package com.ironanchor.landsome.ui.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.ironanchor.landsome.BuildConfig
import com.ironanchor.landsome.data.AccountWorkspaceData
import com.ironanchor.landsome.data.ApiConfigurationException
import com.ironanchor.landsome.data.ApiException
import com.ironanchor.landsome.data.AppMode
import com.ironanchor.landsome.data.AuthProvider
import com.ironanchor.landsome.data.BaybayBarangays
import com.ironanchor.landsome.data.CatalogEntry
import com.ironanchor.landsome.data.CloudListingSyncResult
import com.ironanchor.landsome.data.CloudListingsGateway
import com.ironanchor.landsome.data.CloudMutationResult
import com.ironanchor.landsome.data.EmailAuthOutcome
import com.ironanchor.landsome.data.EmailAuthService
import com.ironanchor.landsome.data.GoogleAuthManager
import com.ironanchor.landsome.data.GoogleSignInOutcome
import com.ironanchor.landsome.data.LISTINGS_PAGE_SIZE
import com.ironanchor.landsome.data.Listing
import com.ironanchor.landsome.data.ListingDetails
import com.ironanchor.landsome.data.ListingFilters
import com.ironanchor.landsome.data.ListingReportRecord
import com.ironanchor.landsome.data.ListingsRepository
import com.ironanchor.landsome.data.LocalDocumentManager
import com.ironanchor.landsome.data.LocalPhotoManager
import com.ironanchor.landsome.data.MapLinkValidationResult
import com.ironanchor.landsome.data.MapLinkValidator
import com.ironanchor.landsome.data.NoOpCloudListingsGateway
import com.ironanchor.landsome.data.OAuthPkceVerifierStore
import com.ironanchor.landsome.data.PasswordResetOutcome
import com.ironanchor.landsome.data.SellerContactInfo
import com.ironanchor.landsome.data.SellerListingDraft
import com.ironanchor.landsome.data.ThemePreference
import com.ironanchor.landsome.data.UserSession
import com.ironanchor.landsome.data.WorkspaceNotification
import com.ironanchor.landsome.data.WorkspaceRepository
import com.ironanchor.landsome.data.WorkspaceSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.time.Instant
import java.util.UUID

enum class BuyerTab {
    HOME,
    SAVED,
    SEARCH,
    PROFILE,
}

enum class SellerTab {
    MY_POSTS,
    NOTIFICATIONS,
    PROFILE,
}

enum class SearchViewMode {
    LIST,
    MAP,
}

sealed class RootScreen {
    data object Onboarding : RootScreen()
    data object Login : RootScreen()
    data object ModeChooser : RootScreen()
    data object BuyerShell : RootScreen()
    data object SellerShell : RootScreen()
}

data class SnackbarNotice(
    val id: Long,
    val message: String,
)

data class LandsomeUiState(
    val hasCompletedOnboarding: Boolean = false,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val rootScreen: RootScreen = RootScreen.Onboarding,
    val session: UserSession = UserSession.SignedOut,
    val activeMode: AppMode? = null,
    val buyerTab: BuyerTab = BuyerTab.HOME,
    val sellerTab: SellerTab = SellerTab.MY_POSTS,
    val searchViewMode: SearchViewMode = SearchViewMode.LIST,
    val isBuyerUpdatesOpen: Boolean = false,
    val signInPromptReason: String? = null,
    val isOAuthBrowserPending: Boolean = false,
    val authTransientError: String? = null,
    val snackbarNotice: SnackbarNotice? = null,
    val defaultSellerContact: SellerContactInfo = SellerContactInfo(),
    // Public API browse & detail state
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMoreRemoteListings: Boolean = false,
    val isRefreshingUpdates: Boolean = false,
    val isSavingListing: Boolean = false,
    val isDeletingAccount: Boolean = false,
    val error: String? = null,
    val remoteListings: List<Listing> = emptyList(),
    val allLocalActiveListings: List<Listing> = emptyList(),
    val barangays: List<CatalogEntry> = BaybayBarangays.defaultCatalog(),
    val landTypes: List<CatalogEntry> = emptyList(),
    val filters: ListingFilters = ListingFilters(),
    val searchText: String = "",
    val selectedListingId: String? = null,
    val detail: ListingDetails? = null,
    val isDetailLoading: Boolean = false,
    val detailError: String? = null,
    // Per-account saved & comparison state
    val favoriteListingIds: Set<String> = emptySet(),
    val selectedCompareIds: Set<String> = emptySet(),
    val isComparing: Boolean = false,
    val comparedListings: List<Listing> = emptyList(),
    val compareError: String? = null,
    // Per-account participation & seller state
    val subscribedBarangayIds: Set<String> = emptySet(),
    val sellerListings: List<SellerListingDraft> = emptyList(),
    val editingSellerListingId: String? = null,
    val isEditorOpen: Boolean = false,
    val reports: List<ListingReportRecord> = emptyList(),
    val notifications: List<WorkspaceNotification> = emptyList(),
    val seenVerificationFingerprints: Set<String> = emptySet(),
    val pendingSystemNotifications: List<WorkspaceNotification> = emptyList(),
) {
    val isSignedIn: Boolean get() = session is UserSession.SignedIn
    val isGuest: Boolean get() = session is UserSession.Guest

    val currentUserUuid: String?
        get() = (session as? UserSession.SignedIn)?.userUuid

    val currentDisplayName: String
        get() = when (session) {
            is UserSession.SignedIn -> session.displayName
            UserSession.Guest, UserSession.SignedOut -> "Guest"
        }

    val allFeedListings: List<Listing>
        get() {
            val localIds = allLocalActiveListings.mapTo(mutableSetOf()) { it.id }
            return allLocalActiveListings + remoteListings.filterNot { it.id in localIds }
        }

    val savedListings: List<Listing>
        get() = allFeedListings.filter { it.id in favoriteListingIds }

    val unreadUpdateCount: Int
        get() = notifications.count { !it.isRead }
}

class LandsomeAppStateHolder(
    private val listingsRepository: ListingsRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val emailAuthService: EmailAuthService? = null,
    private val cloudListingsGateway: CloudListingsGateway = NoOpCloudListingsGateway(),
    private val stateDispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
) : ViewModel() {

    private var accountsMap: MutableMap<String, AccountWorkspaceData> = mutableMapOf()
    private val backgroundScope = CoroutineScope(SupervisorJob() + stateDispatcher)
    private var noticeSeq: Long = 0L
    private var hasLoadedCatalog = false
    private var isExchangingOAuthCallback = false

    override fun onCleared() {
        backgroundScope.cancel()
        super.onCleared()
    }

    var state by mutableStateOf(initialStateFromStore())
        private set

    private fun initialStateFromStore(): LandsomeUiState {
        val snapshot = workspaceRepository.loadSnapshot()
        accountsMap = snapshot.accounts.toMutableMap()
        val account = snapshot.currentAccount()
        val root = when {
            !snapshot.hasCompletedOnboarding -> RootScreen.Onboarding
            snapshot.session is UserSession.SignedOut -> RootScreen.Login
            snapshot.session is UserSession.Guest -> RootScreen.BuyerShell
            snapshot.session is UserSession.SignedIn -> when (account.activeMode) {
                AppMode.BUYER -> RootScreen.BuyerShell
                AppMode.SELLER -> RootScreen.SellerShell
                null -> RootScreen.ModeChooser
            }
            else -> RootScreen.Login
        }
        return LandsomeUiState(
            hasCompletedOnboarding = snapshot.hasCompletedOnboarding,
            themePreference = snapshot.themePreference,
            rootScreen = root,
            session = snapshot.session,
            activeMode = account.activeMode,
            defaultSellerContact = account.defaultSellerContact,
            favoriteListingIds = account.favoriteListingIds,
            subscribedBarangayIds = account.subscribedBarangayIds,
            sellerListings = account.sellerListings,
            allLocalActiveListings = collectAllActiveLocalListings(),
            reports = account.reports,
            notifications = account.notifications,
            seenVerificationFingerprints = account.seenVerificationFingerprints,
        )
    }

    private fun collectAllActiveLocalListings(): List<Listing> =
        accountsMap.values
            .flatMap { it.sellerListings }
            .filter { it.status == "active" }
            .sortedByDescending { it.updatedAt }
            .map { it.toListing() }

    private fun findAnyLocalDraft(listingId: String): SellerListingDraft? =
        accountsMap.values
            .asSequence()
            .flatMap { it.sellerListings.asSequence() }
            .firstOrNull { it.id == listingId }

    private fun syncCurrentAccountIntoMap() {
        val uid = state.currentUserUuid ?: return
        accountsMap[uid] = AccountWorkspaceData(
            activeMode = state.activeMode,
            defaultSellerContact = state.defaultSellerContact,
            favoriteListingIds = state.favoriteListingIds,
            subscribedBarangayIds = state.subscribedBarangayIds,
            sellerListings = state.sellerListings,
            reports = state.reports,
            notifications = state.notifications,
            seenVerificationFingerprints = state.seenVerificationFingerprints,
        )
    }

    private fun persistWorkspace() {
        syncCurrentAccountIntoMap()
        workspaceRepository.saveSnapshot(
            WorkspaceSnapshot(
                hasCompletedOnboarding = state.hasCompletedOnboarding,
                themePreference = state.themePreference,
                session = state.session,
                accounts = accountsMap.toMap(),
            ),
        )
    }

    fun setThemePreference(preference: ThemePreference) {
        if (state.themePreference == preference) return
        state = state.copy(themePreference = preference)
        persistWorkspace()
    }

    fun toggleLightDark(isCurrentlyDark: Boolean) {
        setThemePreference(if (isCurrentlyDark) ThemePreference.LIGHT else ThemePreference.DARK)
    }

    private fun nextNotice(message: String): SnackbarNotice {
        noticeSeq += 1
        return SnackbarNotice(id = noticeSeq, message = message)
    }

    fun clearSnackbar() {
        state = state.copy(snackbarNotice = null)
    }

    fun showToast(message: String) {
        state = state.copy(snackbarNotice = nextNotice(message))
    }

    // ---- Onboarding ----

    fun completeOnboarding() {
        val nextRoot = when (state.session) {
            UserSession.SignedOut -> RootScreen.Login
            UserSession.Guest -> RootScreen.BuyerShell
            is UserSession.SignedIn -> when (state.activeMode) {
                AppMode.BUYER -> RootScreen.BuyerShell
                AppMode.SELLER -> RootScreen.SellerShell
                null -> RootScreen.ModeChooser
            }
        }
        state = state.copy(
            hasCompletedOnboarding = true,
            rootScreen = nextRoot,
        )
        persistWorkspace()
    }

    fun replayOnboarding() {
        state = state.copy(
            rootScreen = RootScreen.Onboarding,
            isBuyerUpdatesOpen = false,
            selectedListingId = null,
            isEditorOpen = false,
            isComparing = false,
        )
    }

    // ---- Authentication (Live Google + Live Supabase Email/Password + Forgot Password) ----

    suspend fun signInWithEmail(email: String, password: String): String? {
        val service = emailAuthService
            ?: return "Email sign-in service is unavailable."
        return when (val result = service.signIn(email, password)) {
            is EmailAuthOutcome.Success -> {
                completeSignIn(
                    UserSession.SignedIn(
                        userUuid = result.userUuid,
                        displayName = result.displayName,
                        username = result.email,
                        authProvider = AuthProvider.SUPABASE_EMAIL,
                        avatarUrl = result.avatarUrl,
                        accessToken = result.accessToken,
                        refreshToken = result.refreshToken,
                        expiresAtEpochSec = result.expiresAtEpochSec,
                    ),
                    banner = "Welcome back, ${result.displayName}!",
                )
                syncMyListingsFromCloud()
                null
            }
            is EmailAuthOutcome.ConfirmationRequired -> result.message
            is EmailAuthOutcome.Error -> result.message
        }
    }

    suspend fun signUpWithEmail(
        email: String,
        password: String,
        displayName: String,
    ): Pair<Boolean, String?> {
        val service = emailAuthService
            ?: return Pair(false, "Account creation service is unavailable.")
        return when (val result = service.signUp(email, password, displayName)) {
            is EmailAuthOutcome.Success -> {
                completeSignIn(
                    UserSession.SignedIn(
                        userUuid = result.userUuid,
                        displayName = result.displayName,
                        username = result.email,
                        authProvider = AuthProvider.SUPABASE_EMAIL,
                        avatarUrl = result.avatarUrl,
                        accessToken = result.accessToken,
                        refreshToken = result.refreshToken,
                        expiresAtEpochSec = result.expiresAtEpochSec,
                    ),
                    banner = "Account created! Welcome, ${result.displayName}.",
                )
                syncMyListingsFromCloud()
                Pair(true, null)
            }
            is EmailAuthOutcome.ConfirmationRequired -> {
                state = state.copy(snackbarNotice = nextNotice(result.message))
                Pair(true, result.message)
            }
            is EmailAuthOutcome.Error -> Pair(false, result.message)
        }
    }

    suspend fun sendPasswordResetEmail(email: String): PasswordResetOutcome {
        val service = emailAuthService
            ?: return PasswordResetOutcome.Error("Password reset service is unavailable.")
        val outcome = service.sendPasswordReset(email)
        if (outcome is PasswordResetOutcome.Sent) {
            state = state.copy(snackbarNotice = nextNotice("Password reset link sent to ${email.trim()}."))
        }
        return outcome
    }

    suspend fun signInWithGoogleOutcome(outcome: GoogleSignInOutcome.Success): String? {
        val service = emailAuthService
        if (service == null) {
            signInWithGoogleAccount(outcome.displayName, outcome.email, outcome.avatarUrl)
            return null
        }
        return when (
            val cloudAuth = service.signInWithGoogleIdToken(
                idToken = outcome.idToken,
                rawNonce = outcome.rawNonce,
                fallbackDisplayName = outcome.displayName,
                fallbackEmail = outcome.email,
                fallbackAvatarUrl = outcome.avatarUrl,
            )
        ) {
            is EmailAuthOutcome.Success -> {
                completeSignIn(
                    UserSession.SignedIn(
                        userUuid = cloudAuth.userUuid,
                        displayName = cloudAuth.displayName.ifBlank { outcome.displayName },
                        username = cloudAuth.email.ifBlank { outcome.email.trim().lowercase() },
                        authProvider = AuthProvider.GOOGLE,
                        avatarUrl = cloudAuth.avatarUrl ?: outcome.avatarUrl,
                        accessToken = cloudAuth.accessToken,
                        refreshToken = cloudAuth.refreshToken,
                        expiresAtEpochSec = cloudAuth.expiresAtEpochSec,
                    ),
                    banner = "Signed in with Google as ${cloudAuth.displayName.ifBlank { outcome.displayName }}.",
                )
                syncMyListingsFromCloud()
                null
            }
            is EmailAuthOutcome.ConfirmationRequired -> cloudAuth.message
            is EmailAuthOutcome.Error -> cloudAuth.message
        }
    }

    fun consumeAuthTransientError() {
        if (state.authTransientError != null) {
            state = state.copy(authTransientError = null)
        }
    }

    fun startBrowserGoogleOAuth(context: Context): String? {
        val supabaseUrl = BuildConfig.SUPABASE_URL.trim()
        if (!supabaseUrl.startsWith("https://")) {
            return "Browser Google Sign-In is unavailable because Supabase Auth is not configured."
        }
        val verifier = GoogleAuthManager.generatePkceVerifier()
        val challenge = GoogleAuthManager.pkceS256Challenge(verifier)
        OAuthPkceVerifierStore.save(context, verifier)
        val oauthUrl = GoogleAuthManager.buildSupabaseGoogleOAuthUrl(
            supabaseUrl = supabaseUrl,
            redirectUri = GoogleAuthManager.OAUTH_REDIRECT_URI,
            codeChallenge = challenge,
        )
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(oauthUrl)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            state = state.copy(
                isOAuthBrowserPending = true,
                authTransientError = null,
            )
            context.startActivity(intent)
            null
        } catch (_: ActivityNotFoundException) {
            OAuthPkceVerifierStore.clear(context)
            state = state.copy(isOAuthBrowserPending = false)
            "No web browser was found on this device to complete Google Sign-In. Please sign in with email instead."
        } catch (_: Exception) {
            OAuthPkceVerifierStore.clear(context)
            state = state.copy(isOAuthBrowserPending = false)
            "Could not open the browser for Google Sign-In. Please try again or sign in with email."
        }
    }

    fun cancelPendingBrowserOAuthIfNeeded(context: Context) {
        if (state.isOAuthBrowserPending && !isExchangingOAuthCallback) {
            OAuthPkceVerifierStore.clear(context)
            state = state.copy(isOAuthBrowserPending = false)
        }
    }

    fun handleOAuthCallbackUri(
        rawUri: String,
        context: Context? = null,
        verifierOverride: String? = null,
    ) {
        isExchangingOAuthCallback = true
        state = state.copy(
            isOAuthBrowserPending = true,
            authTransientError = null,
        )
        backgroundScope.launch {
            completeOAuthCallbackUri(
                rawUri = rawUri,
                context = context,
                verifierOverride = verifierOverride,
            )
        }
    }

    internal suspend fun completeOAuthCallbackUri(
        rawUri: String,
        context: Context? = null,
        verifierOverride: String? = null,
    ): String? {
        isExchangingOAuthCallback = true
        state = state.copy(
            isOAuthBrowserPending = true,
            authTransientError = null,
        )
        return try {
            val parsed = runCatching { URI(rawUri) }.getOrNull()
            val queryParams = parseUrlParams(parsed?.rawQuery)
            val fragmentParams = parseUrlParams(parsed?.rawFragment)

            val callbackError = queryParams["error_description"]
                ?: fragmentParams["error_description"]
                ?: queryParams["error"]
                ?: fragmentParams["error"]
            if (!callbackError.isNullOrBlank()) {
                context?.let(OAuthPkceVerifierStore::clear)
                val friendly = "Google Sign-In did not complete: $callbackError"
                state = state.copy(authTransientError = friendly)
                return friendly
            }

            val service = emailAuthService
            if (service == null) {
                val msg = "Authentication service is unavailable."
                state = state.copy(authTransientError = msg)
                return msg
            }

            val authCode = queryParams["code"]?.takeIf(String::isNotBlank)
                ?: fragmentParams["code"]?.takeIf(String::isNotBlank)
            val outcome = if (authCode != null) {
                val verifier = verifierOverride?.takeIf(String::isNotBlank)
                    ?: context?.let(OAuthPkceVerifierStore::consume)
                    ?: ""
                if (verifier.isBlank()) {
                    EmailAuthOutcome.Error("Browser sign-in session expired. Please tap Continue with Google again.")
                } else {
                    service.exchangeOAuthPkceCode(authCode, verifier)
                }
            } else {
                val accessToken = fragmentParams["access_token"]?.takeIf(String::isNotBlank)
                    ?: queryParams["access_token"]?.takeIf(String::isNotBlank)
                val refreshToken = fragmentParams["refresh_token"]?.takeIf(String::isNotBlank)
                    ?: queryParams["refresh_token"]?.takeIf(String::isNotBlank)
                val expiresIn = (fragmentParams["expires_in"] ?: queryParams["expires_in"])?.toLongOrNull()
                val expiresAt = (fragmentParams["expires_at"] ?: queryParams["expires_at"])?.toLongOrNull()
                    ?: expiresIn?.let { Instant.now().epochSecond + it }
                context?.let(OAuthPkceVerifierStore::clear)
                if (accessToken != null) {
                    service.fetchUserFromAccessToken(
                        accessToken = accessToken,
                        refreshToken = refreshToken,
                        expiresAtEpochSec = expiresAt,
                    )
                } else {
                    EmailAuthOutcome.Error("Google Sign-In returned no authorization code. Please try again.")
                }
            }

            when (outcome) {
                is EmailAuthOutcome.Success -> {
                    completeSignIn(
                        UserSession.SignedIn(
                            userUuid = outcome.userUuid,
                            displayName = outcome.displayName,
                            username = outcome.email,
                            authProvider = AuthProvider.GOOGLE,
                            avatarUrl = outcome.avatarUrl,
                            accessToken = outcome.accessToken,
                            refreshToken = outcome.refreshToken,
                            expiresAtEpochSec = outcome.expiresAtEpochSec,
                        ),
                        banner = "Signed in with Google as ${outcome.displayName}.",
                    )
                    syncMyListingsFromCloud()
                    null
                }
                is EmailAuthOutcome.ConfirmationRequired -> {
                    state = state.copy(authTransientError = outcome.message)
                    outcome.message
                }
                is EmailAuthOutcome.Error -> {
                    state = state.copy(authTransientError = outcome.message)
                    outcome.message
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            val msg = "Could not finish browser Google Sign-In. Please try again."
            state = state.copy(authTransientError = msg)
            msg
        } finally {
            isExchangingOAuthCallback = false
            state = state.copy(isOAuthBrowserPending = false)
        }
    }

    private fun parseUrlParams(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        for (pair in raw.split('&')) {
            if (pair.isBlank()) continue
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) pair.substring(0, idx) else pair
            val value = if (idx >= 0) pair.substring(idx + 1) else ""
            val decodedKey = runCatching { URLDecoder.decode(key, Charsets.UTF_8.name()) }.getOrDefault(key)
            val decodedVal = runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault(value)
            if (decodedKey.isNotBlank()) {
                result[decodedKey] = decodedVal
            }
        }
        return result
    }

    fun signInWithGoogleAccount(
        displayName: String,
        email: String,
        avatarUrl: String? = null,
    ) {
        val cleanEmail = email.trim().lowercase()
        val cleanName = displayName.trim().ifBlank { cleanEmail.substringBefore("@").ifBlank { "Baybay Member" } }
        completeSignIn(
            UserSession.SignedIn(
                userUuid = UUID.nameUUIDFromBytes("google:$cleanEmail".toByteArray()).toString(),
                displayName = cleanName,
                username = cleanEmail,
                authProvider = AuthProvider.GOOGLE,
                avatarUrl = avatarUrl,
            ),
            banner = "Signed in with Google as $cleanName.",
        )
    }

    private suspend fun ensureFreshAccessToken(forceRefresh: Boolean = false): String? {
        val signedIn = state.session as? UserSession.SignedIn ?: return null
        val nowSec = Instant.now().epochSecond
        val currentToken = signedIn.accessToken?.takeIf(String::isNotBlank)
        val isExpiring = signedIn.expiresAtEpochSec != null && nowSec >= (signedIn.expiresAtEpochSec - 60L)
        if (!forceRefresh && currentToken != null && !isExpiring) {
            return currentToken
        }
        val refreshToken = signedIn.refreshToken?.takeIf(String::isNotBlank) ?: return currentToken
        val service = emailAuthService ?: return currentToken
        return when (val refreshed = service.refreshSession(refreshToken)) {
            is EmailAuthOutcome.Success -> {
                val nextToken = refreshed.accessToken?.takeIf(String::isNotBlank) ?: currentToken
                val updatedSession = signedIn.copy(
                    accessToken = nextToken,
                    refreshToken = refreshed.refreshToken?.takeIf(String::isNotBlank) ?: signedIn.refreshToken,
                    expiresAtEpochSec = refreshed.expiresAtEpochSec ?: signedIn.expiresAtEpochSec,
                )
                withContext(stateDispatcher) {
                    state = state.copy(session = updatedSession)
                    persistWorkspace()
                }
                nextToken
            }
            else -> if (forceRefresh) null else currentToken
        }
    }

    private suspend fun hydrateRemoteListingPhotos(listings: List<Listing>): List<Listing> {
        if (listings.isEmpty() || cloudListingsGateway is NoOpCloudListingsGateway) return listings
        val photoMap = runCatching {
            cloudListingsGateway.fetchPublicPhotosByListingIds(listings.map(Listing::id))
        }.getOrDefault(emptyMap())
        if (photoMap.isEmpty()) return listings
        return listings.map { listing ->
            val urls = photoMap[listing.id]
            if (urls.isNullOrEmpty()) {
                listing
            } else {
                listing.copy(
                    localPhotoPaths = urls,
                    photoCount = urls.size.coerceAtLeast(listing.photoCount),
                )
            }
        }
    }

    fun clearPendingSystemNotifications() {
        if (state.pendingSystemNotifications.isNotEmpty()) {
            state = state.copy(pendingSystemNotifications = emptyList())
        }
    }

    suspend fun syncVerificationUpdatesOnResume() {
        if (!state.isSignedIn || cloudListingsGateway is NoOpCloudListingsGateway) return
        syncMyListingsFromCloud()
    }

    private suspend fun syncMyListingsFromCloud(): Int {
        if (cloudListingsGateway is NoOpCloudListingsGateway) return 0
        val signedIn = state.session as? UserSession.SignedIn ?: return 0
        val token = ensureFreshAccessToken() ?: return 0
        val cloudListings = runCatching {
            cloudListingsGateway.fetchMyListings(
                ownerUuid = signedIn.userUuid,
                fallbackDisplayName = signedIn.displayName,
                accessToken = token,
            )
        }.getOrNull()

        var newVerificationCount = 0
        if (cloudListings != null) {
            val cloudIds = cloudListings.mapTo(mutableSetOf()) { it.id }
            val localOnlyDrafts = state.sellerListings.filter {
                it.id !in cloudIds && it.status == "draft"
            }
            val merged = (cloudListings + localOnlyDrafts).sortedByDescending { it.updatedAt }

            val seen = state.seenVerificationFingerprints.toMutableSet()
            val newVerificationNotifs = mutableListOf<WorkspaceNotification>()
            for (listing in cloudListings) {
                val status = listing.verificationStatus.lowercase().trim()
                if (status != "verified" && status != "rejected") continue
                val cleanNote = listing.moderatorNote?.trim().orEmpty()
                val fingerprint = "${listing.id}|$status|$cleanNote"
                if (fingerprint !in seen) {
                    seen += fingerprint
                    val titleLabel = listing.title.ifBlank { "Your listing" }
                    val notif = if (status == "verified") {
                        WorkspaceNotification(
                            title = "Approved & Verified: $titleLabel",
                            summary = if (cleanNote.isNotEmpty()) {
                                "Moderator note: $cleanNote · Your listing now displays the Verified badge."
                            } else {
                                "Your listing passed moderator review and now displays the Verified badge."
                            },
                            category = "verification",
                            isRead = false,
                            listingId = listing.id,
                            openDraftEditor = false,
                        )
                    } else {
                        WorkspaceNotification(
                            title = "Verification rejected: $titleLabel",
                            summary = if (cleanNote.isNotEmpty()) {
                                "Moderator note: $cleanNote · Tap to update credentials and resubmit."
                            } else {
                                "Moderator rejected your verification request · Tap to update credentials and resubmit."
                            },
                            category = "verification",
                            isRead = false,
                            listingId = listing.id,
                            openDraftEditor = true,
                        )
                    }
                    newVerificationNotifs += notif
                }
            }
            newVerificationCount = newVerificationNotifs.size
            val nextBanner = when {
                newVerificationNotifs.size == 1 -> newVerificationNotifs.first().title
                newVerificationNotifs.size > 1 -> "${newVerificationNotifs.size} listing verification updates received."
                else -> null
            }
            state = state.copy(
                sellerListings = merged,
                notifications = if (newVerificationNotifs.isNotEmpty()) {
                    newVerificationNotifs + state.notifications
                } else {
                    state.notifications
                },
                seenVerificationFingerprints = seen.toSet(),
                pendingSystemNotifications = if (newVerificationNotifs.isNotEmpty()) {
                    state.pendingSystemNotifications + newVerificationNotifs
                } else {
                    state.pendingSystemNotifications
                },
                snackbarNotice = nextBanner?.let(::nextNotice) ?: state.snackbarNotice,
            )
        }

        val cloudActivity = runCatching {
            cloudListingsGateway.fetchUserActivity(
                userUuid = signedIn.userUuid,
                accessToken = token,
            )
        }.getOrNull()
        if (cloudActivity != null) {
            state = state.copy(
                favoriteListingIds = state.favoriteListingIds + cloudActivity.favoriteListingIds,
                subscribedBarangayIds = state.subscribedBarangayIds + cloudActivity.subscribedBarangayIds,
            )
        }

        if (cloudListings != null || cloudActivity != null) {
            persistWorkspace()
            state = state.copy(allLocalActiveListings = collectAllActiveLocalListings())
        }
        return newVerificationCount
    }

    private fun completeSignIn(signedIn: UserSession.SignedIn, banner: String) {
        // Persist previous account's data first if one was signed in
        syncCurrentAccountIntoMap()

        // Strictly load ONLY this newly signed-in account's slice (fixes cross-account leak!)
        val accountData = accountsMap[signedIn.userUuid] ?: AccountWorkspaceData(
            notifications = listOf(
                WorkspaceNotification(
                    title = "Welcome to Landsome, ${signedIn.displayName}!",
                    summary = "Tap here to browse Baybay City listings or enable barangay alerts in Profile.",
                    category = "alert",
                    isRead = false,
                ),
            ),
        )

        val cameFromGuestPrompt = state.signInPromptReason != null
        val targetMode = if (cameFromGuestPrompt) {
            accountData.activeMode ?: AppMode.BUYER
        } else {
            accountData.activeMode
        }
        val targetRoot = when {
            cameFromGuestPrompt && targetMode == AppMode.SELLER -> RootScreen.SellerShell
            cameFromGuestPrompt -> RootScreen.BuyerShell
            else -> RootScreen.ModeChooser
        }

        state = state.copy(
            hasCompletedOnboarding = true,
            session = signedIn,
            rootScreen = targetRoot,
            activeMode = targetMode,
            buyerTab = BuyerTab.HOME,
            sellerTab = SellerTab.MY_POSTS,
            isBuyerUpdatesOpen = false,
            selectedListingId = null,
            detail = null,
            isEditorOpen = false,
            editingSellerListingId = null,
            isComparing = false,
            selectedCompareIds = emptySet(),
            signInPromptReason = null,
            defaultSellerContact = accountData.defaultSellerContact,
            favoriteListingIds = accountData.favoriteListingIds,
            subscribedBarangayIds = accountData.subscribedBarangayIds,
            sellerListings = accountData.sellerListings,
            allLocalActiveListings = collectAllActiveLocalListings(),
            reports = accountData.reports,
            notifications = accountData.notifications,
            seenVerificationFingerprints = accountData.seenVerificationFingerprints,
            pendingSystemNotifications = emptyList(),
            snackbarNotice = nextNotice(banner),
        )
        persistWorkspace()
    }

    fun continueAsGuest() {
        syncCurrentAccountIntoMap()
        state = state.copy(
            hasCompletedOnboarding = true,
            session = UserSession.Guest,
            activeMode = AppMode.BUYER,
            rootScreen = RootScreen.BuyerShell,
            buyerTab = BuyerTab.HOME,
            isBuyerUpdatesOpen = false,
            signInPromptReason = null,
            defaultSellerContact = SellerContactInfo(),
            favoriteListingIds = emptySet(),
            selectedCompareIds = emptySet(),
            subscribedBarangayIds = emptySet(),
            sellerListings = emptyList(),
            allLocalActiveListings = collectAllActiveLocalListings(),
            reports = emptyList(),
            notifications = emptyList(),
            seenVerificationFingerprints = emptySet(),
            pendingSystemNotifications = emptyList(),
            snackbarNotice = null,
        )
        persistWorkspace()
    }

    fun chooseMode(mode: AppMode) {
        if (state.session !is UserSession.SignedIn) {
            requestSignIn("Sign in to choose Buyer or Seller workspace.")
            return
        }
        state = state.copy(
            activeMode = mode,
            rootScreen = if (mode == AppMode.BUYER) RootScreen.BuyerShell else RootScreen.SellerShell,
            buyerTab = if (mode == AppMode.BUYER) BuyerTab.HOME else state.buyerTab,
            sellerTab = if (mode == AppMode.SELLER) SellerTab.MY_POSTS else state.sellerTab,
            isBuyerUpdatesOpen = false,
            selectedListingId = null,
            detail = null,
            isEditorOpen = false,
            isComparing = false,
        )
        persistWorkspace()
    }

    fun switchMode() {
        if (!state.isSignedIn) {
            requestSignIn("Sign in to switch to Seller / Landlord mode.")
            return
        }
        val next = if (state.rootScreen == RootScreen.SellerShell) AppMode.BUYER else AppMode.SELLER
        chooseMode(next)
    }

    fun requestSignIn(reason: String) {
        state = state.copy(
            rootScreen = RootScreen.Login,
            signInPromptReason = reason,
            isBuyerUpdatesOpen = false,
            isComparing = false,
            isEditorOpen = false,
        )
    }

    fun cancelSignInPrompt() {
        if (state.rootScreen != RootScreen.Login || state.signInPromptReason == null) return
        val nextRoot = when (state.session) {
            UserSession.Guest -> RootScreen.BuyerShell
            is UserSession.SignedIn -> when (state.activeMode) {
                AppMode.SELLER -> RootScreen.SellerShell
                else -> RootScreen.BuyerShell
            }
            UserSession.SignedOut -> RootScreen.Login
        }
        state = state.copy(
            rootScreen = nextRoot,
            signInPromptReason = null,
        )
    }

    fun signOut() {
        val previousUid = state.currentUserUuid
        syncCurrentAccountIntoMap()
        if (previousUid != null) {
            workspaceRepository.clearTokens(previousUid)
        }
        state = state.copy(
            session = UserSession.SignedOut,
            activeMode = null,
            rootScreen = RootScreen.Login,
            buyerTab = BuyerTab.HOME,
            sellerTab = SellerTab.MY_POSTS,
            isBuyerUpdatesOpen = false,
            selectedListingId = null,
            detail = null,
            isEditorOpen = false,
            editingSellerListingId = null,
            isComparing = false,
            selectedCompareIds = emptySet(),
            signInPromptReason = null,
            defaultSellerContact = SellerContactInfo(),
            favoriteListingIds = emptySet(),
            subscribedBarangayIds = emptySet(),
            sellerListings = emptyList(),
            allLocalActiveListings = collectAllActiveLocalListings(),
            reports = emptyList(),
            notifications = emptyList(),
            seenVerificationFingerprints = emptySet(),
            pendingSystemNotifications = emptyList(),
            snackbarNotice = nextNotice("Signed out."),
        )
        persistWorkspace()
    }

    /**
     * Calls the server-side `delete-account` Edge Function (removing cloud listings,
     * storage photos/documents, favorites, alerts, profile, and Supabase Auth user)
     * and then permanently deletes all local account data on this device.
     */
    suspend fun deleteCurrentAccountWithCloud(): String? {
        if (state.isDeletingAccount) return null
        state = state.copy(isDeletingAccount = true)
        try {
            if (state.session is UserSession.SignedIn && cloudListingsGateway !is NoOpCloudListingsGateway) {
                val token = ensureFreshAccessToken()
                if (!token.isNullOrBlank()) {
                    var res = cloudListingsGateway.deleteAccount(token)
                    if (res is CloudMutationResult.Failure && res.isAuthError) {
                        val refreshed = ensureFreshAccessToken(forceRefresh = true)
                        if (!refreshed.isNullOrBlank()) {
                            res = cloudListingsGateway.deleteAccount(refreshed)
                        }
                    }
                    if (res is CloudMutationResult.Failure) {
                        state = state.copy(snackbarNotice = nextNotice("Could not delete cloud account: ${res.message}"))
                        return res.message
                    }
                }
            }
            deleteCurrentAccount()
            return null
        } finally {
            state = state.copy(isDeletingAccount = false)
        }
    }

    /**
     * Permanently deletes the signed-in account's local profile, contact details,
     * drafts/listings, uploaded local photos, private documents, favorites, alerts, reports, and updates.
     */
    fun deleteCurrentAccount() {
        val uid = state.currentUserUuid ?: return
        workspaceRepository.clearTokens(uid)
        state.sellerListings.forEach { draft ->
            draft.localPhotoPaths.forEach(LocalPhotoManager::deletePhotoFile)
            LocalDocumentManager.deleteDocumentFile(draft.localDocumentPath)
            draft.effectiveDocuments().forEach { LocalDocumentManager.deleteDocumentFile(it.localPath) }
        }
        accountsMap.remove(uid)
        state = state.copy(
            session = UserSession.SignedOut,
            activeMode = null,
            rootScreen = RootScreen.Login,
            buyerTab = BuyerTab.HOME,
            sellerTab = SellerTab.MY_POSTS,
            isBuyerUpdatesOpen = false,
            selectedListingId = null,
            detail = null,
            isEditorOpen = false,
            editingSellerListingId = null,
            isComparing = false,
            selectedCompareIds = emptySet(),
            signInPromptReason = null,
            defaultSellerContact = SellerContactInfo(),
            favoriteListingIds = emptySet(),
            subscribedBarangayIds = emptySet(),
            sellerListings = emptyList(),
            allLocalActiveListings = collectAllActiveLocalListings(),
            reports = emptyList(),
            notifications = emptyList(),
            seenVerificationFingerprints = emptySet(),
            pendingSystemNotifications = emptyList(),
            snackbarNotice = nextNotice("Account and all local data permanently deleted."),
        )
        workspaceRepository.saveSnapshot(
            WorkspaceSnapshot(
                hasCompletedOnboarding = state.hasCompletedOnboarding,
                themePreference = state.themePreference,
                session = UserSession.SignedOut,
                accounts = accountsMap.toMap(),
            ),
        )
    }

    // ---- Seller Contact ----

    fun updateDefaultSellerContact(contact: SellerContactInfo): String? {
        if (!state.isSignedIn) return "Sign in to save your seller contact details."
        val cleaned = SellerContactInfo(
            phoneNumber = contact.phoneNumber.trim(),
            facebookOrMessenger = contact.facebookOrMessenger.trim(),
        )
        if (!cleaned.hasAnyContact()) {
            return "Enter at least a phone number or a Facebook / Messenger account."
        }
        state = state.copy(
            defaultSellerContact = cleaned,
            snackbarNotice = nextNotice("Seller contact details saved."),
        )
        persistWorkspace()
        return null
    }

    // ---- Navigation & Updates ----

    fun selectBuyerTab(tab: BuyerTab) {
        state = state.copy(
            buyerTab = tab,
            isBuyerUpdatesOpen = false,
            selectedListingId = null,
            detail = null,
            detailError = null,
            isComparing = false,
        )
    }

    fun selectSellerTab(tab: SellerTab) {
        state = state.copy(
            sellerTab = tab,
            isBuyerUpdatesOpen = false,
            selectedListingId = null,
            detail = null,
            detailError = null,
            isEditorOpen = false,
        )
    }

    fun openBuyerUpdates() {
        if (!state.isSignedIn) {
            requestSignIn("Sign in to view your Baybay barangay alerts and listing updates.")
            return
        }
        state = state.copy(
            isBuyerUpdatesOpen = true,
            selectedListingId = null,
            isComparing = false,
        )
    }

    fun closeBuyerUpdates() {
        state = state.copy(isBuyerUpdatesOpen = false)
    }

    fun setSearchViewMode(mode: SearchViewMode) {
        state = state.copy(searchViewMode = mode)
    }

    fun updateSearchText(value: String) {
        state = state.copy(searchText = value)
    }

    suspend fun loadCatalogAndListings(forceRefresh: Boolean = false) {
        if (hasLoadedCatalog && !forceRefresh) return
        state = state.copy(isLoading = true, error = null)
        try {
            val remoteBarangays = listingsRepository.getBarangays()
            val mergedBarangays = BaybayBarangays.mergeWithRemote(remoteBarangays)
            val landTypes = listingsRepository.getLandTypes()
            val rawListings = listingsRepository.getListings(state.filters.copy(offset = 0))
            val hydratedListings = hydrateRemoteListingPhotos(rawListings)
            state = state.copy(
                isLoading = false,
                remoteListings = hydratedListings,
                hasMoreRemoteListings = hydratedListings.size >= LISTINGS_PAGE_SIZE,
                barangays = mergedBarangays,
                landTypes = landTypes,
                filters = state.filters.copy(offset = 0),
            )
            hasLoadedCatalog = true
            syncMyListingsFromCloud()
            syncSubscribedBarangayAlerts(hydratedListings, mergedBarangays, notifyIfNone = false)
        } catch (cancelled: CancellationException) {
            state = state.copy(isLoading = false)
            throw cancelled
        } catch (error: Exception) {
            state = state.copy(isLoading = false, error = error.displayMessage())
        }
    }

    suspend fun refreshUpdatesFromLiveFeed() {
        if (!state.isSignedIn) return
        state = state.copy(isRefreshingUpdates = true)
        try {
            val alertFeedRaw = listingsRepository.getListings(ListingFilters(offset = 0))
            val alertFeed = hydrateRemoteListingPhotos(alertFeedRaw)
            val hasActiveFilters = state.filters.transactionType != null ||
                state.filters.barangayId != null ||
                state.filters.landTypeId != null ||
                !state.filters.searchQuery.isNullOrBlank() ||
                !state.filters.minPrice.isNullOrBlank() ||
                !state.filters.maxPrice.isNullOrBlank()
            val refreshedFeed = if (hasActiveFilters) {
                hydrateRemoteListingPhotos(listingsRepository.getListings(state.filters.copy(offset = 0)))
            } else {
                alertFeed
            }
            state = state.copy(
                remoteListings = refreshedFeed,
                hasMoreRemoteListings = refreshedFeed.size >= LISTINGS_PAGE_SIZE,
                isRefreshingUpdates = false,
            )
            val newVerificationUpdates = syncMyListingsFromCloud()
            syncSubscribedBarangayAlerts(
                alertFeed,
                state.barangays,
                notifyIfNone = newVerificationUpdates == 0,
            )
        } catch (cancelled: CancellationException) {
            state = state.copy(isRefreshingUpdates = false)
            throw cancelled
        } catch (error: Exception) {
            state = state.copy(
                isRefreshingUpdates = false,
                snackbarNotice = nextNotice(error.displayMessage()),
            )
        }
    }

    private fun syncSubscribedBarangayAlerts(
        freshRemote: List<Listing>,
        barangays: List<CatalogEntry>,
        notifyIfNone: Boolean,
    ) {
        if (!state.isSignedIn) return
        val subscribed = state.subscribedBarangayIds
        if (subscribed.isEmpty()) {
            if (notifyIfNone) {
                state = state.copy(
                    snackbarNotice = nextNotice("No barangay alerts enabled yet. Turn on alerts in Profile."),
                )
            }
            return
        }
        val combinedActive = (state.allLocalActiveListings + freshRemote).distinctBy { it.id }
        val existingAlertListingIds = state.notifications
            .filter { it.category == "alert" && it.listingId != null }
            .mapNotNullTo(mutableSetOf()) { it.listingId }

        val newAlerts = combinedActive
            .filter { it.barangayId != null && it.barangayId in subscribed && it.id !in existingAlertListingIds }
            .map { listing ->
                val brgyName = barangays.firstOrNull { it.id == listing.barangayId }?.name ?: "Baybay City"
                WorkspaceNotification(
                    title = "New listing in $brgyName",
                    summary = "${listing.title} · Tap to view listing details.",
                    category = "alert",
                    isRead = false,
                    listingId = listing.id,
                    barangayId = listing.barangayId,
                )
            }

        if (newAlerts.isNotEmpty()) {
            state = state.copy(
                notifications = newAlerts + state.notifications,
                snackbarNotice = nextNotice("${newAlerts.size} new barangay update(s) found."),
            )
            persistWorkspace()
        } else if (notifyIfNone) {
            state = state.copy(snackbarNotice = nextNotice("All caught up! No new listings in your subscribed barangays."))
        }
    }

    suspend fun openNotification(notificationId: String) {
        val target = state.notifications.firstOrNull { it.id == notificationId } ?: return
        val updated = state.notifications.map {
            if (it.id == notificationId) it.copy(isRead = true) else it
        }
        state = state.copy(notifications = updated)
        persistWorkspace()

        when {
            target.openDraftEditor && target.listingId != null -> {
                state = state.copy(isBuyerUpdatesOpen = false)
                openEditListingEditor(target.listingId)
            }
            target.listingId != null -> {
                state = state.copy(isBuyerUpdatesOpen = false)
                openDetails(target.listingId)
            }
            target.barangayId != null -> {
                state = state.copy(
                    rootScreen = RootScreen.BuyerShell,
                    activeMode = AppMode.BUYER,
                    buyerTab = BuyerTab.SEARCH,
                    isBuyerUpdatesOpen = false,
                )
                persistWorkspace()
                applyFilters(state.filters.copy(barangayId = target.barangayId))
            }
            else -> {
                state = state.copy(
                    rootScreen = RootScreen.BuyerShell,
                    activeMode = AppMode.BUYER,
                    buyerTab = BuyerTab.HOME,
                    isBuyerUpdatesOpen = false,
                )
                persistWorkspace()
            }
        }
    }

    fun markAllNotificationsRead() {
        state = state.copy(
            notifications = state.notifications.map { it.copy(isRead = true) },
            snackbarNotice = nextNotice("All updates marked as read."),
        )
        persistWorkspace()
    }

    fun dismissNotification(notificationId: String) {
        state = state.copy(
            notifications = state.notifications.filterNot { it.id == notificationId },
        )
        persistWorkspace()
    }

    fun clearReadNotifications() {
        val remaining = state.notifications.filterNot { it.isRead }
        val removed = state.notifications.size - remaining.size
        state = state.copy(
            notifications = remaining,
            snackbarNotice = if (removed > 0) nextNotice("Cleared $removed read update(s).") else state.snackbarNotice,
        )
        persistWorkspace()
    }

    // ---- Search & Paging ----

    suspend fun applyFilters(filters: ListingFilters) {
        val resetFilters = filters.copy(offset = 0)
        state = state.copy(isLoading = true, error = null, filters = resetFilters)
        try {
            val rawListings = listingsRepository.getListings(resetFilters)
            val listings = hydrateRemoteListingPhotos(rawListings)
            state = state.copy(
                isLoading = false,
                remoteListings = listings,
                hasMoreRemoteListings = listings.size >= LISTINGS_PAGE_SIZE,
            )
        } catch (cancelled: CancellationException) {
            state = state.copy(isLoading = false)
            throw cancelled
        } catch (error: Exception) {
            state = state.copy(isLoading = false, error = error.displayMessage())
        }
    }

    suspend fun loadMore() {
        if (state.isLoadingMore || !state.hasMoreRemoteListings) return
        state = state.copy(isLoadingMore = true, error = null)
        val nextOffset = state.remoteListings.size
        try {
            val rawNextPage = listingsRepository.getListings(state.filters.copy(offset = nextOffset))
            val nextPage = hydrateRemoteListingPhotos(rawNextPage)
            val existingIds = state.remoteListings.mapTo(mutableSetOf()) { it.id }
            val distinctNext = nextPage.filterNot { it.id in existingIds }
            state = state.copy(
                isLoadingMore = false,
                remoteListings = state.remoteListings + distinctNext,
                hasMoreRemoteListings = nextPage.size >= LISTINGS_PAGE_SIZE && distinctNext.isNotEmpty(),
                filters = state.filters.copy(offset = nextOffset),
            )
        } catch (cancelled: CancellationException) {
            state = state.copy(isLoadingMore = false)
            throw cancelled
        } catch (error: Exception) {
            state = state.copy(isLoadingMore = false, error = error.displayMessage())
        }
    }

    suspend fun openDetails(listingId: String) {
        val localDraft = state.sellerListings.firstOrNull { it.id == listingId } ?: findAnyLocalDraft(listingId)
        if (localDraft != null) {
            state = state.copy(
                selectedListingId = listingId,
                detail = localDraft.toListingDetails(),
                isDetailLoading = false,
                detailError = null,
            )
            return
        }
        state = state.copy(
            selectedListingId = listingId,
            detail = null,
            isDetailLoading = true,
            detailError = null,
        )
        try {
            val baseDetails = listingsRepository.getListingDetails(listingId)
            val photoUrls = if (cloudListingsGateway !is NoOpCloudListingsGateway) {
                runCatching {
                    cloudListingsGateway.fetchPublicPhotosByListingIds(listOf(listingId))[listingId].orEmpty()
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val cloudPrivate = if (state.isSignedIn && cloudListingsGateway !is NoOpCloudListingsGateway) {
                val token = ensureFreshAccessToken()
                if (!token.isNullOrBlank()) {
                    runCatching {
                        cloudListingsGateway.fetchListingPrivateDetails(listingId, token)
                    }.getOrNull()
                } else {
                    null
                }
            } else {
                null
            }
            val mergedListing = baseDetails.listing.copy(
                localPhotoPaths = if (photoUrls.isNotEmpty()) photoUrls else baseDetails.listing.localPhotoPaths,
                photoCount = photoUrls.size.coerceAtLeast(baseDetails.photos.size).coerceAtLeast(baseDetails.listing.photoCount),
                sellerDisplayName = cloudPrivate?.sellerDisplayName ?: baseDetails.listing.sellerDisplayName,
                sellerPhone = cloudPrivate?.sellerPhone ?: baseDetails.listing.sellerPhone,
                sellerMessenger = cloudPrivate?.sellerMessenger ?: baseDetails.listing.sellerMessenger,
            )
            val mergedDetails = baseDetails.copy(
                listing = mergedListing,
                description = cloudPrivate?.description ?: baseDetails.description,
                roadAccess = cloudPrivate?.roadAccess ?: baseDetails.roadAccess,
                waterSource = cloudPrivate?.waterSource ?: baseDetails.waterSource,
                hasElectricity = cloudPrivate?.hasElectricity ?: baseDetails.hasElectricity,
                terrain = cloudPrivate?.terrain ?: baseDetails.terrain,
                cropsOrTrees = cloudPrivate?.cropsOrTrees ?: baseDetails.cropsOrTrees,
                mapLink = cloudPrivate?.mapLink ?: baseDetails.mapLink,
            )
            state = state.copy(detail = mergedDetails, isDetailLoading = false)
        } catch (cancelled: CancellationException) {
            state = state.copy(isDetailLoading = false)
            throw cancelled
        } catch (error: Exception) {
            state = state.copy(isDetailLoading = false, detailError = error.displayMessage())
        }
    }

    fun closeDetails() {
        state = state.copy(selectedListingId = null, detail = null, detailError = null)
    }

    // ---- Favorites & Compare ----

    fun toggleFavorite(listingId: String) {
        if (!state.isSignedIn) {
            requestSignIn("Sign in to save favorite listings and compare them side by side.")
            return
        }
        val wasSaved = listingId in state.favoriteListingIds
        val updatedFavorites = if (wasSaved) {
            state.favoriteListingIds - listingId
        } else {
            state.favoriteListingIds + listingId
        }
        val updatedCompare = if (wasSaved) state.selectedCompareIds - listingId else state.selectedCompareIds
        val delta = if (wasSaved) -1 else 1

        // Update anonymous interest counter on whichever local account owns this listing
        accountsMap.entries.forEach { (uid, acc) ->
            if (acc.sellerListings.any { it.id == listingId }) {
                accountsMap[uid] = acc.copy(
                    sellerListings = acc.sellerListings.map { d ->
                        if (d.id == listingId) {
                            d.copy(anonymousInterestCount = (d.anonymousInterestCount + delta).coerceAtLeast(0))
                        } else {
                            d
                        }
                    },
                )
            }
        }
        val updatedOwnListings = state.sellerListings.map { draft ->
            if (draft.id == listingId) {
                draft.copy(anonymousInterestCount = (draft.anonymousInterestCount + delta).coerceAtLeast(0))
            } else {
                draft
            }
        }
        state = state.copy(
            favoriteListingIds = updatedFavorites,
            selectedCompareIds = updatedCompare,
            sellerListings = updatedOwnListings,
            allLocalActiveListings = collectAllActiveLocalListings(),
            snackbarNotice = nextNotice(if (wasSaved) "Removed from saved listings." else "Saved to Favorites."),
        )
        persistWorkspace()
        val signedInUid = (state.session as? UserSession.SignedIn)?.userUuid
        if (signedInUid != null && cloudListingsGateway !is NoOpCloudListingsGateway) {
            backgroundScope.launch {
                val token = ensureFreshAccessToken() ?: return@launch
                cloudListingsGateway.setFavorite(signedInUid, listingId, !wasSaved, token)
            }
        }
    }

    fun toggleCompareSelection(listingId: String) {
        val current = state.selectedCompareIds
        val next = when {
            listingId in current -> current - listingId
            current.size >= 4 -> {
                state = state.copy(snackbarNotice = nextNotice("You can compare up to 4 listings at once."))
                return
            }
            else -> current + listingId
        }
        state = state.copy(selectedCompareIds = next)
    }

    suspend fun openComparison() {
        val ids = state.selectedCompareIds.toList()
        if (ids.size !in 2..4) {
            state = state.copy(snackbarNotice = nextNotice("Select 2 to 4 saved listings to compare."))
            return
        }
        val localIds = state.allLocalActiveListings.mapTo(mutableSetOf()) { it.id }
        val allRemote = ids.none { it in localIds }
        val fallbackRows = ids.mapNotNull { id -> state.allFeedListings.firstOrNull { it.id == id } }
        if (!allRemote) {
            state = state.copy(isComparing = true, comparedListings = fallbackRows, compareError = null)
            return
        }
        try {
            val compared = listingsRepository.compareListings(ids)
            state = state.copy(
                isComparing = true,
                comparedListings = if (compared.size >= 2) compared else fallbackRows,
                compareError = null,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            state = state.copy(
                isComparing = true,
                comparedListings = fallbackRows,
                compareError = null,
            )
        }
    }

    fun closeComparison() {
        state = state.copy(isComparing = false, compareError = null)
    }

    // ---- Barangay Alerts ----

    fun toggleBarangayAlert(barangayId: String) {
        if (!state.isSignedIn) {
            requestSignIn("Sign in to subscribe to Baybay City barangay alerts.")
            return
        }
        val updated = if (barangayId in state.subscribedBarangayIds) {
            state.subscribedBarangayIds - barangayId
        } else {
            state.subscribedBarangayIds + barangayId
        }
        val barangayName = state.barangays.firstOrNull { it.id == barangayId }?.name ?: "selected barangay"
        val enabled = barangayId in updated
        val nextNotifications = if (enabled) {
            listOf(
                WorkspaceNotification(
                    title = "Barangay alert enabled: $barangayName",
                    summary = "Tap to browse active land listings in $barangayName.",
                    category = "alert",
                    isRead = false,
                    barangayId = barangayId,
                ),
            ) + state.notifications
        } else {
            state.notifications
        }
        state = state.copy(
            subscribedBarangayIds = updated,
            notifications = nextNotifications,
            snackbarNotice = nextNotice(
                if (enabled) "Subscribed to $barangayName alerts." else "Unsubscribed from $barangayName alerts.",
            ),
        )
        persistWorkspace()
        val signedInUid = (state.session as? UserSession.SignedIn)?.userUuid
        val serverBrgyId = resolveServerBarangayId(barangayId)
        if (signedInUid != null && serverBrgyId != null && cloudListingsGateway !is NoOpCloudListingsGateway) {
            backgroundScope.launch {
                val token = ensureFreshAccessToken() ?: return@launch
                cloudListingsGateway.setBarangayAlert(signedInUid, serverBrgyId, enabled, token)
            }
        }
    }

    // ---- Seller Listing CRUD ----

    fun openNewListingEditor() {
        if (!state.isSignedIn) {
            requestSignIn("Sign in to post a land listing.")
            return
        }
        state = state.copy(isEditorOpen = true, editingSellerListingId = null)
    }

    fun openEditListingEditor(listingId: String) {
        if (!state.isSignedIn) {
            requestSignIn("Sign in to edit your listing.")
            return
        }
        state = state.copy(isEditorOpen = true, editingSellerListingId = listingId)
    }

    fun closeListingEditor() {
        state = state.copy(isEditorOpen = false, editingSellerListingId = null)
    }

    suspend fun saveSellerListing(draft: SellerListingDraft, publish: Boolean): String? {
        val signedIn = state.session as? UserSession.SignedIn
            ?: return "Sign in to save a listing."
        val cleanedMapLink = when (val mapCheck = MapLinkValidator.validate(draft.mapLink)) {
            is MapLinkValidationResult.Valid -> mapCheck.normalizedUrl.orEmpty()
            is MapLinkValidationResult.Invalid -> return mapCheck.message
        }
        val cleanedContact = SellerContactInfo(
            phoneNumber = draft.contact.phoneNumber.trim(),
            facebookOrMessenger = draft.contact.facebookOrMessenger.trim(),
        )
        val resolvedBarangayId = resolveServerBarangayId(draft.barangayId)
        val previousDraft = state.sellerListings.firstOrNull { it.id == draft.id }
        val previousDocs = previousDraft?.effectiveDocuments().orEmpty()
        val desiredDocs = draft.effectiveDocuments()
        val previousCloudPaths = previousDocs.mapNotNull { it.cloudStoragePath?.takeIf(String::isNotBlank) }.toSet()
        val desiredCloudPaths = desiredDocs.mapNotNull { it.cloudStoragePath?.takeIf(String::isNotBlank) }.toSet()
        val hasNewLocalDoc = desiredDocs.any { it.cloudStoragePath.isNullOrBlank() && !it.localPath.isNullOrBlank() }
        val removedCloudDoc = previousCloudPaths.any { it !in desiredCloudPaths }
        val docsChanged = hasNewLocalDoc || removedCloudDoc || previousDocs.size != desiredDocs.size
        val prevStatus = (previousDraft?.verificationStatus ?: draft.verificationStatus).lowercase().ifBlank { "unverified" }
        val nextVerification = when {
            desiredDocs.isEmpty() -> "unverified"
            docsChanged || prevStatus in setOf("unverified", "rejected") -> "pending"
            else -> prevStatus
        }
        val nextModeratorNote = when {
            desiredDocs.isEmpty() || docsChanged || prevStatus == "rejected" -> null
            else -> previousDraft?.moderatorNote ?: draft.moderatorNote
        }
        val latestDoc = desiredDocs.lastOrNull()
        val normalized = draft.copy(
            ownerUuid = signedIn.userUuid,
            ownerDisplayName = signedIn.displayName,
            barangayId = resolvedBarangayId,
            contact = cleanedContact,
            mapLink = cleanedMapLink,
            status = if (publish) "active" else "draft",
            verificationStatus = nextVerification,
            moderatorNote = nextModeratorNote,
            documentStatus = latestDoc?.documentType ?: "Not submitted",
            documents = desiredDocs,
            localDocumentPath = desiredDocs.lastOrNull { !it.localPath.isNullOrBlank() }?.localPath,
            documentFileName = latestDoc?.fileName,
            cloudDocumentPath = latestDoc?.cloudStoragePath,
            updatedAt = Instant.now().toString(),
        )
        if (publish && !normalized.canPublish()) {
            return "To publish as Active, enter Title, Sale/Rent, valid Price, Area, Barangay, Land Type, pin the Map Location, add at least 1 land photo, and provide a Phone or Facebook/Messenger contact."
        }

        val finalDraft = if (cloudListingsGateway !is NoOpCloudListingsGateway) {
            state = state.copy(isSavingListing = true)
            try {
                var token = ensureFreshAccessToken()
                if (token.isNullOrBlank()) {
                    return "Your account is not signed into Landsome cloud yet. Please sign out and sign in again to publish across devices."
                }
                var syncResult = cloudListingsGateway.upsertListing(normalized, publish, token)
                if (syncResult is CloudListingSyncResult.Failure && syncResult.isAuthError) {
                    val refreshed = ensureFreshAccessToken(forceRefresh = true)
                    if (!refreshed.isNullOrBlank()) {
                        token = refreshed
                        syncResult = cloudListingsGateway.upsertListing(normalized, publish, token)
                    }
                }
                when (syncResult) {
                    is CloudListingSyncResult.Success -> syncResult.syncedDraft
                    is CloudListingSyncResult.Failure -> return syncResult.message
                }
            } finally {
                state = state.copy(isSavingListing = false)
            }
        } else {
            normalized
        }

        val existingIndex = state.sellerListings.indexOfFirst { it.id == finalDraft.id }
        val updatedListings = if (existingIndex >= 0) {
            state.sellerListings.toMutableList().apply { set(existingIndex, finalDraft) }
        } else {
            listOf(finalDraft) + state.sellerListings
        }
        val updatedDefaultContact = if (cleanedContact.hasAnyContact() && !state.defaultSellerContact.hasAnyContact()) {
            cleanedContact
        } else {
            state.defaultSellerContact
        }

        val notif = if (publish) {
            WorkspaceNotification(
                title = "Published: ${finalDraft.title}",
                summary = if (finalDraft.verificationStatus == "pending") {
                    "Documents queued for moderator review · Tap to view your listing."
                } else {
                    "Your listing is live on the Baybay map · Tap to view details."
                },
                category = "listing",
                isRead = false,
                listingId = finalDraft.id,
                barangayId = finalDraft.barangayId,
            )
        } else {
            WorkspaceNotification(
                title = "Draft saved: ${finalDraft.title.ifBlank { "Untitled draft" }}",
                summary = "Tap to finish editing and publish your parcel.",
                category = "listing",
                isRead = false,
                listingId = finalDraft.id,
                openDraftEditor = true,
            )
        }

        val updatedFingerprints = if (finalDraft.verificationStatus in setOf("pending", "unverified")) {
            state.seenVerificationFingerprints.filterNot { it.startsWith("${finalDraft.id}|") }.toSet()
        } else {
            state.seenVerificationFingerprints
        }

        state = state.copy(
            sellerListings = updatedListings,
            defaultSellerContact = updatedDefaultContact,
            notifications = listOf(notif) + state.notifications,
            seenVerificationFingerprints = updatedFingerprints,
            isEditorOpen = false,
            editingSellerListingId = null,
            snackbarNotice = nextNotice(if (publish) "Listing published to Landsome!" else "Saved as draft."),
        )
        persistWorkspace()
        state = state.copy(allLocalActiveListings = collectAllActiveLocalListings())
        if (cloudListingsGateway !is NoOpCloudListingsGateway) {
            runCatching { refreshRemoteListingsSilently() }
        }
        return null
    }

    private fun resolveServerBarangayId(barangayId: String?): String? {
        if (barangayId.isNullOrBlank()) return null
        if (runCatching { UUID.fromString(barangayId.trim()) }.isSuccess) return barangayId.trim()
        val fallbackName = BaybayBarangays.defaultCatalog().firstOrNull { it.id == barangayId }?.name
            ?: return barangayId
        return state.barangays.firstOrNull { it.name.equals(fallbackName, ignoreCase = true) }?.id ?: barangayId
    }

    private suspend fun refreshRemoteListingsSilently() {
        val raw = listingsRepository.getListings(state.filters.copy(offset = 0))
        val hydrated = hydrateRemoteListingPhotos(raw)
        state = state.copy(remoteListings = hydrated)
    }

    suspend fun toggleSellerListingStatus(listingId: String): String? {
        val signedIn = state.session as? UserSession.SignedIn ?: return "Sign in to update listing status."
        val target = state.sellerListings.firstOrNull { it.id == listingId } ?: return "Listing not found."
        val wantsActive = target.status != "active"
        if (wantsActive && !target.canPublish()) {
            return "Complete required fields, add a land photo, pin the map location, and include seller contact info before publishing."
        }
        val nextStatus = if (wantsActive) "active" else "draft"
        if (cloudListingsGateway !is NoOpCloudListingsGateway) {
            val token = ensureFreshAccessToken()
                ?: return "Please sign out and sign in again to sync listing status."
            var result = cloudListingsGateway.setListingStatus(listingId, signedIn.userUuid, nextStatus, token)
            if (result is CloudMutationResult.Failure && result.isAuthError) {
                val refreshed = ensureFreshAccessToken(forceRefresh = true)
                if (!refreshed.isNullOrBlank()) {
                    result = cloudListingsGateway.setListingStatus(listingId, signedIn.userUuid, nextStatus, refreshed)
                }
            }
            if (result is CloudMutationResult.Failure) {
                return result.message
            }
        }
        val updated = state.sellerListings.map {
            if (it.id == listingId) {
                it.copy(
                    status = nextStatus,
                    updatedAt = Instant.now().toString(),
                )
            } else {
                it
            }
        }
        state = state.copy(
            sellerListings = updated,
            snackbarNotice = nextNotice(if (wantsActive) "Listing is now Active." else "Moved listing to Draft."),
        )
        persistWorkspace()
        state = state.copy(allLocalActiveListings = collectAllActiveLocalListings())
        if (cloudListingsGateway !is NoOpCloudListingsGateway) {
            runCatching { refreshRemoteListingsSilently() }
        }
        return null
    }

    suspend fun deleteSellerListing(listingId: String) {
        val signedIn = state.session as? UserSession.SignedIn
        val target = state.sellerListings.firstOrNull { it.id == listingId }
        if (signedIn != null && cloudListingsGateway !is NoOpCloudListingsGateway) {
            val token = ensureFreshAccessToken()
            if (!token.isNullOrBlank()) {
                var result = cloudListingsGateway.archiveListing(listingId, signedIn.userUuid, token)
                if (result is CloudMutationResult.Failure && result.isAuthError) {
                    val refreshed = ensureFreshAccessToken(forceRefresh = true)
                    if (!refreshed.isNullOrBlank()) {
                        result = cloudListingsGateway.archiveListing(listingId, signedIn.userUuid, refreshed)
                    }
                }
                if (result is CloudMutationResult.Failure) {
                    state = state.copy(snackbarNotice = nextNotice(result.message))
                    return
                }
            }
        }
        target?.localPhotoPaths?.forEach { path ->
            if (!path.startsWith("http://", ignoreCase = true) && !path.startsWith("https://", ignoreCase = true)) {
                LocalPhotoManager.deletePhotoFile(path)
            }
        }
        LocalDocumentManager.deleteDocumentFile(target?.localDocumentPath)
        target?.effectiveDocuments()?.forEach { LocalDocumentManager.deleteDocumentFile(it.localPath) }
        state = state.copy(
            sellerListings = state.sellerListings.filterNot { it.id == listingId },
            remoteListings = state.remoteListings.filterNot { it.id == listingId },
            favoriteListingIds = state.favoriteListingIds - listingId,
            selectedCompareIds = state.selectedCompareIds - listingId,
            notifications = state.notifications.filterNot { it.listingId == listingId },
            snackbarNotice = nextNotice("Listing deleted."),
        )
        persistWorkspace()
        state = state.copy(allLocalActiveListings = collectAllActiveLocalListings())
    }

    // ---- Report Listing ----

    fun submitListingReport(listing: Listing, reason: String, description: String): String? {
        if (!state.isSignedIn) {
            requestSignIn("Sign in to report suspicious or misleading listings.")
            return null
        }
        if (reason.isBlank()) return "Select a reason for reporting this listing."
        val record = ListingReportRecord(
            listingId = listing.id,
            listingTitle = listing.title,
            reason = reason.trim(),
            description = description.trim(),
        )
        val notif = WorkspaceNotification(
            title = "Report logged: ${listing.title}",
            summary = "Reason: ${record.reason}. Moderators will review this listing.",
            category = "verification",
            isRead = false,
            listingId = listing.id,
        )
        state = state.copy(
            reports = listOf(record) + state.reports,
            notifications = listOf(notif) + state.notifications,
            snackbarNotice = nextNotice("Listing reported for moderator review."),
        )
        persistWorkspace()
        val signedInUid = (state.session as? UserSession.SignedIn)?.userUuid
        if (signedInUid != null && cloudListingsGateway !is NoOpCloudListingsGateway) {
            backgroundScope.launch {
                val token = ensureFreshAccessToken() ?: return@launch
                cloudListingsGateway.submitListingReport(
                    reporterUuid = signedInUid,
                    listingId = listing.id,
                    reason = record.reason,
                    description = record.description,
                    accessToken = token,
                )
            }
        }
        return null
    }

    private fun Exception.displayMessage(): String = when (this) {
        is ApiConfigurationException, is ApiException -> message ?: "The request could not be completed."
        is IOException -> "Could not connect to the listings service. Check your connection and try again."
        else -> {
            Log.e("LandsomeAppStateHolder", "Unexpected listings request failure", this)
            "The listings service could not complete the request. Try again."
        }
    }
}
