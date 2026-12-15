package com.ironanchor.landsome.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class Listing(
    val id: String,
    val title: String,
    val transactionType: String,
    val price: String?,
    val pricePeriod: String?,
    val areaValue: String?,
    val areaUnit: String?,
    val barangayId: String?,
    val landTypeId: String?,
    val verificationStatus: String?,
    val publishedAt: String?,
    val publicLatitude: Double? = null,
    val publicLongitude: Double? = null,
    val sellerDisplayName: String? = null,
    val sellerPhone: String? = null,
    val sellerMessenger: String? = null,
    val photoCount: Int = 0,
    val localPhotoPaths: List<String> = emptyList(),
    val isLocalListing: Boolean = false,
    val status: String = "active",
)

data class CatalogEntry(val id: String, val name: String)

data class ListingDetails(
    val listing: Listing,
    val photos: List<ListingPhoto>,
    val description: String?,
    val roadAccess: String?,
    val waterSource: String?,
    val hasElectricity: Boolean?,
    val terrain: String?,
    val cropsOrTrees: String?,
    val mapLink: String? = null,
)

data class ListingPhoto(val id: String, val storagePath: String, val displayOrder: Int)

data class ListingFilters(
    val searchQuery: String? = null,
    val transactionType: String? = null,
    val barangayId: String? = null,
    val landTypeId: String? = null,
    val minPrice: String? = null,
    val maxPrice: String? = null,
    val offset: Int = 0,
)

interface ListingsRepository {
    suspend fun getBarangays(): List<CatalogEntry>
    suspend fun getLandTypes(): List<CatalogEntry>
    suspend fun getListings(filters: ListingFilters): List<Listing>
    suspend fun getListingDetails(listingId: String): ListingDetails
    suspend fun compareListings(listingIds: List<String>): List<Listing> = emptyList()
}

internal object ListingsRepositoryProvider {
    @Volatile
    var instrumentationOverride: ListingsRepository? = null

    fun create(baseUrl: String): ListingsRepository =
        instrumentationOverride ?: HttpListingsRepository(baseUrl)
}

class ApiException(message: String) : Exception(message)

class ApiConfigurationException(message: String) : Exception(message)

class HttpListingsRepository internal constructor(
    baseUrl: String,
    private val connectionFactory: (URL) -> HttpURLConnection,
) : ListingsRepository {
    constructor(baseUrl: String) : this(baseUrl, { url ->
        url.openConnection() as HttpURLConnection
    })

    private val baseUrl = baseUrl

    override suspend fun getBarangays(): List<CatalogEntry> = withContext(Dispatchers.IO) {
        parseResponse {
            getArray("barangays").map { item ->
                CatalogEntry(item.getString("barangay_uuid"), item.getString("name"))
            }
        }
    }

    override suspend fun getLandTypes(): List<CatalogEntry> = withContext(Dispatchers.IO) {
        parseResponse {
            getArray("land-types").map { item ->
                CatalogEntry(item.getString("land_type_uuid"), item.getString("name"))
            }
        }
    }

    override suspend fun getListings(filters: ListingFilters): List<Listing> = withContext(Dispatchers.IO) {
        parseResponse { getArray(listingsSearchPath(filters)).map(::parseListing) }
    }

    override suspend fun getListingDetails(listingId: String): ListingDetails = withContext(Dispatchers.IO) {
        parseResponse {
            val item = getObject(listingDetailsPath(listingId))
            val photoItems = item.optJSONArray("photos") ?: JSONArray()
            val privateDetails = item.optJSONObject("details")
            ListingDetails(
                listing = parseListing(item, photoCountOverride = photoItems.length()),
                photos = photoItems.map { photo ->
                    ListingPhoto(
                        id = photo.getString("listing_photo_uuid"),
                        storagePath = photo.getString("storage_path"),
                        displayOrder = photo.optInt("display_order"),
                    )
                },
                description = privateDetails?.optStringOrNull("description"),
                roadAccess = privateDetails?.optStringOrNull("road_access"),
                waterSource = privateDetails?.optStringOrNull("water_source"),
                hasElectricity = privateDetails?.let {
                    if (it.has("has_electricity") && !it.isNull("has_electricity")) it.getBoolean("has_electricity") else null
                },
                terrain = privateDetails?.optStringOrNull("terrain"),
                cropsOrTrees = privateDetails?.optStringOrNull("crops_or_trees"),
            )
        }
    }

    override suspend fun compareListings(listingIds: List<String>): List<Listing> = withContext(Dispatchers.IO) {
        parseResponse { getArray(compareListingsPath(listingIds)).map(::parseListing) }
    }

    private fun getArray(path: String): List<JSONObject> {
        val data = getObject(path).getJSONArray("data")
        return data.map { it }
    }

    private fun getObject(path: String): JSONObject {
        val apiBaseUrl = normalizeApiBase(baseUrl)
        val connection = connectionFactory(URL("$apiBaseUrl/$path"))
        connection.requestMethod = "GET"
        connection.connectTimeout = CONNECT_TIMEOUT_MILLIS
        connection.readTimeout = READ_TIMEOUT_MILLIS
        connection.setRequestProperty("Accept", "application/json")
        return connection.useConnection {
            val statusCode = connection.responseCode
            val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.readUtf8().orEmpty()
            val envelope = try {
                JSONObject(response)
            } catch (_: JSONException) {
                throw ApiException("The server returned an unreadable response.")
            }
            if (statusCode !in 200..299) {
                val feedback = envelope.optJSONObject("feedback")
                throw ApiException(
                    apiFailureMessage(
                        statusCode = statusCode,
                        opCode = feedback?.optString("opCode"),
                        message = feedback?.optString("message"),
                    )
                )
            }
            when {
                envelope.optJSONObject("data") != null -> envelope.getJSONObject("data")
                envelope.optJSONArray("data") != null -> JSONObject().put("data", envelope.getJSONArray("data"))
                else -> throw ApiException("The server response did not contain data.")
            }
        }
    }

    private inline fun <T> HttpURLConnection.useConnection(block: () -> T): T {
        return try {
            block()
        } finally {
            disconnect()
        }
    }

    private fun parseListing(item: JSONObject, photoCountOverride: Int? = null): Listing {
        val photosArray = item.optJSONArray("photos")
        return Listing(
            id = item.getString("listing_uuid"),
            title = item.getString("title"),
            transactionType = item.getString("transaction_type"),
            price = item.optStringOrNull("price"),
            pricePeriod = item.optStringOrNull("price_period"),
            areaValue = item.optStringOrNull("area_value"),
            areaUnit = item.optStringOrNull("area_unit"),
            barangayId = item.optStringOrNull("barangay_uuid"),
            landTypeId = item.optStringOrNull("land_type_uuid"),
            verificationStatus = item.optStringOrNull("verification_status"),
            publishedAt = item.optStringOrNull("published_at"),
            publicLatitude = item.optDoubleOrNull("public_latitude"),
            publicLongitude = item.optDoubleOrNull("public_longitude"),
            photoCount = photoCountOverride ?: photosArray?.length() ?: 0,
        )
    }

    private inline fun <T> parseResponse(block: () -> T): T = try {
        block()
    } catch (_: JSONException) {
        throw ApiException("The server returned an invalid response.")
    }

    private fun JSONObject.optStringOrNull(name: String): String? =
        if (!has(name) || isNull(name)) null else optString(name).takeIf(String::isNotBlank)

    private fun JSONObject.optDoubleOrNull(name: String): Double? {
        if (!has(name) || isNull(name)) return null
        val value = optDouble(name, Double.NaN)
        return if (value.isNaN()) null else value
    }

    private fun InputStream.readUtf8(): String =
        BufferedReader(InputStreamReader(this, Charsets.UTF_8)).use { it.readText() }

    private fun <T> JSONArray.map(transform: (JSONObject) -> T): List<T> =
        (0 until length()).map { transform(getJSONObject(it)) }

    private companion object {
        const val CONNECT_TIMEOUT_MILLIS = 10_000
        const val READ_TIMEOUT_MILLIS = 10_000
    }
}
