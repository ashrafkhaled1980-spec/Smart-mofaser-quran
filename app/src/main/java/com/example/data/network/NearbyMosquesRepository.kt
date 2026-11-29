package com.example.data.network

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.util.ArabicNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class NearbyMosque(
    val id: String,
    val osmType: String,
    val osmNumericId: Long,
    val nameAr: String,
    val nameEn: String,
    val address: String?,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Int
)

class NearbyMosquesRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(22, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()

    private val overpassMirrors = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
        "https://overpass.osm.ch/api/interpreter",
        "https://maps.mail.ru/osm/tools/overpass/api/interpreter"
    )

    private val appUserAgent = "MuadhinMushafAndroid/1.0 (com.aistudio.muadhinmushaf.qvrxkp)"

    suspend fun findNearbyMosques(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int = 2000
    ): Result<List<NearbyMosque>> = withContext(Dispatchers.IO) {
        val clampedRadius = radiusMeters.coerceIn(500, 10_000)
        // Fast exact-index Overpass clauses so dense cities (like Medina) never hit regex/memory timeouts
        val query = """
            [out:json][timeout:18];
            (
              nwr["amenity"="place_of_worship"]["religion"="muslim"](around:$clampedRadius,$latitude,$longitude);
              nwr["amenity"="place_of_worship"]["religion"="islam"](around:$clampedRadius,$latitude,$longitude);
              nwr["building"="mosque"](around:$clampedRadius,$latitude,$longitude);
              nwr["amenity"="musalla"](around:$clampedRadius,$latitude,$longitude);
              nwr["amenity"="prayer_room"](around:$clampedRadius,$latitude,$longitude);
              node["amenity"="place_of_worship"]["name"~"مسجد|جامع|مصلى|mosque|masjid",i](around:$clampedRadius,$latitude,$longitude);
              way["amenity"="place_of_worship"]["name"~"مسجد|جامع|مصلى|mosque|masjid",i](around:$clampedRadius,$latitude,$longitude);
            );
            out center tags;
        """.trimIndent()

        var lastError: Exception? = null
        var hadCleanEmptyOverpass = false
        for (endpoint in overpassMirrors) {
            try {
                val formBody = ("data=" + URLEncoder.encode(query, "UTF-8"))
                    .toRequestBody("application/x-www-form-urlencoded; charset=UTF-8".toMediaType())
                val request = Request.Builder()
                    .url(endpoint)
                    .post(formBody)
                    .header("User-Agent", appUserAgent)
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastError = IllegalStateException("Overpass HTTP ${response.code}")
                        return@use
                    }
                    val bodyStr = response.body?.string().orEmpty()
                    if (bodyStr.isBlank() || !bodyStr.trimStart().startsWith("{")) {
                        lastError = IllegalStateException("Invalid Overpass response")
                        return@use
                    }
                    val root = JSONObject(bodyStr)
                    val remark = root.optString("remark").orEmpty()
                    val parsed = parseOverpassRoot(root, latitude, longitude)
                    if (parsed.isNotEmpty()) {
                        return@withContext Result.success(parsed)
                    }
                    if (remark.contains("error", ignoreCase = true) ||
                        remark.contains("timeout", ignoreCase = true) ||
                        remark.contains("memory", ignoreCase = true)
                    ) {
                        Log.w("NearbyMosquesRepo", "Overpass remark on $endpoint: $remark")
                        lastError = IllegalStateException(remark)
                    } else {
                        hadCleanEmptyOverpass = true
                    }
                }
            } catch (e: Exception) {
                Log.w("NearbyMosquesRepo", "Overpass mirror failed ($endpoint): ${e.message}")
                lastError = e
            }
        }

        // Fallback to Nominatim + Photon if Overpass mirrors rate-limit or fail
        val fallbackList = mutableListOf<NearbyMosque>()
        var fallbackSucceeded = false
        try {
            val nom = fetchFromNominatim(latitude, longitude, clampedRadius)
            if (nom != null) {
                fallbackList.addAll(nom)
                fallbackSucceeded = true
            }
        } catch (e: Exception) {
            Log.w("NearbyMosquesRepo", "Nominatim fallback failed: ${e.message}")
            lastError = e
        }
        try {
            val pho = fetchFromPhoton(latitude, longitude, clampedRadius)
            if (pho != null) {
                fallbackList.addAll(pho)
                fallbackSucceeded = true
            }
        } catch (e: Exception) {
            Log.w("NearbyMosquesRepo", "Photon fallback failed: ${e.message}")
            lastError = e
        }

        if (fallbackSucceeded && (fallbackList.isNotEmpty() || hadCleanEmptyOverpass)) {
            return@withContext Result.success(deduplicateAndSort(fallbackList))
        }
        if (hadCleanEmptyOverpass) {
            return@withContext Result.success(emptyList())
        }

        Result.failure(lastError ?: IllegalStateException("Unable to fetch nearby mosques"))
    }

    private fun fetchFromNominatim(
        originLat: Double,
        originLon: Double,
        radiusMeters: Int
    ): List<NearbyMosque>? {
        val latDelta = radiusMeters / 111_320.0
        val lonDelta = radiusMeters / (111_320.0 * cos(Math.toRadians(originLat)).coerceAtLeast(0.2))
        val left = originLon - lonDelta
        val right = originLon + lonDelta
        val top = originLat + latDelta
        val bottom = originLat - latDelta

        val combined = mutableListOf<NearbyMosque>()
        var anySuccess = false
        for (q in listOf("mosque", "مسجد")) {
            val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&q=" +
                URLEncoder.encode(q, "UTF-8") +
                "&viewbox=$left,$top,$right,$bottom&bounded=1&limit=40&namedetails=1&addressdetails=1"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", appUserAgent)
                .header("Accept-Language", "ar,en")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val body = resp.body?.string().orEmpty()
                if (!body.trimStart().startsWith("[")) return@use
                anySuccess = true
                val arr = JSONArray(body)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                    val lon = obj.optString("lon").toDoubleOrNull() ?: continue
                    val dist = haversineMeters(originLat, originLon, lat, lon).roundToInt()
                    if (dist > radiusMeters) continue

                    val names = obj.optJSONObject("namedetails")
                    val nameDefault = obj.optString("name").ifBlank {
                        obj.optString("display_name").substringBefore(",")
                    }.trim()
                    val nameAr = names?.optString("name:ar").orEmpty().ifBlank { nameDefault }
                    val nameEn = names?.optString("name:en").orEmpty().ifBlank { nameDefault }
                    val addrObj = obj.optJSONObject("address")
                    val road = addrObj?.optString("road").orEmpty().trim()
                    val suburb = addrObj?.optString("suburb").orEmpty()
                        .ifBlank { addrObj?.optString("neighbourhood").orEmpty() }
                        .ifBlank { addrObj?.optString("city_district").orEmpty() }.trim()
                    val city = addrObj?.optString("city").orEmpty().trim()
                    val address = listOf(road, suburb, city).filter { it.isNotBlank() }.distinct().joinToString("، ").ifBlank { null }

                    val osmType = obj.optString("osm_type", "node")
                    val osmId = obj.optLong("osm_id", i.toLong())
                    combined.add(
                        NearbyMosque(
                            id = "$osmType:$osmId",
                            osmType = osmType,
                            osmNumericId = osmId,
                            nameAr = nameAr,
                            nameEn = nameEn,
                            address = address,
                            latitude = lat,
                            longitude = lon,
                            distanceMeters = dist
                        )
                    )
                }
            }
        }
        return if (anySuccess) combined else null
    }

    private fun fetchFromPhoton(
        originLat: Double,
        originLon: Double,
        radiusMeters: Int
    ): List<NearbyMosque>? {
        val combined = mutableListOf<NearbyMosque>()
        var anySuccess = false
        for (q in listOf("mosque", "مسجد")) {
            val url = "https://photon.komoot.io/api/?q=" +
                URLEncoder.encode(q, "UTF-8") +
                "&lat=$originLat&lon=$originLon&limit=35"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", appUserAgent)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val body = resp.body?.string().orEmpty()
                if (!body.trimStart().startsWith("{")) return@use
                anySuccess = true
                val features = JSONObject(body).optJSONArray("features") ?: return@use
                for (i in 0 until features.length()) {
                    val feat = features.optJSONObject(i) ?: continue
                    val coords = feat.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                    if (coords.length() < 2) continue
                    val lon = coords.optDouble(0, Double.NaN)
                    val lat = coords.optDouble(1, Double.NaN)
                    if (lat.isNaN() || lon.isNaN()) continue
                    val dist = haversineMeters(originLat, originLon, lat, lon).roundToInt()
                    if (dist > radiusMeters) continue

                    val props = feat.optJSONObject("properties") ?: continue
                    val osmKey = props.optString("osm_key").lowercase()
                    val osmVal = props.optString("osm_value").lowercase()
                    val name = props.optString("name").trim()
                    if (name.isBlank()) continue
                    val isMosqueName = name.contains("مسجد") || name.contains("جامع") ||
                        name.contains("مصلى") || name.contains("mosque", ignoreCase = true) ||
                        name.contains("masjid", ignoreCase = true)
                    val isExplicitOsmMosque = osmVal in setOf("place_of_worship", "mosque", "musalla", "prayer_room")
                    val isExcludedType = osmKey in setOf("highway", "railway", "shop", "landuse", "route")
                    if (!isExplicitOsmMosque && (!isMosqueName || isExcludedType)) {
                        continue
                    }
                    val street = props.optString("street").trim()
                    val district = props.optString("district").trim()
                    val city = props.optString("city").trim()
                    val address = listOf(street, district, city).filter { it.isNotBlank() }.distinct().joinToString("، ").ifBlank { null }
                    val osmTypeRaw = props.optString("osm_type", "N")
                    val osmType = when (osmTypeRaw.uppercase()) {
                        "W" -> "way"
                        "R" -> "relation"
                        else -> "node"
                    }
                    val osmId = props.optLong("osm_id", i.toLong())

                    combined.add(
                        NearbyMosque(
                            id = "$osmType:$osmId",
                            osmType = osmType,
                            osmNumericId = osmId,
                            nameAr = name,
                            nameEn = name,
                            address = address,
                            latitude = lat,
                            longitude = lon,
                            distanceMeters = dist
                        )
                    )
                }
            }
        }
        return if (anySuccess) combined else null
    }

    private fun parseOverpassRoot(
        root: JSONObject,
        originLat: Double,
        originLon: Double
    ): List<NearbyMosque> {
        val elements = root.optJSONArray("elements") ?: return emptyList()
        val rawList = mutableListOf<NearbyMosque>()

        val nonMosqueAmenities = setOf(
            "bus_station", "parking", "fuel", "school", "university",
            "hospital", "clinic", "pharmacy", "restaurant", "cafe",
            "bank", "atm", "marketplace", "toilets", "fountain", "grave_yard"
        )

        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val tags = el.optJSONObject("tags")

            // Skip explicitly non-Muslim places of worship matched accidentally by name
            val religion = tags?.optString("religion").orEmpty().lowercase()
            if (religion.isNotBlank() && religion != "muslim" && religion != "islam") continue

            val amenity = tags?.optString("amenity").orEmpty().lowercase()
            val building = tags?.optString("building").orEmpty().lowercase()
            val prayerRoom = tags?.optString("prayer_room").orEmpty().lowercase()
            val isExplicitPrayerTag = amenity in setOf("place_of_worship", "musalla", "prayer_room") ||
                building == "mosque" ||
                prayerRoom == "yes"

            if (!isExplicitPrayerTag) {
                val hasTransportOrCommercial =
                    !tags?.optString("highway").isNullOrBlank() ||
                        !tags?.optString("railway").isNullOrBlank() ||
                        !tags?.optString("public_transport").isNullOrBlank() ||
                        !tags?.optString("aeroway").isNullOrBlank() ||
                        !tags?.optString("shop").isNullOrBlank() ||
                        !tags?.optString("route").isNullOrBlank() ||
                        amenity in nonMosqueAmenities
                if (hasTransportOrCommercial) continue
            }

            val centerObj = el.optJSONObject("center")
            val lat = centerObj?.optDouble("lat", Double.NaN)
                ?.takeIf { !it.isNaN() }
                ?: el.optDouble("lat", Double.NaN)
            val lon = centerObj?.optDouble("lon", Double.NaN)
                ?.takeIf { !it.isNaN() }
                ?: el.optDouble("lon", Double.NaN)

            if (lat.isNaN() || lon.isNaN()) continue

            val nameArTag = tags?.optString("name:ar").orEmpty().trim()
            val nameDefault = tags?.optString("name").orEmpty().trim()
            val officialName = tags?.optString("official_name").orEmpty().trim()
            val altName = tags?.optString("alt_name").orEmpty().trim()
            val nameEnTag = tags?.optString("name:en").orEmpty().trim()

            val primaryAr = nameArTag.ifBlank {
                nameDefault.ifBlank {
                    officialName.ifBlank { altName }
                }
            }
            val primaryEn = nameEnTag.ifBlank {
                nameDefault.ifBlank { officialName }
            }

            val street = tags?.optString("addr:street").orEmpty().trim()
            val quarter = tags?.optString("addr:quarter").orEmpty().trim()
                .ifBlank { tags?.optString("addr:suburb").orEmpty().trim() }
                .ifBlank { tags?.optString("addr:neighbourhood").orEmpty().trim() }
                .ifBlank { tags?.optString("addr:district").orEmpty().trim() }
            val city = tags?.optString("addr:city").orEmpty().trim()
            val address = listOf(street, quarter, city).filter { it.isNotBlank() }.distinct().joinToString("، ")
                .ifBlank { null }

            val distM = haversineMeters(originLat, originLon, lat, lon).roundToInt()
            val type = el.optString("type", "node")
            val numericId = el.optLong("id", i.toLong())
            val id = "$type:$numericId"

            rawList.add(
                NearbyMosque(
                    id = id,
                    osmType = type,
                    osmNumericId = numericId,
                    nameAr = primaryAr,
                    nameEn = primaryEn,
                    address = address,
                    latitude = lat,
                    longitude = lon,
                    distanceMeters = distM
                )
            )
        }

        return deduplicateAndSort(rawList)
    }

    private fun deduplicateAndSort(rawList: List<NearbyMosque>): List<NearbyMosque> {
        // Sort closest first, preferring named entries when distance ties
        val sorted = rawList.sortedWith(
            compareBy<NearbyMosque> { it.distanceMeters }
                .thenByDescending { it.nameAr.isNotBlank() }
        )

        // Deduplicate node + polygon duplicates for the same mosque without dropping distinct nearby masjids
        val deduped = mutableListOf<NearbyMosque>()
        for (candidate in sorted) {
            val candNorm = normalizeMosqueName(candidate.nameAr.ifBlank { candidate.nameEn })
            val isDuplicate = deduped.any { existing ->
                val distBetween = haversineMeters(
                    existing.latitude, existing.longitude,
                    candidate.latitude, candidate.longitude
                )
                val existNorm = normalizeMosqueName(existing.nameAr.ifBlank { existing.nameEn })
                val sameOrBlankName = candNorm.isBlank() || existNorm.isBlank() ||
                    existNorm == candNorm || existNorm.contains(candNorm) || candNorm.contains(existNorm)

                if (distBetween <= 22.0 && sameOrBlankName) {
                    true
                } else {
                    distBetween <= 95.0 && candNorm.isNotBlank() && existNorm.isNotBlank() &&
                        (existNorm == candNorm || existNorm.contains(candNorm) || candNorm.contains(existNorm))
                }
            }
            if (!isDuplicate) {
                deduped.add(
                    candidate.copy(
                        nameAr = candidate.nameAr.ifBlank { "مسجد قريب" },
                        nameEn = candidate.nameEn.ifBlank { "Nearby Mosque" }
                    )
                )
            }
        }
        return deduped
    }

    private fun normalizeMosqueName(raw: String): String {
        val stripped = ArabicNormalizer.stripDiacritics(raw).lowercase().trim()
        return stripped
            .replace("مسجد ", "")
            .replace("جامع ", "")
            .replace("مصلى ", "")
            .replace("مصلّى ", "")
            .replace("الزاوية ", "")
            .replace("زاوية ", "")
            .replace("mosque", "")
            .replace("masjid", "")
            .trim()
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    companion object {
        fun openMosqueDirections(context: Context, mosque: NearbyMosque, isArabic: Boolean) {
            val label = if (isArabic) mosque.nameAr else mosque.nameEn
            val encodedLabel = Uri.encode(label)
            val geoUri = Uri.parse("geo:${mosque.latitude},${mosque.longitude}?q=${mosque.latitude},${mosque.longitude}($encodedLabel)")
            val mapIntent = Intent(Intent.ACTION_VIEW, geoUri)
            if (mapIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(mapIntent)
            } else {
                val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=${mosque.latitude},${mosque.longitude}")
                context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
            }
        }

        fun openMosqueInOsm(context: Context, mosque: NearbyMosque) {
            val url = if (mosque.osmNumericId > 0L && mosque.osmType in setOf("node", "way", "relation")) {
                "https://www.openstreetmap.org/${mosque.osmType}/${mosque.osmNumericId}"
            } else {
                "https://www.openstreetmap.org/?mlat=${mosque.latitude}&mlon=${mosque.longitude}#map=18/${mosque.latitude}/${mosque.longitude}"
            }
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        }

        fun openAreaInOsm(context: Context, lat: Double, lon: Double, zoom: Int = 15) {
            val url = "https://www.openstreetmap.org/#map=$zoom/$lat/$lon"
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        }

        fun openAllMosquesInMaps(context: Context, lat: Double, lon: Double, isArabic: Boolean) {
            val query = if (isArabic) Uri.encode("مسجد") else "mosque"
            val geoUri = Uri.parse("geo:$lat,$lon?z=17&q=$query")
            val mapIntent = Intent(Intent.ACTION_VIEW, geoUri)
            if (mapIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(mapIntent)
            } else {
                val webUri = Uri.parse("https://www.google.com/maps/search/$query/@$lat,$lon,17z")
                context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
            }
        }
    }
}
