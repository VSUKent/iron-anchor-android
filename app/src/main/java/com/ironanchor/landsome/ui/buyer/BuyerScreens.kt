package com.ironanchor.landsome.ui.buyer

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ironanchor.landsome.R
import com.ironanchor.landsome.data.LISTINGS_PAGE_SIZE
import com.ironanchor.landsome.data.Listing
import com.ironanchor.landsome.data.ListingFilters
import com.ironanchor.landsome.data.SellerContactInfo
import com.ironanchor.landsome.data.ThemePreference
import com.ironanchor.landsome.data.UserSession
import com.ironanchor.landsome.ui.app.LandsomeUiState
import com.ironanchor.landsome.ui.app.SearchViewMode
import com.ironanchor.landsome.ui.components.BarangayPickerDialog
import com.ironanchor.landsome.ui.components.ErrorContent
import com.ironanchor.landsome.ui.components.LiveBaybayListingsMap
import com.ironanchor.landsome.ui.components.LoadingContent
import com.ironanchor.landsome.ui.components.SocialListingCard
import com.ironanchor.landsome.ui.components.VerificationBadge
import com.ironanchor.landsome.ui.components.areaLabel
import com.ironanchor.landsome.ui.components.priceLabel
import com.ironanchor.landsome.ui.components.transactionLabel
import com.ironanchor.landsome.ui.listings.PriceRangeValidation
import com.ironanchor.landsome.ui.listings.validatePriceRange

@Composable
fun BuyerHomeTab(
    state: LandsomeUiState,
    onRetry: () -> Unit,
    onOpenListing: (String) -> Unit,
    onToggleSave: (String) -> Unit,
    onLoadMore: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp),
    ) {
        when {
            state.isLoading -> LoadingContent("Loading Baybay City land listings", "browse-loading")
            state.error != null -> ErrorContent(state.error, onRetry)
            else -> {
                val feedListings = state.allFeedListings
                if (feedListings.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp)
                            .testTag("listings-empty-state")
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_mascot_search),
                            contentDescription = null,
                            modifier = Modifier.size(110.dp),
                        )
                        Text(
                            text = "No listings found.",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        OutlinedButton(onClick = onRetry, shape = RoundedCornerShape(999.dp)) {
                            Text("Refresh feed")
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("listing-results"),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "feed-header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Baybay City Land Feed",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    Text(
                                        text = "${feedListings.size} active listing(s) for sale or rent",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    TextButton(
                                        onClick = onRetry,
                                        modifier = Modifier.testTag("feed-refresh-button"),
                                    ) {
                                        Text("Refresh")
                                    }
                                    TextButton(onClick = onOpenSearch) {
                                        Text("Filter / Map")
                                    }
                                }
                            }
                        }

                        items(feedListings, key = Listing::id) { listing ->
                            SocialListingCard(
                                listing = listing,
                                barangayName = state.barangays.firstOrNull { it.id == listing.barangayId }?.name,
                                landTypeName = state.landTypes.firstOrNull { it.id == listing.landTypeId }?.name,
                                isSaved = listing.id in state.favoriteListingIds,
                                onToggleSave = { onToggleSave(listing.id) },
                                onClick = { onOpenListing(listing.id) },
                            )
                        }

                        if (state.remoteListings.size >= LISTINGS_PAGE_SIZE) {
                            item(key = "load-more") {
                                Button(
                                    onClick = onLoadMore,
                                    enabled = !state.isLoadingMore,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(if (state.isLoadingMore) "Loading more..." else "Load more")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BuyerSavedTab(
    state: LandsomeUiState,
    onRequestSignIn: () -> Unit,
    onOpenListing: (String) -> Unit,
    onToggleSave: (String) -> Unit,
    onToggleCompareSelection: (String) -> Unit,
    onOpenComparison: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!state.isSignedIn) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp)
                .testTag("saved-guest-gate"),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_mascot_welcome),
                        contentDescription = null,
                        modifier = Modifier.size(96.dp),
                    )
                    Text(
                        text = "Save & Compare Land",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        text = "Sign in to save favorite parcels privately and compare up to 4 Baybay City properties side by side.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = onRequestSignIn,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Sign in")
                    }
                }
            }
        }
        return
    }

    val saved = state.savedListings
    val selectedCount = state.selectedCompareIds.count { id -> saved.any { it.id == id } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .testTag("saved-listings-screen"),
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Saved Listings",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = "Private favorites · select 2–4 to compare",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = onOpenComparison,
                enabled = selectedCount in 2..4,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.testTag("compare-selected-button"),
            ) {
                Text("Compare ($selectedCount)")
            }
        }

        Spacer(Modifier.height(10.dp))

        if (saved.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_mascot_search),
                        contentDescription = null,
                        modifier = Modifier.size(88.dp),
                    )
                    Text(
                        text = "No saved land yet",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Tap the Heart icon on any listing in the Home feed or Search results to keep it here privately.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(saved, key = Listing::id) { listing ->
                    val checked = listing.id in state.selectedCompareIds
                    val barangayName = state.barangays.firstOrNull { it.id == listing.barangayId }?.name
                    val landTypeName = state.landTypes.firstOrNull { it.id == listing.landTypeId }?.name

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            if (checked) 1.5.dp else 1.dp,
                            if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenListing(listing.id) },
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleCompareSelection(listing.id) },
                                modifier = Modifier.testTag("compare-check-${listing.id}"),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = listing.title,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "${listing.transactionLabel()} · ${listing.priceLabel()}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = listOfNotNull(
                                        listing.areaLabel(),
                                        barangayName,
                                        landTypeName,
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(4.dp))
                                VerificationBadge(status = listing.verificationStatus)
                            }
                            TextButton(onClick = { onToggleSave(listing.id) }) {
                                Text("Remove")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CompareListingsScreen(
    listings: List<Listing>,
    barangays: Map<String, String>,
    landTypes: Map<String, String>,
    onBack: () -> Unit,
    onOpenListing: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("compare-screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = onBack, shape = RoundedCornerShape(999.dp)) {
                Text("Back")
            }
            Text(
                text = "Side-by-Side Compare (${listings.size})",
                style = MaterialTheme.typography.headlineSmall,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            listings.forEach { listing ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.width(220.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = listing.title,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        VerificationBadge(status = listing.verificationStatus)
                        HorizontalDivider()
                        CompareRow("Status", listing.transactionLabel())
                        CompareRow("Price", listing.priceLabel())
                        CompareRow("Area", listing.areaLabel())
                        CompareRow("Barangay", barangays[listing.barangayId] ?: "Baybay City")
                        CompareRow("Land Type", landTypes[listing.landTypeId] ?: "Not specified")
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = { onOpenListing(listing.id) },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Open details")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareRow(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun BuyerSearchTab(
    state: LandsomeUiState,
    onUpdateSearchText: (String) -> Unit,
    onApplyFilters: (ListingFilters) -> Unit,
    onSetViewMode: (SearchViewMode) -> Unit,
    onRetry: () -> Unit,
    onOpenListing: (String) -> Unit,
    onToggleSave: (String) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var minPrice by remember(state.filters) { mutableStateOf(state.filters.minPrice.orEmpty()) }
    var maxPrice by remember(state.filters) { mutableStateOf(state.filters.maxPrice.orEmpty()) }
    var showBarangayPicker by remember { mutableStateOf(false) }
    var landTypeMenuOpen by remember { mutableStateOf(false) }
    var invalidPriceInput by remember { mutableStateOf(false) }
    val priceValidation = validatePriceRange(minPrice, maxPrice)

    val matchingLocalListings = state.allLocalActiveListings.filter { listing ->
        (state.filters.transactionType == null || listing.transactionType == state.filters.transactionType) &&
            (state.filters.barangayId == null || listing.barangayId == state.filters.barangayId) &&
            (state.filters.landTypeId == null || listing.landTypeId == state.filters.landTypeId) &&
            (state.filters.minPrice == null || (listing.price?.toDoubleOrNull() ?: 0.0) >= (state.filters.minPrice.toDoubleOrNull() ?: 0.0)) &&
            (state.filters.maxPrice == null || (listing.price?.toDoubleOrNull() ?: Double.MAX_VALUE) <= (state.filters.maxPrice.toDoubleOrNull() ?: Double.MAX_VALUE))
    }
    val combinedFiltered = (matchingLocalListings + state.remoteListings.filterNot { r -> matchingLocalListings.any { it.id == r.id } })
        .filter { it.title.contains(state.searchText, ignoreCase = true) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .testTag("search-tab-screen"),
    ) {
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Search Baybay Land",
                style = MaterialTheme.typography.headlineSmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = state.searchViewMode == SearchViewMode.LIST,
                    onClick = { onSetViewMode(SearchViewMode.LIST) },
                    label = { Text("List") },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_list),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    modifier = Modifier.testTag("search-mode-list"),
                )
                FilterChip(
                    selected = state.searchViewMode == SearchViewMode.MAP,
                    onClick = { onSetViewMode(SearchViewMode.MAP) },
                    label = { Text("Map") },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_map),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    modifier = Modifier.testTag("search-mode-map"),
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = state.searchText,
            onValueChange = onUpdateSearchText,
            label = { Text("Search loaded titles") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(6.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.filters.transactionType == null,
                onClick = { onApplyFilters(state.filters.copy(transactionType = null)) },
                label = { Text("All") },
            )
            FilterChip(
                selected = state.filters.transactionType == "sale",
                onClick = { onApplyFilters(state.filters.copy(transactionType = "sale")) },
                label = { Text("For Sale") },
            )
            FilterChip(
                selected = state.filters.transactionType == "rent",
                onClick = { onApplyFilters(state.filters.copy(transactionType = "rent")) },
                label = { Text("For Rent") },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = { showBarangayPicker = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("search-barangay-button"),
            ) {
                Text(
                    text = state.barangays.firstOrNull { it.id == state.filters.barangayId }?.name ?: "All barangays",
                    maxLines = 1,
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                OutlinedButton(
                    onClick = { landTypeMenuOpen = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = state.landTypes.firstOrNull { it.id == state.filters.landTypeId }?.name ?: "All land types",
                        maxLines = 1,
                    )
                }
                DropdownMenu(expanded = landTypeMenuOpen, onDismissRequest = { landTypeMenuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("All land types") },
                        onClick = {
                            landTypeMenuOpen = false
                            onApplyFilters(state.filters.copy(landTypeId = null))
                        },
                    )
                    state.landTypes.forEach { landType ->
                        DropdownMenuItem(
                            text = { Text(landType.name) },
                            onClick = {
                                landTypeMenuOpen = false
                                onApplyFilters(state.filters.copy(landTypeId = landType.id))
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = minPrice,
                onValueChange = {
                    minPrice = it
                    invalidPriceInput = false
                },
                label = { Text("Min price (₱)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .weight(1f)
                    .testTag("min-price"),
            )
            OutlinedTextField(
                value = maxPrice,
                onValueChange = {
                    maxPrice = it
                    invalidPriceInput = false
                },
                label = { Text("Max price (₱)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .weight(1f)
                    .testTag("max-price"),
            )
        }

        Spacer(Modifier.height(6.dp))

        Button(
            onClick = {
                when (val validation = priceValidation) {
                    PriceRangeValidation.Invalid -> invalidPriceInput = true
                    is PriceRangeValidation.Valid -> {
                        invalidPriceInput = false
                        onApplyFilters(
                            state.filters.copy(
                                searchQuery = state.searchText.trim().takeIf(String::isNotEmpty),
                                minPrice = validation.minimum,
                                maxPrice = validation.maximum,
                            ),
                        )
                    }
                }
            },
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("apply-price-filters"),
        ) {
            Text("Apply filters")
        }

        if (invalidPriceInput) {
            Text(
                text = "Enter non-negative prices and make sure the minimum does not exceed the maximum.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .testTag("price-validation-error")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        Spacer(Modifier.height(8.dp))

        when {
            state.isLoading -> LoadingContent("Searching listings", "browse-loading")
            state.error != null -> ErrorContent(state.error, onRetry)
            combinedFiltered.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp)
                        .testTag("listings-empty-state")
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_mascot_search),
                        contentDescription = null,
                        modifier = Modifier.size(88.dp),
                    )
                    Text(
                        text = if (state.remoteListings.isEmpty()) "No listings found." else "No titles match your search.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            state.searchViewMode == SearchViewMode.MAP -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    LiveBaybayListingsMap(
                        listings = combinedFiltered,
                        barangays = state.barangays.associate { it.id to it.name },
                        landTypes = state.landTypes.associate { it.id to it.name },
                        onOpenListing = onOpenListing,
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("listing-results"),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(combinedFiltered, key = Listing::id) { listing ->
                        SocialListingCard(
                            listing = listing,
                            barangayName = state.barangays.firstOrNull { it.id == listing.barangayId }?.name,
                            landTypeName = state.landTypes.firstOrNull { it.id == listing.landTypeId }?.name,
                            isSaved = listing.id in state.favoriteListingIds,
                            onToggleSave = { onToggleSave(listing.id) },
                            onClick = { onOpenListing(listing.id) },
                        )
                    }
                    if (state.remoteListings.size >= LISTINGS_PAGE_SIZE) {
                        item(key = "search-load-more") {
                            Button(
                                onClick = onLoadMore,
                                enabled = !state.isLoadingMore,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (state.isLoadingMore) "Loading more..." else "Load more")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBarangayPicker) {
        BarangayPickerDialog(
            title = "Filter by Barangay",
            barangays = state.barangays,
            selectedId = state.filters.barangayId,
            allowAllOption = true,
            onSelect = { chosen ->
                onApplyFilters(state.filters.copy(barangayId = chosen?.id))
            },
            onDismiss = { showBarangayPicker = false },
        )
    }
}

@Composable
fun ProfileTab(
    state: LandsomeUiState,
    isSellerWorkspace: Boolean,
    onSelectTheme: (ThemePreference) -> Unit,
    onSwitchMode: () -> Unit,
    onSaveDefaultContact: (SellerContactInfo) -> String?,
    onToggleBarangayAlert: (String) -> Unit,
    onReplayOnboarding: () -> Unit,
    onRequestSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    // Keyed by currentUserUuid + defaultSellerContact so switching accounts NEVER shows stale text!
    var phoneInput by remember(state.currentUserUuid, state.defaultSellerContact) {
        mutableStateOf(state.defaultSellerContact.phoneNumber)
    }
    var messengerInput by remember(state.currentUserUuid, state.defaultSellerContact) {
        mutableStateOf(state.defaultSellerContact.facebookOrMessenger)
    }
    var contactError by remember(state.currentUserUuid) { mutableStateOf<String?>(null) }
    var barangaySearch by remember { mutableStateOf("") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deleteConfirmText by remember { mutableStateOf("") }

    val filteredBarangays = remember(state.barangays, barangaySearch) {
        val q = barangaySearch.trim()
        if (q.isEmpty()) {
            state.barangays.take(15)
        } else {
            state.barangays.filter { it.name.contains(q, ignoreCase = true) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("profile-tab-screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Account card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_mascot_avatar),
                            contentDescription = "Profile avatar",
                            modifier = Modifier.size(42.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.currentDisplayName,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = when (val s = state.session) {
                                is UserSession.SignedIn -> "${s.username} · Contributor"
                                else -> "Guest browsing limited public listings"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (state.isSignedIn) {
                    Button(
                        onClick = onSwitchMode,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("switch-mode-button"),
                    ) {
                        Text(
                            if (isSellerWorkspace) {
                                "Switch to Buyer / Renter Mode"
                            } else {
                                "Switch to Seller / Magpa-rent Mode"
                            },
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sign-out-button"),
                    ) {
                        Text("Sign out")
                    }
                } else {
                    Button(
                        onClick = onRequestSignIn,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile-signin-button"),
                    ) {
                        Text("Sign in to unlock full details & Seller mode")
                    }
                }

                TextButton(
                    onClick = onReplayOnboarding,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag("replay-onboarding-button"),
                ) {
                    Text("Replay app onboarding")
                }
            }
        }

        // Appearance (System / Light / Dark — persisted device-wide)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile-appearance-card"),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Choose how Landsome looks on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = state.themePreference == ThemePreference.SYSTEM,
                        onClick = { onSelectTheme(ThemePreference.SYSTEM) },
                        label = { Text("System") },
                        modifier = Modifier.testTag("theme-chip-system"),
                    )
                    FilterChip(
                        selected = state.themePreference == ThemePreference.LIGHT,
                        onClick = { onSelectTheme(ThemePreference.LIGHT) },
                        label = { Text("Light") },
                        modifier = Modifier.testTag("theme-chip-light"),
                    )
                    FilterChip(
                        selected = state.themePreference == ThemePreference.DARK,
                        onClick = { onSelectTheme(ThemePreference.DARK) },
                        label = { Text("Dark") },
                        modifier = Modifier.testTag("theme-chip-dark"),
                    )
                }
            }
        }

        // Seller Direct Contact Info (strictly scoped per signed-in account)
        if (state.isSignedIn) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile-contact-card"),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Your Seller Contact Details",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Saved privately to your account and auto-filled on your land posts so signed-in buyers can contact you directly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it; contactError = null },
                        label = { Text("Phone / Mobile Number (e.g., 0917...)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile-phone-input"),
                    )
                    OutlinedTextField(
                        value = messengerInput,
                        onValueChange = { messengerInput = it; contactError = null },
                        label = { Text("Facebook / Messenger handle or link") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile-messenger-input"),
                    )
                    if (contactError != null) {
                        Text(
                            text = contactError.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Button(
                        onClick = {
                            contactError = onSaveDefaultContact(
                                SellerContactInfo(phoneInput, messengerInput),
                            )
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save-contact-button"),
                    ) {
                        Text("Save Contact Info")
                    }
                }
            }
        }

        // Barangay Alerts subscriptions (searchable across all 92 Baybay barangays)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Baybay Barangay Alerts (${state.subscribedBarangayIds.size} active)",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Search any of Baybay City's ${state.barangays.size} barangays to receive updates when new land is posted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = barangaySearch,
                    onValueChange = { barangaySearch = it },
                    label = { Text("Search barangay alerts...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                filteredBarangays.forEach { barangay ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(barangay.name, style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = barangay.id in state.subscribedBarangayIds,
                            onCheckedChange = { onToggleBarangayAlert(barangay.id) },
                        )
                    }
                }
                if (barangaySearch.isBlank() && state.barangays.size > 15) {
                    Text(
                        text = "Showing 15 of ${state.barangays.size} barangays. Type above to find any barangay.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Data Privacy & Account Deletion (Data Privacy Act compliance)
        if (state.isSignedIn) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("data-privacy-card"),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Data Privacy & Account Deletion",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = "Permanently delete your account data on this device (seller contact, saved favorites, alerts, drafts, listings, and uploaded photos) or submit a formal server deletion request.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = {
                            deleteConfirmText = ""
                            showDeleteDialog = true
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete-account-button"),
                    ) {
                        Text("Delete Account", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://iron-anchor-web.vercel.app/data-deletion"),
                                    ),
                                )
                            }
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text("View Landsome Data Deletion Policy")
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text("Delete your account?", color = MaterialTheme.colorScheme.error)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "This permanently removes your seller contact details, saved favorites, barangay alerts, drafts, published local listings, photos, and updates for ${state.currentDisplayName} on this device.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "Type DELETE below to confirm:",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    OutlinedTextField(
                        value = deleteConfirmText,
                        onValueChange = { deleteConfirmText = it },
                        label = { Text("Type DELETE") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete-account-confirm-input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteAccount()
                    },
                    enabled = deleteConfirmText.trim().equals("DELETE", ignoreCase = true),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("confirm-delete-account-button"),
                ) {
                    Text("Permanently Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
