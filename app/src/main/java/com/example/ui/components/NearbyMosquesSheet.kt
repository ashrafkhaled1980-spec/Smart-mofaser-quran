package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.network.NearbyMosque
import com.example.data.network.NearbyMosquesRepository
import com.example.ui.NearbyMosquesUiState
import com.example.ui.theme.EmeraldPrimary
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearbyMosquesSheet(
    state: NearbyMosquesUiState,
    isArabic: Boolean,
    fallbackLat: Double,
    fallbackLon: Double,
    onSelectRadius: (Int) -> Unit,
    onRefreshGps: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedRadius by rememberSaveable { mutableIntStateOf(2000) }
    val activeRadius = when (state) {
        is NearbyMosquesUiState.Success -> state.radiusMeters
        is NearbyMosquesUiState.Error -> state.radiusMeters
        else -> selectedRadius
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Mosque, contentDescription = null, tint = EmeraldPrimary)
                        }
                    }
                    Column {
                        Text(
                            text = if (isArabic) "أقرب المساجد إليك" else "Nearest Mosques",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isArabic) "مرتبة من الأقرب مسافة بالمتر" else "Sorted strictly by closest distance",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = { onRefreshGps(selectedRadius) },
                    modifier = Modifier.testTag("refresh_mosques_gps_button")
                ) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = if (isArabic) "تحديث الموقع" else "Refresh location"
                    )
                }
            }

            // Radius Selector Chips (1km, 2km, 5km)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(1000, 2000, 5000).forEach { radius ->
                    val label = if (isArabic) "${radius / 1000} كم" else "${radius / 1000} km"
                    FilterChip(
                        selected = activeRadius == radius,
                        onClick = {
                            selectedRadius = radius
                            onSelectRadius(radius)
                        },
                        label = { Text(label) }
                    )
                }
            }

            // GPS Precision Indicator Banner
            when (state) {
                is NearbyMosquesUiState.Success -> {
                    GpsAccuracyBanner(
                        usedLiveGps = state.usedLiveGps,
                        accuracyMeters = state.accuracyMeters,
                        count = state.mosques.size,
                        isArabic = isArabic
                    )
                }
                is NearbyMosquesUiState.Error -> {
                    GpsAccuracyBanner(
                        usedLiveGps = state.usedLiveGps,
                        accuracyMeters = null,
                        count = null,
                        isArabic = isArabic
                    )
                }
                else -> Unit
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            when (state) {
                is NearbyMosquesUiState.Idle,
                is NearbyMosquesUiState.Loading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = if (isArabic) "جارٍ تحديد موقعك الدقيق والبحث عن أقرب المساجد..." else "Acquiring precise GPS & finding nearby mosques...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is NearbyMosquesUiState.Error -> {
                    Text(
                        text = state.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }

                is NearbyMosquesUiState.Success -> {
                    if (state.mosques.isEmpty()) {
                        Text(
                            text = if (isArabic) {
                                "لم يتم العثور على مساجد مسجلة ضمن نطاق ${state.radiusMeters / 1000} كم. جرّب نطاق 5 كم أو افتح خرائط جوجل."
                            } else {
                                "No mapped mosques found within ${state.radiusMeters / 1000} km. Try 5 km or open Google Maps."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(state.mosques, key = { it.id }) { mosque ->
                                MosqueResultRow(
                                    mosque = mosque,
                                    isArabic = isArabic,
                                    onDirectionsClick = {
                                        NearbyMosquesRepository.openMosqueDirections(context, mosque, isArabic)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Open Full Maps Search at the user's actual coordinates
            val mapLat = when (state) {
                is NearbyMosquesUiState.Success -> state.userLat
                is NearbyMosquesUiState.Error -> state.userLat
                else -> fallbackLat
            }
            val mapLon = when (state) {
                is NearbyMosquesUiState.Success -> state.userLon
                is NearbyMosquesUiState.Error -> state.userLon
                else -> fallbackLon
            }

            OutlinedButton(
                onClick = { NearbyMosquesRepository.openAllMosquesInMaps(context, mapLat, mapLon, isArabic) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_all_mosques_maps_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isArabic) "عرض جميع المساجد في خرائط جوجل" else "View All on Google Maps",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun GpsAccuracyBanner(
    usedLiveGps: Boolean,
    accuracyMeters: Int?,
    count: Int?,
    isArabic: Boolean
) {
    Surface(
        color = if (usedLiveGps) EmeraldPrimary.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            1.dp,
            if (usedLiveGps) EmeraldPrimary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    Icons.Rounded.GpsFixed,
                    contentDescription = null,
                    tint = if (usedLiveGps) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (usedLiveGps) {
                        if (isArabic) {
                            val accText = accuracyMeters?.let { " (دقة ±$it م)" } ?: ""
                            "موقعك الفعلي عبر GPS$accText"
                        } else {
                            val accText = accuracyMeters?.let { " (±${it}m)" } ?: ""
                            "Live device GPS$accText"
                        }
                    } else {
                        if (isArabic) {
                            "يستخدم إحداثيات المدينة — فعّل إذن الموقع لدقة الشارع"
                        } else {
                            "Using city center — enable GPS permission for street accuracy"
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (usedLiveGps) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (count != null) {
                Text(
                    text = if (isArabic) "$count مسجد" else "$count found",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun MosqueResultRow(
    mosque: NearbyMosque,
    isArabic: Boolean,
    onDirectionsClick: () -> Unit
) {
    val distLabel = if (mosque.distanceMeters < 1000) {
        if (isArabic) "${mosque.distanceMeters} م" else "${mosque.distanceMeters} m"
    } else {
        val km = ((mosque.distanceMeters / 100.0).roundToInt() / 10.0)
        if (isArabic) "$km كم" else "$km km"
    }
    val walkMinutes = max(1, (mosque.distanceMeters / 75.0).roundToInt())
    val walkLabel = if (isArabic) "~$walkMinutes د مشياً" else "~$walkMinutes min walk"

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = EmeraldPrimary.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = distLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )
                    Text(
                        text = walkLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isArabic) mosque.nameAr else mosque.nameEn,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!mosque.address.isNullOrBlank()) {
                    Text(
                        text = mosque.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Button(
                onClick = onDirectionsClick,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.height(40.dp)
            ) {
                Icon(
                    Icons.Rounded.Directions,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (isArabic) "اتجاه" else "Go",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
