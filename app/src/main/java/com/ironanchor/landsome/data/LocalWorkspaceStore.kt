package com.ironanchor.landsome.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.roundToInt

enum class AuthProvider {
    GOOGLE,
    SUPABASE_EMAIL,
}

enum class AppMode {
    BUYER,
    SELLER,
}

enum class ThemePreference {
    SYSTEM,
    LIGHT,
    DARK,
}

sealed class UserSession {
    data object SignedOut : UserSession()
    data object Guest : UserSession()
    data class SignedIn(
        val userUuid: String,
        val displayName: String,
        val username: String,
        val authProvider: AuthProvider,
        val avatarUrl: String? = null,
        val accessToken: String? = null,
        val refreshToken: String? = null,
        val expiresAtEpochSec: Long? = null,
    ) : UserSession()
}

data class SellerContactInfo(
    val phoneNumber: String = "",
    val facebookOrMessenger: String = "",
) {
    fun hasAnyContact(): Boolean =
        phoneNumber.trim().isNotEmpty() || facebookOrMessenger.trim().isNotEmpty()
}

fun coarsenCoordinate(value: Double): Double = (value * 1000.0).roundToInt() / 1000.0

data class VerificationDocumentAttachment(
    val id: String = UUID.randomUUID().toString(),
    val documentType: String = "Supporting Document",
    val fileName: String,
    val localPath: String? = null,
    val cloudStoragePath: String? = null,
) {
    val isUploaded: Boolean get() = !cloudStoragePath.isNullOrBlank()
}

data class SellerListingDraft(
    val id: String = UUID.randomUUID().toString(),
    val ownerUuid: String,
    val ownerDisplayName: String,
    val title: String,
    val transactionType: String = "sale",
    val price: String = "",
    val pricePeriod: String = "once",
    val areaValue: String = "",
    val areaUnit: String = "hectare",
    val barangayId: String? = null,
    val landTypeId: String? = null,
    val status: String = "draft", // "draft" or "active"
    val verificationStatus: String = "unverified", // "unverified", "pending", "verified", "rejected"
    val description: String = "",
    val roadAccess: String = "",
    val waterSource: String = "",
    val hasElectricity: Boolean = false,
    val terrain: String = "",
    val cropsOrTrees: String = "",
    val mapLink: String = "",
    val documentStatus: String = "Not submitted",
    val documents: List<VerificationDocumentAttachment> = emptyList(),
    val localDocumentPath: String? = null,
    val documentFileName: String? = null,
    val cloudDocumentPath: String? = null,
    val moderatorNote: String? = null,
    val localPhotoPaths: List<String> = emptyList(),
    val contact: SellerContactInfo = SellerContactInfo(),
    val exactLatitude: Double? = null,
    val exactLongitude: Double? = null,
    val anonymousInterestCount: Int = 0,
    val updatedAt: String = Instant.now().toString(),
) {
    val publicLatitude: Double? get() = exactLatitude?.let(::coarsenCoordinate)
    val publicLongitude: Double? get() = exactLongitude?.let(::coarsenCoordinate)

    fun effectiveDocuments(): List<VerificationDocumentAttachment> {
        if (documents.isNotEmpty()) return documents
        val legacyLocal = localDocumentPath?.takeIf(String::isNotBlank)
        val legacyCloud = cloudDocumentPath?.takeIf(String::isNotBlank)
        if (legacyLocal == null && legacyCloud == null) return emptyList()
        val label = documentStatus
            .takeIf { it.isNotBlank() && !it.equals("Not submitted", ignoreCase = true) }
            ?: "Supporting Document"
        val fileName = documentFileName?.takeIf(String::isNotBlank)
            ?: legacyCloud?.substringAfterLast('/')
            ?: legacyLocal?.substringAfterLast('/')
            ?: "document"
        return listOf(
            VerificationDocumentAttachment(
                id = legacyCloud ?: legacyLocal ?: UUID.randomUUID().toString(),
                documentType = label,
                fileName = fileName,
                localPath = legacyLocal,
                cloudStoragePath = legacyCloud,
            ),
        )
    }

    fun hasLocationPin(): Boolean = exactLatitude != null && exactLongitude != null

    fun canPublish(): Boolean =
        title.isNotBlank() &&
            transactionType in setOf("sale", "rent") &&
            price.trim().toDoubleOrNull()?.let { it >= 0.0 } == true &&
            areaValue.trim().toDoubleOrNull()?.let { it > 0.0 } == true &&
            !barangayId.isNullOrBlank() &&
            !landTypeId.isNullOrBlank() &&
            localPhotoPaths.isNotEmpty() &&
            hasLocationPin() &&
            contact.hasAnyContact()

    fun toListing(): Listing = Listing(
        id = id,
        title = title.ifBlank { "Untitled draft" },
        transactionType = transactionType,
        price = price.takeIf(String::isNotBlank),
        pricePeriod = pricePeriod.takeIf(String::isNotBlank),
        areaValue = areaValue.takeIf(String::isNotBlank),
        areaUnit = areaUnit.takeIf(String::isNotBlank),
        barangayId = barangayId,
        landTypeId = landTypeId,
        verificationStatus = verificationStatus,
        publishedAt = if (status == "active") updatedAt else null,
        publicLatitude = publicLatitude,
        publicLongitude = publicLongitude,
        sellerDisplayName = ownerDisplayName,
        sellerPhone = contact.phoneNumber.takeIf(String::isNotBlank),
        sellerMessenger = contact.facebookOrMessenger.takeIf(String::isNotBlank),
        photoCount = localPhotoPaths.size,
        localPhotoPaths = localPhotoPaths,
        isLocalListing = true,
        status = status,
    )

    fun toListingDetails(): ListingDetails = ListingDetails(
        listing = toListing(),
        photos = localPhotoPaths.mapIndexed { index, path ->
            ListingPhoto(
                id = "$id-photo-$index",
                storagePath = path,
                displayOrder = index,
            )
        },
        description = description.takeIf(String::isNotBlank),
        roadAccess = roadAccess.takeIf(String::isNotBlank),
        waterSource = waterSource.takeIf(String::isNotBlank),
        hasElectricity = hasElectricity,
        terrain = terrain.takeIf(String::isNotBlank),
        cropsOrTrees = cropsOrTrees.takeIf(String::isNotBlank),
        mapLink = mapLink.trim().takeIf(String::isNotBlank),
    )
}

data class ListingReportRecord(
    val id: String = UUID.randomUUID().toString(),
    val listingId: String,
    val listingTitle: String,
    val reason: String,
    val description: String,
    val createdAt: String = Instant.now().toString(),
)

data class WorkspaceNotification(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val summary: String,
    val category: String, // "alert" | "listing" | "verification"
    val createdAt: String = Instant.now().toString(),
    val isRead: Boolean = false,
    val listingId: String? = null,
    val barangayId: String? = null,
    val openDraftEditor: Boolean = false,
)

/**
 * Private per-account workspace slice keyed by `userUuid`.
 * Switching Google or Email accounts strictly isolates each user's contact details,
 * favorites, barangay alerts, seller drafts/posts, reports, and updates.
 */
data class AccountWorkspaceData(
    val activeMode: AppMode? = null,
    val defaultSellerContact: SellerContactInfo = SellerContactInfo(),
    val favoriteListingIds: Set<String> = emptySet(),
    val subscribedBarangayIds: Set<String> = emptySet(),
    val sellerListings: List<SellerListingDraft> = emptyList(),
    val reports: List<ListingReportRecord> = emptyList(),
    val notifications: List<WorkspaceNotification> = emptyList(),
    val seenVerificationFingerprints: Set<String> = emptySet(),
)

data class WorkspaceSnapshot(
    val hasCompletedOnboarding: Boolean = false,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val session: UserSession = UserSession.SignedOut,
    val accounts: Map<String, AccountWorkspaceData> = emptyMap(),
) {
    fun currentAccount(): AccountWorkspaceData {
        val uid = (session as? UserSession.SignedIn)?.userUuid ?: return AccountWorkspaceData()
        return accounts[uid] ?: AccountWorkspaceData()
    }
}

interface WorkspaceRepository {
    fun loadSnapshot(): WorkspaceSnapshot
    fun saveSnapshot(snapshot: WorkspaceSnapshot)
    fun clearTokens(userUuid: String) {}
    fun clearAll()
}

internal object WorkspaceRepositoryProvider {
    @Volatile
    var instrumentationOverride: WorkspaceRepository? = null

    fun create(context: Context): WorkspaceRepository =
        instrumentationOverride ?: PrefsWorkspaceRepository(context.applicationContext)
}

class InMemoryWorkspaceRepository(
    initialSnapshot: WorkspaceSnapshot = WorkspaceSnapshot(),
) : WorkspaceRepository {
    private var snapshot: WorkspaceSnapshot = initialSnapshot
    val clearedTokenUserUuids: MutableList<String> = mutableListOf()

    override fun loadSnapshot(): WorkspaceSnapshot = snapshot

    override fun saveSnapshot(snapshot: WorkspaceSnapshot) {
        this.snapshot = snapshot
    }

    override fun clearTokens(userUuid: String) {
        clearedTokenUserUuids += userUuid
    }

    override fun clearAll() {
        snapshot = WorkspaceSnapshot()
        clearedTokenUserUuids.clear()
    }
}

class PrefsWorkspaceRepository(
    context: Context,
    private val tokenVault: TokenVault = AndroidKeystoreTokenVault(context.applicationContext),
) : WorkspaceRepository {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "landsome-workspace-io").apply { isDaemon = true }
    }

    override fun loadSnapshot(): WorkspaceSnapshot {
        val raw = prefs.getString(KEY_SNAPSHOT, null) ?: return WorkspaceSnapshot()
        val decoded = try {
            WorkspaceJsonCodec.decode(raw)
        } catch (_: JSONException) {
            return WorkspaceSnapshot()
        }
        val signedIn = decoded.session as? UserSession.SignedIn ?: return decoded
        val vaultTokens = tokenVault.loadTokens(signedIn.userUuid)
        if (vaultTokens.hasAnyToken()) {
            return decoded.copy(
                session = signedIn.copy(
                    accessToken = vaultTokens.accessToken ?: signedIn.accessToken,
                    refreshToken = vaultTokens.refreshToken ?: signedIn.refreshToken,
                    expiresAtEpochSec = vaultTokens.expiresAtEpochSec ?: signedIn.expiresAtEpochSec,
                ),
            )
        }
        // Seamless one-time migration of legacy plaintext tokens into Android Keystore vault
        if (!signedIn.accessToken.isNullOrBlank() || !signedIn.refreshToken.isNullOrBlank()) {
            tokenVault.saveTokens(
                signedIn.userUuid,
                AuthTokens(
                    accessToken = signedIn.accessToken,
                    refreshToken = signedIn.refreshToken,
                    expiresAtEpochSec = signedIn.expiresAtEpochSec,
                ),
            )
            saveSnapshot(decoded)
        }
        return decoded
    }

    override fun saveSnapshot(snapshot: WorkspaceSnapshot) {
        val signedIn = snapshot.session as? UserSession.SignedIn
        val redacted = if (signedIn != null) {
            snapshot.copy(
                session = signedIn.copy(
                    accessToken = null,
                    refreshToken = null,
                    expiresAtEpochSec = null,
                ),
            )
        } else {
            snapshot
        }
        ioExecutor.execute {
            if (signedIn != null) {
                tokenVault.saveTokens(
                    signedIn.userUuid,
                    AuthTokens(
                        accessToken = signedIn.accessToken,
                        refreshToken = signedIn.refreshToken,
                        expiresAtEpochSec = signedIn.expiresAtEpochSec,
                    ),
                )
            }
            prefs.edit().putString(KEY_SNAPSHOT, WorkspaceJsonCodec.encode(redacted)).apply()
        }
    }

    override fun clearTokens(userUuid: String) {
        if (userUuid.isBlank()) return
        ioExecutor.execute {
            tokenVault.clearTokens(userUuid)
        }
    }

    override fun clearAll() {
        ioExecutor.execute {
            tokenVault.clearAll()
            prefs.edit().remove(KEY_SNAPSHOT).apply()
        }
    }

    private companion object {
        const val PREFS_NAME = "landsome_local_workspace"
        const val KEY_SNAPSHOT = "snapshot_v3_per_account"
    }
}

internal object WorkspaceJsonCodec {
    fun encode(snapshot: WorkspaceSnapshot): String {
        val root = JSONObject()
        root.put("hasCompletedOnboarding", snapshot.hasCompletedOnboarding)
        root.put("themePreference", snapshot.themePreference.name)
        root.put("session", encodeSession(snapshot.session))
        val accountsObj = JSONObject()
        snapshot.accounts.forEach { (uid, data) ->
            accountsObj.put(uid, encodeAccount(data))
        }
        root.put("accounts", accountsObj)
        return root.toString()
    }

    fun decode(raw: String): WorkspaceSnapshot {
        val root = JSONObject(raw)
        val hasCompletedOnboarding = root.optBoolean("hasCompletedOnboarding", false)
        val themePreference = root.optString("themePreference").takeIf(String::isNotBlank)?.let {
            runCatching { ThemePreference.valueOf(it) }.getOrNull()
        } ?: ThemePreference.SYSTEM
        val session = decodeSession(root.optJSONObject("session"))
        val accountsObj = root.optJSONObject("accounts")
        val accounts = LinkedHashMap<String, AccountWorkspaceData>()
        if (accountsObj != null) {
            val keys = accountsObj.keys()
            while (keys.hasNext()) {
                val uid = keys.next()
                val obj = accountsObj.optJSONObject(uid)
                if (obj != null) {
                    accounts[uid] = decodeAccount(obj)
                }
            }
        }
        return WorkspaceSnapshot(
            hasCompletedOnboarding = hasCompletedOnboarding,
            themePreference = themePreference,
            session = session,
            accounts = accounts,
        )
    }

    private fun encodeAccount(data: AccountWorkspaceData): JSONObject {
        val obj = JSONObject()
        if (data.activeMode != null) {
            obj.put("activeMode", data.activeMode.name)
        }
        obj.put("defaultSellerContact", encodeContact(data.defaultSellerContact))
        obj.put("favoriteListingIds", JSONArray(data.favoriteListingIds.toList()))
        obj.put("subscribedBarangayIds", JSONArray(data.subscribedBarangayIds.toList()))
        obj.put(
            "sellerListings",
            JSONArray().apply { data.sellerListings.forEach { put(encodeListing(it)) } },
        )
        obj.put(
            "reports",
            JSONArray().apply { data.reports.forEach { put(encodeReport(it)) } },
        )
        obj.put(
            "notifications",
            JSONArray().apply { data.notifications.forEach { put(encodeNotification(it)) } },
        )
        obj.put("seenVerificationFingerprints", JSONArray(data.seenVerificationFingerprints.toList()))
        return obj
    }

    private fun decodeAccount(obj: JSONObject): AccountWorkspaceData {
        val activeMode = obj.optString("activeMode").takeIf(String::isNotBlank)?.let {
            runCatching { AppMode.valueOf(it) }.getOrNull()
        }
        return AccountWorkspaceData(
            activeMode = activeMode,
            defaultSellerContact = decodeContact(obj.optJSONObject("defaultSellerContact")),
            favoriteListingIds = obj.optJSONArray("favoriteListingIds").toStringSet(),
            subscribedBarangayIds = obj.optJSONArray("subscribedBarangayIds").toStringSet(),
            sellerListings = obj.optJSONArray("sellerListings").mapObjects(::decodeListing),
            reports = obj.optJSONArray("reports").mapObjects(::decodeReport),
            notifications = obj.optJSONArray("notifications").mapObjects(::decodeNotification),
            seenVerificationFingerprints = obj.optJSONArray("seenVerificationFingerprints").toStringSet(),
        )
    }

    private fun encodeSession(session: UserSession): JSONObject = when (session) {
        UserSession.SignedOut -> JSONObject().put("type", "signed_out")
        UserSession.Guest -> JSONObject().put("type", "guest")
        is UserSession.SignedIn -> JSONObject()
            .put("type", "signed_in")
            .put("userUuid", session.userUuid)
            .put("displayName", session.displayName)
            .put("username", session.username)
            .put("authProvider", session.authProvider.name)
            .put("avatarUrl", session.avatarUrl ?: JSONObject.NULL)
            .put("accessToken", session.accessToken ?: JSONObject.NULL)
            .put("refreshToken", session.refreshToken ?: JSONObject.NULL)
            .put("expiresAtEpochSec", session.expiresAtEpochSec ?: JSONObject.NULL)
    }

    private fun decodeSession(obj: JSONObject?): UserSession {
        if (obj == null) return UserSession.SignedOut
        return when (obj.optString("type")) {
            "guest" -> UserSession.Guest
            "signed_in" -> {
                val userUuid = obj.optString("userUuid").ifBlank { UUID.randomUUID().toString() }
                val displayName = obj.optString("displayName").ifBlank { "Baybay Member" }
                val username = obj.optString("username").ifBlank { "member" }
                val provider = runCatching {
                    AuthProvider.valueOf(obj.optString("authProvider"))
                }.getOrDefault(AuthProvider.SUPABASE_EMAIL)
                val avatarUrl = obj.optNullableString("avatarUrl")
                val accessToken = obj.optNullableString("accessToken")
                val refreshToken = obj.optNullableString("refreshToken")
                val expiresAt = if (obj.has("expiresAtEpochSec") && !obj.isNull("expiresAtEpochSec")) {
                    obj.optLong("expiresAtEpochSec", 0L).takeIf { it > 0L }
                } else {
                    null
                }
                UserSession.SignedIn(
                    userUuid = userUuid,
                    displayName = displayName,
                    username = username,
                    authProvider = provider,
                    avatarUrl = avatarUrl,
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    expiresAtEpochSec = expiresAt,
                )
            }
            else -> UserSession.SignedOut
        }
    }

    private fun encodeContact(contact: SellerContactInfo): JSONObject = JSONObject()
        .put("phoneNumber", contact.phoneNumber)
        .put("facebookOrMessenger", contact.facebookOrMessenger)

    private fun decodeContact(obj: JSONObject?): SellerContactInfo {
        if (obj == null) return SellerContactInfo()
        return SellerContactInfo(
            phoneNumber = obj.optString("phoneNumber"),
            facebookOrMessenger = obj.optString("facebookOrMessenger"),
        )
    }

    private fun encodeListing(item: SellerListingDraft): JSONObject = JSONObject()
        .put("id", item.id)
        .put("ownerUuid", item.ownerUuid)
        .put("ownerDisplayName", item.ownerDisplayName)
        .put("title", item.title)
        .put("transactionType", item.transactionType)
        .put("price", item.price)
        .put("pricePeriod", item.pricePeriod)
        .put("areaValue", item.areaValue)
        .put("areaUnit", item.areaUnit)
        .put("barangayId", item.barangayId ?: JSONObject.NULL)
        .put("landTypeId", item.landTypeId ?: JSONObject.NULL)
        .put("status", item.status)
        .put("verificationStatus", item.verificationStatus)
        .put("description", item.description)
        .put("roadAccess", item.roadAccess)
        .put("waterSource", item.waterSource)
        .put("hasElectricity", item.hasElectricity)
        .put("terrain", item.terrain)
        .put("cropsOrTrees", item.cropsOrTrees)
        .put("mapLink", item.mapLink)
        .put("documentStatus", item.documentStatus)
        .put(
            "documents",
            JSONArray().apply {
                item.effectiveDocuments().forEach { put(encodeDocument(it)) }
            },
        )
        .put("localDocumentPath", item.localDocumentPath ?: JSONObject.NULL)
        .put("documentFileName", item.documentFileName ?: JSONObject.NULL)
        .put("cloudDocumentPath", item.cloudDocumentPath ?: JSONObject.NULL)
        .put("moderatorNote", item.moderatorNote ?: JSONObject.NULL)
        .put("localPhotoPaths", JSONArray(item.localPhotoPaths))
        .put("contact", encodeContact(item.contact))
        .put("exactLatitude", item.exactLatitude ?: JSONObject.NULL)
        .put("exactLongitude", item.exactLongitude ?: JSONObject.NULL)
        .put("anonymousInterestCount", item.anonymousInterestCount)
        .put("updatedAt", item.updatedAt)

    private fun encodeDocument(doc: VerificationDocumentAttachment): JSONObject = JSONObject()
        .put("id", doc.id)
        .put("documentType", doc.documentType)
        .put("fileName", doc.fileName)
        .put("localPath", doc.localPath ?: JSONObject.NULL)
        .put("cloudStoragePath", doc.cloudStoragePath ?: JSONObject.NULL)

    private fun decodeDocument(obj: JSONObject): VerificationDocumentAttachment = VerificationDocumentAttachment(
        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
        documentType = obj.optString("documentType").ifBlank { "Supporting Document" },
        fileName = obj.optString("fileName").ifBlank { "document" },
        localPath = obj.optNullableString("localPath"),
        cloudStoragePath = obj.optNullableString("cloudStoragePath"),
    )

    private fun decodeListing(obj: JSONObject): SellerListingDraft {
        val legacyLocalDoc = obj.optNullableString("localDocumentPath")
        val legacyFileName = obj.optNullableString("documentFileName")
        val legacyCloudDoc = obj.optNullableString("cloudDocumentPath")
        val docStatus = obj.optString("documentStatus").ifBlank { "Not submitted" }
        val parsedDocs = obj.optJSONArray("documents").mapObjects(::decodeDocument)
        val documents = if (parsedDocs.isNotEmpty() || obj.has("documents")) {
            parsedDocs
        } else if (legacyLocalDoc != null || legacyCloudDoc != null) {
            listOf(
                VerificationDocumentAttachment(
                    id = legacyCloudDoc ?: legacyLocalDoc ?: UUID.randomUUID().toString(),
                    documentType = docStatus.takeIf { !it.equals("Not submitted", ignoreCase = true) }
                        ?: "Supporting Document",
                    fileName = legacyFileName
                        ?: legacyCloudDoc?.substringAfterLast('/')
                        ?: legacyLocalDoc?.substringAfterLast('/')
                        ?: "document",
                    localPath = legacyLocalDoc,
                    cloudStoragePath = legacyCloudDoc,
                ),
            )
        } else {
            emptyList()
        }
        return SellerListingDraft(
            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
            ownerUuid = obj.optString("ownerUuid"),
            ownerDisplayName = obj.optString("ownerDisplayName").ifBlank { "Baybay Landowner" },
            title = obj.optString("title"),
            transactionType = obj.optString("transactionType").ifBlank { "sale" },
            price = obj.optString("price"),
            pricePeriod = obj.optString("pricePeriod").ifBlank { "once" },
            areaValue = obj.optString("areaValue"),
            areaUnit = obj.optString("areaUnit").ifBlank { "hectare" },
            barangayId = obj.optNullableString("barangayId"),
            landTypeId = obj.optNullableString("landTypeId"),
            status = obj.optString("status").ifBlank { "draft" },
            verificationStatus = obj.optString("verificationStatus").ifBlank { "unverified" },
            description = obj.optString("description"),
            roadAccess = obj.optString("roadAccess"),
            waterSource = obj.optString("waterSource"),
            hasElectricity = obj.optBoolean("hasElectricity", false),
            terrain = obj.optString("terrain"),
            cropsOrTrees = obj.optString("cropsOrTrees"),
            mapLink = obj.optString("mapLink"),
            documentStatus = docStatus,
            documents = documents,
            localDocumentPath = legacyLocalDoc,
            documentFileName = legacyFileName,
            cloudDocumentPath = legacyCloudDoc,
            moderatorNote = obj.optNullableString("moderatorNote"),
            localPhotoPaths = obj.optJSONArray("localPhotoPaths").toStringList(),
            contact = decodeContact(obj.optJSONObject("contact")),
            exactLatitude = obj.optNullableDouble("exactLatitude"),
            exactLongitude = obj.optNullableDouble("exactLongitude"),
            anonymousInterestCount = obj.optInt("anonymousInterestCount", 0),
            updatedAt = obj.optString("updatedAt").ifBlank { Instant.now().toString() },
        )
    }

    private fun encodeReport(item: ListingReportRecord): JSONObject = JSONObject()
        .put("id", item.id)
        .put("listingId", item.listingId)
        .put("listingTitle", item.listingTitle)
        .put("reason", item.reason)
        .put("description", item.description)
        .put("createdAt", item.createdAt)

    private fun decodeReport(obj: JSONObject): ListingReportRecord = ListingReportRecord(
        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
        listingId = obj.optString("listingId"),
        listingTitle = obj.optString("listingTitle"),
        reason = obj.optString("reason"),
        description = obj.optString("description"),
        createdAt = obj.optString("createdAt").ifBlank { Instant.now().toString() },
    )

    private fun encodeNotification(item: WorkspaceNotification): JSONObject = JSONObject()
        .put("id", item.id)
        .put("title", item.title)
        .put("summary", item.summary)
        .put("category", item.category)
        .put("createdAt", item.createdAt)
        .put("isRead", item.isRead)
        .put("listingId", item.listingId ?: JSONObject.NULL)
        .put("barangayId", item.barangayId ?: JSONObject.NULL)
        .put("openDraftEditor", item.openDraftEditor)

    private fun decodeNotification(obj: JSONObject): WorkspaceNotification = WorkspaceNotification(
        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
        title = obj.optString("title"),
        summary = obj.optString("summary"),
        category = obj.optString("category").ifBlank { "alert" },
        createdAt = obj.optString("createdAt").ifBlank { Instant.now().toString() },
        isRead = obj.optBoolean("isRead", false),
        listingId = obj.optNullableString("listingId"),
        barangayId = obj.optNullableString("barangayId"),
        openDraftEditor = obj.optBoolean("openDraftEditor", false),
    )

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf(String::isNotBlank)

    private fun JSONObject.optNullableDouble(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val value = optDouble(key, Double.NaN)
        return if (value.isNaN()) null else value
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }
    }

    private fun JSONArray?.toStringSet(): Set<String> = toStringList().toSet()

    private fun <T> JSONArray?.mapObjects(transform: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        return (0 until length()).map { transform(getJSONObject(it)) }
    }
}
