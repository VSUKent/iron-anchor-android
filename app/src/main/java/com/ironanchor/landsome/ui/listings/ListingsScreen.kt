package com.ironanchor.landsome.ui.listings

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import com.ironanchor.landsome.data.ApiConfigurationException
import com.ironanchor.landsome.data.ApiException
import com.ironanchor.landsome.data.CatalogEntry
import com.ironanchor.landsome.data.Listing
import com.ironanchor.landsome.data.ListingDetails
import com.ironanchor.landsome.data.ListingFilters
import com.ironanchor.landsome.data.LISTINGS_PAGE_SIZE
import com.ironanchor.landsome.data.ListingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.IOException

data class ListingsUiState(
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val listings: List<Listing> = emptyList(),
    val barangays: List<CatalogEntry> = emptyList(),
    val landTypes: List<CatalogEntry> = emptyList(),
    val filters: ListingFilters = ListingFilters(),
    val searchText: String = "",
    val selectedListingId: String? = null,
    val detail: ListingDetails? = null,
    val isDetailLoading: Boolean = false,
    val detailError: String? = null,
)

class ListingsStateHolder(private val repository: ListingsRepository) : ViewModel() {
    var state by mutableStateOf(ListingsUiState())
        private set
    private var hasLoaded = false

    suspend fun load(forceRefresh: Boolean = false) {
        if (hasLoaded && !forceRefresh) return
        state = state.copy(isLoading = true, error = null)
        try {
            val barangays = repository.getBarangays()
            val landTypes = repository.getLandTypes()
            val listings = repository.getListings(state.filters.copy(offset = 0))
            state = state.copy(
                isLoading = false,
                listings = listings,
                barangays = barangays,
                landTypes = landTypes,
                filters = state.filters.copy(offset = 0),
            )
            hasLoaded = true
        } catch (cancelled: CancellationException) {
            state = state.copy(isLoading = false)
            throw cancelled
        } catch (error: Exception) {
            state = state.copy(isLoading = false, error = error.displayMessage())
        }
    }

    suspend fun applyFilters(filters: ListingFilters) {
        state = state.copy(isLoading = true, error = null, filters = filters.copy(offset = 0))
        try {
            val listings = repository.getListings(state.filters)
            state = state.copy(isLoading = false, listings = listings)
        } catch (cancelled: CancellationException) {
            state = state.copy(isLoading = false)
            throw cancelled
        } catch (error: Exception) {
            state = state.copy(isLoading = false, error = error.displayMessage())
        }
    }

    suspend fun loadMore() {
        if (state.isLoadingMore || state.listings.size < PAGE_SIZE) return
        state = state.copy(isLoadingMore = true, error = null)
        val nextOffset = state.listings.size
        try {
            val nextPage = repository.getListings(state.filters.copy(offset = nextOffset))
            state = state.copy(
                isLoadingMore = false,
                listings = state.listings + nextPage,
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
        state = state.copy(selectedListingId = listingId, detail = null, isDetailLoading = true, detailError = null)
        try {
            state = state.copy(detail = repository.getListingDetails(listingId), isDetailLoading = false)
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

    fun updateSearchText(value: String) {
        state = state.copy(searchText = value)
    }

    private fun Exception.displayMessage(): String = when (this) {
        is ApiConfigurationException, is ApiException -> message ?: "The request could not be completed."
        is IOException -> "Could not connect to the listings service. Check your connection and try again."
        else -> {
            Log.e("ListingsStateHolder", "Unexpected listings request failure", this)
            "The listings service could not complete the request. Try again."
        }
    }

    private companion object {
        const val PAGE_SIZE = LISTINGS_PAGE_SIZE
    }
}

@Composable
fun ListingsApp(
    repository: ListingsRepository,
    modifier: Modifier = Modifier,
) {
    val stateHolder = remember(repository) { ListingsStateHolder(repository) }
    ListingsApp(stateHolder, modifier)
}

@Composable
fun ListingsApp(
    stateHolder: ListingsStateHolder,
    modifier: Modifier = Modifier,
) {
    val state = stateHolder.state
    val scope = rememberCoroutineScope()

    LaunchedEffect(stateHolder) {
        val selectedId = stateHolder.state.selectedListingId
        if (selectedId != null && stateHolder.state.detail == null) {
            stateHolder.openDetails(selectedId)
        } else {
            stateHolder.load()
        }
    }

    BackHandler(enabled = state.selectedListingId != null) {
        stateHolder.closeDetails()
    }

    if (state.selectedListingId != null) {
        val selectedListingId = state.selectedListingId
        ListingDetailsScreen(
            state = state,
            stateHolder = stateHolder,
            onRetry = { scope.launch { stateHolder.openDetails(selectedListingId) } },
            modifier = modifier,
        )
    } else {
        ListingBrowseScreen(
            state = state,
            stateHolder = stateHolder,
            onRetry = { scope.launch { stateHolder.load(forceRefresh = true) } },
            onApplyFilters = { filters -> scope.launch { stateHolder.applyFilters(filters) } },
            onOpenListing = { id -> scope.launch { stateHolder.openDetails(id) } },
            onLoadMore = { scope.launch { stateHolder.loadMore() } },
            modifier = modifier,
        )
    }
}

@Composable
private fun ListingBrowseScreen(
    state: ListingsUiState,
    stateHolder: ListingsStateHolder,
    onRetry: () -> Unit,
    onApplyFilters: (ListingFilters) -> Unit,
    onOpenListing: (String) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var minPrice by remember(state.filters) { mutableStateOf(state.filters.minPrice.orEmpty()) }
    var maxPrice by remember(state.filters) { mutableStateOf(state.filters.maxPrice.orEmpty()) }
    var barangayMenuOpen by remember { mutableStateOf(false) }
    var landTypeMenuOpen by remember { mutableStateOf(false) }
    var invalidPriceInput by remember { mutableStateOf(false) }
    val priceValidation = validatePriceRange(minPrice, maxPrice)

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(
            text = "Land listings",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
        )
        OutlinedTextField(
            value = state.searchText,
            onValueChange = stateHolder::updateSearchText,
            label = { Text("Filter loaded titles") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.filters.transactionType == null,
                onClick = { onApplyFilters(state.filters.copy(transactionType = null)) },
                label = { Text("All") },
            )
            FilterChip(
                selected = state.filters.transactionType == "sale",
                onClick = { onApplyFilters(state.filters.copy(transactionType = "sale")) },
                label = { Text("For sale") },
            )
            FilterChip(
                selected = state.filters.transactionType == "rent",
                onClick = { onApplyFilters(state.filters.copy(transactionType = "rent")) },
                label = { Text("For rent") },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column {
                Button(onClick = { barangayMenuOpen = true }) {
                    Text(state.barangays.firstOrNull { it.id == state.filters.barangayId }?.name ?: "All barangays")
                }
                DropdownMenu(expanded = barangayMenuOpen, onDismissRequest = { barangayMenuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("All barangays") },
                        onClick = {
                            barangayMenuOpen = false
                            onApplyFilters(state.filters.copy(barangayId = null))
                        },
                    )
                    state.barangays.forEach { barangay ->
                        DropdownMenuItem(
                            text = { Text(barangay.name) },
                            onClick = {
                                barangayMenuOpen = false
                                onApplyFilters(state.filters.copy(barangayId = barangay.id))
                            },
                        )
                    }
                }
            }
            Column {
                Button(onClick = { landTypeMenuOpen = true }) {
                    Text(state.landTypes.firstOrNull { it.id == state.filters.landTypeId }?.name ?: "All land types")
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = minPrice,
                onValueChange = {
                    minPrice = it
                    invalidPriceInput = false
                },
                label = { Text("Min price") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f).testTag("min-price"),
            )
            OutlinedTextField(
                value = maxPrice,
                onValueChange = {
                    maxPrice = it
                    invalidPriceInput = false
                },
                label = { Text("Max price") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f).testTag("max-price"),
            )
        }
        Button(
            onClick = {
                when (val validation = priceValidation) {
                    PriceRangeValidation.Invalid -> invalidPriceInput = true
                    is PriceRangeValidation.Valid -> {
                        invalidPriceInput = false
                        onApplyFilters(
                            state.filters.copy(
                                minPrice = validation.minimum,
                                maxPrice = validation.maximum,
                            ),
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("apply-price-filters"),
        ) {
            Text("Apply filters")
        }
        if (invalidPriceInput) {
            Text(
                "Enter non-negative prices and make sure the minimum does not exceed the maximum.",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .testTag("price-validation-error")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        when {
            state.isLoading -> LoadingContent("Loading listings", "browse-loading")
            state.error != null -> ErrorContent(state.error, onRetry)
            else -> {
                val visibleListings = state.listings.filter {
                    it.title.contains(state.searchText, ignoreCase = true)
                }
                if (visibleListings.isEmpty()) {
                    Text(
                        text = if (state.listings.isEmpty()) "No listings found." else "No titles match your search.",
                        modifier = Modifier
                            .padding(vertical = 24.dp)
                            .testTag("listings-empty-state")
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).testTag("listing-results"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(visibleListings, key = Listing::id) { listing ->
                            ListingCard(
                                listing = listing,
                                barangayName = state.barangays.firstOrNull { it.id == listing.barangayId }?.name,
                                landTypeName = state.landTypes.firstOrNull { it.id == listing.landTypeId }?.name,
                                onClick = { onOpenListing(listing.id) },
                            )
                        }
                        if (state.listings.size >= 20) {
                            item {
                                Button(
                                    onClick = onLoadMore,
                                    enabled = !state.isLoadingMore,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(if (state.isLoadingMore) "Loading more..." else "Load more")
                                }
                            }
                        }
                        state.error?.let { error ->
                            item { Text(error, color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ListingCard(
    listing: Listing,
    barangayName: String?,
    landTypeName: String?,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("listing-card-${listing.id}")
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(
                    "Open listing ${listing.title}",
                    "${listing.transactionType.replaceFirstChar(Char::uppercase)} ${listing.priceLabel()}",
                    listing.areaLabel(),
                    barangayName,
                    landTypeName,
                    "Verification ${listing.verificationStatus ?: "unverified"}",
                ).joinToString(". ")
            },
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(listing.title, style = MaterialTheme.typography.titleLarge)
            Text("${listing.transactionType.replaceFirstChar(Char::uppercase)} · ${listing.priceLabel()}")
            Text("${listing.areaLabel()}${barangayName?.let { " · $it" }.orEmpty()}")
            if (landTypeName != null) Text(landTypeName)
            Text("Verification: ${listing.verificationStatus ?: "unverified"}")
        }
    }
}

@Composable
private fun ListingDetailsScreen(
    state: ListingsUiState,
    stateHolder: ListingsStateHolder,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("listing-detail"),
    ) {
        Button(onClick = stateHolder::closeDetails) { Text("Back to listings") }
        when {
            state.isDetailLoading -> LoadingContent("Loading listing details", "listing-detail-loading")
            state.detailError != null -> ErrorContent(state.detailError, onRetry)
            state.detail != null -> {
                val detail = state.detail
                Text(detail.listing.title, style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(8.dp))
                Text("${detail.listing.transactionType.replaceFirstChar(Char::uppercase)} · ${detail.listing.priceLabel()}")
                Text(detail.listing.areaLabel())
                Text("Verification: ${detail.listing.verificationStatus ?: "unverified"}")
                Spacer(Modifier.height(16.dp))
                Text("Property details", style = MaterialTheme.typography.titleLarge)
                if (
                    detail.description == null &&
                    detail.roadAccess == null &&
                    detail.waterSource == null &&
                    detail.hasElectricity == null &&
                    detail.terrain == null &&
                    detail.cropsOrTrees == null
                ) {
                    Text("Additional details require authentication, which is not part of this milestone.")
                }
                detail.description?.let { Text(it) }
                detail.roadAccess?.let { Text("Road access: $it") }
                detail.waterSource?.let { Text("Water source: $it") }
                detail.hasElectricity?.let { Text("Electricity: ${if (it) "Available" else "Not available"}") }
                detail.terrain?.let { Text("Terrain: $it") }
                detail.cropsOrTrees?.let { Text("Crops or trees: $it") }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (detail.photos.isEmpty()) {
                        "No photo previews are available."
                    } else {
                        "Photo previews are unavailable from the current API contract."
                    },
                )
            }
        }
    }
}

@Composable
private fun LoadingContent(message: String, testTag: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp).testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CircularProgressIndicator()
        Text(message, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
}

@Composable
private fun ErrorContent(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp).testTag("request-error-state"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            message,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Button(onClick = onRetry, modifier = Modifier.testTag("retry-button")) { Text("Retry") }
    }
}

private fun Listing.priceLabel(): String {
    val formattedPrice = price ?: "Price not provided"
    val period = pricePeriod?.let { " / $it" }.orEmpty()
    return "₱$formattedPrice$period"
}

private fun Listing.areaLabel(): String {
    val area = areaValue ?: return "Area not provided"
    val unit = areaUnit?.replace('_', ' ') ?: "unit not provided"
    return "$area $unit"
}
