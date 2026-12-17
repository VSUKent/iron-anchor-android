package com.ironanchor.landsome.ui.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ironanchor.landsome.R
import com.ironanchor.landsome.data.GoogleSignInOutcome
import com.ironanchor.landsome.data.Listing
import com.ironanchor.landsome.data.LocalNotificationNotifier
import com.ironanchor.landsome.data.UserSession
import com.ironanchor.landsome.ui.auth.LoginScreen
import com.ironanchor.landsome.ui.auth.ModeChooserScreen
import com.ironanchor.landsome.ui.buyer.BuyerHomeTab
import com.ironanchor.landsome.ui.buyer.BuyerSavedTab
import com.ironanchor.landsome.ui.buyer.BuyerSearchTab
import com.ironanchor.landsome.ui.buyer.CompareListingsScreen
import com.ironanchor.landsome.ui.buyer.ProfileTab
import com.ironanchor.landsome.ui.components.BuyerBottomBar
import com.ironanchor.landsome.ui.components.ErrorContent
import com.ironanchor.landsome.ui.components.FullscreenPhotoViewerDialog
import com.ironanchor.landsome.ui.components.LandPhotoFrame
import com.ironanchor.landsome.ui.components.LandsomeHeaderBar
import com.ironanchor.landsome.ui.components.LoadingContent
import com.ironanchor.landsome.ui.components.SellerBottomBar
import com.ironanchor.landsome.ui.components.VerificationBadge
import com.ironanchor.landsome.ui.components.areaLabel
import com.ironanchor.landsome.ui.components.posterName
import com.ironanchor.landsome.ui.components.priceLabel
import com.ironanchor.landsome.ui.components.transactionLabel
import com.ironanchor.landsome.ui.onboarding.OnboardingScreen
import com.ironanchor.landsome.ui.seller.ListingEditorScreen
import com.ironanchor.landsome.ui.seller.SellerMyPostsTab
import com.ironanchor.landsome.ui.seller.UpdatesScreen
import com.ironanchor.landsome.ui.theme.LandsomeHeart
import kotlinx.coroutines.launch

internal object GoogleSignInTestHook {
    @Volatile
    var invokerOverride: (suspend () -> GoogleSignInOutcome)? = null
}

@Composable
fun LandsomeApp(
    stateHolder: LandsomeAppStateHolder,
    isDarkTheme: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val state = stateHolder.state
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    var askedNotificationPermission by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        // Permission outcome is optional; in-app Updates tab and toasts always remain active.
    }

    // Request Android 13+ notification permission once when a signed-in seller enters Seller mode
    LaunchedEffect(state.rootScreen, state.isSignedIn, state.sellerListings.size) {
        if (!askedNotificationPermission &&
            state.isSignedIn &&
            (state.rootScreen == RootScreen.SellerShell || state.sellerListings.isNotEmpty())
        ) {
            askedNotificationPermission = true
            LocalNotificationNotifier.ensureChannel(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !LocalNotificationNotifier.hasNotificationPermission(context)
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Post native Android status-bar notifications whenever verification status changes are detected
    LaunchedEffect(state.pendingSystemNotifications) {
        val pending = state.pendingSystemNotifications
        if (pending.isNotEmpty()) {
            pending.forEach { item ->
                LocalNotificationNotifier.notifyVerificationUpdate(context, item)
            }
            stateHolder.clearPendingSystemNotifications()
        }
    }

    // Check cloud verification updates whenever the user returns to the app
    DisposableEffect(lifecycleOwner, stateHolder) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                stateHolder.cancelPendingBrowserOAuthIfNeeded(context)
                scope.launch { stateHolder.syncVerificationUpdatesOnResume() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Floating bottom snackbar — auto-dismissing, never pushes content at the top
    LaunchedEffect(state.snackbarNotice?.id) {
        val notice = state.snackbarNotice ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(
            message = notice.message,
            duration = SnackbarDuration.Short,
            withDismissAction = true,
        )
        stateHolder.clearSnackbar()
    }

    LaunchedEffect(stateHolder, state.rootScreen) {
        if (state.rootScreen == RootScreen.BuyerShell || state.rootScreen == RootScreen.SellerShell) {
            val selectedId = stateHolder.state.selectedListingId
            if (selectedId != null && stateHolder.state.detail == null) {
                stateHolder.openDetails(selectedId)
            } else {
                stateHolder.loadCatalogAndListings()
            }
        }
    }

    val hasOverlay = state.selectedListingId != null ||
        state.isEditorOpen ||
        state.isComparing ||
        state.isBuyerUpdatesOpen
    val canBackFromPromptedLogin = state.rootScreen == RootScreen.Login && state.signInPromptReason != null
    val canBackFromReplayedOnboarding = state.rootScreen == RootScreen.Onboarding && state.hasCompletedOnboarding

    BackHandler(enabled = hasOverlay || canBackFromPromptedLogin || canBackFromReplayedOnboarding) {
        when {
            state.isEditorOpen -> stateHolder.closeListingEditor()
            state.isComparing -> stateHolder.closeComparison()
            state.selectedListingId != null -> stateHolder.closeDetails()
            state.isBuyerUpdatesOpen -> stateHolder.closeBuyerUpdates()
            canBackFromPromptedLogin -> stateHolder.cancelSignInPrompt()
            canBackFromReplayedOnboarding -> stateHolder.completeOnboarding()
        }
    }

    val showShellChrome = !hasOverlay &&
        (state.rootScreen == RootScreen.BuyerShell || state.rootScreen == RootScreen.SellerShell)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (showShellChrome) {
                if (state.rootScreen == RootScreen.BuyerShell) {
                    LandsomeHeaderBar(
                        modeBadge = if (state.isGuest) "Guest Mode" else "Buyer / Renter",
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = { stateHolder.toggleLightDark(isDarkTheme) },
                        showUpdatesBell = true,
                        unreadUpdatesCount = state.unreadUpdateCount,
                        onOpenUpdates = stateHolder::openBuyerUpdates,
                    )
                } else {
                    LandsomeHeaderBar(
                        modeBadge = "Seller / Landlord",
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = { stateHolder.toggleLightDark(isDarkTheme) },
                        showUpdatesBell = false,
                        unreadUpdatesCount = 0,
                        onOpenUpdates = {},
                    )
                }
            }
        },
        bottomBar = {
            if (showShellChrome) {
                if (state.rootScreen == RootScreen.BuyerShell) {
                    BuyerBottomBar(
                        selectedTab = state.buyerTab,
                        savedCount = state.savedListings.size,
                        onSelectTab = stateHolder::selectBuyerTab,
                    )
                } else {
                    SellerBottomBar(
                        selectedTab = state.sellerTab,
                        unreadUpdateCount = state.unreadUpdateCount,
                        onSelectTab = stateHolder::selectSellerTab,
                    )
                }
            }
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .then(if (!showShellChrome) Modifier.imePadding() else Modifier)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("floating-snackbar-host"),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    actionColor = MaterialTheme.colorScheme.tertiary,
                    dismissActionContentColor = MaterialTheme.colorScheme.inverseOnSurface,
                )
            }
        },
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .consumeWindowInsets(contentPadding)
                .imePadding(),
        ) {
            val activeDestinationKey = when {
                state.rootScreen == RootScreen.Onboarding -> "onboarding"
                state.rootScreen == RootScreen.Login -> "login"
                state.rootScreen == RootScreen.ModeChooser -> "mode-chooser"
                state.isEditorOpen -> "editor"
                state.isComparing -> "compare"
                state.selectedListingId != null -> "detail"
                state.isBuyerUpdatesOpen -> "buyer-updates"
                state.rootScreen == RootScreen.BuyerShell -> "buyer-shell"
                else -> "seller-shell"
            }

            AnimatedContent(
                targetState = activeDestinationKey,
                transitionSpec = {
                    val isOpeningOverlay = targetState in setOf("detail", "editor", "compare", "buyer-updates")
                    val isClosingOverlay = initialState in setOf("detail", "editor", "compare", "buyer-updates") &&
                        targetState in setOf("buyer-shell", "seller-shell")
                    when {
                        isOpeningOverlay -> {
                            (fadeIn(tween(220)) + slideInHorizontally(tween(240)) { it / 12 })
                                .togetherWith(fadeOut(tween(180)))
                        }
                        isClosingOverlay -> {
                            fadeIn(tween(200))
                                .togetherWith(fadeOut(tween(180)) + slideOutHorizontally(tween(200)) { it / 12 })
                        }
                        else -> {
                            fadeIn(tween(210)).togetherWith(fadeOut(tween(160)))
                        }
                    }
                },
                label = "landsome-root-transition",
            ) { destinationKey ->
                when (destinationKey) {
                    "onboarding" -> {
                        OnboardingScreen(
                            onFinished = stateHolder::completeOnboarding,
                        )
                    }

                    "login" -> {
                        LoginScreen(
                            promptReason = state.signInPromptReason,
                            isDarkTheme = isDarkTheme,
                            onToggleTheme = { stateHolder.toggleLightDark(isDarkTheme) },
                            onEmailSignIn = stateHolder::signInWithEmail,
                            onEmailSignUp = stateHolder::signUpWithEmail,
                            onSendPasswordReset = stateHolder::sendPasswordResetEmail,
                            onGoogleSignInSuccess = stateHolder::signInWithGoogleOutcome,
                            onLaunchBrowserGoogleSignIn = { stateHolder.startBrowserGoogleOAuth(context) },
                            isOAuthBrowserPending = state.isOAuthBrowserPending,
                            authTransientError = state.authTransientError,
                            onConsumeAuthTransientError = stateHolder::consumeAuthTransientError,
                            onContinueAsGuest = stateHolder::continueAsGuest,
                            googleSignInInvoker = GoogleSignInTestHook.invokerOverride,
                        )
                    }

                    "mode-chooser" -> {
                        ModeChooserScreen(
                            displayName = state.currentDisplayName,
                            onSelectMode = stateHolder::chooseMode,
                            onSignOut = stateHolder::signOut,
                        )
                    }

                    "editor" -> {
                        val signedIn = state.session as? UserSession.SignedIn
                        val editing = state.sellerListings.firstOrNull { it.id == state.editingSellerListingId }
                        ListingEditorScreen(
                            initialDraft = editing,
                            defaultContact = state.defaultSellerContact,
                            ownerUuid = signedIn?.userUuid.orEmpty(),
                            ownerDisplayName = state.currentDisplayName,
                            barangays = state.barangays,
                            landTypes = state.landTypes,
                            isSaving = state.isSavingListing,
                            onCancel = stateHolder::closeListingEditor,
                            onSave = stateHolder::saveSellerListing,
                        )
                    }

                    "compare" -> {
                        CompareListingsScreen(
                            listings = state.comparedListings,
                            barangays = state.barangays.associate { it.id to it.name },
                            landTypes = state.landTypes.associate { it.id to it.name },
                            onBack = stateHolder::closeComparison,
                            onOpenListing = { id ->
                                stateHolder.closeComparison()
                                scope.launch { stateHolder.openDetails(id) }
                            },
                        )
                    }

                    "detail" -> {
                        val selectedId = state.selectedListingId
                        if (selectedId != null) {
                            LandsomeListingDetailScreen(
                                state = state,
                                onBack = stateHolder::closeDetails,
                                onRetry = { scope.launch { stateHolder.openDetails(selectedId) } },
                                onToggleSave = { stateHolder.toggleFavorite(selectedId) },
                                onRequestSignIn = {
                                    stateHolder.requestSignIn("Sign in to view full property details and seller contact information.")
                                },
                                onSubmitReport = { listing, reason, desc -> stateHolder.submitListingReport(listing, reason, desc) },
                            )
                        }
                    }

                    "buyer-updates" -> {
                        UpdatesScreen(
                            state = state,
                            showBackButton = true,
                            onBack = stateHolder::closeBuyerUpdates,
                            onRefreshLiveAlerts = { scope.launch { stateHolder.refreshUpdatesFromLiveFeed() } },
                            onOpenNotification = { id -> scope.launch { stateHolder.openNotification(id) } },
                            onMarkAllRead = stateHolder::markAllNotificationsRead,
                            onDismissNotification = stateHolder::dismissNotification,
                            onClearRead = stateHolder::clearReadNotifications,
                        )
                    }

                    "buyer-shell" -> {
                        AnimatedContent(
                            targetState = state.buyerTab,
                            transitionSpec = { fadeIn(tween(190)).togetherWith(fadeOut(tween(140))) },
                            label = "buyer-tab-transition",
                        ) { tab ->
                            when (tab) {
                                BuyerTab.HOME -> BuyerHomeTab(
                                    state = state,
                                    onRetry = { scope.launch { stateHolder.loadCatalogAndListings(forceRefresh = true) } },
                                    onOpenListing = { id -> scope.launch { stateHolder.openDetails(id) } },
                                    onToggleSave = stateHolder::toggleFavorite,
                                    onLoadMore = { scope.launch { stateHolder.loadMore() } },
                                    onOpenSearch = { stateHolder.selectBuyerTab(BuyerTab.SEARCH) },
                                )

                                BuyerTab.SAVED -> BuyerSavedTab(
                                    state = state,
                                    onRequestSignIn = {
                                        stateHolder.requestSignIn("Sign in to save favorite parcels and compare them side by side.")
                                    },
                                    onOpenListing = { id -> scope.launch { stateHolder.openDetails(id) } },
                                    onToggleSave = stateHolder::toggleFavorite,
                                    onToggleCompareSelection = stateHolder::toggleCompareSelection,
                                    onOpenComparison = { scope.launch { stateHolder.openComparison() } },
                                )

                                BuyerTab.SEARCH -> BuyerSearchTab(
                                    state = state,
                                    onUpdateSearchText = stateHolder::updateSearchText,
                                    onApplyFilters = { filters -> scope.launch { stateHolder.applyFilters(filters) } },
                                    onSetViewMode = stateHolder::setSearchViewMode,
                                    onRetry = { scope.launch { stateHolder.loadCatalogAndListings(forceRefresh = true) } },
                                    onOpenListing = { id -> scope.launch { stateHolder.openDetails(id) } },
                                    onToggleSave = stateHolder::toggleFavorite,
                                    onLoadMore = { scope.launch { stateHolder.loadMore() } },
                                )

                                BuyerTab.PROFILE -> ProfileTab(
                                    state = state,
                                    isSellerWorkspace = false,
                                    onSelectTheme = stateHolder::setThemePreference,
                                    onSwitchMode = stateHolder::switchMode,
                                    onSaveDefaultContact = stateHolder::updateDefaultSellerContact,
                                    onToggleBarangayAlert = stateHolder::toggleBarangayAlert,
                                    onReplayOnboarding = stateHolder::replayOnboarding,
                                    onRequestSignIn = {
                                        stateHolder.requestSignIn("Sign in to access Seller mode, Favorites, and Barangay Alerts.")
                                    },
                                    onSignOut = stateHolder::signOut,
                                    onDeleteAccount = stateHolder::deleteCurrentAccountWithCloud,
                                )
                            }
                        }
                    }

                    else -> {
                        AnimatedContent(
                            targetState = state.sellerTab,
                            transitionSpec = { fadeIn(tween(190)).togetherWith(fadeOut(tween(140))) },
                            label = "seller-tab-transition",
                        ) { tab ->
                            when (tab) {
                                SellerTab.MY_POSTS -> SellerMyPostsTab(
                                    state = state,
                                    onCreateNew = stateHolder::openNewListingEditor,
                                    onEditListing = stateHolder::openEditListingEditor,
                                    onOpenListing = { id -> scope.launch { stateHolder.openDetails(id) } },
                                    onToggleStatus = stateHolder::toggleSellerListingStatus,
                                    onDeleteListing = stateHolder::deleteSellerListing,
                                )

                                SellerTab.NOTIFICATIONS -> UpdatesScreen(
                                    state = state,
                                    showBackButton = false,
                                    onBack = {},
                                    onRefreshLiveAlerts = { scope.launch { stateHolder.refreshUpdatesFromLiveFeed() } },
                                    onOpenNotification = { id -> scope.launch { stateHolder.openNotification(id) } },
                                    onMarkAllRead = stateHolder::markAllNotificationsRead,
                                    onDismissNotification = stateHolder::dismissNotification,
                                    onClearRead = stateHolder::clearReadNotifications,
                                )

                                SellerTab.PROFILE -> ProfileTab(
                                    state = state,
                                    isSellerWorkspace = true,
                                    onSelectTheme = stateHolder::setThemePreference,
                                    onSwitchMode = stateHolder::switchMode,
                                    onSaveDefaultContact = stateHolder::updateDefaultSellerContact,
                                    onToggleBarangayAlert = stateHolder::toggleBarangayAlert,
                                    onReplayOnboarding = stateHolder::replayOnboarding,
                                    onRequestSignIn = { stateHolder.requestSignIn("Sign in to continue.") },
                                    onSignOut = stateHolder::signOut,
                                    onDeleteAccount = stateHolder::deleteCurrentAccountWithCloud,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LandsomeListingDetailScreen(
    state: LandsomeUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleSave: () -> Unit,
    onRequestSignIn: () -> Unit,
    onSubmitReport: (Listing, String, String) -> String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showReportDialog by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("Misleading details") }
    var reportDesc by remember { mutableStateOf("") }
    var reportError by remember { mutableStateOf<String?>(null) }
    var fullscreenPhotoIndex by remember(state.selectedListingId) { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("listing-detail"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = onBack, shape = RoundedCornerShape(999.dp)) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_arrow_back),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Back to listings")
            }

            state.detail?.let { detail ->
                val isSaved = detail.listing.id in state.favoriteListingIds
                OutlinedButton(
                    onClick = onToggleSave,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("detail-save-button"),
                ) {
                    Icon(
                        painter = painterResource(
                            id = if (isSaved) R.drawable.ic_nav_heart_filled else R.drawable.ic_nav_heart_outline,
                        ),
                        contentDescription = null,
                        tint = if (isSaved) LandsomeHeart else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSaved) "Saved" else "Save")
                }
            }
        }

        when {
            state.isDetailLoading -> LoadingContent("Loading listing details", "listing-detail-loading")
            state.detailError != null -> ErrorContent(state.detailError, onRetry)
            state.detail != null -> {
                val detail = state.detail
                val listing = detail.listing
                val barangayName = state.barangays.firstOrNull { it.id == listing.barangayId }?.name
                val landTypeName = state.landTypes.firstOrNull { it.id == listing.landTypeId }?.name

                LandPhotoFrame(
                    title = listing.title,
                    barangayName = barangayName,
                    transactionLabel = listing.transactionLabel(),
                    photoCount = detail.photos.size.coerceAtLeast(listing.photoCount),
                    localPhotoPaths = listing.localPhotoPaths,
                    onPhotoClick = { index -> fullscreenPhotoIndex = index },
                )

                fullscreenPhotoIndex?.let { startIndex ->
                    FullscreenPhotoViewerDialog(
                        title = listing.title,
                        photoPaths = listing.localPhotoPaths,
                        initialIndex = startIndex,
                        onDismiss = { fullscreenPhotoIndex = null },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = listing.posterName(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    VerificationBadge(status = listing.verificationStatus)
                }

                Text(listing.title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                Text(
                    text = "${listing.priceLabel()} · ${listing.transactionLabel()}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = listOfNotNull(
                        listing.areaLabel(),
                        barangayName?.let { "Brgy. $it, Baybay City" },
                        landTypeName,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                HorizontalDivider()

                Text("Property details", style = MaterialTheme.typography.titleLarge)

                val hasPrivateDetails = detail.description != null ||
                    detail.roadAccess != null ||
                    detail.waterSource != null ||
                    detail.hasElectricity != null ||
                    detail.terrain != null ||
                    detail.cropsOrTrees != null

                if (!state.isSignedIn) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("guest-detail-gate"),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Sign in to view full details, map guide & seller contact",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Guests see limited public property information to protect landowner privacy in Baybay City.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = onRequestSignIn,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("detail-signin-cta"),
                            ) {
                                Text("Sign in")
                            }
                        }
                    }
                } else {
                    if (!hasPrivateDetails) {
                        Text(
                            text = "No additional property notes were added by the seller.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        detail.description?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                        detail.roadAccess?.let { Text("Road access: $it", style = MaterialTheme.typography.bodyMedium) }
                        detail.waterSource?.let { Text("Water source: $it", style = MaterialTheme.typography.bodyMedium) }
                        detail.hasElectricity?.let {
                            Text(
                                text = "Electricity: ${if (it) "Available" else "Not available"}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        detail.terrain?.let { Text("Terrain: $it", style = MaterialTheme.typography.bodyMedium) }
                        detail.cropsOrTrees?.let { Text("Crops or trees: $it", style = MaterialTheme.typography.bodyMedium) }
                    }

                    val detailedMapLink = detail.mapLink?.trim()?.takeIf(String::isNotBlank)
                    if (detailedMapLink != null) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail-map-link-card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Detailed Map Location Guide",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Provided by the landowner for step-by-step directions.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Button(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(detailedMapLink)),
                                                )
                                            }.onFailure {
                                                copyToClipboard(context, "Map link", detailedMapLink)
                                            }
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("detail-open-map-link"),
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_location),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Open Map Guide")
                                    }
                                    OutlinedButton(
                                        onClick = { copyToClipboard(context, "Map link", detailedMapLink) },
                                        shape = RoundedCornerShape(999.dp),
                                    ) {
                                        Text("Copy")
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("seller-contact-card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Contact Seller Directly",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val phone = listing.sellerPhone?.takeIf(String::isNotBlank)
                            val messenger = listing.sellerMessenger?.takeIf(String::isNotBlank)

                            if (phone == null && messenger == null) {
                                Text(
                                    text = "Direct phone or Facebook/Messenger contact has not been added on this listing yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                if (phone != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Mobile / Phone", style = MaterialTheme.typography.labelSmall)
                                            Text(phone, style = MaterialTheme.typography.titleSmall)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OutlinedButton(
                                                onClick = { copyToClipboard(context, "Seller phone", phone) },
                                                shape = RoundedCornerShape(999.dp),
                                            ) {
                                                Text("Copy")
                                            }
                                            Button(
                                                onClick = {
                                                    runCatching {
                                                        val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                                                        context.startActivity(dial)
                                                    }.onFailure {
                                                        Toast.makeText(context, "No dialer available.", Toast.LENGTH_SHORT).show()
                                                    }
                                                },
                                                shape = RoundedCornerShape(999.dp),
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_phone),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text("Call")
                                            }
                                        }
                                    }
                                }
                                if (messenger != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Facebook / Messenger", style = MaterialTheme.typography.labelSmall)
                                            Text(messenger, style = MaterialTheme.typography.titleSmall)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OutlinedButton(
                                                onClick = { copyToClipboard(context, "Seller Facebook/Messenger", messenger) },
                                                shape = RoundedCornerShape(999.dp),
                                            ) {
                                                Text("Copy")
                                            }
                                            Button(
                                                onClick = {
                                                    val url = normalizeSocialContactUrl(messenger)
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                                    }.onFailure {
                                                        copyToClipboard(context, "Seller Facebook/Messenger", messenger)
                                                    }
                                                },
                                                shape = RoundedCornerShape(999.dp),
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_share_link),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text("Open")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))
                OutlinedButton(
                    onClick = {
                        if (state.isSignedIn) {
                            reportError = null
                            showReportDialog = true
                        } else {
                            onRequestSignIn()
                        }
                    },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("detail-report-button"),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_flag),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Report suspicious listing", color = MaterialTheme.colorScheme.error)
                }

                if (showReportDialog) {
                    val dialogFocusManager = LocalFocusManager.current
                    val reasons = listOf(
                        "Misleading details",
                        "Suspected fraud",
                        "Wrong location",
                        "Duplicate listing",
                    )
                    AlertDialog(
                        onDismissRequest = { showReportDialog = false },
                        containerColor = MaterialTheme.colorScheme.surface,
                        title = { Text("Report Listing") },
                        text = {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Flag suspicious or misleading Baybay City listings for moderator review.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    reasons.forEach { option ->
                                        FilterChip(
                                            selected = reportReason == option,
                                            onClick = { reportReason = option },
                                            label = { Text(option) },
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = reportDesc,
                                    onValueChange = { reportDesc = it; reportError = null },
                                    label = { Text("Additional notes (optional)") },
                                    minLines = 2,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(
                                        onDone = { dialogFocusManager.clearFocus() },
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (reportError != null) {
                                    Text(reportError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    val err = onSubmitReport(listing, reportReason, reportDesc)
                                    if (err == null) {
                                        reportDesc = ""
                                        showReportDialog = false
                                    } else {
                                        reportError = err
                                    }
                                },
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text("Submit report")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showReportDialog = false }) {
                                Text("Cancel")
                            }
                        },
                    )
                }
            }
        }
    }
}

private fun normalizeSocialContactUrl(input: String): String {
    val trimmed = input.trim()
    return when {
        trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
        trimmed.startsWith("m.me/", ignoreCase = true) ||
            trimmed.startsWith("fb.com/", ignoreCase = true) ||
            trimmed.startsWith("facebook.com/", ignoreCase = true) -> "https://$trimmed"
        else -> "https://m.me/${trimmed.removePrefix("@")}"
    }
}

private fun copyToClipboard(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}
