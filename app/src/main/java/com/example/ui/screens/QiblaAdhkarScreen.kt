package com.example.ui.screens

import com.example.ui.components.AdhkarRemindersDialog

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppLanguage
import com.example.data.model.DhikrCategory
import com.example.data.seed.AdhkarAndNamesData
import com.example.ui.MainViewModel
import com.example.ui.UiStrings
import com.example.ui.components.NearbyMosquesSheet
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.EmeraldSuccess
import com.example.util.ArabicNormalizer
import com.example.util.PrayerTimeCalculator
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun QiblaAdhkarScreen(
    viewModel: MainViewModel,
    strings: UiStrings,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val nearbyMosquesState by viewModel.nearbyMosquesState.collectAsStateWithLifecycle()
    val isArabic = prefs.language == AppLanguage.AR
    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) }
    var showNearbyMosquesSheet by rememberSaveable { mutableStateOf(false) }

    val mosqueLocationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        showNearbyMosquesSheet = true
        viewModel.loadNearbyMosques(radiusMeters = 2000, forceRefreshGps = true)
    }

    fun openNearestMosques() {
        val fine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            showNearbyMosquesSheet = true
            viewModel.loadNearbyMosques(radiusMeters = 2000, forceRefreshGps = true)
        } else {
            mosqueLocationLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val qiblaBearing = remember(prefs.selectedCity) {
        PrayerTimeCalculator.calculateQiblaBearing(
            prefs.selectedCity.latitude,
            prefs.selectedCity.longitude
        )
    }
    val distanceKm = remember(prefs.selectedCity) {
        PrayerTimeCalculator.calculateDistanceToKaabaKm(
            prefs.selectedCity.latitude,
            prefs.selectedCity.longitude
        )
    }

    val subTabs = listOf(
        strings.tabHisnMuslim,
        strings.tabQiblaCompass,
        strings.tabTasbih,
        strings.tabNames99
    )

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            // Header Section (matching Screenshot 4)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.qiblaSectionTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                val cityLabel = if (isArabic) {
                    val countryPart = if (prefs.selectedCity.countryAr.isNotBlank()) " — ${prefs.selectedCity.countryAr}" else ""
                    "${prefs.selectedCity.nameAr}$countryPart • ${strings.qiblaDirection} ${qiblaBearing.roundToInt()}° • ${strings.distanceToKaaba} $distanceKm ${strings.kmUnit}"
                } else {
                    val countryPart = if (prefs.selectedCity.countryEn.isNotBlank()) " — ${prefs.selectedCity.countryEn}" else ""
                    "${prefs.selectedCity.nameEn}$countryPart • ${strings.qiblaDirection} ${qiblaBearing.roundToInt()}° • $distanceKm ${strings.kmUnit}"
                }
                Text(
                    text = cityLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Nearest Mosque on Map Button (aligned to end without fixed height clipping)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = { openNearestMosques() },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.heightIn(min = 40.dp)
                    ) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.nearestMosqueMap,
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // 4-Tab Segmented Container: 1 row on tablets, clean 2x2 grid on phones so no tab is clipped
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isWideLayout = maxWidth >= 520.dp
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val renderTab: @Composable (Int, String, Modifier) -> Unit = { index, title, tabMod ->
                            val selected = selectedSubTab == index
                            Surface(
                                color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                                shape = RoundedCornerShape(9.dp),
                                modifier = tabMod
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { selectedSubTab = index }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = title,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = if (isWideLayout) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (isWideLayout) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                subTabs.forEachIndexed { index, title ->
                                    renderTab(index, title, Modifier.weight(1f))
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                subTabs.chunked(2).forEachIndexed { rowIdx, pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        pair.forEachIndexed { colIdx, title ->
                                            val index = rowIdx * 2 + colIdx
                                            renderTab(index, title, Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            when (selectedSubTab) {
                0 -> HisnMuslimTab(viewModel = viewModel, isArabic = isArabic, strings = strings)
                1 -> QiblaCompassTab(
                    viewModel = viewModel,
                    isArabic = isArabic,
                    strings = strings,
                    onNearestMosqueClick = { openNearestMosques() }
                )
                2 -> TasbihTab(viewModel = viewModel, isArabic = isArabic, strings = strings)
                3 -> AllahNamesTab(isArabic = isArabic)
            }
        }
    }

    if (showNearbyMosquesSheet) {
        NearbyMosquesSheet(
            state = nearbyMosquesState,
            isArabic = isArabic,
            fallbackLat = prefs.selectedCity.latitude,
            fallbackLon = prefs.selectedCity.longitude,
            onSelectRadius = { radius ->
                viewModel.loadNearbyMosques(radiusMeters = radius, forceRefreshGps = false)
            },
            onRefreshGps = { radius ->
                viewModel.loadNearbyMosques(radiusMeters = radius, forceRefreshGps = true)
            },
            onSearchAtCoordinates = { radius, lat, lon ->
                viewModel.loadNearbyMosques(radiusMeters = radius, forceRefreshGps = false, customLat = lat, customLon = lon)
            },
            onDismiss = { showNearbyMosquesSheet = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HisnMuslimTab(
    viewModel: MainViewModel,
    isArabic: Boolean,
    strings: UiStrings
) {
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    var selectedCategory by rememberSaveable { mutableStateOf(DhikrCategory.MORNING) }
    var showAdhkarRemindersDialog by rememberSaveable { mutableStateOf(false) }
    val counts by viewModel.dhikrCounts.collectAsStateWithLifecycle()
    val isAudioPlaying by viewModel.audioHelper.isPlaying.collectAsStateWithLifecycle()
    val activeSpeechId by viewModel.audioHelper.activeSpeechId.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    val items = remember(selectedCategory) {
        AdhkarAndNamesData.adhkarList.filter { it.category == selectedCategory }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Daily Adhkar Reminders Banner Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showAdhkarRemindersDialog = true }
                    .testTag("open_adhkar_reminders_dialog_card")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isArabic) "تنبيهات أذكار الصباح والمساء" else "Morning & Evening Adhkar Reminders",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val morningTime = String.format(java.util.Locale.US, "%02d:%02d", prefs.morningAdhkarHour, prefs.morningAdhkarMinute)
                        val eveningTime = String.format(java.util.Locale.US, "%02d:%02d", prefs.eveningAdhkarHour, prefs.eveningAdhkarMinute)
                        Text(
                            text = if (isArabic) {
                                "الصباح: $morningTime (${if (prefs.morningAdhkarSpoken) "منطوقة" else "صامتة"}) • المساء: $eveningTime"
                            } else {
                                "Morning: $morningTime • Evening: $eveningTime"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 6 Adhkar Category Chips + Reset All Counters Button (matching Screenshot 4)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DhikrCategory.entries.forEach { cat ->
                        val selected = selectedCategory == cat
                        Surface(
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedCategory = cat }
                        ) {
                            Text(
                                text = if (isArabic) cat.nameAr else cat.nameEn,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = { viewModel.resetAllDhikr() },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.resetAllCounters, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        items(items, key = { it.id }) { dhikr ->
            val current = counts[dhikr.id] ?: 0
            val remaining = (dhikr.repeatCount - current).coerceAtLeast(0)
            val completed = remaining == 0

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (!completed) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.incrementDhikr(dhikr.id, dhikr.repeatCount)
                        }
                    },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (completed) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ),
                border = BorderStroke(
                    1.dp,
                    if (completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Top Metadata Row: Reference (start) + Listen (end) matching Screenshot 4
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isArabic) dhikr.referenceAr else dhikr.referenceEn,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        val isThisDhikrPlaying = isAudioPlaying && activeSpeechId == "dhikr_${dhikr.id}"
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    if (isThisDhikrPlaying) {
                                        viewModel.audioHelper.stopAll()
                                    } else {
                                        viewModel.playDhikr(dhikr)
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("dhikr_listen_${dhikr.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (isThisDhikrPlaying) strings.stopAudioTafsir else strings.listenLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isThisDhikrPlaying) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                imageVector = if (isThisDhikrPlaying) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                contentDescription = if (isThisDhikrPlaying) strings.stopAudioTafsir else strings.listenLabel,
                                tint = if (isThisDhikrPlaying) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Dhikr Amiri Text
                    Text(
                        text = dhikr.textAr,
                        fontFamily = AmiriFontFamily,
                        fontSize = 22.sp,
                        lineHeight = 38.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (!isArabic) {
                        Text(
                            text = dhikr.translationEn,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                    // Bottom Footer: Required Repeat + Green "Remaining: X" Pill (matching Screenshot 4)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.requiredRepeat}: ${dhikr.repeatCount}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )

                        Surface(
                            color = if (completed) EmeraldSuccess.copy(alpha = 0.22f) else MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(10.dp),
                            border = if (completed) BorderStroke(1.dp, EmeraldSuccess) else null,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (!completed) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.incrementDhikr(dhikr.id, dhikr.repeatCount)
                                    } else {
                                        viewModel.resetDhikr(dhikr.id)
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (completed) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = EmeraldSuccess,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = if (completed) {
                                        if (isArabic) "مكتمل" else "Done"
                                    } else {
                                        "${strings.remainingCount}: $remaining"
                                    },
                                    color = if (completed) EmeraldSuccess else Color.White,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdhkarRemindersDialog) {
        AdhkarRemindersDialog(
            prefs = prefs,
            isArabic = isArabic,
            onSaveMorning = { enabled, hour, minute, spoken ->
                viewModel.setMorningAdhkarSettings(enabled, hour, minute, spoken)
            },
            onSaveEvening = { enabled, hour, minute, spoken ->
                viewModel.setEveningAdhkarSettings(enabled, hour, minute, spoken)
            },
            onTestMorning = {
                viewModel.testAdhkarAlert(isMorning = true)
            },
            onTestEvening = {
                viewModel.testAdhkarAlert(isMorning = false)
            },
            onDismiss = { showAdhkarRemindersDialog = false }
        )
    }
}

@Composable
private fun QiblaCompassTab(
    viewModel: MainViewModel,
    isArabic: Boolean,
    strings: UiStrings,
    onNearestMosqueClick: () -> Unit
) {
    val context = LocalContext.current
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val qiblaBearing = remember(prefs.selectedCity) {
        PrayerTimeCalculator.calculateQiblaBearing(
            prefs.selectedCity.latitude,
            prefs.selectedCity.longitude
        )
    }
    val distanceKm = remember(prefs.selectedCity) {
        PrayerTimeCalculator.calculateDistanceToKaabaKm(
            prefs.selectedCity.latitude,
            prefs.selectedCity.longitude
        )
    }
    val declinationDeg = remember(prefs.selectedCity) {
        try {
            GeomagneticField(
                prefs.selectedCity.latitude.toFloat(),
                prefs.selectedCity.longitude.toFloat(),
                0f,
                System.currentTimeMillis()
            ).declination
        } catch (_: Exception) {
            0f
        }
    }

    var continuousAzimuth by remember { mutableFloatStateOf(0f) }
    var hasLiveSensor by remember { mutableStateOf(false) }

    DisposableEffect(context, declinationDeg) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val geoRotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
        val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        if (rotSensor == null && geoRotSensor == null && (accelSensor == null || magSensor == null)) {
            hasLiveSensor = false
            onDispose { }
        } else {
            val gravity = FloatArray(3)
            val geomagnetic = FloatArray(3)
            var hasGravity = false
            var hasMag = false
            var smoothSin = 0.0
            var smoothCos = 1.0
            var initialized = false

            fun pushHeading(rawMagneticDeg: Double) {
                val trueNorthDeg = (rawMagneticDeg + declinationDeg + 360.0) % 360.0
                val rad = Math.toRadians(trueNorthDeg)
                val alpha = 0.22
                if (!initialized) {
                    smoothSin = sin(rad)
                    smoothCos = cos(rad)
                    initialized = true
                } else {
                    smoothSin = smoothSin * (1.0 - alpha) + sin(rad) * alpha
                    smoothCos = smoothCos * (1.0 - alpha) + cos(rad) * alpha
                }
                val filteredDeg = ((Math.toDegrees(atan2(smoothSin, smoothCos)) + 360.0) % 360.0).toFloat()
                // Unwrap angle smoothly to prevent 360 -> 0 backward spin
                val currentWrapped = ((continuousAzimuth % 360f) + 360f) % 360f
                var delta = filteredDeg - currentWrapped
                if (delta > 180f) delta -= 360f
                if (delta < -180f) delta += 360f
                continuousAzimuth += delta
                hasLiveSensor = true
            }

            fun extractHeadingFromRotationMatrix(rMat: FloatArray): Double {
                val orientation = FloatArray(3)
                SensorManager.getOrientation(rMat, orientation)
                // Automatic tilt compensation when device is held upright (>45 deg pitch)
                val pitchDeg = abs(Math.toDegrees(orientation[1].toDouble()))
                return if (pitchDeg > 45.0) {
                    val remapped = FloatArray(9)
                    SensorManager.remapCoordinateSystem(
                        rMat,
                        SensorManager.AXIS_X,
                        SensorManager.AXIS_Z,
                        remapped
                    )
                    SensorManager.getOrientation(remapped, orientation)
                    (Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0
                } else {
                    (Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0
                }
            }

            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    when (event.sensor.type) {
                        Sensor.TYPE_ROTATION_VECTOR,
                        Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> {
                            val rMat = FloatArray(9)
                            SensorManager.getRotationMatrixFromVector(rMat, event.values)
                            pushHeading(extractHeadingFromRotationMatrix(rMat))
                        }
                        Sensor.TYPE_ACCELEROMETER -> {
                            val alpha = 0.25f
                            for (i in 0..2) {
                                gravity[i] = if (!hasGravity) event.values[i] else gravity[i] * (1f - alpha) + event.values[i] * alpha
                            }
                            hasGravity = true
                        }
                        Sensor.TYPE_MAGNETIC_FIELD -> {
                            val alpha = 0.25f
                            for (i in 0..2) {
                                geomagnetic[i] = if (!hasMag) event.values[i] else geomagnetic[i] * (1f - alpha) + event.values[i] * alpha
                            }
                            hasMag = true
                            if (hasGravity) {
                                val rMat = FloatArray(9)
                                val iMat = FloatArray(9)
                                if (SensorManager.getRotationMatrix(rMat, iMat, gravity, geomagnetic)) {
                                    pushHeading(extractHeadingFromRotationMatrix(rMat))
                                }
                            }
                        }
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }

            when {
                rotSensor != null -> sensorManager.registerListener(listener, rotSensor, SensorManager.SENSOR_DELAY_GAME)
                geoRotSensor != null -> sensorManager.registerListener(listener, geoRotSensor, SensorManager.SENSOR_DELAY_GAME)
                else -> {
                    sensorManager.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_UI)
                    sensorManager.registerListener(listener, magSensor, SensorManager.SENSOR_DELAY_UI)
                }
            }
            onDispose { sensorManager.unregisterListener(listener) }
        }
    }

    val wrappedAzimuth = ((continuousAzimuth % 360f) + 360f) % 360f
    val diffToQibla = ((qiblaBearing - wrappedAzimuth + 540.0) % 360.0) - 180.0
    val isAligned = hasLiveSensor && abs(diffToQibla) <= 6.0

    val animatedDialRotation by animateFloatAsState(
        targetValue = -continuousAzimuth,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "qiblaDial"
    )
    val animatedNeedleRotation by animateFloatAsState(
        targetValue = qiblaBearing.toFloat() - continuousAzimuth,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "qiblaNeedle"
    )

    val dialGold = MaterialTheme.colorScheme.secondary
    val dialPrimary = MaterialTheme.colorScheme.primary
    val needleColor = if (isAligned) EmeraldSuccess else MaterialTheme.colorScheme.secondary
    val textMeasurer = rememberTextMeasurer()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(
                1.5.dp,
                if (isAligned) EmeraldSuccess else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (isArabic) prefs.selectedCity.nameAr else prefs.selectedCity.nameEn,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                Text(
                    text = if (isAligned) {
                        if (isArabic) "أنت متجه نحو القبلة المشرفة" else "Aligned with Qibla"
                    } else {
                        "${strings.qiblaDirection}: ${qiblaBearing.roundToInt()}°"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isAligned) EmeraldSuccess else MaterialTheme.colorScheme.onSurface
                )

                // Live Auto-Active Compass Dial Canvas (no manual calibration required)
                Canvas(modifier = Modifier.size(240.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.minDimension * 0.43f

                    drawCircle(
                        color = dialGold.copy(alpha = 0.2f),
                        radius = radius + 12.dp.toPx(),
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = if (isAligned) EmeraldSuccess else dialPrimary,
                        radius = radius,
                        center = center,
                        style = Stroke(width = 4.dp.toPx())
                    )

                    rotate(animatedDialRotation, pivot = center) {
                        for (deg in 0 until 360 step 15) {
                            val rad = Math.toRadians(deg.toDouble())
                            val inner = if (deg % 90 == 0) radius - 16.dp.toPx() else radius - 8.dp.toPx()
                            val start = Offset(
                                center.x + (inner * sin(rad)).toFloat(),
                                center.y - (inner * cos(rad)).toFloat()
                            )
                            val end = Offset(
                                center.x + (radius * sin(rad)).toFloat(),
                                center.y - (radius * cos(rad)).toFloat()
                            )
                            drawLine(
                                color = if (deg == 0) Color(0xFFD32F2F) else dialGold,
                                start = start,
                                end = end,
                                strokeWidth = if (deg % 90 == 0) 3.dp.toPx() else 1.5.dp.toPx()
                            )
                        }
                        val cardinals = listOf(0 to "N", 90 to "E", 180 to "S", 270 to "W")
                        cardinals.forEach { (deg, label) ->
                            val rad = Math.toRadians(deg.toDouble())
                            val labelDist = radius - 28.dp.toPx()
                            val measured = textMeasurer.measure(
                                text = label,
                                style = TextStyle(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (deg == 0) Color(0xFFD32F2F) else dialGold
                                )
                            )
                            val lx = center.x + (labelDist * sin(rad)).toFloat() - measured.size.width / 2f
                            val ly = center.y - (labelDist * cos(rad)).toFloat() - measured.size.height / 2f
                            drawText(textLayoutResult = measured, topLeft = Offset(lx, ly))
                        }
                    }

                    rotate(animatedNeedleRotation, pivot = center) {
                        val needlePath = Path().apply {
                            moveTo(center.x, center.y - radius * 0.78f)
                            lineTo(center.x - 14.dp.toPx(), center.y + 16.dp.toPx())
                            lineTo(center.x, center.y + 4.dp.toPx())
                            lineTo(center.x + 14.dp.toPx(), center.y + 16.dp.toPx())
                            close()
                        }
                        drawPath(needlePath, color = needleColor)
                        drawRect(
                            color = Color(0xFF1A1A1A),
                            topLeft = Offset(center.x - 9.dp.toPx(), center.y - radius * 0.88f),
                            size = androidx.compose.ui.geometry.Size(18.dp.toPx(), 18.dp.toPx())
                        )
                        drawRect(
                            color = dialGold,
                            topLeft = Offset(center.x - 9.dp.toPx(), center.y - radius * 0.83f),
                            size = androidx.compose.ui.geometry.Size(18.dp.toPx(), 3.dp.toPx())
                        )
                    }
                    drawCircle(color = dialPrimary, radius = 8.dp.toPx(), center = center)
                }

                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "${strings.distanceToKaaba}: $distanceKm ${strings.kmUnit}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                Button(
                    onClick = onNearestMosqueClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Mosque, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.nearestMosqueMap, maxLines = 1)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TasbihTab(
    viewModel: MainViewModel,
    isArabic: Boolean,
    strings: UiStrings
) {
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val currentCount by viewModel.tasbihCurrentCount.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    val preset = AdhkarAndNamesData.tasbihPresets.getOrElse(prefs.tasbihSelectedPresetIndex) {
        AdhkarAndNamesData.tasbihPresets.first()
    }
    val target = prefs.tasbihCycleTarget
    val progress = if (target > 0) (currentCount.toFloat() / target).coerceIn(0f, 1f) else 1f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AdhkarAndNamesData.tasbihPresets.forEachIndexed { idx, pair ->
                FilterChip(
                    selected = prefs.tasbihSelectedPresetIndex == idx,
                    onClick = { viewModel.setTasbihPreset(idx) },
                    label = { Text(if (isArabic) pair.first else pair.second) }
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = strings.cycleTarget,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            listOf(33, 99, 100, 0).forEach { c ->
                FilterChip(
                    selected = target == c,
                    onClick = { viewModel.setTasbihCycleTarget(c) },
                    label = { Text(if (c == 0) strings.openCycle else "$c") }
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = if (isArabic) preset.first else "${preset.first} (${preset.second})",
                    fontFamily = AmiriFontFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(210.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.incrementTasbih()
                        }
                        .testTag("tasbih_tap_button")
                ) {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.size(205.dp),
                        strokeWidth = 10.dp,
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(168.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "$currentCount",
                                style = MaterialTheme.typography.displayLarge.copy(fontSize = 48.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (target > 0) {
                                Text(
                                    text = "/ $target",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.TouchApp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "${strings.totalTasbih}: ${prefs.tasbihTotalCount}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                    OutlinedButton(onClick = { viewModel.resetTasbihCycle() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.resetCounter)
                    }
                }
            }
        }
    }
}

@Composable
private fun AllahNamesTab(isArabic: Boolean) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(query) {
        val q = ArabicNormalizer.stripDiacritics(query).lowercase()
        if (q.isEmpty()) AdhkarAndNamesData.allahNames
        else AdhkarAndNamesData.allahNames.filter {
            ArabicNormalizer.stripDiacritics(it.arabic).contains(q) ||
                it.transliteration.lowercase().contains(q) ||
                it.meaningAr.contains(q) ||
                it.meaningEn.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(if (isArabic) "ابحث في أسماء الله الحسنى (99 اسماً)..." else "Search 99 Names of Allah...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true
        )

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(filtered, key = { it.number }) { name ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${name.number}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Text(
                                text = name.transliteration,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Text(
                            text = name.arabic,
                            fontFamily = AmiriFontFamily,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (isArabic) name.meaningAr else name.meaningEn,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
