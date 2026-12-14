package com.ironanchor.landsome.data

import java.util.Locale
import java.util.UUID

data class GeoPointData(val latitude: Double, val longitude: Double)

object BaybayBarangays {
    val CITY_CENTER = GeoPointData(10.6785, 124.8006)

    val OFFICIAL_NAMES: List<String> = listOf(
        "Altavista",
        "Ambacan",
        "Amguhan",
        "Ampihanon",
        "Balao",
        "Banahao",
        "Biasong",
        "Bidlinan",
        "Bitanhuan",
        "Bubon",
        "Buenavista",
        "Bunga",
        "Butigan",
        "Can-ipa",
        "Candadam",
        "Caridad",
        "Ciabo",
        "Cogon",
        "Gaas",
        "Gabas",
        "Gakat",
        "Guadalupe",
        "Gubang",
        "Hibunawan",
        "Higuloan",
        "Hilapnitan",
        "Hipusngo",
        "Igang",
        "Imelda",
        "Jaena",
        "Kabalasan",
        "Kabatuan",
        "Kabungaan",
        "Kagumay",
        "Kambonggan",
        "Kansungka",
        "Kantagnos",
        "Kilim",
        "Lintaon",
        "Maganhan",
        "Mahayahay",
        "Mailhi",
        "Maitum",
        "Makinhas",
        "Mapgap",
        "Marcos",
        "Maslug",
        "Matam-is",
        "Maybog",
        "Maypatag",
        "Monte Verde",
        "Monterico",
        "Palhi",
        "Pangasugan",
        "Pansagan",
        "Patag",
        "Plaridel",
        "Poblacion Zone 1",
        "Poblacion Zone 2",
        "Poblacion Zone 3",
        "Poblacion Zone 4",
        "Poblacion Zone 5",
        "Poblacion Zone 6",
        "Poblacion Zone 7",
        "Poblacion Zone 8",
        "Poblacion Zone 9",
        "Poblacion Zone 10",
        "Poblacion Zone 11",
        "Poblacion Zone 12",
        "Poblacion Zone 13",
        "Poblacion Zone 14",
        "Poblacion Zone 15",
        "Poblacion Zone 16",
        "Poblacion Zone 17",
        "Poblacion Zone 18",
        "Poblacion Zone 19",
        "Poblacion Zone 20",
        "Poblacion Zone 21",
        "Poblacion Zone 22",
        "Poblacion Zone 23",
        "Pomponan",
        "Punta",
        "Sabang",
        "San Agustin",
        "San Isidro",
        "San Juan",
        "Santa Cruz",
        "Santo Rosario",
        "Sapa",
        "Villa Mag-aso",
        "Villa Solidaridad",
        "Zacarito",
    )

    // Approximate public reference coordinates for major Baybay City barangays
    private val APPROX_CENTERS: Map<String, GeoPointData> = mapOf(
        "poblacion-zone-1" to GeoPointData(10.6785, 124.8006),
        "guadalupe" to GeoPointData(10.7155, 124.7980),
        "pangasugan" to GeoPointData(10.7445, 124.7946),
        "gaas" to GeoPointData(10.6680, 124.8120),
        "candadam" to GeoPointData(10.6625, 124.8050),
        "kilim" to GeoPointData(10.7060, 124.7975),
        "gabas" to GeoPointData(10.7280, 124.7960),
        "marcos" to GeoPointData(10.7610, 124.7920),
        "patag" to GeoPointData(10.7520, 124.8050),
        "caridad" to GeoPointData(10.7930, 124.7890),
        "hilapnitan" to GeoPointData(10.7780, 124.8150),
        "plaridel" to GeoPointData(10.5920, 124.8080),
        "pomponan" to GeoPointData(10.6180, 124.8060),
        "punta" to GeoPointData(10.6380, 124.7980),
        "cogon" to GeoPointData(10.6720, 124.8030),
        "hibunawan" to GeoPointData(10.6920, 124.8160),
        "bunga" to GeoPointData(10.6480, 124.8020),
        "san-isidro" to GeoPointData(10.6860, 124.8250),
        "santa-cruz" to GeoPointData(10.6540, 124.8140),
        "maybog" to GeoPointData(10.7010, 124.8240),
        "hipusngo" to GeoPointData(10.6750, 124.8090),
        "bitanhuan" to GeoPointData(10.6110, 124.8040),
        "maitum" to GeoPointData(10.5790, 124.8100),
    )

    fun slugFor(name: String): String = name
        .trim()
        .lowercase(Locale.US)
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')

    fun deterministicUuidFor(name: String): String =
        UUID.nameUUIDFromBytes("baybay-barangay:${slugFor(name)}".toByteArray()).toString()

    fun defaultCatalog(): List<CatalogEntry> = OFFICIAL_NAMES.map { name ->
        CatalogEntry(id = deterministicUuidFor(name), name = name)
    }

    /**
     * Merges live API barangays with all 92 official Baybay City barangays.
     * Live API entries retain their exact server `barangay_uuid` so existing API filters and listings match.
     */
    fun mergeWithRemote(remote: List<CatalogEntry>): List<CatalogEntry> {
        val bySlug = LinkedHashMap<String, CatalogEntry>()
        remote.forEach { entry ->
            bySlug[slugFor(entry.name)] = entry
        }
        OFFICIAL_NAMES.forEach { name ->
            val slug = slugFor(name)
            if (slug !in bySlug) {
                bySlug[slug] = CatalogEntry(id = deterministicUuidFor(name), name = name)
            }
        }
        return bySlug.values.sortedWith(compareBy<CatalogEntry> { it.name.lowercase(Locale.US) })
    }

    fun approxCenterFor(barangayName: String?): GeoPointData {
        if (barangayName.isNullOrBlank()) return CITY_CENTER
        val slug = slugFor(barangayName)
        APPROX_CENTERS[slug]?.let { return it }
        if (slug.startsWith("poblacion-zone-")) return CITY_CENTER
        return CITY_CENTER
    }
}
