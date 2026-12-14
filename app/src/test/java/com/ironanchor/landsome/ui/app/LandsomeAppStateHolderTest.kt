package com.ironanchor.landsome.ui.app

import com.ironanchor.landsome.data.AppMode
import com.ironanchor.landsome.data.AuthProvider
import com.ironanchor.landsome.data.CatalogEntry
import com.ironanchor.landsome.data.EmailAuthOutcome
import com.ironanchor.landsome.data.EmailAuthService
import com.ironanchor.landsome.data.InMemoryWorkspaceRepository
import com.ironanchor.landsome.data.Listing
import com.ironanchor.landsome.data.ListingDetails
import com.ironanchor.landsome.data.ListingFilters
import com.ironanchor.landsome.data.ListingsRepository
import com.ironanchor.landsome.data.PasswordResetOutcome
import com.ironanchor.landsome.data.SellerContactInfo
import com.ironanchor.landsome.data.SellerListingDraft
import com.ironanchor.landsome.data.ThemePreference
import com.ironanchor.landsome.data.UserSession
import com.ironanchor.landsome.data.coarsenCoordinate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LandsomeAppStateHolderTest {

    @Test
    fun themePreferencePersistsDeviceWideAcrossSignOutAccountSwitchAndDeletion() {
        val workspace = InMemoryWorkspaceRepository()
        val holder = LandsomeAppStateHolder(StubListingsRepository(), workspace, FakeEmailAuthService())
        assertEquals(ThemePreference.SYSTEM, holder.state.themePreference)

        holder.toggleLightDark(isCurrentlyDark = false)
        assertEquals(ThemePreference.DARK, holder.state.themePreference)

        holder.completeOnboarding()
        holder.signInWithGoogleAccount("Kent", "kent@gmail.com")
        assertEquals(ThemePreference.DARK, holder.state.themePreference)

        holder.signOut()
        assertEquals(ThemePreference.DARK, holder.state.themePreference)

        holder.signInWithGoogleAccount("Jayvee", "jayvee@gmail.com")
        assertEquals(ThemePreference.DARK, holder.state.themePreference)

        holder.deleteCurrentAccount()
        assertEquals(ThemePreference.DARK, holder.state.themePreference)

        // Relaunch restores saved device-wide theme
        val relaunched = LandsomeAppStateHolder(StubListingsRepository(), workspace, FakeEmailAuthService())
        assertEquals(ThemePreference.DARK, relaunched.state.themePreference)

        relaunched.setThemePreference(ThemePreference.LIGHT)
        assertEquals(ThemePreference.LIGHT, relaunched.state.themePreference)
    }

    @Test
    fun onboardingShowsOnFirstLaunchAndCanBeReplayed() {
        val workspace = InMemoryWorkspaceRepository()
        val holder = LandsomeAppStateHolder(StubListingsRepository(), workspace, FakeEmailAuthService())

        assertEquals(RootScreen.Onboarding, holder.state.rootScreen)
        assertFalse(holder.state.hasCompletedOnboarding)

        holder.completeOnboarding()
        assertEquals(RootScreen.Login, holder.state.rootScreen)
        assertTrue(holder.state.hasCompletedOnboarding)

        // Second app launch skips onboarding
        val relaunched = LandsomeAppStateHolder(StubListingsRepository(), workspace, FakeEmailAuthService())
        assertEquals(RootScreen.Login, relaunched.state.rootScreen)

        // Replay onboarding works
        relaunched.replayOnboarding()
        assertEquals(RootScreen.Onboarding, relaunched.state.rootScreen)
    }

    @Test
    fun switchingGoogleAccountsStrictlyIsolatesSellerContactAndPrivateWorkspace() = runBlocking {
        val workspace = InMemoryWorkspaceRepository()
        val holder = LandsomeAppStateHolder(StubListingsRepository(), workspace, FakeEmailAuthService())
        holder.completeOnboarding()

        // Account A signs in and configures Seller Contact, Favorite, Alert, and a Published Listing
        holder.signInWithGoogleAccount("Kent Aseo", "kent@gmail.com")
        holder.chooseMode(AppMode.SELLER)
        holder.loadCatalogAndListings()
        assertNull(holder.updateDefaultSellerContact(SellerContactInfo("09171111111", "fb.com/kent")))
        holder.toggleFavorite(REMOTE_LISTING_1.id)
        holder.toggleBarangayAlert(BRGY_1.id)
        val draftA = SellerListingDraft(
            ownerUuid = holder.state.currentUserUuid!!,
            ownerDisplayName = "Kent Aseo",
            title = "Kent's Coconut Farm",
            transactionType = "sale",
            price = "900000",
            areaValue = "2.0",
            barangayId = BRGY_1.id,
            landTypeId = TYPE_1.id,
            localPhotoPaths = listOf("/tmp/kent_photo.jpg"),
            exactLatitude = 10.715,
            exactLongitude = 124.798,
            contact = SellerContactInfo("09171111111", "fb.com/kent"),
        )
        assertNull(holder.saveSellerListing(draftA, publish = true))

        // Sign out and sign in with Google Account B
        holder.signOut()
        assertEquals("", holder.state.defaultSellerContact.phoneNumber)
        assertEquals("", holder.state.defaultSellerContact.facebookOrMessenger)

        holder.signInWithGoogleAccount("Jayvee Vitualla", "jayvee@gmail.com")
        holder.chooseMode(AppMode.BUYER)

        // Account B MUST NOT see Account A's Seller Contact Details, Favorites, Alerts, or Seller Drafts!
        assertEquals("", holder.state.defaultSellerContact.phoneNumber)
        assertEquals("", holder.state.defaultSellerContact.facebookOrMessenger)
        assertTrue(holder.state.favoriteListingIds.isEmpty())
        assertTrue(holder.state.subscribedBarangayIds.isEmpty())
        assertTrue(holder.state.sellerListings.isEmpty())

        // Account B CAN browse Account A's published active listing in the public feed
        assertTrue(holder.state.allFeedListings.any { it.title == "Kent's Coconut Farm" })

        // Switching back to Account A restores Account A's contact details and data
        holder.signOut()
        holder.signInWithGoogleAccount("Kent Aseo", "kent@gmail.com")
        assertEquals("09171111111", holder.state.defaultSellerContact.phoneNumber)
        assertEquals("fb.com/kent", holder.state.defaultSellerContact.facebookOrMessenger)
        assertEquals(1, holder.state.sellerListings.size)
        assertTrue(REMOTE_LISTING_1.id in holder.state.favoriteListingIds)
    }

    @Test
    fun deleteCurrentAccountPermanentlyWipesOnlyThatAccount() = runBlocking {
        val workspace = InMemoryWorkspaceRepository()
        val holder = LandsomeAppStateHolder(StubListingsRepository(), workspace, FakeEmailAuthService())
        holder.completeOnboarding()

        // Create data on Account B first
        holder.signInWithGoogleAccount("Jayvee", "jayvee@gmail.com")
        assertNull(holder.updateDefaultSellerContact(SellerContactInfo("09182222222", "m.me/jayvee")))
        holder.signOut()

        // Create data on Account A, then delete Account A
        holder.signInWithGoogleAccount("Kent", "kent@gmail.com")
        assertNull(holder.updateDefaultSellerContact(SellerContactInfo("09171111111", "m.me/kent")))
        holder.toggleFavorite(REMOTE_LISTING_1.id)
        holder.deleteCurrentAccount()

        assertEquals(UserSession.SignedOut, holder.state.session)
        assertEquals(RootScreen.Login, holder.state.rootScreen)
        assertEquals("", holder.state.defaultSellerContact.phoneNumber)

        // Signing back in as Kent starts completely fresh (all prior data erased)
        holder.signInWithGoogleAccount("Kent", "kent@gmail.com")
        assertEquals("", holder.state.defaultSellerContact.phoneNumber)
        assertTrue(holder.state.favoriteListingIds.isEmpty())

        // Jayvee's account remains intact
        holder.signOut()
        holder.signInWithGoogleAccount("Jayvee", "jayvee@gmail.com")
        assertEquals("09182222222", holder.state.defaultSellerContact.phoneNumber)
    }

    @Test
    fun supabaseEmailAuthAndForgotPasswordWork() = runBlocking {
        val workspace = InMemoryWorkspaceRepository()
        val auth = FakeEmailAuthService()
        val holder = LandsomeAppStateHolder(StubListingsRepository(), workspace, auth)
        holder.completeOnboarding()

        val (created, confirmMsg) = holder.signUpWithEmail("buyer@baybay.ph", "secret123", "Maria Cruz")
        assertTrue(created)
        assertNull(confirmMsg)
        assertTrue(holder.state.isSignedIn)
        assertEquals(AuthProvider.SUPABASE_EMAIL, (holder.state.session as UserSession.SignedIn).authProvider)

        holder.signOut()

        val reset = holder.sendPasswordResetEmail("buyer@baybay.ph")
        assertTrue(reset is PasswordResetOutcome.Sent)
        assertEquals("buyer@baybay.ph", auth.lastResetEmail)
        assertNotNull(holder.state.snackbarNotice)

        assertNull(holder.signInWithEmail("buyer@baybay.ph", "secret123"))
        assertTrue(holder.state.isSignedIn)
    }

    @Test
    fun interactiveUpdatesDetectSubscribedBarangayListingsAndNavigateOnTap() = runBlocking {
        val workspace = InMemoryWorkspaceRepository()
        val holder = LandsomeAppStateHolder(StubListingsRepository(), workspace, FakeEmailAuthService())
        holder.completeOnboarding()
        holder.signInWithGoogleAccount("Kent", "kent@gmail.com")
        holder.chooseMode(AppMode.BUYER)
        holder.loadCatalogAndListings()

        holder.toggleBarangayAlert(BRGY_1.id)
        holder.refreshUpdatesFromLiveFeed()

        val listingAlert = holder.state.notifications.firstOrNull { it.listingId == REMOTE_LISTING_1.id }
        assertNotNull(listingAlert)
        assertFalse(listingAlert!!.isRead)

        // Calling refresh again deduplicates existing listing alerts
        val countBefore = holder.state.notifications.size
        holder.refreshUpdatesFromLiveFeed()
        assertEquals(countBefore, holder.state.notifications.size)

        // Opening the notification marks it read and opens listing detail
        holder.openNotification(listingAlert.id)
        assertEquals(REMOTE_LISTING_1.id, holder.state.selectedListingId)
        assertTrue(holder.state.notifications.first { it.id == listingAlert.id }.isRead)

        holder.markAllNotificationsRead()
        assertEquals(0, holder.state.unreadUpdateCount)

        holder.dismissNotification(listingAlert.id)
        assertTrue(holder.state.notifications.none { it.id == listingAlert.id })
    }

    @Test
    fun sellerListingRequiresPhotoMapPinAndContactAndCoarsensCoordinates() = runBlocking {
        val workspace = InMemoryWorkspaceRepository()
        val holder = LandsomeAppStateHolder(StubListingsRepository(), workspace, FakeEmailAuthService())
        holder.completeOnboarding()
        holder.signInWithGoogleAccount("Kent Aseo", "kent@gmail.com")
        holder.chooseMode(AppMode.SELLER)
        holder.loadCatalogAndListings()

        assertEquals(92, holder.state.barangays.size)

        val incomplete = SellerListingDraft(
            ownerUuid = "u1",
            ownerDisplayName = "Kent Aseo",
            title = "Hilltop Coconut Farm",
            transactionType = "sale",
            price = "850000",
            areaValue = "1.5",
            barangayId = BRGY_1.id,
            landTypeId = TYPE_1.id,
        )
        assertNotNull(holder.saveSellerListing(incomplete, publish = true))
        assertNull(holder.saveSellerListing(incomplete, publish = false))

        val complete = holder.state.sellerListings.first().copy(
            localPhotoPaths = listOf("/tmp/land_1.jpg"),
            exactLatitude = 10.678912,
            exactLongitude = 124.801234,
            contact = SellerContactInfo("09171234567", "kent.aseo"),
            documentStatus = "Tax Declaration attached",
        )
        assertNull(holder.saveSellerListing(complete, publish = true))
        val saved = holder.state.sellerListings.first()
        assertEquals("active", saved.status)
        assertEquals(coarsenCoordinate(10.678912), saved.publicLatitude)
        assertEquals(coarsenCoordinate(124.801234), saved.publicLongitude)
    }
}

private val BRGY_1 = CatalogEntry("11111111-1111-4111-8111-000000000001", "Guadalupe")
private val TYPE_1 = CatalogEntry("22222222-2222-4222-8222-000000000001", "Agricultural")

private val REMOTE_LISTING_1 = Listing(
    id = "123e4567-e89b-12d3-a456-426614174010",
    title = "Valley farm",
    transactionType = "sale",
    price = "1250000",
    pricePeriod = null,
    areaValue = "2.5",
    areaUnit = "hectare",
    barangayId = BRGY_1.id,
    landTypeId = TYPE_1.id,
    verificationStatus = "verified",
    publishedAt = "2026-01-01T00:00:00Z",
    publicLatitude = 10.68,
    publicLongitude = 124.80,
)

private val REMOTE_LISTING_2 = Listing(
    id = "123e4567-e89b-12d3-a456-426614174011",
    title = "Coastal rental lot",
    transactionType = "rent",
    price = "15000",
    pricePeriod = "month",
    areaValue = "600",
    areaUnit = "square_meter",
    barangayId = BRGY_1.id,
    landTypeId = TYPE_1.id,
    verificationStatus = "unverified",
    publishedAt = "2026-01-02T00:00:00Z",
    publicLatitude = 10.67,
    publicLongitude = 124.79,
)

private class StubListingsRepository : ListingsRepository {
    override suspend fun getBarangays(): List<CatalogEntry> = listOf(BRGY_1)
    override suspend fun getLandTypes(): List<CatalogEntry> = listOf(TYPE_1)
    override suspend fun getListings(filters: ListingFilters): List<Listing> =
        listOf(REMOTE_LISTING_1, REMOTE_LISTING_2)

    override suspend fun getListingDetails(listingId: String): ListingDetails {
        val listing = listOf(REMOTE_LISTING_1, REMOTE_LISTING_2).first { it.id == listingId }
        return ListingDetails(listing, emptyList(), null, null, null, null, null, null)
    }

    override suspend fun compareListings(listingIds: List<String>): List<Listing> =
        listOf(REMOTE_LISTING_1, REMOTE_LISTING_2).filter { it.id in listingIds }
}

private class FakeEmailAuthService : EmailAuthService {
    var lastResetEmail: String? = null

    override suspend fun signIn(email: String, password: String): EmailAuthOutcome =
        EmailAuthOutcome.Success(
            userUuid = "email-user-1",
            displayName = "Maria Cruz",
            email = email,
        )

    override suspend fun signUp(email: String, password: String, displayName: String): EmailAuthOutcome =
        EmailAuthOutcome.Success(
            userUuid = "email-user-1",
            displayName = displayName,
            email = email,
        )

    override suspend fun sendPasswordReset(email: String): PasswordResetOutcome {
        lastResetEmail = email
        return PasswordResetOutcome.Sent("Reset email sent to $email")
    }
}
