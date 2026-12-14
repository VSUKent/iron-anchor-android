package com.ironanchor.landsome.data

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.ironanchor.landsome.BuildConfig
import java.security.MessageDigest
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
    data class NotConfigured(val message: String) : GoogleSignInOutcome()
    data class Error(val message: String) : GoogleSignInOutcome()
}

object GoogleAuthManager {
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
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(false)
            .setNonce(hashedNonce)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val response = credentialManager.getCredential(
                context = activityContext,
                request = request,
            )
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
                GoogleSignInOutcome.Error("Unexpected Google credential response. Please try again.")
            }
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInOutcome.Cancelled
        } catch (_: NoCredentialException) {
            GoogleSignInOutcome.Error(
                "No Google account is available on this device. Sign into a Google account in device Settings and try again.",
            )
        } catch (_: GoogleIdTokenParsingException) {
            GoogleSignInOutcome.Error("Could not read your Google account credentials. Please try again.")
        } catch (e: GetCredentialException) {
            val detail = e.errorMessage?.toString()?.takeIf(String::isNotBlank)
            GoogleSignInOutcome.Error(
                detail ?: "Google Sign-In failed. Check your internet connection and Google Play Services.",
            )
        } catch (_: Exception) {
            GoogleSignInOutcome.Error("Could not start Google Sign-In. Please try again.")
        }
    }

    internal fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { "%02x".format(it) }
    }
}
