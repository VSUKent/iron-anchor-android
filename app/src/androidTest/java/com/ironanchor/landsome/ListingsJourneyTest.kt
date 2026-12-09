package com.ironanchor.landsome

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironanchor.landsome.data.ApiException
import com.ironanchor.landsome.data.CatalogEntry
import com.ironanchor.landsome.data.HttpListingsRepository
import com.ironanchor.landsome.data.Listing
import com.ironanchor.landsome.data.ListingDetails
import com.ironanchor.landsome.data.ListingFilters
import com.ironanchor.landsome.data.ListingsRepository
import com.ironanchor.landsome.data.ListingsRepositoryProvider
import com.ironanchor.landsome.ui.listings.ListingsApp
import com.ironanchor.landsome.ui.theme.LandsomeTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class ListingsJourneyTest {
    private val repository = FakeListingsRepository()

    init {
        ListingsRepositoryProvider.instrumentationOverride = repository
    }

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @After
    fun clearRepositoryOverride() {
        ListingsRepositoryProvider.instrumentationOverride = null
    }

    @Test
    fun cleanLaunchBrowseListingOpenDetailsAndReturnToResults() {
        repository.release()

        composeRule.onNodeWithTag("listing-card-$PUBLIC_LISTING_UUID").performClick()
        composeRule.onNodeWithTag("listing-detail").assertIsDisplayed()
        composeRule.onNodeWithText("Valley farm").assertIsDisplayed()
        composeRule.onNodeWithText("Additional details require authentication, which is not part of this milestone.")
            .assertIsDisplayed()

        pressBack()

        composeRule.onNodeWithTag("listing-results").assertIsDisplayed()
        composeRule.onNodeWithText("Valley farm").assertIsDisplayed()
    }
}

@RunWith(AndroidJUnit4::class)
class ListingsStatesTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun loadingStateIsVisibleUntilCatalogRequestCompletes() {
        val repository = FakeListingsRepository()
        composeRule.setListingContent(repository)

        composeRule.onNodeWithTag("browse-loading").assertIsDisplayed()
        repository.release()
        composeRule.onNodeWithTag("listing-card-$PUBLIC_LISTING_UUID").assertIsDisplayed()
    }

    @Test
    fun emptyStateIsVisibleWhenApiReturnsNoListings() {
        val repository = FakeListingsRepository()
        composeRule.setListingContent(repository)
        repository.release(listings = emptyList())

        composeRule.onNodeWithTag("listings-empty-state").assertIsDisplayed()
        composeRule.onNodeWithText("No listings found.").assertIsDisplayed()
    }

    @Test
    fun invalidPriceDoesNotIssueAnotherListingsRequest() {
        val repository = FakeListingsRepository()
        composeRule.setListingContent(repository)
        repository.release()
        composeRule.onNodeWithTag("listing-card-$PUBLIC_LISTING_UUID").assertIsDisplayed()

        composeRule.onNodeWithTag("min-price").performTextInput("-1")
        composeRule.onNodeWithTag("apply-price-filters").performClick()

        composeRule.onNodeWithTag("price-validation-error").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(1, repository.listingRequests.get()) }
    }

    @Test
    fun failedRequestShowsBackendErrorAndRetryReloadsListings() {
        val repository = FakeListingsRepository()
        composeRule.setListingContent(repository)
        repository.release(failFirstListingsRequest = true)

        composeRule.onNodeWithText("IA-502: The data service is temporarily unavailable.").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").assertIsDisplayed()
        composeRule.onNodeWithTag("retry-button").performClick()
        composeRule.onNodeWithTag("listing-card-$PUBLIC_LISTING_UUID").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(2, repository.listingRequests.get()) }
    }

    @Test
    fun listingControlsAndCardExposeAccessibleNamesAndActions() {
        val repository = FakeListingsRepository()
        composeRule.setListingContent(repository)
        repository.release()

        composeRule.onNodeWithText("Min price").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "Open listing Valley farm. Sale ₱1250000. 2.5 hectare. San Isidro. Agricultural. Verification unverified"
        ).assertHasClickAction()
    }

    @Test
    fun missingApiAddressShowsConfigurationErrorInsteadOfCrashing() {
        composeRule.setContent {
            LandsomeTheme {
                ListingsApp(HttpListingsRepository(""))
            }
        }

        composeRule.onNodeWithText(
            "API address is not configured. Set the Gradle property ironAnchorApiBaseUrl."
        ).assertIsDisplayed()
        composeRule.onNodeWithTag("retry-button").assertIsDisplayed()
    }
}

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.setListingContent(
    repository: ListingsRepository,
) {
    setContent {
        LandsomeTheme {
            ListingsApp(repository)
        }
    }
}

private const val PUBLIC_LISTING_UUID = "123e4567-e89b-12d3-a456-426614174000"

private class FakeListingsRepository : ListingsRepository {
    private val catalogGate = CompletableDeferred<Unit>()
    private var listings: List<Listing> = listOf(publicListing)
    private var failFirstListingsRequest = false
    val listingRequests = AtomicInteger()

    fun release(
        listings: List<Listing> = listOf(publicListing),
        failFirstListingsRequest: Boolean = false,
    ) {
        this.listings = listings
        this.failFirstListingsRequest = failFirstListingsRequest
        catalogGate.complete(Unit)
    }

    override suspend fun getBarangays(): List<CatalogEntry> {
        catalogGate.await()
        return listOf(CatalogEntry(BARANGAY_UUID, "San Isidro"))
    }

    override suspend fun getLandTypes() = listOf(CatalogEntry(LAND_TYPE_UUID, "Agricultural"))

    override suspend fun getListings(filters: ListingFilters): List<Listing> {
        val requestNumber = listingRequests.incrementAndGet()
        if (failFirstListingsRequest && requestNumber == 1) {
            throw ApiException("IA-502: The data service is temporarily unavailable.")
        }
        return listings
    }

    override suspend fun getListingDetails(listingId: String): ListingDetails {
        if (listingId != publicListing.id) {
            throw ApiException("IA-404: The requested resource was not found.")
        }
        return ListingDetails(
            listing = publicListing,
            photos = emptyList(),
            description = null,
            roadAccess = null,
            waterSource = null,
            hasElectricity = null,
            terrain = null,
            cropsOrTrees = null,
        )
    }
}

private const val BARANGAY_UUID = "123e4567-e89b-12d3-a456-426614174001"
private const val LAND_TYPE_UUID = "123e4567-e89b-12d3-a456-426614174002"

private val publicListing = Listing(
    id = PUBLIC_LISTING_UUID,
    title = "Valley farm",
    transactionType = "sale",
    price = "1250000",
    pricePeriod = null,
    areaValue = "2.5",
    areaUnit = "hectare",
    barangayId = BARANGAY_UUID,
    landTypeId = LAND_TYPE_UUID,
    verificationStatus = "unverified",
    publishedAt = "2026-01-01T00:00:00Z",
)
