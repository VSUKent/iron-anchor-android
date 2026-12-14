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
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironanchor.landsome.data.ApiException
import com.ironanchor.landsome.data.CatalogEntry
import com.ironanchor.landsome.data.CloudListingsGatewayProvider
import com.ironanchor.landsome.data.EmailAuthOutcome
import com.ironanchor.landsome.data.EmailAuthService
import com.ironanchor.landsome.data.EmailAuthServiceProvider
import com.ironanchor.landsome.data.GoogleSignInOutcome
import com.ironanchor.landsome.data.HttpListingsRepository
import com.ironanchor.landsome.data.InMemoryWorkspaceRepository
import com.ironanchor.landsome.data.Listing
import com.ironanchor.landsome.data.ListingDetails
import com.ironanchor.landsome.data.NoOpCloudListingsGateway
import com.ironanchor.landsome.data.PasswordResetOutcome
import com.ironanchor.landsome.data.ListingFilters
import com.ironanchor.landsome.data.ListingsRepository
import com.ironanchor.landsome.data.ListingsRepositoryProvider
import com.ironanchor.landsome.data.WorkspaceRepositoryProvider
import com.ironanchor.landsome.ui.app.GoogleSignInTestHook
import com.ironanchor.landsome.ui.listings.ListingsApp
import com.ironanchor.landsome.ui.theme.LandsomeTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class ListingsJourneyTest {
    private val repository = FakeListingsRepository()
    private val workspace = InMemoryWorkspaceRepository()

    init {
        ListingsRepositoryProvider.instrumentationOverride = repository
        WorkspaceRepositoryProvider.instrumentationOverride = workspace
        CloudListingsGatewayProvider.instrumentationOverride = NoOpCloudListingsGateway()
        EmailAuthServiceProvider.instrumentationOverride = object : EmailAuthService {
            override suspend fun signIn(email: String, password: String): EmailAuthOutcome =
                EmailAuthOutcome.Success("11111111-1111-4111-8111-000000000099", "Kent Aseo", email, "test-jwt")

            override suspend fun signUp(email: String, password: String, displayName: String): EmailAuthOutcome =
                EmailAuthOutcome.Success("11111111-1111-4111-8111-000000000099", displayName, email, "test-jwt")

            override suspend fun sendPasswordReset(email: String): PasswordResetOutcome =
                PasswordResetOutcome.Sent("Sent")

            override suspend fun signInWithGoogleIdToken(
                idToken: String,
                rawNonce: String,
                fallbackDisplayName: String,
                fallbackEmail: String,
                fallbackAvatarUrl: String?,
            ): EmailAuthOutcome = EmailAuthOutcome.Success(
                userUuid = "11111111-1111-4111-8111-000000000099",
                displayName = fallbackDisplayName,
                email = fallbackEmail,
                accessToken = "test-jwt",
                avatarUrl = fallbackAvatarUrl,
            )
        }
        GoogleSignInTestHook.invokerOverride = {
            GoogleSignInOutcome.Success(
                displayName = "Kent Aseo",
                email = "kentaseo073@gmail.com",
                avatarUrl = null,
                idToken = "test-token",
                rawNonce = "test-nonce",
            )
        }
    }

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @After
    fun clearRepositoryOverride() {
        ListingsRepositoryProvider.instrumentationOverride = null
        WorkspaceRepositoryProvider.instrumentationOverride = null
        CloudListingsGatewayProvider.instrumentationOverride = null
        EmailAuthServiceProvider.instrumentationOverride = null
        GoogleSignInTestHook.invokerOverride = null
    }

    @Test
    fun cleanLaunchBrowseListingOpenDetailsAndReturnToResults() {
        repository.release()

        composeRule.onNodeWithTag("onboarding-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding-skip-button").performClick()

        composeRule.onNodeWithTag("login-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("browse-as-guest-button").performClick()

        composeRule.onNodeWithTag("listing-card-$PUBLIC_LISTING_UUID").performClick()
        composeRule.onNodeWithTag("listing-detail").assertIsDisplayed()
        composeRule.onNodeWithText("Valley farm").assertIsDisplayed()
        composeRule.onNodeWithTag("guest-detail-gate").assertIsDisplayed()

        composeRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("listing-results").assertIsDisplayed()
        composeRule.onNodeWithText("Valley farm").assertIsDisplayed()
    }

    @Test
    fun slowDetailSurvivesActivityRecreation() {
        repository.release()
        repository.holdDetails()

        composeRule.onNodeWithTag("onboarding-skip-button").performClick()
        composeRule.onNodeWithTag("browse-as-guest-button").performClick()
        composeRule.onNodeWithTag("listing-card-$PUBLIC_LISTING_UUID").performClick()
        composeRule.onNodeWithTag("listing-detail-loading").assertIsDisplayed()

        composeRule.activityRule.scenario.recreate()
        composeRule.onNodeWithTag("listing-detail-loading").assertIsDisplayed()

        repository.releaseDetails()
        composeRule.onNodeWithTag("listing-detail").assertIsDisplayed()
        composeRule.onNodeWithText("Valley farm").assertIsDisplayed()
    }

    @Test
    fun signInModeChooserBuyerSearchMapAndSellerWorkspaceJourney() {
        repository.release()

        composeRule.onNodeWithTag("onboarding-skip-button").performClick()
        composeRule.onNodeWithTag("google-signin-button").performClick()
        composeRule.onNodeWithTag("mode-chooser-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("mode-buy-card").performClick()

        composeRule.onNodeWithTag("listing-card-$PUBLIC_LISTING_UUID").assertIsDisplayed()
        composeRule.onNodeWithTag("save-listing-$PUBLIC_LISTING_UUID").performClick()

        composeRule.onNodeWithTag("buyer-tab-search").performClick()
        composeRule.onNodeWithTag("search-mode-map").performClick()
        composeRule.onNodeWithTag("baybay-map-view").assertIsDisplayed()

        composeRule.onNodeWithTag("buyer-tab-profile").performClick()
        composeRule.onNodeWithTag("switch-mode-button").performClick()
        composeRule.onNodeWithTag("seller-posts-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("post-land-button").performClick()
        composeRule.onNodeWithTag("listing-editor-screen").assertIsDisplayed()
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
    fun unavailableNetworkShowsConnectionMessageAndRetry() {
        val repository = HttpListingsRepository("https://api.example.test") {
            throw IOException("offline")
        }
        composeRule.setContent {
            LandsomeTheme {
                ListingsApp(repository)
            }
        }

        composeRule.onNodeWithText(
            "Could not connect to the listings service. Check your connection and try again."
        ).assertIsDisplayed()
        composeRule.onNodeWithTag("retry-button").assertIsDisplayed()
    }

    @Test
    fun unauthorizedResponseShowsBackendFeedbackWithoutAuthorizationHeader() {
        val connection = StubHttpURLConnection(
            URL("https://api.example.test/api/barangays"),
            statusCode = 401,
            errorBody = """{"feedback":{"opCode":"IA-401","message":"Sign-in is required."}}""",
        )
        val repository = HttpListingsRepository("https://api.example.test") { connection }
        composeRule.setContent {
            LandsomeTheme {
                ListingsApp(repository)
            }
        }

        composeRule.onNodeWithText("IA-401: Sign-in is required.").assertIsDisplayed()
        assertNull(connection.requestHeaders["Authorization"])
    }

    @Test
    fun malformedSuccessfulResponseShowsSafeError() {
        val connection = StubHttpURLConnection(
            URL("https://api.example.test/api/barangays"),
            statusCode = 200,
            body = """{"data":{}}""",
        )
        val repository = HttpListingsRepository("https://api.example.test") { connection }
        composeRule.setContent {
            LandsomeTheme {
                ListingsApp(repository)
            }
        }

        composeRule.onNodeWithText("The server returned an invalid response.").assertIsDisplayed()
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
    private val detailsGate = CompletableDeferred<Unit>()
    private var listings: List<Listing> = listOf(publicListing)
    private var failFirstListingsRequest = false
    private var firstListingsFailure: Exception? = null
    private var detailsAreHeld = false
    val listingRequests = AtomicInteger()

    fun release(
        listings: List<Listing> = listOf(publicListing),
        failFirstListingsRequest: Boolean = false,
        firstListingsFailure: Exception? = null,
    ) {
        this.listings = listings
        this.failFirstListingsRequest = failFirstListingsRequest
        this.firstListingsFailure = firstListingsFailure
        catalogGate.complete(Unit)
    }

    fun holdDetails() {
        detailsAreHeld = true
    }

    fun releaseDetails() {
        detailsGate.complete(Unit)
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
        if (requestNumber == 1) firstListingsFailure?.let { throw it }
        return listings
    }

    override suspend fun getListingDetails(listingId: String): ListingDetails {
        if (detailsAreHeld) detailsGate.await()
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

private class StubHttpURLConnection(
    url: URL,
    private val statusCode: Int,
    private val body: String = "",
    private val errorBody: String = body,
) : HttpURLConnection(url) {
    val requestHeaders = mutableMapOf<String, String>()

    override fun connect() = Unit
    override fun disconnect() = Unit
    override fun usingProxy() = false
    override fun getResponseCode() = statusCode
    override fun getInputStream(): InputStream = ByteArrayInputStream(body.toByteArray())
    override fun getErrorStream(): InputStream = ByteArrayInputStream(errorBody.toByteArray())
    override fun setRequestProperty(key: String, value: String) {
        requestHeaders[key] = value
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
