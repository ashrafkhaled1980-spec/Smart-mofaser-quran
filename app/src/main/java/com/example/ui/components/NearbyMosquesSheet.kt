package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.network.NearbyMosque
import com.example.data.network.NearbyMosquesRepository
import com.example.ui.NearbyMosquesUiState
import com.example.ui.theme.EmeraldPrimary
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NearbyMosquesSheet(
    state: NearbyMosquesUiState,
    isArabic: Boolean,
    fallbackLat: Double,
    fallbackLon: Double,
    onSelectRadius: (Int) -> Unit,
    onRefreshGps: (Int) -> Unit,
    onSearchAtCoordinates: (Int, Double, Double) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var selectedRadius by rememberSaveable { mutableIntStateOf(2000) }
    var filterQuery by rememberSaveable { mutableStateOf("") }
    var selectedMosqueId by rememberSaveable { mutableStateOf<String?>(null) }
    var showRadiusMenu by remember { mutableStateOf(false) }

    var pinnedLat by remember { mutableDoubleStateOf(fallbackLat) }
    var pinnedLon by remember { mutableDoubleStateOf(fallbackLon) }
    var hasCustomPin by remember { mutableStateOf(false) }

    LaunchedEffect(state) {
        when (state) {
            is NearbyMosquesUiState.Success -> {
                selectedRadius = state.radiusMeters
                pinnedLat = state.userLat
                pinnedLon = state.userLon
                hasCustomPin = state.isCustomPin
                if (state.mosques.none { it.id == selectedMosqueId }) {
                    selectedMosqueId = state.mosques.firstOrNull()?.id
                }
            }
            is NearbyMosquesUiState.Error -> {
                selectedRadius = state.radiusMeters
                pinnedLat = state.userLat
                pinnedLon = state.userLon
                hasCustomPin = state.isCustomPin
            }
            else -> Unit
        }
    }

    val allMosques = (state as? NearbyMosquesUiState.Success)?.mosques.orEmpty()
    val filteredMosques = remember(allMosques, filterQuery) {
        val q = filterQuery.trim().lowercase()
        if (q.isBlank()) allMosques else {
            allMosques.filter { m ->
                m.nameAr.lowercase().contains(q) ||
                    m.nameEn.lowercase().contains(q) ||
                    (m.address?.lowercase()?.contains(q) == true)
            }
        }
    }

    val activeLat = when (state) {
        is NearbyMosquesUiState.Success -> state.userLat
        is NearbyMosquesUiState.Error -> state.userLat
        else -> pinnedLat
    }
    val activeLon = when (state) {
        is NearbyMosquesUiState.Success -> state.userLon
        is NearbyMosquesUiState.Error -> state.userLon
        else -> pinnedLon
    }
    val locationLabel = when (state) {
        is NearbyMosquesUiState.Success -> state.locationLabel
        is NearbyMosquesUiState.Error -> state.locationLabel
        else -> ""
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .fillMaxHeight(0.94f)
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val mapHeight = if (maxHeight >= 760.dp) 310.dp else 230.dp

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 1. Header: Title, City/Map Tap Hint, Auto-GPS & Close
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = EmeraldPrimary.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.LocationOn,
                                            contentDescription = null,
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = if (isArabic) "المساجد القريبة" else "Nearby Mosques",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val sub = buildString {
                                        if (locationLabel.isNotBlank()) {
                                            append(locationLabel)
                                            append(" • ")
                                        }
                                        append(
                                            if (isArabic) "انقر على الخريطة لتعديل موقعك"
                                            else "Tap map to adjust your location"
                                        )
                                    }
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        hasCustomPin = false
                                        onRefreshGps(selectedRadius)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .height(36.dp)
                                        .testTag("refresh_mosques_gps_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.GpsFixed,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (isArabic) "تحديد موقعي" else "Auto GPS",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EmeraldPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = if (isArabic) "إغلاق" else "Close"
                                    )
                                }
                            }
                        }

                        // 2. Controls Row: Refresh Search + Radius Dropdown + Text Filter
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (hasCustomPin) {
                                        onSearchAtCoordinates(selectedRadius, pinnedLat, pinnedLon)
                                    } else {
                                        onSelectRadius(selectedRadius)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.height(44.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (isArabic) "تحديث البحث" else "Search",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            Box {
                                OutlinedButton(
                                    onClick = { showRadiusMenu = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.height(44.dp)
                                ) {
                                    Text(
                                        text = if (isArabic) "نطاق ${selectedRadius / 1000} كم ▾" else "${selectedRadius / 1000} km ▾",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                DropdownMenu(
                                    expanded = showRadiusMenu,
                                    onDismissRequest = { showRadiusMenu = false }
                                ) {
                                    listOf(1000, 2000, 3000, 5000).forEach { r ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(if (isArabic) "نطاق ${r / 1000} كم" else "Radius ${r / 1000} km")
                                            },
                                            onClick = {
                                                selectedRadius = r
                                                showRadiusMenu = false
                                                if (hasCustomPin) {
                                                    onSearchAtCoordinates(r, pinnedLat, pinnedLon)
                                                } else {
                                                    onSelectRadius(r)
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = filterQuery,
                                onValueChange = { filterQuery = it },
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        text = if (isArabic) "تصفية باسم المسجد أو الحي..." else "Filter by mosque or street...",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                trailingIcon = {
                                    if (filterQuery.isNotEmpty()) {
                                        IconButton(onClick = { filterQuery = "" }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                textStyle = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .weight(1f, fill = true)
                                    .widthIn(min = 180.dp)
                            )
                        }

                        // 3. Interactive OpenStreetMap View + OSM Attribution Bar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(mapHeight)
                        ) {
                            OsmInteractiveMap(
                                originLat = activeLat,
                                originLon = activeLon,
                                mosques = filteredMosques,
                                selectedMosqueId = selectedMosqueId,
                                radiusMeters = selectedRadius,
                                isArabic = isArabic,
                                onMosqueSelected = { mosque ->
                                    selectedMosqueId = mosque.id
                                    val idx = filteredMosques.indexOfFirst { it.id == mosque.id }
                                    if (idx >= 0) {
                                        scope.launch { listState.animateScrollToItem(idx) }
                                    }
                                },
                                onMapLocationTapped = { tappedLat, tappedLon ->
                                    pinnedLat = tappedLat
                                    pinnedLon = tappedLon
                                    hasCustomPin = true
                                    selectedMosqueId = null
                                    onSearchAtCoordinates(selectedRadius, tappedLat, tappedLon)
                                },
                                modifier = Modifier.fillMaxSize()
                            )

                            if (state is NearbyMosquesUiState.Loading) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                    shape = RoundedCornerShape(12.dp),
                                    shadowElevation = 4.dp,
                                    modifier = Modifier.align(Alignment.Center)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Text(
                                            text = if (isArabic) "جارٍ جلب المساجد..." else "Loading mosques...",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }

                        // Map footer bar (View area in OSM + count + GPS badge)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { NearbyMosquesRepository.openAreaInOsm(context, activeLat, activeLon) }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.OpenInNew,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isArabic) "عرض المنطقة في OSM" else "View area in OSM",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            val statusChip = when (state) {
                                is NearbyMosquesUiState.Success -> {
                                    val acc = state.accuracyMeters?.let { " ±${it}م" } ?: ""
                                    val countTxt = if (isArabic) "${filteredMosques.size} مسجد" else "${filteredMosques.size} mosques"
                                    val gpsTxt = when {
                                        state.isCustomPin -> if (isArabic) "نقطة محددة" else "Custom pin"
                                        state.usedLiveGps -> if (isArabic) "GPS$acc" else "GPS$acc"
                                        else -> if (isArabic) "مركز المدينة" else "City center"
                                    }
                                    "$countTxt • $gpsTxt"
                                }
                                else -> if (isArabic) "Overpass API • OpenStreetMap" else "Overpass API • OpenStreetMap"
                            }
                            Text(
                                text = statusChip,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                        // 4. Numbered Closest Mosques List
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            when (state) {
                                is NearbyMosquesUiState.Idle,
                                is NearbyMosquesUiState.Loading -> {
                                    if (allMosques.isEmpty()) {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text(
                                                text = if (isArabic) "جارٍ تحديد أقرب المساجد على الخريطة..." else "Finding closest mosques on map...",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                is NearbyMosquesUiState.Error -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = state.message,
                                            color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }

                                is NearbyMosquesUiState.Success -> {
                                    if (filteredMosques.isEmpty()) {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text(
                                                text = if (isArabic) {
                                                    "لا توجد مساجد مطابقة في نطاق ${selectedRadius / 1000} كم. جرّب توسيع النطاق أو مسح التصفية."
                                                } else {
                                                    "No matching mosques within ${selectedRadius / 1000} km. Try widening radius or clearing filter."
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    } else {
                                        LazyColumn(
                                            state = listState,
                                            modifier = Modifier.fillMaxSize(),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            itemsIndexed(filteredMosques, key = { _, m -> m.id }) { index, mosque ->
                                                MosqueResultRow(
                                                    indexNumber = index + 1,
                                                    mosque = mosque,
                                                    isSelected = mosque.id == selectedMosqueId,
                                                    isArabic = isArabic,
                                                    onCardClick = { selectedMosqueId = mosque.id },
                                                    onDirectionsClick = {
                                                        NearbyMosquesRepository.openMosqueDirections(context, mosque, isArabic)
                                                    },
                                                    onOsmClick = {
                                                        NearbyMosquesRepository.openMosqueInOsm(context, mosque)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Secondary external Google Maps link
                        TextButton(
                            onClick = { NearbyMosquesRepository.openAllMosquesInMaps(context, activeLat, activeLon, isArabic) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .testTag("open_all_mosques_maps_button")
                        ) {
                            Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isArabic) "فتح المنطقة في خرائط جوجل" else "Open area in Google Maps",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MosqueResultRow(
    indexNumber: Int,
    mosque: NearbyMosque,
    isSelected: Boolean,
    isArabic: Boolean,
    onCardClick: () -> Unit,
    onDirectionsClick: () -> Unit,
    onOsmClick: () -> Unit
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
        color = if (isSelected) EmeraldPrimary.copy(alpha = 0.09f) else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onCardClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = if (isSelected) EmeraldPrimary else EmeraldPrimary.copy(alpha = 0.12f),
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
                        color = if (isSelected) Color.White else EmeraldPrimary
                    )
                    Text(
                        text = walkLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "$indexNumber. ${if (isArabic) mosque.nameAr else mosque.nameEn}",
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
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onOsmClick)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "OpenStreetMap",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldPrimary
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
                    Icons.Rounded.NearMe,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (isArabic) "الاتجاهات" else "Go",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
