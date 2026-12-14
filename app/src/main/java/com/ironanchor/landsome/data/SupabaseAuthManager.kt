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

sealed class EmailAuthOutcome {
    data class Success(
        val userUuid: String,
        val displayName: String,
        val email: String,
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
}

internal object EmailAuthServiceProvider {
    @Volatile
    var instrumentationOverride: EmailAuthService? = null

    fun create(): EmailAuthService =
        instrumentationOverride ?: SupabaseEmailAuthService(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
            resetRedirectUrl = BuildConfig.PASSWORD_RESET_REDIRECT_URL,
        )
}

class SupabaseEmailAuthService internal constructor(
    private val supabaseUrl: String,
    private val publishableKey: String,
    private val resetRedirectUrl: String,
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
                return@withContext EmailAuthOutcome.Error("Supabase Auth is not configured in local.properties.")
            }
            val body = JSONObject()
                .put("email", cleanEmail)
                .put("password", password)
                .toString()

            postJson("auth/v1/token?grant_type=password", body).fold(
                onSuccess = { json ->
                    val userObj = json.optJSONObject("user")
                    val uid = userObj?.optString("id").orEmpty()
                    val userEmail = userObj?.optString("email").orEmpty().ifBlank { cleanEmail }
                    val meta = userObj?.optJSONObject("user_metadata")
                    val name = meta?.optString("full_name")?.takeIf(String::isNotBlank)
                        ?: meta?.optString("name")?.takeIf(String::isNotBlank)
                        ?: defaultDisplayNameFromEmail(userEmail)
                    if (uid.isBlank()) {
                        EmailAuthOutcome.Error("Sign-in succeeded but account details were incomplete.")
                    } else {
                        EmailAuthOutcome.Success(userUuid = uid, displayName = name, email = userEmail)
                    }
                },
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
            return@withContext EmailAuthOutcome.Error("Supabase Auth is not configured in local.properties.")
        }
        val body = JSONObject()
            .put("email", cleanEmail)
            .put("password", password)
            .put("data", JSONObject().put("full_name", cleanName))
            .toString()

        postJson("auth/v1/signup", body).fold(
            onSuccess = { json ->
                val accessToken = json.optString("access_token")
                val userObj = json.optJSONObject("user") ?: json
                val uid = userObj.optString("id")
                val userEmail = userObj.optString("email").ifBlank { cleanEmail }
                if (accessToken.isNotBlank() && uid.isNotBlank()) {
                    EmailAuthOutcome.Success(
                        userUuid = uid,
                        displayName = cleanName,
                        email = userEmail,
                    )
                } else {
                    EmailAuthOutcome.ConfirmationRequired(
                        "Account created! Check $userEmail to verify your email address, then log in.",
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
                return@withContext PasswordResetOutcome.Error("Supabase Auth is not configured in local.properties.")
            }
            val payload = JSONObject().put("email", cleanEmail)
            val querySuffix = if (resetRedirectUrl.isNotBlank()) {
                "?redirect_to=${java.net.URLEncoder.encode(resetRedirectUrl.trim(), Charsets.UTF_8.name())}"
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

    private fun extractErrorMessage(statusCode: Int, json: JSONObject): String {
        val serverMsg = json.optString("msg").takeIf(String::isNotBlank)
            ?: json.optString("error_description").takeIf(String::isNotBlank)
            ?: json.optString("message").takeIf(String::isNotBlank)
        return when {
            statusCode == 429 -> "Too many requests. Please wait a minute before trying again."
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
