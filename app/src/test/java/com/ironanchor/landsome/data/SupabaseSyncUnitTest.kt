package com.ironanchor.landsome.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

class SupabaseSyncUnitTest {

    @Test
    fun signUpPassesConfirmEmailRedirectUrl() = runBlocking {
        val recordedUrls = mutableListOf<String>()
        val service = SupabaseEmailAuthService(
            supabaseUrl = "https://shratujcskhkkxjtskrh.supabase.co",
            publishableKey = "sb_publishable_test",
            resetRedirectUrl = "https://iron-anchor-web.vercel.app/reset-password",
            confirmRedirectUrl = "https://iron-anchor-web.vercel.app/confirm-email",
            connectionFactory = { url ->
                recordedUrls += url.toString()
                RecordingHttpConnection(
                    url = url,
                    responseCodeValue = 200,
                    responseBody = """{"id":"11111111-1111-4111-8111-000000000010","email":"test@baybay.ph"}""",
                )
            },
        )

        val outcome = service.signUp("test@baybay.ph", "secret123", "Test User")
        assertTrue(outcome is EmailAuthOutcome.ConfirmationRequired)
        assertEquals(1, recordedUrls.size)
        assertEquals(
            "https://shratujcskhkkxjtskrh.supabase.co/auth/v1/signup?redirect_to=https%3A%2F%2Firon-anchor-web.vercel.app%2Fconfirm-email",
            recordedUrls.first(),
        )
    }

    @Test
    fun signUpDetectsExistingEmailWhenIdentitiesIsEmpty() = runBlocking {
        val service = SupabaseEmailAuthService(
            supabaseUrl = "https://shratujcskhkkxjtskrh.supabase.co",
            publishableKey = "sb_publishable_test",
            resetRedirectUrl = "https://iron-anchor-web.vercel.app/reset-password",
            confirmRedirectUrl = "https://iron-anchor-web.vercel.app/confirm-email",
            connectionFactory = { url ->
                RecordingHttpConnection(
                    url = url,
                    responseCodeValue = 200,
                    responseBody = """{"id":"11111111-1111-4111-8111-000000000010","email":"existing@baybay.ph","identities":[]}""",
                )
            },
        )

        val outcome = service.signUp("existing@baybay.ph", "secret123", "Existing User")
        assertTrue(outcome is EmailAuthOutcome.Error)
        assertTrue((outcome as EmailAuthOutcome.Error).message.contains("already exists"))
    }

    @Test
    fun googleIdTokenExchangeReturnsJwtAndUserUuid() = runBlocking {
        val bodies = mutableListOf<String>()
        val service = SupabaseEmailAuthService(
            supabaseUrl = "https://shratujcskhkkxjtskrh.supabase.co",
            publishableKey = "sb_publishable_test",
            resetRedirectUrl = "https://iron-anchor-web.vercel.app/reset-password",
            connectionFactory = { url ->
                RecordingHttpConnection(
                    url = url,
                    responseCodeValue = 200,
                    responseBody = """
                        {
                          "access_token": "supa-jwt-123",
                          "refresh_token": "supa-refresh-456",
                          "expires_at": 1999999999,
                          "user": {
                            "id": "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
                            "email": "kent@gmail.com",
                            "user_metadata": { "full_name": "Kent Aseo" }
                          }
                        }
                    """.trimIndent(),
                    onBody = { bodies += it },
                )
            },
        )

        val outcome = service.signInWithGoogleIdToken(
            idToken = "google-id-token",
            rawNonce = "nonce-raw",
            fallbackDisplayName = "Kent",
            fallbackEmail = "kent@gmail.com",
            fallbackAvatarUrl = null,
        )
        assertTrue(outcome is EmailAuthOutcome.Success)
        val success = outcome as EmailAuthOutcome.Success
        assertEquals("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa", success.userUuid)
        assertEquals("supa-jwt-123", success.accessToken)
        assertEquals("supa-refresh-456", success.refreshToken)
        assertTrue(bodies.first().contains("\"provider\":\"google\""))
        assertTrue(bodies.first().contains("\"nonce\":\"nonce-raw\""))
    }

    @Test
    fun upsertListingPublishesDraftThenPhotosThenActivates() = runBlocking {
        val calls = mutableListOf<Pair<String, String>>()
        val service = SupabaseListingsSyncService(
            supabaseUrl = "https://shratujcskhkkxjtskrh.supabase.co",
            publishableKey = "sb_publishable_test",
            connectionFactory = { url ->
                val body = when {
                    url.path.endsWith("/rest/v1/listings") && url.query != null -> "[]"
                    url.path.endsWith("/rest/v1/listing_locations") && url.query != null -> "[]"
                    url.path.endsWith("/rest/v1/listing_private_details") && url.query != null -> "[]"
                    url.path.endsWith("/rest/v1/listing_photos") && url.query != null -> "[]"
                    else -> """[{"listing_uuid":"44444444-4444-4444-8444-444444444444"}]"""
                }
                RecordingHttpConnection(
                    url = url,
                    responseCodeValue = 200,
                    responseBody = body,
                    onMethod = { method -> calls += method to url.path },
                )
            },
            fileBytesReader = { byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) },
        )

        val draft = SellerListingDraft(
            id = "44444444-4444-4444-8444-444444444444",
            ownerUuid = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
            ownerDisplayName = "Kent Aseo",
            title = "Baybay Farm Lot",
            transactionType = "sale",
            price = "1200000",
            areaValue = "1.2",
            areaUnit = "hectare",
            barangayId = "11111111-1111-4111-8111-000000000001",
            landTypeId = "22222222-2222-4222-8222-000000000001",
            localPhotoPaths = listOf("/fake/photo.jpg"),
            exactLatitude = 10.68,
            exactLongitude = 124.80,
            contact = SellerContactInfo("09171234567", "m.me/kent"),
        )

        val result = service.upsertListing(draft, publish = true, accessToken = "jwt-123")
        assertTrue(result is CloudListingSyncResult.Success)
        val synced = (result as CloudListingSyncResult.Success).syncedDraft
        assertEquals("active", synced.status)
        assertTrue(synced.localPhotoPaths.first().startsWith("https://shratujcskhkkxjtskrh.supabase.co/storage/v1/object/public/listing-photos/"))

        val storageIdx = calls.indexOfFirst { it.second.contains("/storage/v1/object/listing-photos/") }
        val photoInsertIdx = calls.indexOfFirst { it.first == "POST" && it.second.endsWith("/rest/v1/listing_photos") }
        val activateIdx = calls.indexOfLast { it.first == "PATCH" && it.second.endsWith("/rest/v1/listings") }
        assertTrue("Photo must upload before listing_photos insert", storageIdx in 0 until photoInsertIdx)
        assertTrue("listing_photos insert must happen before activating listing", photoInsertIdx < activateIdx)
    }
}

private class RecordingHttpConnection(
    url: URL,
    private val responseCodeValue: Int,
    private val responseBody: String,
    private val onMethod: (String) -> Unit = {},
    private val onBody: (String) -> Unit = {},
) : HttpURLConnection(url) {
    private val out = ByteArrayOutputStream()
    private var recorded = false

    override fun setRequestMethod(method: String?) {
        // Bypass JDK HttpURLConnection's PATCH restriction in JVM unit tests (Android OkHttp supports PATCH natively)
        this.method = method
    }

    override fun getOutputStream(): OutputStream = out

    override fun getResponseCode(): Int {
        if (!recorded) {
            recorded = true
            onMethod(method ?: "GET")
            if (out.size() > 0) {
                onBody(out.toString(Charsets.UTF_8.name()))
            }
        }
        return responseCodeValue
    }

    override fun getInputStream(): InputStream = ByteArrayInputStream(responseBody.toByteArray(Charsets.UTF_8))
    override fun getErrorStream(): InputStream = ByteArrayInputStream(responseBody.toByteArray(Charsets.UTF_8))
    override fun disconnect() = Unit
    override fun usingProxy(): Boolean = false
    override fun connect() = Unit
}
