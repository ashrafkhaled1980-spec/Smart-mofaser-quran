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
        "https://overpass.kumi.systems/api/interpreter",
        "https://maps.mail.ru/osm/tools/overpass/api/interpreter"
    )

    suspend fun findNearbyMosques(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int = 2000
    ): Result<List<NearbyMosque>> = withContext(Dispatchers.IO) {
        val clampedRadius = radiusMeters.coerceIn(500, 10_000)
        // Query OSM comprehensively for every mosque representation: place_of_worship (muslim/islam/denomination),
        // building=mosque, amenity=musalla/prayer_room, prayer_room=yes, and Arabic/English mosque names.
        val query = """
            [out:json][timeout:20];
            (
              nwr["amenity"="place_of_worship"]["religion"~"^(muslim|islam)$",i](around:$clampedRadius,$latitude,$longitude);
              nwr["amenity"="place_of_worship"]["denomination"~"^(sunni|shia|ibadi|ahmadiyya)$",i](around:$clampedRadius,$latitude,$longitude);
              nwr["building"="mosque"](around:$clampedRadius,$latitude,$longitude);
              nwr["amenity"~"^(musalla|prayer_room)$",i](around:$clampedRadius,$latitude,$longitude);
              nwr["prayer_room"="yes"](around:$clampedRadius,$latitude,$longitude);
              nwr["amenity"="place_of_worship"]["name"~"مسجد|جامع|مصلى|مصلّى|زاوية|mosque|masjid|jami",i](around:$clampedRadius,$latitude,$longitude);
              nwr["name"~"مسجد|جامع|مصلى|مصلّى|زاوية|mosque|masjid|jami",i](around:$clampedRadius,$latitude,$longitude);
            );
            out center tags;
        """.trimIndent()

        var lastError: Exception? = null
        for (endpoint in overpassMirrors) {
            try {
                val formBody = ("data=" + URLEncoder.encode(query, "UTF-8"))
                    .toRequestBody("application/x-www-form-urlencoded; charset=UTF-8".toMediaType())
                val request = Request.Builder()
                    .url(endpoint)
                    .post(formBody)
                    .header("User-Agent", "MuadhinMushafAndroid/1.0")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastError = IllegalStateException("Overpass HTTP ${response.code}")
                        return@use
                    }
                    val bodyStr = response.body?.string().orEmpty()
                    if (bodyStr.isBlank()) {
                        lastError = IllegalStateException("Empty response from Overpass")
                        return@use
                    }
                    val parsed = parseOverpassResponse(bodyStr, latitude, longitude)
                    return@withContext Result.success(parsed)
                }
            } catch (e: Exception) {
                Log.w("NearbyMosquesRepo", "Overpass mirror failed ($endpoint): ${e.message}")
                lastError = e
            }
        }
        Result.failure(lastError ?: IllegalStateException("Unable to fetch nearby mosques"))
    }

    private fun parseOverpassResponse(
        jsonBody: String,
        originLat: Double,
        originLon: Double
    ): List<NearbyMosque> {
        val root = JSONObject(jsonBody)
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
