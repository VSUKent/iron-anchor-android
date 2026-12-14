package com.ironanchor.landsome.ui.app

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.ironanchor.landsome.data.AccountWorkspaceData
import com.ironanchor.landsome.data.ApiConfigurationException
import com.ironanchor.landsome.data.ApiException
import com.ironanchor.landsome.data.AppMode
import com.ironanchor.landsome.data.AuthProvider
import com.ironanchor.landsome.data.BaybayBarangays
import com.ironanchor.landsome.data.CatalogEntry
import com.ironanchor.landsome.data.EmailAuthOutcome
import com.ironanchor.landsome.data.EmailAuthService
import com.ironanchor.landsome.data.LISTINGS_PAGE_SIZE
import com.ironanchor.landsome.data.Listing
import com.ironanchor.landsome.data.ListingDetails
import com.ironanchor.landsome.data.ListingFilters
import com.ironanchor.landsome.data.ListingReportRecord
import com.ironanchor.landsome.data.ListingsRepository
import com.ironanchor.landsome.data.LocalPhotoManager
import com.ironanchor.landsome.data.PasswordResetOutcome
import com.ironanchor.landsome.data.SellerContactInfo
import com.ironanchor.landsome.data.SellerListingDraft
import com.ironanchor.landsome.data.ThemePreference
import com.ironanchor.landsome.data.UserSession
import com.ironanchor.landsome.data.WorkspaceNotification
import com.ironanchor.landsome.data.WorkspaceRepository
import com.ironanchor.landsome.data.WorkspaceSnapshot
import kotlinx.coroutines.CancellationException
import java.io.IOException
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
    val snackbarNotice: SnackbarNotice? = null,
    val defaultSellerContact: SellerContactInfo = SellerContactInfo(),
    // Public API browse & detail state
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isRefreshingUpdates: Boolean = false,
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
) : ViewModel() {

    private var accountsMap: MutableMap<String, AccountWorkspaceData> = mutableMapOf()
    private var noticeSeq: Long = 0L
    private var hasLoadedCatalog = false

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
                    ),
                    banner = "Welcome back, ${result.displayName}!",
                )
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
                    ),
                    banner = "Account created! Welcome, ${result.displayName}.",
                )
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
            requestSignIn("Sign in to switch to Seller / For Rent mode.")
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

    fun signOut() {
        syncCurrentAccountIntoMap()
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
            snackbarNotice = nextNotice("Signed out."),
        )
        persistWorkspace()
    }

    /**
     * Permanently deletes the signed-in account's local profile, contact details,
     * drafts/listings, uploaded local photos, favorites, alerts, reports, and updates.
     */
    fun deleteCurrentAccount() {
        val uid = state.currentUserUuid ?: return
        state.sellerListings.forEach { draft ->
            draft.localPhotoPaths.forEach(LocalPhotoManager::deletePhotoFile)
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
            val listings = listingsRepository.getListings(state.filters.copy(offset = 0))
            state = state.copy(
                isLoading = false,
                remoteListings = listings,
                barangays = mergedBarangays,
                landTypes = landTypes,
                filters = state.filters.copy(offset = 0),
            )
            hasLoadedCatalog = true
            syncSubscribedBarangayAlerts(listings, mergedBarangays, notifyIfNone = false)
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
            val freshListings = listingsRepository.getListings(ListingFilters(offset = 0))
            state = state.copy(remoteListings = freshListings, isRefreshingUpdates = false)
            syncSubscribedBarangayAlerts(freshListings, state.barangays, notifyIfNone = true)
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
            val listings = listingsRepository.getListings(resetFilters)
            state = state.copy(isLoading = false, remoteListings = listings)
        } catch (cancelled: CancellationException) {
            state = state.copy(isLoading = false)
            throw cancelled
        } catch (error: Exception) {
            state = state.copy(isLoading = false, error = error.displayMessage())
        }
    }

    suspend fun loadMore() {
        if (state.isLoadingMore || state.remoteListings.size < LISTINGS_PAGE_SIZE) return
        state = state.copy(isLoadingMore = true, error = null)
        val nextOffset = state.remoteListings.size
        try {
            val nextPage = listingsRepository.getListings(state.filters.copy(offset = nextOffset))
            state = state.copy(
                isLoadingMore = false,
                remoteListings = state.remoteListings + nextPage,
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
            val details = listingsRepository.getListingDetails(listingId)
            state = state.copy(detail = details, isDetailLoading = false)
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

    fun saveSellerListing(draft: SellerListingDraft, publish: Boolean): String? {
        val signedIn = state.session as? UserSession.SignedIn
            ?: return "Sign in to save a listing."
        val cleanedContact = SellerContactInfo(
            phoneNumber = draft.contact.phoneNumber.trim(),
            facebookOrMessenger = draft.contact.facebookOrMessenger.trim(),
        )
        val normalized = draft.copy(
            ownerUuid = signedIn.userUuid,
            ownerDisplayName = signedIn.displayName,
            contact = cleanedContact,
            status = if (publish) "active" else "draft",
            verificationStatus = if (draft.documentStatus != "Not submitted") "pending" else "unverified",
            updatedAt = Instant.now().toString(),
        )
        if (publish && !normalized.canPublish()) {
            return "To publish as Active, enter Title, Sale/Rent, valid Price, Area, Barangay, Land Type, pin the Map Location, add at least 1 land photo, and provide a Phone or Facebook/Messenger contact."
        }
        val existingIndex = state.sellerListings.indexOfFirst { it.id == normalized.id }
        val updatedListings = if (existingIndex >= 0) {
            state.sellerListings.toMutableList().apply { set(existingIndex, normalized) }
        } else {
            listOf(normalized) + state.sellerListings
        }
        val updatedDefaultContact = if (cleanedContact.hasAnyContact() && !state.defaultSellerContact.hasAnyContact()) {
            cleanedContact
        } else {
            state.defaultSellerContact
        }

        val notif = if (publish) {
            WorkspaceNotification(
                title = "Published: ${normalized.title}",
                summary = if (normalized.verificationStatus == "pending") {
                    "Documents queued for moderator review · Tap to view your listing."
                } else {
                    "Your listing is live on the Baybay map · Tap to view details."
                },
                category = "listing",
                isRead = false,
                listingId = normalized.id,
                barangayId = normalized.barangayId,
            )
        } else {
            WorkspaceNotification(
                title = "Draft saved: ${normalized.title.ifBlank { "Untitled draft" }}",
                summary = "Tap to finish editing and publish your parcel.",
                category = "listing",
                isRead = false,
                listingId = normalized.id,
                openDraftEditor = true,
            )
        }

        state = state.copy(
            sellerListings = updatedListings,
            defaultSellerContact = updatedDefaultContact,
            notifications = listOf(notif) + state.notifications,
            isEditorOpen = false,
            editingSellerListingId = null,
            snackbarNotice = nextNotice(if (publish) "Listing published!" else "Saved as draft."),
        )
        persistWorkspace()
        state = state.copy(allLocalActiveListings = collectAllActiveLocalListings())
        return null
    }

    fun toggleSellerListingStatus(listingId: String): String? {
        val target = state.sellerListings.firstOrNull { it.id == listingId } ?: return "Listing not found."
        val wantsActive = target.status != "active"
        if (wantsActive && !target.canPublish()) {
            return "Complete required fields, add a land photo, pin the map location, and include seller contact info before publishing."
        }
        val updated = state.sellerListings.map {
            if (it.id == listingId) {
                it.copy(
                    status = if (wantsActive) "active" else "draft",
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
        return null
    }

    fun deleteSellerListing(listingId: String) {
        val target = state.sellerListings.firstOrNull { it.id == listingId }
        target?.localPhotoPaths?.forEach(LocalPhotoManager::deletePhotoFile)
        state = state.copy(
            sellerListings = state.sellerListings.filterNot { it.id == listingId },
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
