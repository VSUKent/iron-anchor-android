package com.ironanchor.landsome.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

class GoogleAuthPkceTest {

    @Test
    fun pkceS256ChallengeMatchesRfc7636Vector() {
        // RFC 7636 Appendix B test vector
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        val expectedChallenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
        assertEquals(expectedChallenge, GoogleAuthManager.pkceS256Challenge(verifier))
    }

    @Test
    fun generatedPkceVerifierIsUrlSafeAndProperLength() {
        val verifier = GoogleAuthManager.generatePkceVerifier()
        assertTrue(verifier.length in 43..128)
        assertFalse(verifier.contains('='))
        assertFalse(verifier.contains('+'))
        assertFalse(verifier.contains('/'))
    }

    @Test
    fun buildSupabaseGoogleOAuthUrlIncludesProviderRedirectAndPkceParams() {
        val url = GoogleAuthManager.buildSupabaseGoogleOAuthUrl(
            supabaseUrl = "https://example.supabase.co/",
            redirectUri = GoogleAuthManager.OAUTH_REDIRECT_URI,
            codeChallenge = "abc_123-XYZ",
        )
        assertEquals(
            "https://example.supabase.co/auth/v1/authorize?provider=google&redirect_to=landsome%3A%2F%2Fauth-callback&code_challenge=abc_123-XYZ&code_challenge_method=s256",
            url,
        )
    }

    @Test
    fun exchangeOAuthPkceCodeParsesSessionAndSendsExpectedBody() = runBlocking {
        var capturedUrl = ""
        var capturedBody = ""
        val service = SupabaseEmailAuthService(
            supabaseUrl = "https://example.supabase.co",
            publishableKey = "sb_publishable_test",
            resetRedirectUrl = "https://iron-anchor-web.vercel.app/reset-password",
            connectionFactory = { url ->
                capturedUrl = url.toString()
                StubHttpConnection(
                    url = url,
                    status = 200,
                    responseBody = """
                        {
                          "access_token": "pkce-access-token",
                          "refresh_token": "pkce-refresh-token",
                          "expires_in": 3600,
                          "user": {
                            "id": "user-pkce-123",
                            "email": "tester@gmail.com",
                            "user_metadata": {
                              "full_name": "Xiaomi Tester"
                            }
                          }
                        }
                    """.trimIndent(),
                    onBodyWritten = { capturedBody = it },
                )
            },
        )

        val outcome = service.exchangeOAuthPkceCode(
            authCode = "oauth-code-999",
            codeVerifier = "verifier-xyz",
        )
        assertTrue(outcome is EmailAuthOutcome.Success)
        val success = outcome as EmailAuthOutcome.Success
        assertEquals("user-pkce-123", success.userUuid)
        assertEquals("Xiaomi Tester", success.displayName)
        assertEquals("tester@gmail.com", success.email)
        assertEquals("pkce-access-token", success.accessToken)
        assertEquals("pkce-refresh-token", success.refreshToken)
        assertEquals("https://example.supabase.co/auth/v1/token?grant_type=pkce", capturedUrl)
        assertTrue(capturedBody.contains("\"auth_code\":\"oauth-code-999\""))
        assertTrue(capturedBody.contains("\"code_verifier\":\"verifier-xyz\""))
    }

    @Test
    fun emailRateLimit429ReturnsClearEmailLimitMessage() = runBlocking {
        val service = SupabaseEmailAuthService(
            supabaseUrl = "https://example.supabase.co",
            publishableKey = "sb_publishable_test",
            resetRedirectUrl = "https://iron-anchor-web.vercel.app/reset-password",
            connectionFactory = { url ->
                StubHttpConnection(
                    url = url,
                    status = 429,
                    responseBody = """{"code":429,"error_code":"over_email_send_rate_limit","msg":"email rate limit exceeded"}""",
                )
            },
        )

        val outcome = service.signUp("tester@gmail.com", "secret123", "Tester")
        assertTrue(outcome is EmailAuthOutcome.Error)
        val err = (outcome as EmailAuthOutcome.Error).message
        assertTrue(err.contains("Email confirmation limit", ignoreCase = true))
        assertTrue(err.contains("Continue with Google", ignoreCase = true))
    }

    private class StubHttpConnection(
        url: URL,
        private val status: Int,
        private val responseBody: String,
        private val onBodyWritten: (String) -> Unit = {},
    ) : HttpURLConnection(url) {
        private val out = object : ByteArrayOutputStream() {
            override fun close() {
                super.close()
                onBodyWritten(toString(Charsets.UTF_8.name()))
            }
        }

        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy(): Boolean = false
        override fun getOutputStream(): OutputStream = out
        override fun getResponseCode(): Int = status
        override fun getInputStream(): InputStream = ByteArrayInputStream(responseBody.toByteArray(Charsets.UTF_8))
        override fun getErrorStream(): InputStream = ByteArrayInputStream(responseBody.toByteArray(Charsets.UTF_8))
    }
}
