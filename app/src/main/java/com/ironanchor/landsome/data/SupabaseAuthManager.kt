package com.ironanchor.landsome.data

import com.ironanchor.landsome.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant

sealed class EmailAuthOutcome {
    data class Success(
        val userUuid: String,
        val displayName: String,
        val email: String,
        val accessToken: String? = null,
        val refreshToken: String? = null,
        val expiresAtEpochSec: Long? = null,
        val avatarUrl: String? = null,
    ) : EmailAuthOutcome()

    data class ConfirmationRequired(val message: String) : EmailAuthOutcome()
    data class Error(val message: String) : EmailAuthOutcome()
}

sealed class PasswordResetOutcome {
    data class Sent(val message: String) : PasswordResetOutcome()
    data class Error(val message: String) : PasswordResetOutcome()
}

interface EmailAuthService {
    suspend fun signIn(email: String, password: String): EmailAuthOutcome
    suspend fun signUp(email: String, password: String, displayName: String): EmailAuthOutcome
    suspend fun sendPasswordReset(email: String): PasswordResetOutcome
    suspend fun signInWithGoogleIdToken(
        idToken: String,
        rawNonce: String,
        fallbackDisplayName: String,
        fallbackEmail: String,
        fallbackAvatarUrl: String?,
    ): EmailAuthOutcome = EmailAuthOutcome.Error("Google cloud authentication is unavailable.")

    suspend fun refreshSession(refreshToken: String): EmailAuthOutcome =
        EmailAuthOutcome.Error("Session refresh is unavailable.")

    suspend fun exchangeOAuthPkceCode(
        authCode: String,
        codeVerifier: String,
    ): EmailAuthOutcome = EmailAuthOutcome.Error("Browser OAuth sign-in is unavailable.")

    suspend fun fetchUserFromAccessToken(
        accessToken: String,
        refreshToken: String? = null,
        expiresAtEpochSec: Long? = null,
    ): EmailAuthOutcome = EmailAuthOutcome.Error("Browser OAuth session lookup is unavailable.")
}

internal object EmailAuthServiceProvider {
    @Volatile
    var instrumentationOverride: EmailAuthService? = null

    fun create(): EmailAuthService =
        instrumentationOverride ?: SupabaseEmailAuthService(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
            resetRedirectUrl = BuildConfig.PASSWORD_RESET_REDIRECT_URL,
            confirmRedirectUrl = BuildConfig.EMAIL_CONFIRM_REDIRECT_URL,
        )
}

class SupabaseEmailAuthService internal constructor(
    private val supabaseUrl: String,
    private val publishableKey: String,
    private val resetRedirectUrl: String,
    private val confirmRedirectUrl: String = "https://iron-anchor-web.vercel.app/confirm-email",
    private val connectionFactory: (URL) -> HttpURLConnection = { url ->
        url.openConnection() as HttpURLConnection
    },
) : EmailAuthService {

    override suspend fun signIn(email: String, password: String): EmailAuthOutcome =
        withContext(Dispatchers.IO) {
            val cleanEmail = email.trim()
            if (!isLikelyEmail(cleanEmail)) {
                return@withContext EmailAuthOutcome.Error("Enter a valid email address.")
            }
            if (password.length < 6) {
                return@withContext EmailAuthOutcome.Error("Password must be at least 6 characters.")
            }
            if (!isConfigured()) {
                return@withContext EmailAuthOutcome.Error("Supabase Auth is not configured.")
            }
            val body = JSONObject()
                .put("email", cleanEmail)
                .put("password", password)
                .toString()

            postJson("auth/v1/token?grant_type=password", body).fold(
                onSuccess = { json -> parseSessionResponse(json, fallbackEmail = cleanEmail) },
                onFailure = { msg -> EmailAuthOutcome.Error(msg) },
            )
        }

    override suspend fun signUp(
        email: String,
        password: String,
        displayName: String,
    ): EmailAuthOutcome = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim()
        val cleanName = displayName.trim().ifBlank { defaultDisplayNameFromEmail(cleanEmail) }
        if (!isLikelyEmail(cleanEmail)) {
            return@withContext EmailAuthOutcome.Error("Enter a valid email address.")
        }
        if (password.length < 6) {
            return@withContext EmailAuthOutcome.Error("Password must be at least 6 characters.")
        }
        if (!isConfigured()) {
            return@withContext EmailAuthOutcome.Error("Supabase Auth is not configured.")
        }
        val body = JSONObject()
            .put("email", cleanEmail)
            .put("password", password)
            .put("data", JSONObject().put("full_name", cleanName))
            .toString()
        val querySuffix = if (confirmRedirectUrl.isNotBlank()) {
            "?redirect_to=${URLEncoder.encode(confirmRedirectUrl.trim(), Charsets.UTF_8.name())}"
        } else {
            ""
        }

        postJson("auth/v1/signup$querySuffix", body).fold(
            onSuccess = { json ->
                val accessToken = json.optString("access_token")
                val userObj = json.optJSONObject("user") ?: json
                val uid = userObj.optString("id")
                val userEmail = userObj.optString("email").ifBlank { cleanEmail }
                val identities = userObj.optJSONArray("identities")
                if (accessToken.isNotBlank() && uid.isNotBlank()) {
                    parseSessionResponse(
                        json = json,
                        fallbackDisplayName = cleanName,
                        fallbackEmail = userEmail,
                    )
                } else if (identities != null && identities.length() == 0) {
                    EmailAuthOutcome.Error(
                        "An account with $userEmail already exists. Switch to Log in or tap Forgot password.",
                    )
                } else {
                    EmailAuthOutcome.ConfirmationRequired(
                        "Account created! Check $userEmail (including Spam) and tap Confirm email address, then log in.",
                    )
                }
            },
            onFailure = { msg -> EmailAuthOutcome.Error(msg) },
        )
    }

    override suspend fun sendPasswordReset(email: String): PasswordResetOutcome =
        withContext(Dispatchers.IO) {
            val cleanEmail = email.trim()
            if (!isLikelyEmail(cleanEmail)) {
                return@withContext PasswordResetOutcome.Error("Enter the email address for your account.")
            }
            if (!isConfigured()) {
                return@withContext PasswordResetOutcome.Error("Supabase Auth is not configured.")
            }
            val payload = JSONObject().put("email", cleanEmail)
            val querySuffix = if (resetRedirectUrl.isNotBlank()) {
                "?redirect_to=${URLEncoder.encode(resetRedirectUrl.trim(), Charsets.UTF_8.name())}"
            } else {
                ""
            }
            postJson("auth/v1/recover$querySuffix", payload.toString()).fold(
                onSuccess = {
                    PasswordResetOutcome.Sent(
                        "Password reset email sent to $cleanEmail. Check your inbox (and spam folder) and open the reset link.",
                    )
                },
                onFailure = { msg -> PasswordResetOutcome.Error(msg) },
            )
        }

    override suspend fun signInWithGoogleIdToken(
        idToken: String,
        rawNonce: String,
        fallbackDisplayName: String,
        fallbackEmail: String,
        fallbackAvatarUrl: String?,
    ): EmailAuthOutcome = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext EmailAuthOutcome.Error("Supabase Auth is not configured.")
        }
        val body = JSONObject()
            .put("provider", "google")
            .put("id_token", idToken)
            .apply {
                if (rawNonce.isNotBlank()) put("nonce", rawNonce)
            }
            .toString()

        postJson("auth/v1/token?grant_type=id_token", body).fold(
            onSuccess = { json ->
                parseSessionResponse(
                    json = json,
                    fallbackDisplayName = fallbackDisplayName,
                    fallbackEmail = fallbackEmail,
                    fallbackAvatarUrl = fallbackAvatarUrl,
                )
            },
            onFailure = { msg -> EmailAuthOutcome.Error(msg) },
        )
    }

    override suspend fun refreshSession(refreshToken: String): EmailAuthOutcome =
        withContext(Dispatchers.IO) {
            val cleanRefresh = refreshToken.trim()
            if (cleanRefresh.isEmpty()) {
                return@withContext EmailAuthOutcome.Error("Missing refresh token. Please sign in again.")
            }
            if (!isConfigured()) {
                return@withContext EmailAuthOutcome.Error("Supabase Auth is not configured.")
            }
            val body = JSONObject().put("refresh_token", cleanRefresh).toString()
            postJson("auth/v1/token?grant_type=refresh_token", body).fold(
                onSuccess = { json -> parseSessionResponse(json) },
                onFailure = { msg -> EmailAuthOutcome.Error(msg) },
            )
        }

    override suspend fun exchangeOAuthPkceCode(
        authCode: String,
        codeVerifier: String,
    ): EmailAuthOutcome = withContext(Dispatchers.IO) {
        val cleanCode = authCode.trim()
        val cleanVerifier = codeVerifier.trim()
        if (cleanCode.isEmpty() || cleanVerifier.isEmpty()) {
            return@withContext EmailAuthOutcome.Error("Browser sign-in session expired. Please try again.")
        }
        if (!isConfigured()) {
            return@withContext EmailAuthOutcome.Error("Supabase Auth is not configured.")
        }
        val body = JSONObject()
            .put("auth_code", cleanCode)
            .put("code_verifier", cleanVerifier)
            .toString()
        postJson("auth/v1/token?grant_type=pkce", body).fold(
            onSuccess = { json -> parseSessionResponse(json) },
            onFailure = { msg -> EmailAuthOutcome.Error(msg) },
        )
    }

    override suspend fun fetchUserFromAccessToken(
        accessToken: String,
        refreshToken: String?,
        expiresAtEpochSec: Long?,
    ): EmailAuthOutcome = withContext(Dispatchers.IO) {
        val cleanToken = accessToken.trim()
        if (cleanToken.isEmpty()) {
            return@withContext EmailAuthOutcome.Error("Missing browser sign-in token. Please try again.")
        }
        if (!isConfigured()) {
            return@withContext EmailAuthOutcome.Error("Supabase Auth is not configured.")
        }
        getJson("auth/v1/user", bearerToken = cleanToken).fold(
            onSuccess = { userJson ->
                val wrapped = JSONObject()
                    .put("user", userJson)
                    .put("access_token", cleanToken)
                    .apply {
                        if (!refreshToken.isNullOrBlank()) put("refresh_token", refreshToken)
                        if (expiresAtEpochSec != null && expiresAtEpochSec > 0L) put("expires_at", expiresAtEpochSec)
                    }
                parseSessionResponse(wrapped)
            },
            onFailure = { msg -> EmailAuthOutcome.Error(msg) },
        )
    }

    private fun parseSessionResponse(
        json: JSONObject,
        fallbackDisplayName: String? = null,
        fallbackEmail: String? = null,
        fallbackAvatarUrl: String? = null,
    ): EmailAuthOutcome {
        val userObj = json.optJSONObject("user")
        val uid = userObj?.optString("id").orEmpty()
        val userEmail = userObj?.optString("email").orEmpty().ifBlank { fallbackEmail.orEmpty() }
        val meta = userObj?.optJSONObject("user_metadata")
        val name = meta?.optString("full_name")?.takeIf(String::isNotBlank)
            ?: meta?.optString("name")?.takeIf(String::isNotBlank)
            ?: fallbackDisplayName?.takeIf(String::isNotBlank)
            ?: defaultDisplayNameFromEmail(userEmail)
        val avatar = meta?.optString("avatar_url")?.takeIf(String::isNotBlank)
            ?: meta?.optString("picture")?.takeIf(String::isNotBlank)
            ?: fallbackAvatarUrl
        val accessToken = json.optString("access_token").takeIf(String::isNotBlank)
        val refreshToken = json.optString("refresh_token").takeIf(String::isNotBlank)
        val expiresAt = when {
            json.has("expires_at") && !json.isNull("expires_at") -> json.optLong("expires_at", 0L).takeIf { it > 0L }
            json.has("expires_in") && !json.isNull("expires_in") -> {
                val ttl = json.optLong("expires_in", 0L)
                if (ttl > 0L) Instant.now().epochSecond + ttl else null
            }
            else -> null
        }
        return if (uid.isBlank()) {
            EmailAuthOutcome.Error("Sign-in succeeded but account details were incomplete.")
        } else {
            EmailAuthOutcome.Success(
                userUuid = uid,
                displayName = name,
                email = userEmail,
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtEpochSec = expiresAt,
                avatarUrl = avatar,
            )
        }
    }

    private fun isConfigured(): Boolean =
        supabaseUrl.trim().startsWith("https://") && publishableKey.trim().isNotEmpty()

    private inline fun <T> HttpResult.fold(
        onSuccess: (JSONObject) -> T,
        onFailure: (String) -> T,
    ): T = when (this) {
        is HttpResult.Ok -> onSuccess(json)
        is HttpResult.Err -> onFailure(message)
    }

    private sealed class HttpResult {
        data class Ok(val json: JSONObject) : HttpResult()
        data class Err(val message: String) : HttpResult()
    }

    private fun postJson(path: String, jsonBody: String): HttpResult {
        val base = supabaseUrl.trim().trimEnd('/')
        return try {
            val connection = connectionFactory(URL("$base/$path"))
            connection.requestMethod = "POST"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.doOutput = true
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("apikey", publishableKey.trim())
            try {
                connection.outputStream.use { out ->
                    out.write(jsonBody.toByteArray(Charsets.UTF_8))
                }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val raw = stream?.readUtf8().orEmpty().trim()
                val parsed = if (raw.isEmpty()) {
                    JSONObject()
                } else {
                    try {
                        JSONObject(raw)
                    } catch (_: JSONException) {
                        JSONObject()
                    }
                }
                if (code in 200..299) {
                    HttpResult.Ok(parsed)
                } else {
                    HttpResult.Err(extractErrorMessage(code, parsed))
                }
            } finally {
                connection.disconnect()
            }
        } catch (_: IOException) {
            HttpResult.Err("Could not reach the authentication service. Check your internet connection and try again.")
        } catch (_: Exception) {
            HttpResult.Err("Authentication request failed. Please try again.")
        }
    }

    private fun getJson(path: String, bearerToken: String): HttpResult {
        val base = supabaseUrl.trim().trimEnd('/')
        return try {
            val connection = connectionFactory(URL("$base/$path"))
            connection.requestMethod = "GET"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("apikey", publishableKey.trim())
            connection.setRequestProperty("Authorization", "Bearer $bearerToken")
            try {
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val raw = stream?.readUtf8().orEmpty().trim()
                val parsed = if (raw.isEmpty()) {
                    JSONObject()
                } else {
                    try {
                        JSONObject(raw)
                    } catch (_: JSONException) {
                        JSONObject()
                    }
                }
                if (code in 200..299) {
                    HttpResult.Ok(parsed)
                } else {
                    HttpResult.Err(extractErrorMessage(code, parsed))
                }
            } finally {
                connection.disconnect()
            }
        } catch (_: IOException) {
            HttpResult.Err("Could not reach the authentication service. Check your internet connection and try again.")
        } catch (_: Exception) {
            HttpResult.Err("Authentication request failed. Please try again.")
        }
    }

    private fun extractErrorMessage(statusCode: Int, json: JSONObject): String {
        val errorCode = json.optString("error_code").trim().lowercase()
        val serverMsg = json.optString("msg").takeIf(String::isNotBlank)
            ?: json.optString("error_description").takeIf(String::isNotBlank)
            ?: json.optString("message").takeIf(String::isNotBlank)
        return when {
            statusCode == 429 && (
                errorCode == "over_email_send_rate_limit" ||
                    serverMsg?.contains("email rate limit", ignoreCase = true) == true
                ) -> "Email confirmation limit was temporarily reached. Please try again later or use Continue with Google."
            statusCode == 429 -> serverMsg ?: "Too many attempts right now. Please wait a moment and try again."
            serverMsg != null -> serverMsg
            statusCode == 400 -> "Invalid email or password."
            else -> "Authentication error (HTTP $statusCode). Please try again."
        }
    }

    private fun InputStream.readUtf8(): String =
        BufferedReader(InputStreamReader(this, Charsets.UTF_8)).use { it.readText() }

    private companion object {
        const val TIMEOUT_MS = 12_000

        fun isLikelyEmail(value: String): Boolean {
            val at = value.indexOf('@')
            return at > 0 && value.indexOf('.', at + 1) > at + 1 && !value.contains(' ')
        }

        fun defaultDisplayNameFromEmail(email: String): String =
            email.substringBefore("@")
                .split('.', '_', '-', ' ')
                .filter(String::isNotBlank)
                .joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
                .ifBlank { "Baybay Member" }
    }
}
