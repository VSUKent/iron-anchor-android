package com.ironanchor.landsome.data

import com.ironanchor.landsome.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.UUID

data class CloudPrivateDetails(
    val description: String? = null,
    val roadAccess: String? = null,
    val waterSource: String? = null,
    val hasElectricity: Boolean? = null,
    val terrain: String? = null,
    val cropsOrTrees: String? = null,
    val mapLink: String? = null,
    val sellerDisplayName: String? = null,
    val sellerPhone: String? = null,
    val sellerMessenger: String? = null,
)

data class CloudUserActivity(
    val favoriteListingIds: Set<String> = emptySet(),
    val subscribedBarangayIds: Set<String> = emptySet(),
)

sealed class CloudListingSyncResult {
    data class Success(val syncedDraft: SellerListingDraft) : CloudListingSyncResult()
    data class Failure(val message: String, val isAuthError: Boolean = false) : CloudListingSyncResult()
}

sealed class CloudMutationResult {
    data object Success : CloudMutationResult()
    data class Failure(val message: String, val isAuthError: Boolean = false) : CloudMutationResult()
}

interface CloudListingsGateway {
    suspend fun fetchPublicPhotosByListingIds(listingIds: List<String>): Map<String, List<String>>
    suspend fun fetchListingPrivateDetails(listingId: String, accessToken: String): CloudPrivateDetails?
    suspend fun fetchMyListings(
        ownerUuid: String,
        fallbackDisplayName: String,
        accessToken: String,
    ): List<SellerListingDraft>?

    suspend fun upsertListing(
        draft: SellerListingDraft,
        publish: Boolean,
        accessToken: String,
    ): CloudListingSyncResult

    suspend fun setListingStatus(
        listingId: String,
        ownerUuid: String,
        status: String,
        accessToken: String,
    ): CloudMutationResult

    suspend fun archiveListing(
        listingId: String,
        ownerUuid: String,
        accessToken: String,
    ): CloudMutationResult

    suspend fun fetchUserActivity(
        userUuid: String,
        accessToken: String,
    ): CloudUserActivity? = null

    suspend fun setFavorite(
        userUuid: String,
        listingId: String,
        isFavorite: Boolean,
        accessToken: String,
    ): CloudMutationResult = CloudMutationResult.Success

    suspend fun setBarangayAlert(
        userUuid: String,
        barangayId: String,
        isEnabled: Boolean,
        accessToken: String,
    ): CloudMutationResult = CloudMutationResult.Success

    suspend fun submitListingReport(
        reporterUuid: String,
        listingId: String,
        reason: String,
        description: String,
        accessToken: String,
    ): CloudMutationResult = CloudMutationResult.Success

    suspend fun deleteAccount(accessToken: String): CloudMutationResult =
        CloudMutationResult.Success
}

internal object CloudListingsGatewayProvider {
    @Volatile
    var instrumentationOverride: CloudListingsGateway? = null

    fun create(): CloudListingsGateway =
        instrumentationOverride ?: SupabaseListingsSyncService(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
        )
}

class NoOpCloudListingsGateway : CloudListingsGateway {
    override suspend fun fetchPublicPhotosByListingIds(listingIds: List<String>): Map<String, List<String>> =
        emptyMap()

    override suspend fun fetchListingPrivateDetails(listingId: String, accessToken: String): CloudPrivateDetails? =
        null

    override suspend fun fetchMyListings(
        ownerUuid: String,
        fallbackDisplayName: String,
        accessToken: String,
    ): List<SellerListingDraft>? = null

    override suspend fun upsertListing(
        draft: SellerListingDraft,
        publish: Boolean,
        accessToken: String,
    ): CloudListingSyncResult = CloudListingSyncResult.Success(draft)

    override suspend fun setListingStatus(
        listingId: String,
        ownerUuid: String,
        status: String,
        accessToken: String,
    ): CloudMutationResult = CloudMutationResult.Success

    override suspend fun archiveListing(
        listingId: String,
        ownerUuid: String,
        accessToken: String,
    ): CloudMutationResult = CloudMutationResult.Success
}

class SupabaseListingsSyncService internal constructor(
    private val supabaseUrl: String,
    private val publishableKey: String,
    private val connectionFactory: (URL) -> HttpURLConnection = { url ->
        url.openConnection() as HttpURLConnection
    },
    private val fileBytesReader: (String) -> ByteArray? = { path ->
        val file = File(path)
        if (file.exists() && file.isFile) runCatching { file.readBytes() }.getOrNull() else null
    },
) : CloudListingsGateway {

    private val cleanBaseUrl: String get() = supabaseUrl.trim().trimEnd('/')
    private val cleanKey: String get() = publishableKey.trim()

    internal fun publicPhotoUrl(storagePath: String): String =
        "$cleanBaseUrl/storage/v1/object/public/$LISTING_PHOTOS_BUCKET/${storagePath.trimStart('/')}"

    internal fun extractStoragePathFromPublicUrl(pathOrUrl: String): String? {
        val prefix = "$cleanBaseUrl/storage/v1/object/public/$LISTING_PHOTOS_BUCKET/"
        return if (pathOrUrl.startsWith(prefix)) {
            pathOrUrl.removePrefix(prefix).trimStart('/').takeIf(String::isNotBlank)
        } else {
            null
        }
    }

    override suspend fun fetchPublicPhotosByListingIds(listingIds: List<String>): Map<String, List<String>> =
        withContext(Dispatchers.IO) {
            if (!isConfigured()) return@withContext emptyMap()
            val validIds = listingIds.map(String::trim).filter(::isUuid).distinct()
            if (validIds.isEmpty()) return@withContext emptyMap()
            val idFilter = validIds.joinToString(",")
            val path = "rest/v1/public_listing_photos?select=listing_uuid,storage_path,display_order" +
                "&listing_uuid=in.($idFilter)&order=display_order.asc"
            val result = requestJson("GET", path, accessToken = null)
            if (result !is RawResult.Ok) return@withContext emptyMap()
            val arr = runCatching { JSONArray(result.body) }.getOrNull() ?: return@withContext emptyMap()
            val grouped = LinkedHashMap<String, MutableList<String>>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val lid = obj.optString("listing_uuid")
                val storagePath = obj.optString("storage_path")
                if (lid.isNotBlank() && storagePath.isNotBlank()) {
                    grouped.getOrPut(lid) { mutableListOf() }.add(publicPhotoUrl(storagePath))
                }
            }
            grouped
        }

    override suspend fun fetchListingPrivateDetails(
        listingId: String,
        accessToken: String,
    ): CloudPrivateDetails? = withContext(Dispatchers.IO) {
        if (!isConfigured() || !isUuid(listingId) || accessToken.isBlank()) return@withContext null
        val path = "rest/v1/listing_private_details" +
            "?select=description,road_access,water_source,has_electricity,terrain,crops_or_trees,map_link," +
            "seller_display_name,seller_phone,seller_messenger" +
            "&listing_uuid=eq.$listingId&archived_at=is.null&limit=1"
        val result = requestJson("GET", path, accessToken = accessToken)
        if (result !is RawResult.Ok) return@withContext null
        val arr = runCatching { JSONArray(result.body) }.getOrNull() ?: return@withContext null
        val obj = arr.optJSONObject(0) ?: return@withContext null
        CloudPrivateDetails(
            description = obj.optNullableString("description"),
            roadAccess = obj.optNullableString("road_access"),
            waterSource = obj.optNullableString("water_source"),
            hasElectricity = if (obj.has("has_electricity") && !obj.isNull("has_electricity")) {
                obj.optBoolean("has_electricity")
            } else {
                null
            },
            terrain = obj.optNullableString("terrain"),
            cropsOrTrees = obj.optNullableString("crops_or_trees"),
            mapLink = obj.optNullableString("map_link"),
            sellerDisplayName = obj.optNullableString("seller_display_name"),
            sellerPhone = obj.optNullableString("seller_phone"),
            sellerMessenger = obj.optNullableString("seller_messenger"),
        )
    }

    override suspend fun fetchMyListings(
        ownerUuid: String,
        fallbackDisplayName: String,
        accessToken: String,
    ): List<SellerListingDraft>? = withContext(Dispatchers.IO) {
        if (!isConfigured() || !isUuid(ownerUuid) || accessToken.isBlank()) return@withContext null
        val listingsPath = "rest/v1/listings" +
            "?select=listing_uuid,owner_uuid,barangay_uuid,land_type_uuid,title,transaction_type," +
            "price,price_period,area_value,area_unit,public_latitude,public_longitude,status,updated_at" +
            "&owner_uuid=eq.$ownerUuid&archived_at=is.null&order=updated_at.desc"
        val res = requestJson("GET", listingsPath, accessToken = accessToken)
        if (res !is RawResult.Ok) return@withContext null
        val listingArr = runCatching { JSONArray(res.body) }.getOrNull() ?: return@withContext null
        if (listingArr.length() == 0) return@withContext emptyList()

        val ids = (0 until listingArr.length())
            .mapNotNull { listingArr.optJSONObject(it)?.optString("listing_uuid")?.takeIf(::isUuid) }
        val idFilter = ids.joinToString(",")

        val locationsById = fetchKeyedMap(
            path = "rest/v1/listing_locations?select=listing_uuid,exact_latitude,exact_longitude" +
                "&listing_uuid=in.($idFilter)&archived_at=is.null",
            accessToken = accessToken,
        )
        val detailsById = fetchKeyedMap(
            path = "rest/v1/listing_private_details?select=listing_uuid,description,road_access,water_source," +
                "has_electricity,terrain,crops_or_trees,map_link,seller_display_name,seller_phone,seller_messenger" +
                "&listing_uuid=in.($idFilter)&archived_at=is.null",
            accessToken = accessToken,
        )
        val verificationsById = fetchKeyedMap(
            path = "rest/v1/listing_verifications?select=listing_uuid,status,moderator_note" +
                "&listing_uuid=in.($idFilter)&archived_at=is.null",
            accessToken = accessToken,
        )
        val documentsById = LinkedHashMap<String, MutableList<VerificationDocumentAttachment>>()
        val docsRes = requestJson(
            "GET",
            "rest/v1/listing_documents?select=listing_document_uuid,listing_uuid,document_type,storage_path,created_at" +
                "&listing_uuid=in.($idFilter)&archived_at=is.null&order=created_at.asc",
            accessToken = accessToken,
        )
        if (docsRes is RawResult.Ok) {
            runCatching { JSONArray(docsRes.body) }.getOrNull()?.let { dArr ->
                for (i in 0 until dArr.length()) {
                    val obj = dArr.optJSONObject(i) ?: continue
                    val lid = obj.optString("listing_uuid")
                    val docUuid = obj.optString("listing_document_uuid").ifBlank { UUID.randomUUID().toString() }
                    val sp = obj.optString("storage_path")
                    val dtype = obj.optNullableString("document_type") ?: "Supporting Document"
                    if (lid.isNotBlank() && sp.isNotBlank()) {
                        documentsById.getOrPut(lid) { mutableListOf() }.add(
                            VerificationDocumentAttachment(
                                id = docUuid,
                                documentType = dtype,
                                fileName = sp.substringAfterLast('/'),
                                localPath = null,
                                cloudStoragePath = sp,
                            ),
                        )
                    }
                }
            }
        }
        val photosById = LinkedHashMap<String, MutableList<String>>()
        val photosRes = requestJson(
            "GET",
            "rest/v1/listing_photos?select=listing_uuid,storage_path,display_order" +
                "&listing_uuid=in.($idFilter)&archived_at=is.null&order=display_order.asc",
            accessToken = accessToken,
        )
        if (photosRes is RawResult.Ok) {
            runCatching { JSONArray(photosRes.body) }.getOrNull()?.let { pArr ->
                for (i in 0 until pArr.length()) {
                    val obj = pArr.optJSONObject(i) ?: continue
                    val lid = obj.optString("listing_uuid")
                    val sp = obj.optString("storage_path")
                    if (lid.isNotBlank() && sp.isNotBlank()) {
                        photosById.getOrPut(lid) { mutableListOf() }.add(publicPhotoUrl(sp))
                    }
                }
            }
        }

        val drafts = mutableListOf<SellerListingDraft>()
        for (i in 0 until listingArr.length()) {
            val row = listingArr.optJSONObject(i) ?: continue
            val lid = row.optString("listing_uuid")
            if (lid.isBlank()) continue
            val loc = locationsById[lid]
            val det = detailsById[lid]
            val ver = verificationsById[lid]
            val docs = documentsById[lid].orEmpty()
            val latestDoc = docs.lastOrNull()
            val exactLat = loc?.optNullableDouble("exact_latitude") ?: row.optNullableDouble("public_latitude")
            val exactLon = loc?.optNullableDouble("exact_longitude") ?: row.optNullableDouble("public_longitude")
            val cloudDocPath = latestDoc?.cloudStoragePath
            val docStatus = latestDoc?.documentType ?: "Not submitted"
            drafts += SellerListingDraft(
                id = lid,
                ownerUuid = row.optString("owner_uuid").ifBlank { ownerUuid },
                ownerDisplayName = det?.optNullableString("seller_display_name") ?: fallbackDisplayName,
                title = row.optNullableString("title").orEmpty(),
                transactionType = row.optNullableString("transaction_type") ?: "sale",
                price = row.optNumericString("price"),
                pricePeriod = row.optNullableString("price_period") ?: "once",
                areaValue = row.optNumericString("area_value"),
                areaUnit = row.optNullableString("area_unit") ?: "hectare",
                barangayId = row.optNullableString("barangay_uuid"),
                landTypeId = row.optNullableString("land_type_uuid"),
                status = row.optNullableString("status") ?: "draft",
                verificationStatus = ver?.optNullableString("status") ?: "unverified",
                description = det?.optNullableString("description").orEmpty(),
                roadAccess = det?.optNullableString("road_access").orEmpty(),
                waterSource = det?.optNullableString("water_source").orEmpty(),
                hasElectricity = det?.optBoolean("has_electricity", false) ?: false,
                terrain = det?.optNullableString("terrain").orEmpty(),
                cropsOrTrees = det?.optNullableString("crops_or_trees").orEmpty(),
                mapLink = det?.optNullableString("map_link").orEmpty(),
                documentStatus = docStatus,
                documents = docs,
                documentFileName = latestDoc?.fileName,
                cloudDocumentPath = cloudDocPath,
                moderatorNote = ver?.optNullableString("moderator_note"),
                localPhotoPaths = photosById[lid].orEmpty(),
                contact = SellerContactInfo(
                    phoneNumber = det?.optNullableString("seller_phone").orEmpty(),
                    facebookOrMessenger = det?.optNullableString("seller_messenger").orEmpty(),
                ),
                exactLatitude = exactLat,
                exactLongitude = exactLon,
                updatedAt = row.optNullableString("updated_at") ?: Instant.now().toString(),
            )
        }
        drafts
    }

    override suspend fun upsertListing(
        draft: SellerListingDraft,
        publish: Boolean,
        accessToken: String,
    ): CloudListingSyncResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext CloudListingSyncResult.Failure("Cloud sync is not configured.")
        }
        if (accessToken.isBlank()) {
            return@withContext CloudListingSyncResult.Failure(
                "Your sign-in session is missing cloud credentials. Please sign out and sign in again.",
                isAuthError = true,
            )
        }
        val listingId = if (isUuid(draft.id)) draft.id else UUID.randomUUID().toString()
        val ownerUuid = draft.ownerUuid.trim()
        if (!isUuid(ownerUuid)) {
            return@withContext CloudListingSyncResult.Failure(
                "Your account is not linked to a cloud user ID. Sign out and sign in again.",
                isAuthError = true,
            )
        }
        val barangayUuid = draft.barangayId?.trim()?.takeIf(::isUuid)
        if (draft.barangayId != null && barangayUuid == null) {
            return@withContext CloudListingSyncResult.Failure(
                "Please wait for the live Baybay barangay list to load, then re-select the barangay.",
            )
        }
        val landTypeUuid = draft.landTypeId?.trim()?.takeIf(::isUuid)
        if (draft.landTypeId != null && landTypeUuid == null) {
            return@withContext CloudListingSyncResult.Failure(
                "Please select a valid land type before saving.",
            )
        }

        val nowIso = Instant.now().toString()
        val priceNum = draft.price.trim().toDoubleOrNull()
        val areaNum = draft.areaValue.trim().toDoubleOrNull()
        val publicLat = draft.publicLatitude
        val publicLon = draft.publicLongitude

        // 1. Check whether the listing already exists on Supabase; update or insert as 'draft' first
        //    so PostgreSQL's assert_listing_publishable trigger succeeds before photos are uploaded.
        val corePatchPayload = JSONObject().apply {
            put("barangay_uuid", barangayUuid ?: JSONObject.NULL)
            put("land_type_uuid", landTypeUuid ?: JSONObject.NULL)
            put("title", draft.title.trim().ifBlank { null } ?: JSONObject.NULL)
            put("transaction_type", draft.transactionType)
            put("price", priceNum ?: JSONObject.NULL)
            put("price_period", if (draft.transactionType == "sale") "once" else draft.pricePeriod)
            put("area_value", areaNum ?: JSONObject.NULL)
            put("area_unit", draft.areaUnit)
            put("public_latitude", publicLat ?: JSONObject.NULL)
            put("public_longitude", publicLon ?: JSONObject.NULL)
            if (!publish) {
                put("status", "draft")
            }
            put("updated_at", nowIso)
        }

        val patchExisting = requestJson(
            method = "PATCH",
            path = "rest/v1/listings?listing_uuid=eq.$listingId&owner_uuid=eq.$ownerUuid&archived_at=is.null",
            accessToken = accessToken,
            body = corePatchPayload.toString(),
            prefer = "return=representation",
        )
        if (patchExisting is RawResult.Err) {
            return@withContext CloudListingSyncResult.Failure(patchExisting.message, patchExisting.isAuthError)
        }
        val existingRows = runCatching { JSONArray((patchExisting as RawResult.Ok).body) }.getOrNull()
        val rowAlreadyExisted = existingRows != null && existingRows.length() > 0
        if (!rowAlreadyExisted) {
            val insertPayload = JSONObject(corePatchPayload.toString()).apply {
                put("listing_uuid", listingId)
                put("owner_uuid", ownerUuid)
                put("status", "draft")
            }
            val insertRes = requestJson(
                method = "POST",
                path = "rest/v1/listings",
                accessToken = accessToken,
                body = insertPayload.toString(),
                prefer = "return=representation",
            )
            if (insertRes is RawResult.Err) {
                return@withContext CloudListingSyncResult.Failure(insertRes.message, insertRes.isAuthError)
            }
        }

        // 2. Upsert exact map location (PATCH-before-POST for partial unique index on archived_at IS NULL)
        if (draft.exactLatitude != null && draft.exactLongitude != null) {
            val locPayload = JSONObject()
                .put("exact_latitude", draft.exactLatitude)
                .put("exact_longitude", draft.exactLongitude)
                .put("updated_at", nowIso)
            val locErr = patchOrInsertChild(
                table = "listing_locations",
                listingId = listingId,
                patchPayload = locPayload,
                insertPayload = JSONObject(locPayload.toString())
                    .put("listing_location_uuid", UUID.randomUUID().toString())
                    .put("listing_uuid", listingId),
                accessToken = accessToken,
            )
            if (locErr != null) {
                return@withContext CloudListingSyncResult.Failure(locErr.message, locErr.isAuthError)
            }
        }

        // 3. Upsert private details + seller contact (gated by authenticated-only RLS)
        val detailsPayload = JSONObject()
            .put("description", draft.description.trim().ifBlank { null } ?: JSONObject.NULL)
            .put("road_access", draft.roadAccess.trim().ifBlank { null } ?: JSONObject.NULL)
            .put("water_source", draft.waterSource.trim().ifBlank { null } ?: JSONObject.NULL)
            .put("has_electricity", draft.hasElectricity)
            .put("terrain", draft.terrain.trim().ifBlank { null } ?: JSONObject.NULL)
            .put("crops_or_trees", draft.cropsOrTrees.trim().ifBlank { null } ?: JSONObject.NULL)
            .put("map_link", draft.mapLink.trim().ifBlank { null } ?: JSONObject.NULL)
            .put("seller_display_name", draft.ownerDisplayName.trim().ifBlank { null } ?: JSONObject.NULL)
            .put("seller_phone", draft.contact.phoneNumber.trim().ifBlank { null } ?: JSONObject.NULL)
            .put("seller_messenger", draft.contact.facebookOrMessenger.trim().ifBlank { null } ?: JSONObject.NULL)
            .put("updated_at", nowIso)
        val detailsErr = patchOrInsertChild(
            table = "listing_private_details",
            listingId = listingId,
            patchPayload = detailsPayload,
            insertPayload = JSONObject(detailsPayload.toString())
                .put("listing_private_details_uuid", UUID.randomUUID().toString())
                .put("listing_uuid", listingId),
            accessToken = accessToken,
        )
        if (detailsErr != null) {
            return@withContext CloudListingSyncResult.Failure(detailsErr.message, detailsErr.isAuthError)
        }

        // 4. Upload new local photos to Supabase Storage & sync listing_photos rows
        val existingPhotosRes = requestJson(
            method = "GET",
            path = "rest/v1/listing_photos?select=listing_photo_uuid,storage_path,display_order" +
                "&listing_uuid=eq.$listingId&archived_at=is.null&order=display_order.asc",
            accessToken = accessToken,
        )
        val existingPhotoRows = mutableListOf<Triple<String, String, Int>>()
        if (existingPhotosRes is RawResult.Ok) {
            runCatching { JSONArray(existingPhotosRes.body) }.getOrNull()?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val pid = obj.optString("listing_photo_uuid")
                    val sp = obj.optString("storage_path")
                    val order = obj.optInt("display_order", i)
                    if (pid.isNotBlank() && sp.isNotBlank()) {
                        existingPhotoRows += Triple(pid, sp, order)
                    }
                }
            }
        }
        var nextDisplayOrder = (existingPhotoRows.maxOfOrNull { it.third } ?: -1) + 1
        val keptStoragePaths = mutableSetOf<String>()
        val finalPhotoUrls = mutableListOf<String>()
        val newPhotoRowsToInsert = JSONArray()

        for (photoPath in draft.localPhotoPaths) {
            val existingStoragePath = extractStoragePathFromPublicUrl(photoPath)
            if (existingStoragePath != null) {
                keptStoragePaths += existingStoragePath
                finalPhotoUrls += photoPath
            } else {
                val bytes = fileBytesReader(photoPath)
                if (bytes == null || bytes.isEmpty()) continue
                val photoUuid = UUID.randomUUID().toString()
                val storagePath = "$listingId/$photoUuid.jpg"
                val uploadRes = uploadBinary(
                    path = "storage/v1/object/$LISTING_PHOTOS_BUCKET/$storagePath",
                    bytes = bytes,
                    contentType = "image/jpeg",
                    accessToken = accessToken,
                )
                if (uploadRes is RawResult.Err) {
                    return@withContext CloudListingSyncResult.Failure(
                        "Photo upload failed: ${uploadRes.message}",
                        uploadRes.isAuthError,
                    )
                }
                keptStoragePaths += storagePath
                finalPhotoUrls += publicPhotoUrl(storagePath)
                newPhotoRowsToInsert.put(
                    JSONObject()
                        .put("listing_photo_uuid", photoUuid)
                        .put("listing_uuid", listingId)
                        .put("storage_path", storagePath)
                        .put("display_order", nextDisplayOrder++),
                )
            }
        }

        // Insert newly uploaded photos FIRST so an already-active listing never drops to 0 photos
        if (newPhotoRowsToInsert.length() > 0) {
            val photoInsertRes = requestJson(
                method = "POST",
                path = "rest/v1/listing_photos",
                accessToken = accessToken,
                body = newPhotoRowsToInsert.toString(),
                prefer = "return=minimal",
            )
            if (photoInsertRes is RawResult.Err) {
                return@withContext CloudListingSyncResult.Failure(photoInsertRes.message, photoInsertRes.isAuthError)
            }
        }

        // Archive any photos removed by the seller during edit
        for ((photoUuid, storagePath, _) in existingPhotoRows) {
            if (storagePath !in keptStoragePaths) {
                requestJson(
                    method = "PATCH",
                    path = "rest/v1/listing_photos?listing_photo_uuid=eq.$photoUuid",
                    accessToken = accessToken,
                    body = JSONObject().put("archived_at", nowIso).put("updated_at", nowIso).toString(),
                    prefer = "return=minimal",
                )
            }
        }

        // 5. Flip status to 'active' after photos and details are in place
        if (publish) {
            val activateRes = requestJson(
                method = "PATCH",
                path = "rest/v1/listings?listing_uuid=eq.$listingId&owner_uuid=eq.$ownerUuid&archived_at=is.null",
                accessToken = accessToken,
                body = JSONObject().put("status", "active").put("updated_at", nowIso).toString(),
                prefer = "return=representation",
            )
            if (activateRes is RawResult.Err) {
                return@withContext CloudListingSyncResult.Failure(activateRes.message, activateRes.isAuthError)
            }
        }

        // 6. Sync private supporting verification documents (add/remove multiple) and smart verification status
        val existingDocsRes = requestJson(
            method = "GET",
            path = "rest/v1/listing_documents?select=listing_document_uuid,document_type,storage_path" +
                "&listing_uuid=eq.$listingId&archived_at=is.null",
            accessToken = accessToken,
        )
        val existingDocRows = mutableListOf<Triple<String, String, String>>()
        if (existingDocsRes is RawResult.Ok) {
            runCatching { JSONArray(existingDocsRes.body) }.getOrNull()?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val did = obj.optString("listing_document_uuid")
                    val dtype = obj.optString("document_type").ifBlank { "Supporting Document" }
                    val sp = obj.optString("storage_path")
                    if (did.isNotBlank() && sp.isNotBlank()) {
                        existingDocRows += Triple(did, dtype, sp)
                    }
                }
            }
        }

        val desiredDocs = draft.effectiveDocuments()
        val keptCloudPaths = desiredDocs.mapNotNull { it.cloudStoragePath?.takeIf(String::isNotBlank) }.toSet()
        val syncedDocs = mutableListOf<VerificationDocumentAttachment>()
        var uploadedNewCount = 0
        var archivedRemovedCount = 0

        for (doc in desiredDocs) {
            val cloudPath = doc.cloudStoragePath?.takeIf(String::isNotBlank)
            if (cloudPath != null) {
                syncedDocs += doc.copy(localPath = null)
                continue
            }
            val localPath = doc.localPath?.takeIf(String::isNotBlank) ?: continue
            val docBytes = fileBytesReader(localPath)
            if (docBytes == null || docBytes.isEmpty()) {
                return@withContext CloudListingSyncResult.Failure(
                    "Could not read the attached verification document (${doc.fileName}).",
                )
            }
            val mimeType = LocalDocumentManager.mimeTypeForPath(localPath)
            val ext = when (mimeType) {
                "application/pdf" -> "pdf"
                "image/png" -> "png"
                else -> "jpg"
            }
            val newDocUuid = UUID.randomUUID().toString()
            val docStoragePath = "$listingId/doc_$newDocUuid.$ext"
            val docUploadRes = uploadBinary(
                path = "storage/v1/object/$LISTING_DOCUMENTS_BUCKET/$docStoragePath",
                bytes = docBytes,
                contentType = mimeType,
                accessToken = accessToken,
            )
            if (docUploadRes is RawResult.Err) {
                return@withContext CloudListingSyncResult.Failure(docUploadRes.message, docUploadRes.isAuthError)
            }
            val docTypeLabel = doc.documentType
                .takeIf { it.isNotBlank() && !it.equals("Not submitted", ignoreCase = true) }
                ?: "Supporting Document"
            val docInsertRes = requestJson(
                method = "POST",
                path = "rest/v1/listing_documents",
                accessToken = accessToken,
                body = JSONObject()
                    .put("listing_document_uuid", newDocUuid)
                    .put("listing_uuid", listingId)
                    .put("submitted_by_uuid", ownerUuid)
                    .put("document_type", docTypeLabel)
                    .put("storage_path", docStoragePath)
                    .put("updated_at", nowIso)
                    .toString(),
                prefer = "return=minimal",
            )
            if (docInsertRes is RawResult.Err) {
                return@withContext CloudListingSyncResult.Failure(docInsertRes.message, docInsertRes.isAuthError)
            }
            uploadedNewCount++
            syncedDocs += VerificationDocumentAttachment(
                id = newDocUuid,
                documentType = docTypeLabel,
                fileName = doc.fileName.ifBlank { docStoragePath.substringAfterLast('/') },
                localPath = null,
                cloudStoragePath = docStoragePath,
            )
        }

        // Soft-archive any cloud documents removed by the seller during edit
        for ((docUuid, _, storagePath) in existingDocRows) {
            if (storagePath !in keptCloudPaths) {
                val archiveDocRes = requestJson(
                    method = "PATCH",
                    path = "rest/v1/listing_documents?listing_document_uuid=eq.$docUuid",
                    accessToken = accessToken,
                    body = JSONObject().put("archived_at", nowIso).put("updated_at", nowIso).toString(),
                    prefer = "return=minimal",
                )
                if (archiveDocRes is RawResult.Err) {
                    return@withContext CloudListingSyncResult.Failure(archiveDocRes.message, archiveDocRes.isAuthError)
                }
                archivedRemovedCount++
            }
        }

        val docsChanged = uploadedNewCount > 0 || archivedRemovedCount > 0
        var syncedVerificationStatus = draft.verificationStatus.lowercase().ifBlank { "unverified" }
        var syncedModeratorNote = draft.moderatorNote

        when {
            syncedDocs.isEmpty() && (docsChanged || syncedVerificationStatus in setOf("pending", "rejected", "verified")) -> {
                val unverifiedPatch = JSONObject()
                    .put("status", "unverified")
                    .put("reviewed_by_uuid", JSONObject.NULL)
                    .put("reviewed_at", JSONObject.NULL)
                    .put("moderator_note", JSONObject.NULL)
                    .put("updated_at", nowIso)
                val patchVerRes = requestJson(
                    method = "PATCH",
                    path = "rest/v1/listing_verifications?listing_uuid=eq.$listingId&archived_at=is.null",
                    accessToken = accessToken,
                    body = unverifiedPatch.toString(),
                    prefer = "return=representation",
                )
                if (patchVerRes is RawResult.Err) {
                    return@withContext CloudListingSyncResult.Failure(patchVerRes.message, patchVerRes.isAuthError)
                }
                syncedVerificationStatus = "unverified"
                syncedModeratorNote = null
            }

            syncedDocs.isNotEmpty() && (docsChanged || syncedVerificationStatus in setOf("unverified", "rejected")) -> {
                val pendingPatch = JSONObject()
                    .put("status", "pending")
                    .put("reviewed_by_uuid", JSONObject.NULL)
                    .put("reviewed_at", JSONObject.NULL)
                    .put("moderator_note", JSONObject.NULL)
                    .put("updated_at", nowIso)
                val pendingInsert = JSONObject()
                    .put("listing_verification_uuid", UUID.randomUUID().toString())
                    .put("listing_uuid", listingId)
                    .put("status", "pending")
                    .put("reviewed_by_uuid", JSONObject.NULL)
                    .put("reviewed_at", JSONObject.NULL)
                    .put("moderator_note", JSONObject.NULL)
                    .put("updated_at", nowIso)
                val verErr = patchOrInsertChild(
                    table = "listing_verifications",
                    listingId = listingId,
                    patchPayload = pendingPatch,
                    insertPayload = pendingInsert,
                    accessToken = accessToken,
                )
                if (verErr != null) {
                    return@withContext CloudListingSyncResult.Failure(verErr.message, verErr.isAuthError)
                }
                syncedVerificationStatus = "pending"
                syncedModeratorNote = null
            }
        }

        val latestSyncedDoc = syncedDocs.lastOrNull()
        CloudListingSyncResult.Success(
            syncedDraft = draft.copy(
                id = listingId,
                status = if (publish) "active" else "draft",
                verificationStatus = syncedVerificationStatus,
                moderatorNote = syncedModeratorNote,
                documentStatus = latestSyncedDoc?.documentType ?: "Not submitted",
                documents = syncedDocs,
                localDocumentPath = null,
                documentFileName = latestSyncedDoc?.fileName,
                cloudDocumentPath = latestSyncedDoc?.cloudStoragePath,
                localPhotoPaths = if (finalPhotoUrls.isNotEmpty()) finalPhotoUrls else draft.localPhotoPaths,
                updatedAt = nowIso,
            ),
        )
    }

    override suspend fun setListingStatus(
        listingId: String,
        ownerUuid: String,
        status: String,
        accessToken: String,
    ): CloudMutationResult = withContext(Dispatchers.IO) {
        if (!isConfigured() || !isUuid(listingId) || !isUuid(ownerUuid) || accessToken.isBlank()) {
            return@withContext CloudMutationResult.Failure("Missing cloud session. Please sign in again.", true)
        }
        val nowIso = Instant.now().toString()
        val res = requestJson(
            method = "PATCH",
            path = "rest/v1/listings?listing_uuid=eq.$listingId&owner_uuid=eq.$ownerUuid&archived_at=is.null",
            accessToken = accessToken,
            body = JSONObject().put("status", status).put("updated_at", nowIso).toString(),
            prefer = "return=representation",
        )
        when (res) {
            is RawResult.Ok -> CloudMutationResult.Success
            is RawResult.Err -> CloudMutationResult.Failure(res.message, res.isAuthError)
        }
    }

    override suspend fun archiveListing(
        listingId: String,
        ownerUuid: String,
        accessToken: String,
    ): CloudMutationResult = withContext(Dispatchers.IO) {
        if (!isConfigured() || !isUuid(listingId) || !isUuid(ownerUuid) || accessToken.isBlank()) {
            return@withContext CloudMutationResult.Failure("Missing cloud session. Please sign in again.", true)
        }
        val nowIso = Instant.now().toString()
        val res = requestJson(
            method = "PATCH",
            path = "rest/v1/listings?listing_uuid=eq.$listingId&owner_uuid=eq.$ownerUuid&archived_at=is.null",
            accessToken = accessToken,
            body = JSONObject().put("archived_at", nowIso).put("updated_at", nowIso).toString(),
            prefer = "return=minimal",
        )
        when (res) {
            is RawResult.Ok -> CloudMutationResult.Success
            is RawResult.Err -> CloudMutationResult.Failure(res.message, res.isAuthError)
        }
    }

    override suspend fun fetchUserActivity(
        userUuid: String,
        accessToken: String,
    ): CloudUserActivity? = withContext(Dispatchers.IO) {
        if (!isConfigured() || !isUuid(userUuid) || accessToken.isBlank()) return@withContext null
        val favRes = requestJson(
            method = "GET",
            path = "rest/v1/favorites?select=listing_uuid&user_uuid=eq.$userUuid&archived_at=is.null&limit=200",
            accessToken = accessToken,
        )
        val alertRes = requestJson(
            method = "GET",
            path = "rest/v1/barangay_alerts?select=barangay_uuid,is_enabled&user_uuid=eq.$userUuid&archived_at=is.null&limit=150",
            accessToken = accessToken,
        )
        if (favRes !is RawResult.Ok && alertRes !is RawResult.Ok) return@withContext null
        val favIds = LinkedHashSet<String>()
        if (favRes is RawResult.Ok) {
            runCatching { JSONArray(favRes.body) }.getOrNull()?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.optString("listing_uuid")?.takeIf(String::isNotBlank)?.let(favIds::add)
                }
            }
        }
        val brgyIds = LinkedHashSet<String>()
        if (alertRes is RawResult.Ok) {
            runCatching { JSONArray(alertRes.body) }.getOrNull()?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    if (obj.optBoolean("is_enabled", true)) {
                        obj.optString("barangay_uuid").takeIf(String::isNotBlank)?.let(brgyIds::add)
                    }
                }
            }
        }
        CloudUserActivity(favoriteListingIds = favIds, subscribedBarangayIds = brgyIds)
    }

    override suspend fun setFavorite(
        userUuid: String,
        listingId: String,
        isFavorite: Boolean,
        accessToken: String,
    ): CloudMutationResult = withContext(Dispatchers.IO) {
        if (!isConfigured() || !isUuid(userUuid) || !isUuid(listingId) || accessToken.isBlank()) {
            return@withContext CloudMutationResult.Failure("Missing cloud session.", true)
        }
        val nowIso = Instant.now().toString()
        val res = if (isFavorite) {
            val check = requestJson(
                method = "GET",
                path = "rest/v1/favorites?select=favorite_uuid&user_uuid=eq.$userUuid&listing_uuid=eq.$listingId&archived_at=is.null&limit=1",
                accessToken = accessToken,
            )
            val alreadyExists = (check as? RawResult.Ok)?.let {
                runCatching { JSONArray(it.body).length() > 0 }.getOrDefault(false)
            } ?: false
            if (alreadyExists) {
                RawResult.Ok("")
            } else {
                requestJson(
                    method = "POST",
                    path = "rest/v1/favorites",
                    accessToken = accessToken,
                    body = JSONObject()
                        .put("favorite_uuid", UUID.randomUUID().toString())
                        .put("user_uuid", userUuid)
                        .put("listing_uuid", listingId)
                        .put("updated_at", nowIso)
                        .toString(),
                    prefer = "return=minimal",
                )
            }
        } else {
            requestJson(
                method = "PATCH",
                path = "rest/v1/favorites?user_uuid=eq.$userUuid&listing_uuid=eq.$listingId&archived_at=is.null",
                accessToken = accessToken,
                body = JSONObject().put("archived_at", nowIso).put("updated_at", nowIso).toString(),
                prefer = "return=minimal",
            )
        }
        when (res) {
            is RawResult.Ok -> CloudMutationResult.Success
            is RawResult.Err -> CloudMutationResult.Failure(res.message, res.isAuthError)
        }
    }

    override suspend fun setBarangayAlert(
        userUuid: String,
        barangayId: String,
        isEnabled: Boolean,
        accessToken: String,
    ): CloudMutationResult = withContext(Dispatchers.IO) {
        if (!isConfigured() || !isUuid(userUuid) || !isUuid(barangayId) || accessToken.isBlank()) {
            return@withContext CloudMutationResult.Failure("Missing cloud session.", true)
        }
        val nowIso = Instant.now().toString()
        val res = if (isEnabled) {
            val check = requestJson(
                method = "GET",
                path = "rest/v1/barangay_alerts?select=barangay_alert_uuid&user_uuid=eq.$userUuid&barangay_uuid=eq.$barangayId&archived_at=is.null&limit=1",
                accessToken = accessToken,
            )
            val alreadyExists = (check as? RawResult.Ok)?.let {
                runCatching { JSONArray(it.body).length() > 0 }.getOrDefault(false)
            } ?: false
            if (alreadyExists) {
                requestJson(
                    method = "PATCH",
                    path = "rest/v1/barangay_alerts?user_uuid=eq.$userUuid&barangay_uuid=eq.$barangayId&archived_at=is.null",
                    accessToken = accessToken,
                    body = JSONObject().put("is_enabled", true).put("updated_at", nowIso).toString(),
                    prefer = "return=minimal",
                )
            } else {
                requestJson(
                    method = "POST",
                    path = "rest/v1/barangay_alerts",
                    accessToken = accessToken,
                    body = JSONObject()
                        .put("barangay_alert_uuid", UUID.randomUUID().toString())
                        .put("user_uuid", userUuid)
                        .put("barangay_uuid", barangayId)
                        .put("is_enabled", true)
                        .put("updated_at", nowIso)
                        .toString(),
                    prefer = "return=minimal",
                )
            }
        } else {
            requestJson(
                method = "PATCH",
                path = "rest/v1/barangay_alerts?user_uuid=eq.$userUuid&barangay_uuid=eq.$barangayId&archived_at=is.null",
                accessToken = accessToken,
                body = JSONObject()
                    .put("is_enabled", false)
                    .put("archived_at", nowIso)
                    .put("updated_at", nowIso)
                    .toString(),
                prefer = "return=minimal",
            )
        }
        when (res) {
            is RawResult.Ok -> CloudMutationResult.Success
            is RawResult.Err -> CloudMutationResult.Failure(res.message, res.isAuthError)
        }
    }

    override suspend fun submitListingReport(
        reporterUuid: String,
        listingId: String,
        reason: String,
        description: String,
        accessToken: String,
    ): CloudMutationResult = withContext(Dispatchers.IO) {
        if (!isConfigured() || !isUuid(reporterUuid) || !isUuid(listingId) || accessToken.isBlank()) {
            return@withContext CloudMutationResult.Failure("Missing cloud session.", true)
        }
        val nowIso = Instant.now().toString()
        val res = requestJson(
            method = "POST",
            path = "rest/v1/listing_reports",
            accessToken = accessToken,
            body = JSONObject()
                .put("listing_report_uuid", UUID.randomUUID().toString())
                .put("listing_uuid", listingId)
                .put("reporter_uuid", reporterUuid)
                .put("reason", reason.trim())
                .put("description", description.trim().ifBlank { null } ?: JSONObject.NULL)
                .put("updated_at", nowIso)
                .toString(),
            prefer = "return=minimal",
        )
        when (res) {
            is RawResult.Ok -> CloudMutationResult.Success
            is RawResult.Err -> CloudMutationResult.Failure(res.message, res.isAuthError)
        }
    }

    override suspend fun deleteAccount(accessToken: String): CloudMutationResult =
        withContext(Dispatchers.IO) {
            if (!isConfigured() || accessToken.isBlank()) {
                return@withContext CloudMutationResult.Failure("Missing cloud session.", true)
            }
            val res = requestJson(
                method = "POST",
                path = "functions/v1/delete-account",
                accessToken = accessToken,
                body = "{}",
            )
            when (res) {
                is RawResult.Ok -> CloudMutationResult.Success
                is RawResult.Err -> CloudMutationResult.Failure(res.message, res.isAuthError)
            }
        }

    private fun patchOrInsertChild(
        table: String,
        listingId: String,
        patchPayload: JSONObject,
        insertPayload: JSONObject,
        accessToken: String,
    ): RawResult.Err? {
        val patchRes = requestJson(
            method = "PATCH",
            path = "rest/v1/$table?listing_uuid=eq.$listingId&archived_at=is.null",
            accessToken = accessToken,
            body = patchPayload.toString(),
            prefer = "return=representation",
        )
        if (patchRes is RawResult.Err) return patchRes
        val updated = runCatching { JSONArray((patchRes as RawResult.Ok).body) }.getOrNull()
        if (updated != null && updated.length() > 0) return null

        val insertRes = requestJson(
            method = "POST",
            path = "rest/v1/$table",
            accessToken = accessToken,
            body = insertPayload.toString(),
            prefer = "return=minimal",
        )
        return insertRes as? RawResult.Err
    }

    private fun fetchKeyedMap(path: String, accessToken: String): Map<String, JSONObject> {
        val res = requestJson("GET", path, accessToken = accessToken)
        if (res !is RawResult.Ok) return emptyMap()
        val arr = runCatching { JSONArray(res.body) }.getOrNull() ?: return emptyMap()
        val map = LinkedHashMap<String, JSONObject>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val lid = obj.optString("listing_uuid")
            if (lid.isNotBlank()) map[lid] = obj
        }
        return map
    }

    private sealed class RawResult {
        data class Ok(val body: String) : RawResult()
        data class Err(val message: String, val isAuthError: Boolean = false) : RawResult()
    }

    private fun requestJson(
        method: String,
        path: String,
        accessToken: String?,
        body: String? = null,
        prefer: String? = null,
    ): RawResult {
        return try {
            val connection = connectionFactory(URL("$cleanBaseUrl/$path"))
            connection.requestMethod = method
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("apikey", cleanKey)
            if (!accessToken.isNullOrBlank()) {
                connection.setRequestProperty("Authorization", "Bearer ${accessToken.trim()}")
            }
            if (!prefer.isNullOrBlank()) {
                connection.setRequestProperty("Prefer", prefer)
            }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { out ->
                    out.write(body.toByteArray(Charsets.UTF_8))
                }
            }
            try {
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val raw = stream?.readUtf8().orEmpty().trim()
                if (code in 200..299) {
                    RawResult.Ok(raw)
                } else {
                    RawResult.Err(parseError(code, raw), isAuthError = code == 401 || code == 403)
                }
            } finally {
                connection.disconnect()
            }
        } catch (_: IOException) {
            RawResult.Err("Could not reach Landsome cloud. Check your internet connection and try again.")
        } catch (_: Exception) {
            RawResult.Err("Cloud sync failed unexpectedly. Please try again.")
        }
    }

    private fun uploadBinary(
        path: String,
        bytes: ByteArray,
        contentType: String,
        accessToken: String,
    ): RawResult {
        return try {
            val connection = connectionFactory(URL("$cleanBaseUrl/$path"))
            connection.requestMethod = "POST"
            connection.connectTimeout = UPLOAD_TIMEOUT_MS
            connection.readTimeout = UPLOAD_TIMEOUT_MS
            connection.doOutput = true
            connection.setRequestProperty("apikey", cleanKey)
            connection.setRequestProperty("Authorization", "Bearer ${accessToken.trim()}")
            connection.setRequestProperty("Content-Type", contentType)
            connection.setRequestProperty("x-upsert", "true")
            connection.outputStream.use { out -> out.write(bytes) }
            try {
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val raw = stream?.readUtf8().orEmpty().trim()
                if (code in 200..299) {
                    RawResult.Ok(raw)
                } else {
                    RawResult.Err(parseError(code, raw), isAuthError = code == 401 || code == 403)
                }
            } finally {
                connection.disconnect()
            }
        } catch (_: IOException) {
            RawResult.Err("Could not upload photo. Check your internet connection and try again.")
        } catch (_: Exception) {
            RawResult.Err("Photo upload failed. Please try again.")
        }
    }

    private fun parseError(code: Int, raw: String): String {
        val parsed = runCatching { JSONObject(raw) }.getOrNull()
        val msg = parsed?.optString("message")?.takeIf(String::isNotBlank)
            ?: parsed?.optString("error_description")?.takeIf(String::isNotBlank)
            ?: parsed?.optString("details")?.takeIf(String::isNotBlank)
            ?: parsed?.optString("error")?.takeIf(String::isNotBlank)
        return when {
            code == 401 -> "Your session expired. Please sign in again."
            msg != null -> msg
            else -> "Cloud request failed (HTTP $code)."
        }
    }

    private fun isConfigured(): Boolean =
        cleanBaseUrl.startsWith("https://") && cleanKey.isNotEmpty()

    private fun InputStream.readUtf8(): String =
        BufferedReader(InputStreamReader(this, Charsets.UTF_8)).use { it.readText() }

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf(String::isNotBlank)

    private fun JSONObject.optNullableDouble(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return if (v.isNaN()) null else v
    }

    private fun JSONObject.optNumericString(key: String): String {
        if (!has(key) || isNull(key)) return ""
        val raw = optString(key).trim()
        if (raw.isEmpty() || raw.equals("null", ignoreCase = true)) return ""
        return raw.removeSuffix(".0")
    }

    private companion object {
        const val LISTING_PHOTOS_BUCKET = "listing-photos"
        const val LISTING_DOCUMENTS_BUCKET = "listing-documents"
        const val TIMEOUT_MS = 15_000
        const val UPLOAD_TIMEOUT_MS = 30_000

        fun isUuid(value: String): Boolean =
            runCatching { UUID.fromString(value.trim()) }.isSuccess
    }
}
