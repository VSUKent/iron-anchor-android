package com.ironanchor.landsome.ui.seller

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ironanchor.landsome.R
import com.ironanchor.landsome.data.BaybayBarangays
import com.ironanchor.landsome.data.CatalogEntry
import com.ironanchor.landsome.data.DocumentImportOutcome
import com.ironanchor.landsome.data.GeoPointData
import com.ironanchor.landsome.data.LocalDocumentManager
import com.ironanchor.landsome.data.LocalPhotoManager
import com.ironanchor.landsome.data.MapLinkValidationResult
import com.ironanchor.landsome.data.MapLinkValidator
import com.ironanchor.landsome.data.PendingCameraCapture
import com.ironanchor.landsome.data.SellerContactInfo
import com.ironanchor.landsome.data.SellerListingDraft
import com.ironanchor.landsome.data.VerificationDocumentAttachment
import com.ironanchor.landsome.data.WorkspaceNotification
import com.ironanchor.landsome.ui.app.LandsomeUiState
import com.ironanchor.landsome.ui.components.BarangayPickerDialog
import com.ironanchor.landsome.ui.components.FullscreenPhotoViewerDialog
import com.ironanchor.landsome.ui.components.LandPhotoFrame
import com.ironanchor.landsome.ui.components.MapLocationPicker
import com.ironanchor.landsome.ui.components.VerificationBadge
import com.ironanchor.landsome.ui.components.areaLabel
import com.ironanchor.landsome.ui.components.priceLabel
import com.ironanchor.landsome.ui.components.transactionLabel
import com.ironanchor.landsome.ui.theme.LandsomeHeart
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun SellerMyPostsTab(
    state: LandsomeUiState,
    onCreateNew: () -> Unit,
    onEditListing: (String) -> Unit,
    onOpenListing: (String) -> Unit,
    onToggleStatus: suspend (String) -> String?,
    onDeleteListing: suspend (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var statusFilter by remember { mutableStateOf("all") }
    var actionError by remember { mutableStateOf<String?>(null) }
    var busyListingId by remember { mutableStateOf<String?>(null) }
    var listingPendingDelete by remember { mutableStateOf<SellerListingDraft?>(null) }

    val filtered = state.sellerListings.filter {
        statusFilter == "all" || it.status == statusFilter
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .testTag("seller-posts-screen"),
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${state.currentDisplayName}'s Posts",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = "Manage drafts, active parcels & direct contact info",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = onCreateNew,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.testTag("post-land-button"),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_add),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("Post Land")
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = statusFilter == "all",
                onClick = { statusFilter = "all" },
                label = { Text("All (${state.sellerListings.size})") },
            )
            FilterChip(
                selected = statusFilter == "active",
                onClick = { statusFilter = "active" },
                label = { Text("Active (${state.sellerListings.count { it.status == "active" }})") },
            )
            FilterChip(
                selected = statusFilter == "draft",
                onClick = { statusFilter = "draft" },
                label = { Text("Drafts (${state.sellerListings.count { it.status == "draft" }})") },
            )
        }

        if (actionError != null) {
            Text(
                text = actionError.orEmpty(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }

        if (filtered.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_mascot_welcome),
                        contentDescription = null,
                        modifier = Modifier.size(92.dp),
                    )
                    Text(
                        text = "No land posts yet",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Tap Post Land to upload or capture photos, pin your Baybay City parcel on the map, and publish for sale or rent.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(filtered, key = SellerListingDraft::id) { draft ->
                    val asListing = draft.toListing()
                    val barangayName = state.barangays.firstOrNull { it.id == draft.barangayId }?.name

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenListing(draft.id) }
                            .testTag("seller-listing-card-${draft.id}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = draft.ownerDisplayName.firstOrNull()?.uppercaseChar()?.toString() ?: "S",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(draft.ownerDisplayName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "${draft.status.uppercase()} · ${barangayName ?: "Barangay not set"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                VerificationBadge(status = draft.verificationStatus)
                            }

                            Text(asListing.title, style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "${asListing.transactionLabel()} · ${asListing.priceLabel()} · ${asListing.areaLabel()}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )

                            ModeratorNoteBanner(
                                verificationStatus = draft.verificationStatus,
                                moderatorNote = draft.moderatorNote,
                                onEditToResubmit = { onEditListing(draft.id) },
                            )

                            LandPhotoFrame(
                                title = asListing.title,
                                barangayName = barangayName,
                                transactionLabel = asListing.transactionLabel(),
                                photoCount = draft.localPhotoPaths.size,
                                localPhotoPaths = draft.localPhotoPaths,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_nav_heart_filled),
                                        contentDescription = null,
                                        tint = LandsomeHeart,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "${draft.anonymousInterestCount} private save(s)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = if (draft.hasLocationPin()) "Map pinned" else "No map pin",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (draft.hasLocationPin()) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    },
                                )
                            }

                            HorizontalDivider()

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                TextButton(onClick = { onEditListing(draft.id) }) {
                                    Text("Edit")
                                }
                                TextButton(
                                    enabled = busyListingId == null,
                                    onClick = {
                                        busyListingId = draft.id
                                        actionError = null
                                        scope.launch {
                                            actionError = onToggleStatus(draft.id)
                                            busyListingId = null
                                        }
                                    },
                                ) {
                                    Text(
                                        when {
                                            busyListingId == draft.id -> "Syncing..."
                                            draft.status == "active" -> "Move to draft"
                                            else -> "Publish"
                                        },
                                    )
                                }
                                TextButton(
                                    enabled = busyListingId == null,
                                    onClick = { listingPendingDelete = draft },
                                ) {
                                    Text("Delete", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    listingPendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { if (busyListingId == null) listingPendingDelete = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete listing?", color = MaterialTheme.colorScheme.error) },
            text = {
                Text(
                    text = "Are you sure you want to delete \"${pending.title.ifBlank { "Untitled listing" }}\"? This will remove the listing, photos, and any attached verification documents.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    enabled = busyListingId == null,
                    onClick = {
                        val targetId = pending.id
                        listingPendingDelete = null
                        busyListingId = targetId
                        actionError = null
                        scope.launch {
                            onDeleteListing(targetId)
                            busyListingId = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("confirm-delete-listing-button"),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = busyListingId == null,
                    onClick = { listingPendingDelete = null },
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
fun UpdatesScreen(
    state: LandsomeUiState,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onRefreshLiveAlerts: () -> Unit,
    onOpenNotification: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onDismissNotification: (String) -> Unit,
    onClearRead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var filter by remember { mutableStateOf("all") }

    val visibleUpdates = remember(state.notifications, filter) {
        when (filter) {
            "unread" -> state.notifications.filter { !it.isRead }
            "alert" -> state.notifications.filter { it.category == "alert" }
            "listing" -> state.notifications.filter { it.category == "listing" || it.category == "verification" }
            else -> state.notifications
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .testTag("updates-screen"),
    ) {
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showBackButton) {
                    OutlinedButton(onClick = onBack, shape = RoundedCornerShape(999.dp)) {
                        Text("Back")
                    }
                }
                Column {
                    Text(
                        text = "Updates",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        text = "${state.unreadUpdateCount} unread · ${state.subscribedBarangayIds.size} barangay alert(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Button(
                onClick = onRefreshLiveAlerts,
                enabled = !state.isRefreshingUpdates,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.testTag("updates-check-now-button"),
            ) {
                if (state.isRefreshingUpdates) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                } else {
                    Text("Check now")
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = filter == "all",
                onClick = { filter = "all" },
                label = { Text("All (${state.notifications.size})") },
            )
            FilterChip(
                selected = filter == "unread",
                onClick = { filter = "unread" },
                label = { Text("Unread (${state.unreadUpdateCount})") },
            )
            FilterChip(
                selected = filter == "alert",
                onClick = { filter = "alert" },
                label = { Text("Barangay Alerts") },
            )
            FilterChip(
                selected = filter == "listing",
                onClick = { filter = "listing" },
                label = { Text("Listings & Trust") },
            )
        }

        if (state.notifications.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                if (state.unreadUpdateCount > 0) {
                    TextButton(
                        onClick = onMarkAllRead,
                        modifier = Modifier.testTag("updates-mark-all-read"),
                    ) {
                        Text("Mark all read")
                    }
                }
                if (state.notifications.any { it.isRead }) {
                    TextButton(
                        onClick = onClearRead,
                        modifier = Modifier.testTag("updates-clear-read"),
                    ) {
                        Text("Clear read")
                    }
                }
            }
        }

        if (visibleUpdates.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_mascot_verified),
                        contentDescription = null,
                        modifier = Modifier.size(92.dp),
                    )
                    Text(
                        text = "You're all caught up",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Enable Baybay barangay alerts in Profile and tap Check now anytime to discover newly published land.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(visibleUpdates, key = WorkspaceNotification::id) { item ->
                    UpdateItemCard(
                        item = item,
                        onOpen = { onOpenNotification(item.id) },
                        onDismiss = { onDismissNotification(item.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateItemCard(
    item: WorkspaceNotification,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    val actionLabel = when {
        item.openDraftEditor && item.listingId != null -> "Edit draft"
        item.listingId != null -> "Open listing"
        item.barangayId != null -> "Browse barangay"
        else -> "Explore feed"
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            if (item.isRead) 1.dp else 1.5.dp,
            if (item.isRead) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("update-item-${item.id}"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (!item.isRead) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("dismiss-update-${item.id}"),
                ) {
                    Text("Dismiss")
                }
            }

            Text(
                text = item.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = item.category.replaceFirstChar(Char::uppercase),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = "$actionLabel →",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
fun ListingEditorScreen(
    initialDraft: SellerListingDraft?,
    defaultContact: SellerContactInfo,
    ownerUuid: String,
    ownerDisplayName: String,
    barangays: List<CatalogEntry>,
    landTypes: List<CatalogEntry>,
    isSaving: Boolean = false,
    onCancel: () -> Unit,
    onSave: suspend (draft: SellerListingDraft, publish: Boolean) -> String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var title by remember(initialDraft) { mutableStateOf(initialDraft?.title.orEmpty()) }
    var transactionType by remember(initialDraft) { mutableStateOf(initialDraft?.transactionType ?: "sale") }
    var price by remember(initialDraft) { mutableStateOf(initialDraft?.price.orEmpty()) }
    var pricePeriod by remember(initialDraft) { mutableStateOf(initialDraft?.pricePeriod ?: "once") }
    var areaValue by remember(initialDraft) { mutableStateOf(initialDraft?.areaValue.orEmpty()) }
    var areaUnit by remember(initialDraft) { mutableStateOf(initialDraft?.areaUnit ?: "hectare") }
    var barangayId by remember(initialDraft) { mutableStateOf(initialDraft?.barangayId) }
    var landTypeId by remember(initialDraft) { mutableStateOf(initialDraft?.landTypeId) }
    var description by remember(initialDraft) { mutableStateOf(initialDraft?.description.orEmpty()) }
    var roadAccess by remember(initialDraft) { mutableStateOf(initialDraft?.roadAccess.orEmpty()) }
    var waterSource by remember(initialDraft) { mutableStateOf(initialDraft?.waterSource.orEmpty()) }
    var hasElectricity by remember(initialDraft) { mutableStateOf(initialDraft?.hasElectricity ?: false) }
    var terrain by remember(initialDraft) { mutableStateOf(initialDraft?.terrain.orEmpty()) }
    var cropsOrTrees by remember(initialDraft) { mutableStateOf(initialDraft?.cropsOrTrees.orEmpty()) }
    var mapLink by remember(initialDraft) { mutableStateOf(initialDraft?.mapLink.orEmpty()) }
    var mapLinkError by remember(initialDraft) { mutableStateOf<String?>(null) }
    val initialDocuments = remember(initialDraft) { initialDraft?.effectiveDocuments().orEmpty() }
    var attachedDocuments by remember(initialDraft) { mutableStateOf(initialDocuments) }
    var pendingRemovedDocPaths by remember(initialDraft) { mutableStateOf<List<String>>(emptyList()) }
    var newlyImportedDocPaths by remember(initialDraft) { mutableStateOf<List<String>>(emptyList()) }
    var selectedDocType by remember(initialDraft) { mutableStateOf("TCT / OCT Title") }
    var isImportingDocument by remember { mutableStateOf(false) }
    var localPhotoPaths by remember(initialDraft) { mutableStateOf(initialDraft?.localPhotoPaths ?: emptyList()) }
    var contactPhone by remember(initialDraft, ownerUuid, defaultContact) {
        mutableStateOf(
            initialDraft?.contact?.phoneNumber?.takeIf(String::isNotBlank)
                ?: defaultContact.phoneNumber,
        )
    }
    var contactMessenger by remember(initialDraft, ownerUuid, defaultContact) {
        mutableStateOf(
            initialDraft?.contact?.facebookOrMessenger?.takeIf(String::isNotBlank)
                ?: defaultContact.facebookOrMessenger,
        )
    }
    var pinnedPoint by remember(initialDraft) {
        mutableStateOf(
            if (initialDraft?.exactLatitude != null && initialDraft.exactLongitude != null) {
                GeoPointData(initialDraft.exactLatitude, initialDraft.exactLongitude)
            } else {
                null
            },
        )
    }

    var showBarangayPicker by remember { mutableStateOf(false) }
    var previewPhotoIndex by remember { mutableStateOf<Int?>(null) }
    var landTypeMenuOpen by remember { mutableStateOf(false) }
    var pendingCapture by remember { mutableStateOf<PendingCameraCapture?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6),
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val imported = LocalPhotoManager.importGalleryUris(context, uris)
                if (imported.isNotEmpty()) {
                    localPhotoPaths = (localPhotoPaths + imported).take(6)
                    errorMessage = null
                } else {
                    errorMessage = "Could not load selected image(s). Try another photo."
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val capture = pendingCapture
        pendingCapture = null
        if (success && capture != null) {
            scope.launch {
                val savedPath = LocalPhotoManager.finalizeCameraCapture(context, capture.file)
                if (savedPath != null) {
                    localPhotoPaths = (localPhotoPaths + savedPath).take(6)
                    errorMessage = null
                } else {
                    errorMessage = "Could not save captured photo."
                }
            }
        } else if (capture != null) {
            capture.file.delete()
        }
    }

    val documentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isImportingDocument = true
            when (val outcome = LocalDocumentManager.importDocumentUri(context, uri)) {
                is DocumentImportOutcome.Success -> {
                    val added = VerificationDocumentAttachment(
                        id = java.util.UUID.randomUUID().toString(),
                        documentType = selectedDocType,
                        fileName = outcome.document.displayName,
                        localPath = outcome.document.localPath,
                        cloudStoragePath = null,
                    )
                    attachedDocuments = attachedDocuments + added
                    newlyImportedDocPaths = newlyImportedDocPaths + outcome.document.localPath
                    errorMessage = null
                }
                is DocumentImportOutcome.Error -> {
                    errorMessage = outcome.message
                }
            }
            isImportingDocument = false
        }
    }

    val selectedBarangayName = barangays.firstOrNull { it.id == barangayId }?.name
    val cameraFocusHint = BaybayBarangays.approxCenterFor(selectedBarangayName)
    val docTypeOptions = listOf(
        "TCT / OCT Title",
        "Tax Declaration",
        "Deed of Sale",
        "Rental Authorization / Gov ID",
        "Other Proof",
    )

    fun buildDraft(): SellerListingDraft {
        val latestDoc = attachedDocuments.lastOrNull()
        return SellerListingDraft(
            id = initialDraft?.id ?: java.util.UUID.randomUUID().toString(),
            ownerUuid = ownerUuid,
            ownerDisplayName = ownerDisplayName,
            title = title.trim(),
            transactionType = transactionType,
            price = price.trim(),
            pricePeriod = if (transactionType == "sale") "once" else pricePeriod,
            areaValue = areaValue.trim(),
            areaUnit = areaUnit,
            barangayId = barangayId,
            landTypeId = landTypeId,
            status = initialDraft?.status ?: "draft",
            verificationStatus = initialDraft?.verificationStatus ?: "unverified",
            description = description.trim(),
            roadAccess = roadAccess.trim(),
            waterSource = waterSource.trim(),
            hasElectricity = hasElectricity,
            terrain = terrain.trim(),
            cropsOrTrees = cropsOrTrees.trim(),
            mapLink = mapLink.trim(),
            documentStatus = latestDoc?.documentType ?: "Not submitted",
            documents = attachedDocuments,
            localDocumentPath = attachedDocuments.lastOrNull { !it.localPath.isNullOrBlank() }?.localPath,
            documentFileName = latestDoc?.fileName,
            cloudDocumentPath = attachedDocuments.lastOrNull { !it.cloudStoragePath.isNullOrBlank() }?.cloudStoragePath,
            moderatorNote = initialDraft?.moderatorNote,
            localPhotoPaths = localPhotoPaths,
            contact = SellerContactInfo(
                phoneNumber = contactPhone.trim(),
                facebookOrMessenger = contactMessenger.trim(),
            ),
            exactLatitude = pinnedPoint?.latitude,
            exactLongitude = pinnedPoint?.longitude,
            anonymousInterestCount = initialDraft?.anonymousInterestCount ?: 0,
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("listing-editor-screen"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (initialDraft == null) "Post Land Listing" else "Edit Land Listing",
                style = MaterialTheme.typography.headlineSmall,
            )
            TextButton(
                onClick = {
                    focusManager.clearFocus()
                    newlyImportedDocPaths.forEach(LocalDocumentManager::deleteDocumentFile)
                    onCancel()
                },
            ) {
                Text("Cancel")
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it; errorMessage = null },
            label = { Text("Listing title *") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("editor-title"),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = transactionType == "sale",
                onClick = { transactionType = "sale"; pricePeriod = "once" },
                label = { Text("For Sale") },
            )
            FilterChip(
                selected = transactionType == "rent",
                onClick = { transactionType = "rent"; if (pricePeriod == "once") pricePeriod = "month" },
                label = { Text("For Rent / Magpa-rent") },
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = price,
                onValueChange = { price = it; errorMessage = null },
                label = { Text("Price (₱) *") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                modifier = Modifier
                    .weight(1f)
                    .testTag("editor-price"),
            )
            if (transactionType == "rent") {
                Row(
                    modifier = Modifier.align(Alignment.CenterVertically),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = pricePeriod == "month",
                        onClick = { pricePeriod = "month" },
                        label = { Text("/mo") },
                    )
                    FilterChip(
                        selected = pricePeriod == "year",
                        onClick = { pricePeriod = "year" },
                        label = { Text("/yr") },
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = areaValue,
                onValueChange = { areaValue = it; errorMessage = null },
                label = { Text("Area *") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier
                    .weight(1f)
                    .testTag("editor-area"),
            )
            Row(
                modifier = Modifier.align(Alignment.CenterVertically),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = areaUnit == "hectare",
                    onClick = { areaUnit = "hectare" },
                    label = { Text("ha") },
                )
                FilterChip(
                    selected = areaUnit == "square_meter",
                    onClick = { areaUnit = "square_meter" },
                    label = { Text("sq.m") },
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { showBarangayPicker = true },
                modifier = Modifier
                    .weight(1f)
                    .testTag("editor-barangay-button"),
            ) {
                Text(
                    text = selectedBarangayName ?: "Select barangay *",
                    maxLines = 1,
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                OutlinedButton(
                    onClick = { landTypeMenuOpen = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor-landtype-button"),
                ) {
                    Text(
                        text = landTypes.firstOrNull { it.id == landTypeId }?.name ?: "Select land type *",
                        maxLines = 1,
                    )
                }
                DropdownMenu(expanded = landTypeMenuOpen, onDismissRequest = { landTypeMenuOpen = false }) {
                    landTypes.forEach { lt ->
                        DropdownMenuItem(
                            text = { Text(lt.name) },
                            onClick = {
                                landTypeId = lt.id
                                landTypeMenuOpen = false
                                errorMessage = null
                            },
                        )
                    }
                }
            }
        }

        HorizontalDivider()

        Text("Land Photos * (${localPhotoPaths.size}/6)", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("editor-upload-photo"),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_photo),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Gallery")
            }
            OutlinedButton(
                onClick = {
                    runCatching {
                        val capture = LocalPhotoManager.createCameraCapture(context)
                        pendingCapture = capture
                        cameraLauncher.launch(capture.contentUri)
                    }.onFailure {
                        errorMessage = "Camera is unavailable on this device."
                    }
                },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("editor-camera-photo"),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_camera),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Camera")
            }
        }

        if (localPhotoPaths.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                localPhotoPaths.forEachIndexed { index, path ->
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { previewPhotoIndex = index },
                    ) {
                        AsyncImage(
                            model = if (path.startsWith("http://", ignoreCase = true) ||
                                path.startsWith("https://", ignoreCase = true)
                            ) {
                                path
                            } else {
                                File(path)
                            },
                            contentDescription = "Uploaded land photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Surface(
                            color = Color.Black.copy(alpha = 0.65f),
                            shape = CircleShape,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(24.dp)
                                .clickable {
                                    localPhotoPaths = localPhotoPaths - path
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("×", color = Color.White, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider()

        Text("Pin Land Location on Map *", style = MaterialTheme.typography.titleSmall)
        MapLocationPicker(
            selectedPoint = pinnedPoint,
            cameraFocusHint = cameraFocusHint,
            onPointPicked = {
                pinnedPoint = it
                errorMessage = null
            },
        )

        OutlinedTextField(
            value = mapLink,
            onValueChange = { next ->
                mapLink = next
                mapLinkError = when (val check = MapLinkValidator.validate(next)) {
                    is MapLinkValidationResult.Valid -> null
                    is MapLinkValidationResult.Invalid -> check.message
                }
                errorMessage = null
            },
            label = { Text("Detailed Map Link (Optional)") },
            placeholder = { Text("https://maps.app.goo.gl/... or Google Maps link") },
            supportingText = {
                Text(
                    text = mapLinkError
                        ?: "Optional https:// Google Maps, OpenStreetMap, Apple Maps, or Waze link shown to signed-in buyers.",
                )
            },
            isError = mapLinkError != null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
            trailingIcon = if (mapLink.isNotBlank()) {
                {
                    TextButton(
                        onClick = {
                            mapLink = ""
                            mapLinkError = null
                        },
                    ) {
                        Text("Clear")
                    }
                }
            } else {
                null
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("editor-map-link"),
        )

        HorizontalDivider()

        Text("Direct Seller Contact * (at least one)", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = contactPhone,
            onValueChange = { contactPhone = it; errorMessage = null },
            label = { Text("Phone / Mobile Number") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("editor-contact-phone"),
        )
        OutlinedTextField(
            value = contactMessenger,
            onValueChange = { contactMessenger = it; errorMessage = null },
            label = { Text("Facebook / Messenger account or link") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("editor-contact-messenger"),
        )

        HorizontalDivider()
        Text("Supporting Property Details", style = MaterialTheme.typography.titleSmall)

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Description") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = roadAccess,
            onValueChange = { roadAccess = it },
            label = { Text("Road access (e.g., Barangay concrete road)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = waterSource,
            onValueChange = { waterSource = it },
            label = { Text("Water source (e.g., Deep well, spring)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Electricity available", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = hasElectricity, onCheckedChange = { hasElectricity = it })
        }
        OutlinedTextField(
            value = terrain,
            onValueChange = { terrain = it },
            label = { Text("Terrain (e.g., Flat, gently sloping)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = cropsOrTrees,
            onValueChange = { cropsOrTrees = it },
            label = { Text("Crops or trees (e.g., Coconut, banana)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier.fillMaxWidth(),
        )

        Text("Document Verification (Private · Moderator Only)", style = MaterialTheme.typography.titleSmall)
        Text(
            text = "Optional for publishing, required for a Verified badge. Attach one or more PDF/JPEG/PNG files (max 20 MB each) such as Land Title (TCT/OCT), Tax Declaration, Deed, or Rental Authorization. Stored privately for Landsome moderators only.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (initialDraft != null) {
            ModeratorNoteBanner(
                verificationStatus = initialDraft.verificationStatus,
                moderatorNote = initialDraft.moderatorNote,
                onEditToResubmit = null,
            )
        }

        Text(
            text = "Credential type for next upload:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            docTypeOptions.forEach { option ->
                FilterChip(
                    selected = selectedDocType == option,
                    onClick = { selectedDocType = option },
                    label = { Text(option) },
                )
            }
        }
        OutlinedButton(
            enabled = !isImportingDocument && !isSaving,
            onClick = {
                documentLauncher.launch(arrayOf("application/pdf", "image/jpeg", "image/png"))
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("attach-verification-document"),
        ) {
            Text(
                text = when {
                    isImportingDocument -> "Importing document..."
                    attachedDocuments.isEmpty() -> "Add Credential (PDF or Photo)"
                    else -> "Add Another Credential (PDF or Photo)"
                },
            )
        }

        if (attachedDocuments.isNotEmpty()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor-attached-documents-list"),
            ) {
                attachedDocuments.forEach { doc ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = doc.documentType,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = doc.fileName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    text = if (doc.isUploaded) "Uploaded privately" else "Ready to upload on save",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                enabled = !isSaving,
                                onClick = {
                                    doc.localPath?.takeIf(String::isNotBlank)?.let { removedPath ->
                                        pendingRemovedDocPaths = pendingRemovedDocPaths + removedPath
                                    }
                                    attachedDocuments = attachedDocuments.filterNot { it.id == doc.id }
                                },
                                modifier = Modifier.testTag("remove-verification-document-${doc.id}"),
                            ) {
                                Text("Remove", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        val credentialsEditedOnVerified = initialDraft?.verificationStatus.equals("verified", ignoreCase = true) &&
            attachedDocuments != initialDocuments
        if (credentialsEditedOnVerified) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("verified-credential-edit-warning"),
            ) {
                Text(
                    text = if (attachedDocuments.isEmpty()) {
                        "Warning: Removing all credentials from a Verified listing will reset its status to Unverified when saved."
                    } else {
                        "Warning: Updating credentials on a Verified listing will send it back to Pending review so a moderator can re-verify the new proof."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }

        if (errorMessage != null) {
            Text(
                text = errorMessage.orEmpty(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("editor-error"),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                enabled = !isSaving,
                onClick = {
                    focusManager.clearFocus()
                    errorMessage = null
                    scope.launch {
                        val err = onSave(buildDraft(), false)
                        if (err == null) {
                            pendingRemovedDocPaths.forEach(LocalDocumentManager::deleteDocumentFile)
                            pendingRemovedDocPaths = emptyList()
                            newlyImportedDocPaths = emptyList()
                        }
                        errorMessage = err
                    }
                },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("editor-save-draft"),
            ) {
                Text(if (isSaving) "Saving..." else "Save Draft")
            }
            Button(
                enabled = !isSaving,
                onClick = {
                    focusManager.clearFocus()
                    errorMessage = null
                    scope.launch {
                        val err = onSave(buildDraft(), true)
                        if (err == null) {
                            pendingRemovedDocPaths.forEach(LocalDocumentManager::deleteDocumentFile)
                            pendingRemovedDocPaths = emptyList()
                            newlyImportedDocPaths = emptyList()
                        }
                        errorMessage = err
                    }
                },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("editor-publish"),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Publishing...")
                } else {
                    Text("Publish Active")
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    if (showBarangayPicker) {
        BarangayPickerDialog(
            title = "Select Baybay Barangay",
            barangays = barangays,
            selectedId = barangayId,
            allowAllOption = false,
            onSelect = { chosen ->
                barangayId = chosen?.id
                errorMessage = null
            },
            onDismiss = { showBarangayPicker = false },
        )
    }

    previewPhotoIndex?.let { startIndex ->
        FullscreenPhotoViewerDialog(
            title = title.ifBlank { "Uploaded Land Photo" },
            photoPaths = localPhotoPaths,
            initialIndex = startIndex,
            onDismiss = { previewPhotoIndex = null },
        )
    }
}

@Composable
private fun ModeratorNoteBanner(
    verificationStatus: String,
    moderatorNote: String?,
    onEditToResubmit: (() -> Unit)?,
) {
    val normalized = verificationStatus.lowercase().trim()
    val cleanNote = moderatorNote?.trim().orEmpty()
    val showBanner = normalized == "rejected" || cleanNote.isNotEmpty()
    if (!showBanner) return

    val isRejected = normalized == "rejected"
    val isVerified = normalized == "verified"

    val bg = when {
        isRejected -> MaterialTheme.colorScheme.errorContainer
        isVerified -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val borderColor = when {
        isRejected -> MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
        isVerified -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outline
    }
    val titleColor = when {
        isRejected -> MaterialTheme.colorScheme.error
        isVerified -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val bodyColor = when {
        isRejected -> MaterialTheme.colorScheme.onErrorContainer
        isVerified -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val heading = when {
        isRejected -> "Verification Rejected — Action Needed"
        isVerified -> "Verified by Moderator"
        else -> "Moderator Note"
    }
    val body = when {
        cleanNote.isNotEmpty() -> cleanNote
        isRejected -> "Your supporting credentials were not approved. Update your attached documents and save to resubmit for review."
        else -> ""
    }

    Surface(
        color = bg,
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("moderator-note-banner"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = heading,
                style = MaterialTheme.typography.labelLarge,
                color = titleColor,
            )
            if (body.isNotEmpty()) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = bodyColor,
                )
            }
            if (isRejected && onEditToResubmit != null) {
                TextButton(
                    onClick = onEditToResubmit,
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "Update Credentials & Resubmit →",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
