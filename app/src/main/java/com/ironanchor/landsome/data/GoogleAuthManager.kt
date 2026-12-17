package com.ironanchor.landsome.data

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.ironanchor.landsome.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

sealed class GoogleSignInOutcome {
    data class Success(
        val displayName: String,
        val email: String,
        val avatarUrl: String?,
        val idToken: String,
        val rawNonce: String,
    ) : GoogleSignInOutcome()

    data object Cancelled : GoogleSignInOutcome()
    data class FallbackToBrowser(val reason: String) : GoogleSignInOutcome()
    data class NotConfigured(val message: String) : GoogleSignInOutcome()
    data class Error(val message: String) : GoogleSignInOutcome()
}

object OAuthPkceVerifierStore {
    private const val FILE_NAME = "oauth_pkce_verifier.tmp"

    @Volatile
    private var inMemoryVerifier: String? = null

    fun save(context: Context, verifier: String) {
        inMemoryVerifier = verifier
        runCatching {
            File(context.cacheDir, FILE_NAME).writeText(verifier, Charsets.UTF_8)
        }
    }

    fun consume(context: Context): String? {
        val memory = inMemoryVerifier
        inMemoryVerifier = null
        val file = File(context.cacheDir, FILE_NAME)
        val disk = runCatching {
            if (file.exists()) file.readText(Charsets.UTF_8).trim().takeIf(String::isNotEmpty) else null
        }.getOrNull()
        runCatching {
            if (file.exists()) file.delete()
        }
        return memory?.takeIf(String::isNotBlank) ?: disk
    }

    fun clear(context: Context) {
        inMemoryVerifier = null
        runCatching {
            val file = File(context.cacheDir, FILE_NAME)
            if (file.exists()) file.delete()
        }
    }
}

object GoogleAuthManager {
    const val OAUTH_REDIRECT_URI = "landsome://auth-callback"
    internal const val CREDENTIAL_TIMEOUT_MS = 25_000L

    suspend fun signIn(activityContext: Context): GoogleSignInOutcome {
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (webClientId.isEmpty()) {
            return GoogleSignInOutcome.NotConfigured(
                "Google Sign-In is not configured yet. Add googleWebClientId to local.properties and rebuild.",
            )
        }

        val rawNonce = UUID.randomUUID().toString()
        val hashedNonce = sha256Hex(rawNonce)

        val credentialManager = CredentialManager.create(activityContext)
        val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
            .setNonce(hashedNonce)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInWithGoogleOption)
            .build()

        return try {
            val response = withTimeout(CREDENTIAL_TIMEOUT_MS) {
                credentialManager.getCredential(
                    context = activityContext,
                    request = request,
                )
            }
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val email = googleCred.id.trim()
                val name = googleCred.displayName?.trim()?.takeIf(String::isNotEmpty)
                    ?: email.substringBefore("@").ifBlank { "Baybay Member" }
                GoogleSignInOutcome.Success(
                    displayName = name,
                    email = email,
                    avatarUrl = googleCred.profilePictureUri?.toString(),
                    idToken = googleCred.idToken,
                    rawNonce = rawNonce,
                )
            } else {
                GoogleSignInOutcome.FallbackToBrowser(
                    "Continuing Google Sign-In in your browser...",
                )
            }
        } catch (_: TimeoutCancellationException) {
            GoogleSignInOutcome.FallbackToBrowser(
                "Native Google Sign-In timed out on this device. Continuing in your browser...",
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInOutcome.Cancelled
        } catch (_: NoCredentialException) {
            GoogleSignInOutcome.FallbackToBrowser(
                "No native Google credential was returned. Continuing in your browser...",
            )
        } catch (_: GetCredentialUnsupportedException) {
            GoogleSignInOutcome.FallbackToBrowser(
                "Native Credential Manager is unavailable on this device. Continuing in your browser...",
            )
        } catch (_: GetCredentialProviderConfigurationException) {
            GoogleSignInOutcome.FallbackToBrowser(
                "Google credential provider is unavailable. Continuing in your browser...",
            )
        } catch (_: GoogleIdTokenParsingException) {
            GoogleSignInOutcome.FallbackToBrowser(
                "Could not parse native Google token. Continuing in your browser...",
            )
        } catch (_: GetCredentialException) {
            GoogleSignInOutcome.FallbackToBrowser(
                "Native Google Sign-In could not finish on this device. Continuing in your browser...",
            )
        } catch (_: Exception) {
            GoogleSignInOutcome.FallbackToBrowser(
                "Switching to browser Google Sign-In...",
            )
        }
    }

    internal fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { "%02x".format(it) }
    }

    internal fun generatePkceVerifier(): String {
        val bytes = ByteArray(48)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    internal fun pkceS256Challenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    internal fun buildSupabaseGoogleOAuthUrl(
        supabaseUrl: String,
        redirectUri: String = OAUTH_REDIRECT_URI,
        codeChallenge: String,
    ): String {
        val base = supabaseUrl.trim().trimEnd('/')
        val encodedRedirect = URLEncoder.encode(redirectUri, Charsets.UTF_8.name())
        val encodedChallenge = URLEncoder.encode(codeChallenge, Charsets.UTF_8.name())
        return "$base/auth/v1/authorize?provider=google&redirect_to=$encodedRedirect&code_challenge=$encodedChallenge&code_challenge_method=s256"
    }
}
