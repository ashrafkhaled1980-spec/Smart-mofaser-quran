package com.example.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.network.NearbyMosque
import com.example.ui.theme.EmeraldPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

private object OsmTileLoader {
    private val cache = object : LruCache<String, ImageBitmap>(180) {}
    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    private val failedCounts = ConcurrentHashMap<String, Int>()

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    fun getCached(z: Int, x: Int, y: Int): ImageBitmap? = cache.get("$z/$x/$y")

    private fun tileCacheFile(context: Context, z: Int, x: Int, y: Int): File {
        val dir = File(context.cacheDir, "map_tiles")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "${z}_${x}_${y}.png")
    }

    private fun fetchTileBytes(url: String): ByteArray? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "MuadhinMushafAndroid/1.0 (com.aistudio.muadhinmushaf.qvrxkp)")
            .build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            if (contentType.isNotBlank() && !contentType.startsWith("image/")) return@use null
            resp.body?.bytes()
        }
    }

    suspend fun loadTile(context: Context, z: Int, x: Int, y: Int): ImageBitmap? {
        val key = "$z/$x/$y"
        cache.get(key)?.let { return it }
        if ((failedCounts[key] ?: 0) >= 3) return null
        if (!inFlight.add(key)) return null

        return try {
            withContext(Dispatchers.IO) {
                val diskFile = tileCacheFile(context, z, x, y)
                if (diskFile.exists() && diskFile.length() > 200L) {
                    val bmp = BitmapFactory.decodeFile(diskFile.absolutePath)
                    if (bmp != null) {
                        val img = bmp.asImageBitmap()
                        cache.put(key, img)
                        return@withContext img
                    }
                }

                val candidateUrls = listOf(
                    // ArcGIS World Street Map: keyless public street tiles ({z}/{y}/{x}), zero API-key watermarks
                    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$z/$y/$x",
                    // OpenStreetMap DE fallback ({z}/{x}/{y})
                    "https://tile.openstreetmap.de/$z/$x/$y.png"
                )
                for (url in candidateUrls) {
                    val bytes = try {
                        fetchTileBytes(url)
                    } catch (_: Exception) {
                        null
                    }
                    if (bytes != null && bytes.size > 150) {
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bmp != null) {
                            runCatching { diskFile.writeBytes(bytes) }
                            val img = bmp.asImageBitmap()
                            cache.put(key, img)
                            return@withContext img
                        }
                    }
                }
                failedCounts[key] = (failedCounts[key] ?: 0) + 1
                null
            }
        } catch (_: Exception) {
            failedCounts[key] = (failedCounts[key] ?: 0) + 1
            null
        } finally {
            inFlight.remove(key)
        }
    }
}

private fun lonToTileX(lon: Double, zoom: Int): Double {
    val n = 2.0.pow(zoom)
    return (lon + 180.0) / 360.0 * n
}

private fun latToTileY(lat: Double, zoom: Int): Double {
    val clamped = lat.coerceIn(-85.0511, 85.0511)
    val rad = Math.toRadians(clamped)
    val n = 2.0.pow(zoom)
    return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0 * n
}

private fun tileXToLon(tileX: Double, zoom: Int): Double {
    val n = 2.0.pow(zoom)
    return (tileX / n * 360.0 - 180.0).coerceIn(-180.0, 180.0)
}

private fun tileYToLat(tileY: Double, zoom: Int): Double {
    val n = 2.0.pow(zoom)
    val latRad = atan(sinh(PI * (1.0 - 2.0 * tileY / n)))
    return Math.toDegrees(latRad).coerceIn(-85.0511, 85.0511)
}

private fun metersToPixels(meters: Double, lat: Double, zoom: Int, tileSizePx: Float): Float {
    val metersPerTile = 40_075_016.686 * cos(Math.toRadians(lat.coerceIn(-85.0, 85.0))) / 2.0.pow(zoom)
    return ((meters / metersPerTile) * tileSizePx).toFloat()
}

@Composable
fun OsmInteractiveMap(
    originLat: Double,
    originLon: Double,
    mosques: List<NearbyMosque>,
    selectedMosqueId: String?,
    radiusMeters: Int,
    isArabic: Boolean,
    onMosqueSelected: (NearbyMosque) -> Unit,
    onMapLocationTapped: (Double, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val tileSizePx = with(density) { 240.dp.toPx() }.coerceAtLeast(240f)
    val markerHitRadiusPx = with(density) { 26.dp.toPx() }

    val defaultZoom = when {
        radiusMeters <= 1000 -> 16
        radiusMeters <= 2000 -> 15
        radiusMeters <= 3000 -> 14
        else -> 14
    }

    var mapCenterLat by remember { mutableDoubleStateOf(originLat) }
    var mapCenterLon by remember { mutableDoubleStateOf(originLon) }
    var zoom by remember { mutableIntStateOf(defaultZoom) }
    var canvasWidthPx by remember { mutableIntStateOf(0) }
    var canvasHeightPx by remember { mutableIntStateOf(0) }
    var tileRevision by remember { mutableIntStateOf(0) }

    // Re-center map when the user updates GPS, pins a new point, or picks a new radius
    LaunchedEffect(originLat, originLon, defaultZoom) {
        mapCenterLat = originLat
        mapCenterLon = originLon
        zoom = defaultZoom
    }

    // Center smoothly on selected mosque when picked from the list
    LaunchedEffect(selectedMosqueId) {
        if (selectedMosqueId != null) {
            mosques.firstOrNull { it.id == selectedMosqueId }?.let { m ->
                mapCenterLat = m.latitude
                mapCenterLon = m.longitude
            }
        }
    }

    // Fetch all visible map tiles whenever viewport center/zoom/size changes
    LaunchedEffect(mapCenterLat, mapCenterLon, zoom, canvasWidthPx, canvasHeightPx) {
        if (canvasWidthPx <= 0 || canvasHeightPx <= 0) return@LaunchedEffect
        val maxTileIndex = (1 shl zoom) - 1
        val centerTx = lonToTileX(mapCenterLon, zoom)
        val centerTy = latToTileY(mapCenterLat, zoom)
        val halfTilesW = (canvasWidthPx / 2.0) / tileSizePx + 1.0
        val halfTilesH = (canvasHeightPx / 2.0) / tileSizePx + 1.0

        val minTx = floor(centerTx - halfTilesW).toInt()
        val maxTx = ceil(centerTx + halfTilesW).toInt()
        val minTy = floor(centerTy - halfTilesH).toInt().coerceIn(0, maxTileIndex)
        val maxTy = ceil(centerTy + halfTilesH).toInt().coerceIn(0, maxTileIndex)

        for (ty in minTy..maxTy) {
            for (txRaw in minTx..maxTx) {
                val tx = ((txRaw % (maxTileIndex + 1)) + (maxTileIndex + 1)) % (maxTileIndex + 1)
                if (OsmTileLoader.getCached(zoom, tx, ty) == null) {
                    scope.launch {
                        val loaded = OsmTileLoader.loadTile(context, zoom, tx, ty)
                        if (loaded != null) {
                            tileRevision++
                        }
                    }
                }
            }
        }
    }

    val selectedMosque = remember(mosques, selectedMosqueId) {
        mosques.firstOrNull { it.id == selectedMosqueId }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFEAECE6))
            .onSizeChanged { size ->
                canvasWidthPx = size.width
                canvasHeightPx = size.height
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(zoom, tileSizePx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val curTx = lonToTileX(mapCenterLon, zoom)
                        val curTy = latToTileY(mapCenterLat, zoom)
                        val nextTx = curTx - (dragAmount.x / tileSizePx)
                        val nextTy = curTy - (dragAmount.y / tileSizePx)
                        mapCenterLon = tileXToLon(nextTx, zoom)
                        mapCenterLat = tileYToLat(nextTy, zoom)
                    }
                }
                .pointerInput(mosques, zoom, tileSizePx, mapCenterLat, mapCenterLon) {
                    detectTapGestures { tapOffset ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val centerTx = lonToTileX(mapCenterLon, zoom)
                        val centerTy = latToTileY(mapCenterLat, zoom)

                        // 1. Check if tap landed on any mosque marker
                        var closestMosque: NearbyMosque? = null
                        var bestDist = Float.MAX_VALUE
                        for (m in mosques) {
                            val mx = ((lonToTileX(m.longitude, zoom) - centerTx) * tileSizePx + w / 2f).toFloat()
                            val my = ((latToTileY(m.latitude, zoom) - centerTy) * tileSizePx + h / 2f).toFloat()
                            val dist = hypot(tapOffset.x - mx, tapOffset.y - my)
                            if (dist <= markerHitRadiusPx && dist < bestDist) {
                                bestDist = dist
                                closestMosque = m
                            }
                        }
                        if (closestMosque != null) {
                            onMosqueSelected(closestMosque)
                            return@detectTapGestures
                        }

                        // 2. Otherwise move search center to the tapped map point
                        val tapTx = centerTx + (tapOffset.x - w / 2f) / tileSizePx
                        val tapTy = centerTy + (tapOffset.y - h / 2f) / tileSizePx
                        val tappedLon = tileXToLon(tapTx, zoom)
                        val tappedLat = tileYToLat(tapTy, zoom)
                        mapCenterLat = tappedLat
                        mapCenterLon = tappedLon
                        onMapLocationTapped(tappedLat, tappedLon)
                    }
                }
        ) {
            // Read tileRevision to ensure redraw as tiles arrive
            @Suppress("UNUSED_VARIABLE")
            val rev = tileRevision

            val w = size.width
            val h = size.height
            val maxTileIndex = (1 shl zoom) - 1
            val centerTx = lonToTileX(mapCenterLon, zoom)
            val centerTy = latToTileY(mapCenterLat, zoom)
            val halfTilesW = (w / 2.0) / tileSizePx + 1.0
            val halfTilesH = (h / 2.0) / tileSizePx + 1.0

            val minTx = floor(centerTx - halfTilesW).toInt()
            val maxTx = ceil(centerTx + halfTilesW).toInt()
            val minTy = floor(centerTy - halfTilesH).toInt().coerceIn(0, maxTileIndex)
            val maxTy = ceil(centerTy + halfTilesH).toInt().coerceIn(0, maxTileIndex)

            val tileIntPx = tileSizePx.roundToInt() + 1

            // 1. Draw cached OSM map tiles
            for (ty in minTy..maxTy) {
                for (txRaw in minTx..maxTx) {
                    val tx = ((txRaw % (maxTileIndex + 1)) + (maxTileIndex + 1)) % (maxTileIndex + 1)
                    val screenX = ((txRaw - centerTx) * tileSizePx + w / 2f).roundToInt()
                    val screenY = ((ty - centerTy) * tileSizePx + h / 2f).roundToInt()
                    val img = OsmTileLoader.getCached(zoom, tx, ty)
                    if (img != null) {
                        drawImage(
                            image = img,
                            dstOffset = IntOffset(screenX, screenY),
                            dstSize = IntSize(tileIntPx, tileIntPx)
                        )
                    } else {
                        drawRect(
                            color = Color(0xFFE3E7E1),
                            topLeft = Offset(screenX.toFloat(), screenY.toFloat()),
                            size = androidx.compose.ui.geometry.Size(tileIntPx.toFloat(), tileIntPx.toFloat())
                        )
                    }
                }
            }

            // 2. Draw search radius circle around origin
            val originX = ((lonToTileX(originLon, zoom) - centerTx) * tileSizePx + w / 2f).toFloat()
            val originY = ((latToTileY(originLat, zoom) - centerTy) * tileSizePx + h / 2f).toFloat()
            val radiusPx = metersToPixels(radiusMeters.toDouble(), originLat, zoom, tileSizePx)
            if (radiusPx in 20f..w * 2.5f) {
                drawCircle(
                    color = EmeraldPrimary.copy(alpha = 0.06f),
                    radius = radiusPx,
                    center = Offset(originX, originY)
                )
                drawCircle(
                    color = EmeraldPrimary.copy(alpha = 0.28f),
                    radius = radiusPx,
                    center = Offset(originX, originY),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            // 3. Draw all mosque markers (selected one drawn last on top)
            for (m in mosques) {
                if (m.id == selectedMosqueId) continue
                val mx = ((lonToTileX(m.longitude, zoom) - centerTx) * tileSizePx + w / 2f).toFloat()
                val my = ((latToTileY(m.latitude, zoom) - centerTy) * tileSizePx + h / 2f).toFloat()
                if (mx in -40f..(w + 40f) && my in -40f..(h + 40f)) {
                    drawMosquePin(center = Offset(mx, my), isSelected = false)
                }
            }

            // 4. Draw user's current / tapped search origin blue dot
            drawCircle(
                color = Color(0xFF2563EB).copy(alpha = 0.22f),
                radius = 15.dp.toPx(),
                center = Offset(originX, originY)
            )
            drawCircle(
                color = Color.White,
                radius = 8.dp.toPx(),
                center = Offset(originX, originY)
            )
            drawCircle(
                color = Color(0xFF2563EB),
                radius = 5.5.dp.toPx(),
                center = Offset(originX, originY)
            )

            // 5. Draw selected mosque marker on top in warm bronze/gold
            selectedMosque?.let { sel ->
                val sx = ((lonToTileX(sel.longitude, zoom) - centerTx) * tileSizePx + w / 2f).toFloat()
                val sy = ((latToTileY(sel.latitude, zoom) - centerTy) * tileSizePx + h / 2f).toFloat()
                drawMosquePin(center = Offset(sx, sy), isSelected = true)
            }
        }

        // Top-left Zoom +/- & Recenter controls
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = Color.White.copy(alpha = 0.96f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFFD1D5DB)),
                shadowElevation = 3.dp
            ) {
                Column {
                    IconButton(
                        onClick = { zoom = (zoom + 1).coerceAtMost(18) },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = if (isArabic) "تكبير" else "Zoom in",
                            tint = Color(0xFF1F2937),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .padding(horizontal = 4.dp)
                            .background(Color(0xFFE5E7EB))
                            .size(width = 28.dp, height = 1.dp)
                    )
                    IconButton(
                        onClick = { zoom = (zoom - 1).coerceAtLeast(12) },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Remove,
                            contentDescription = if (isArabic) "تصغير" else "Zoom out",
                            tint = Color(0xFF1F2937),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Surface(
                color = Color.White.copy(alpha = 0.96f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFFD1D5DB)),
                shadowElevation = 3.dp
            ) {
                IconButton(
                    onClick = {
                        mapCenterLat = originLat
                        mapCenterLon = originLon
                        zoom = defaultZoom
                    },
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        Icons.Rounded.MyLocation,
                        contentDescription = if (isArabic) "توسيط الموقع" else "Center on location",
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Selected mosque floating pill at top-end when tapped
        if (selectedMosque != null) {
            Surface(
                color = Color(0xFF112A22).copy(alpha = 0.92f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFFD97706)),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isArabic) selectedMosque.nameAr else selectedMosque.nameEn,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isArabic) "${selectedMosque.distanceMeters} م" else "${selectedMosque.distanceMeters} m",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFCD34D)
                    )
                }
            }
        }

        // Map Attribution Pill (bottom-end)
        Surface(
            color = Color.White.copy(alpha = 0.88f),
            shape = RoundedCornerShape(topStart = 8.dp),
            modifier = Modifier.align(Alignment.BottomEnd)
        ) {
            Text(
                text = "© Esri • OpenStreetMap",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF374151),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

private fun DrawScope.drawMosquePin(center: Offset, isSelected: Boolean) {
    val outerR = if (isSelected) 16.dp.toPx() else 12.dp.toPx()
    val pinColor = if (isSelected) Color(0xFFB45309) else Color(0xFF166534)

    // Drop shadow
    drawCircle(
        color = Color.Black.copy(alpha = 0.22f),
        radius = outerR + 1.5.dp.toPx(),
        center = Offset(center.x, center.y + 1.5.dp.toPx())
    )
    if (isSelected) {
        drawCircle(
            color = Color(0xFFF59E0B).copy(alpha = 0.30f),
            radius = outerR + 5.dp.toPx(),
            center = center
        )
    }
    // White outer ring + colored fill
    drawCircle(color = Color.White, radius = outerR, center = center)
    drawCircle(color = pinColor, radius = outerR - 2.dp.toPx(), center = center)

    // Minimal crisp dome + arch silhouette inside the pin
    val s = if (isSelected) 1.25f else 0.95f
    val domePath = Path().apply {
        val baseY = center.y + 4.5f * s * density
        val topY = center.y - 5.5f * s * density
        val halfW = 5.5f * s * density
        moveTo(center.x - halfW, baseY)
        lineTo(center.x - halfW, center.y + 0.2f * s * density)
        cubicTo(
            center.x - halfW, center.y - 3.5f * s * density,
            center.x - 1.5f * s * density, topY,
            center.x, topY - 1.5f * s * density
        )
        cubicTo(
            center.x + 1.5f * s * density, topY,
            center.x + halfW, center.y - 3.5f * s * density,
            center.x + halfW, center.y + 0.2f * s * density
        )
        lineTo(center.x + halfW, baseY)
        close()
    }
    drawPath(domePath, color = Color.White)
}
