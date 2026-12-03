package com.example.ui.screens

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.notifications.PrayerAlarmScheduler
import com.example.notifications.PrayerSilentScheduler
import com.example.data.local.BookmarkEntity
import com.example.data.local.UserPrefsState
import com.example.data.model.AdhanFormat
import com.example.data.model.AppLanguage
import com.example.data.model.AsrMadhab
import com.example.data.model.BookmarkType
import com.example.data.model.CalculationMethod
import com.example.data.model.CityInfo
import com.example.data.model.MuadhinVoice
import com.example.data.model.PrayerTimeEntry
import com.example.data.model.PrayerTimesResult
import com.example.data.model.PrayerType
import com.example.data.seed.CitiesData
import com.example.data.seed.QuranMetadata
import com.example.ui.AppTab
import com.example.ui.MainViewModel
import com.example.ui.UiStrings
import com.example.ui.components.NearbyMosquesSheet
import com.example.ui.components.SectionHeaderPill
import com.example.ui.theme.AmiriFontFamily
import com.example.util.PrayerTimeCalculator
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MuadhinScreen(
    viewModel: MainViewModel,
    strings: UiStrings,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val nowMillis by viewModel.nowMillis.collectAsStateWithLifecycle()
    val prayerResult by viewModel.prayerResult.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val isAudioPlaying by viewModel.audioHelper.isPlaying.collectAsStateWithLifecycle()
    val gpsLoading by viewModel.gpsLoading.collectAsStateWithLifecycle()
    val gpsMessage by viewModel.gpsMessage.collectAsStateWithLifecycle()
    val nearbyMosquesState by viewModel.nearbyMosquesState.collectAsStateWithLifecycle()

    // Collapsed by default per user requirement
    var settingsExpanded by rememberSaveable { mutableStateOf(false) }
    var showCitySheet by rememberSaveable { mutableStateOf(false) }
    var showNearbyMosquesSheet by rememberSaveable { mutableStateOf(false) }
    var citySearchQuery by rememberSaveable { mutableStateOf("") }

    val isArabic = prefs.language == AppLanguage.AR
    val lifecycleOwner = LocalLifecycleOwner.current

    fun checkPostNotificationsGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    var notificationsPermGranted by remember { mutableStateOf(checkPostNotificationsGranted()) }
    var exactAlarmPermGranted by remember {
        mutableStateOf(PrayerAlarmScheduler.canScheduleExactPrayerAlarms(context))
    }
    var batteryOptIgnored by remember {
        mutableStateOf(PrayerAlarmScheduler.isIgnoringBatteryOptimizations(context))
    }
    var dndPolicyGranted by remember {
        mutableStateOf(PrayerSilentScheduler.hasNotificationPolicyAccess(context))
    }
    var isSilencedByApp by remember {
        mutableStateOf(PrayerSilentScheduler.isCurrentlySilencedByApp(context))
    }
    var promptedNotifOnLaunch by rememberSaveable { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) viewModel.detectGpsLocation()
    }

    val mosqueLocationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        showNearbyMosquesSheet = true
        viewModel.loadNearbyMosques(radiusMeters = 2000, forceRefreshGps = true)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsPermGranted = granted
        viewModel.setNotificationsEnabled(granted)
        if (granted) viewModel.rescheduleAlarms()
        if (PrayerAlarmScheduler.shouldPromptBatteryOptOnInstall(context)) {
            PrayerAlarmScheduler.markBatteryOptPrompted(context)
            PrayerAlarmScheduler.requestIgnoreBatteryOptimizations(context)
        }
    }

    val salawatPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsPermGranted = granted
        if (granted) {
            viewModel.setSalawatSettings(true, prefs.salawatIntervalHours)
        }
    }

    // Request Android 13+ POST_NOTIFICATIONS and Battery Optimization bypass on first install
    LaunchedEffect(prefs.notificationsEnabled) {
        notificationsPermGranted = checkPostNotificationsGranted()
        exactAlarmPermGranted = PrayerAlarmScheduler.canScheduleExactPrayerAlarms(context)
        batteryOptIgnored = PrayerAlarmScheduler.isIgnoringBatteryOptimizations(context)
        if (prefs.notificationsEnabled && !notificationsPermGranted && !promptedNotifOnLaunch &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            promptedNotifOnLaunch = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (PrayerAlarmScheduler.shouldPromptBatteryOptOnInstall(context)) {
            PrayerAlarmScheduler.markBatteryOptPrompted(context)
            PrayerAlarmScheduler.requestIgnoreBatteryOptimizations(context)
        }
    }

    // Refresh permission states and re-schedule exact alarms whenever user returns from Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsPermGranted = checkPostNotificationsGranted()
                exactAlarmPermGranted = PrayerAlarmScheduler.canScheduleExactPrayerAlarms(context)
                batteryOptIgnored = PrayerAlarmScheduler.isIgnoringBatteryOptimizations(context)
                dndPolicyGranted = PrayerSilentScheduler.hasNotificationPolicyAccess(context)
                viewModel.rescheduleAlarms()
                isSilencedByApp = PrayerSilentScheduler.isCurrentlySilencedByApp(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Date + City + Action Row (Nearest Mosque, GPS, Light/Dark)
            item {
                LocationAndDateBar(
                    prefs = prefs,
                    nowMillis = nowMillis,
                    strings = strings,
                    gpsLoading = gpsLoading,
                    gpsMessage = gpsMessage,
                    onCityClick = { showCitySheet = true },
                    onGpsClick = {
                        val fine = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.ACCESS_FINE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        val coarse = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        if (fine || coarse) viewModel.detectGpsLocation()
                        else locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                Manifest.permission.ACCESS_FINE_LOCATION
                            )
                        )
                    },
                    onNearestMosqueClick = {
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
                    },
                    onToggleTheme = { viewModel.toggleDarkTheme() }
                )
            }

            if (prefs.notificationsEnabled && (!notificationsPermGranted || !exactAlarmPermGranted || !batteryOptIgnored)) {
                item {
                    AlarmPermissionWarningBanner(
                        needsNotifications = !notificationsPermGranted,
                        needsExactAlarm = !exactAlarmPermGranted,
                        needsBatteryExemption = !batteryOptIgnored,
                        isArabic = isArabic,
                        onGrantNotifications = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onOpenNotificationSettings = {
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            }
                            context.startActivity(intent)
                        },
                        onGrantExactAlarm = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                val intent = Intent(
                                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    Uri.parse("package:${context.packageName}")
                                )
                                context.startActivity(intent)
                            }
                        },
                        onGrantBatteryExemption = {
                            PrayerAlarmScheduler.requestIgnoreBatteryOptimizations(context)
                        }
                    )
                }
            }

            // 2. Prayer Times Card (Countdown header, 3x2 Grid, Gear Settings Bar, Astro Footer)
            item {
                PrayerHeroCard(
                    prefs = prefs,
                    prayerResult = prayerResult,
                    nowMillis = nowMillis,
                    strings = strings,
                    settingsExpanded = settingsExpanded,
                    isAudioPlaying = isAudioPlaying,
                    citySearchQuery = citySearchQuery,
                    onCitySearchChange = { citySearchQuery = it },
                    onToggleSettings = { settingsExpanded = !settingsExpanded },
                    onTogglePreAlertPrayer = { viewModel.togglePreAlertForPrayer(it) },
                    onToggleAdhanPrayer = { viewModel.toggleAdhanForPrayer(it) },
                    onSelectPreMinutes = { viewModel.setPrePrayerMinutes(it) },
                    onSetAllPreAlerts = { viewModel.setAllPreAlerts(it) },
                    onTestPreAlert = { viewModel.audioHelper.playPrePrayerChime(prayerResult.nextPrayer.nameAr) },
                    onSelectVoice = { viewModel.setMuadhinVoice(it) },
                    onSelectFormat = { viewModel.setAdhanFormat(it) },
                    onSetAllAdhan = { viewModel.setAllAdhan(it) },
                    onTestAdhan = {
                        viewModel.audioHelper.playAdhan(
                            prefs.muadhinVoice,
                            prefs.adhanFormat,
                            prayerResult.nextPrayer.nameAr
                        )
                    },
                    onStopAudio = { viewModel.audioHelper.stopAll() },
                    onToggleNotifications = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.setNotificationsEnabled(true)
                            }
                        } else {
                            viewModel.setNotificationsEnabled(enabled)
                        }
                    },
                    onToggleSalawat = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) {
                                salawatPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.setSalawatSettings(true, prefs.salawatIntervalHours)
                            }
                        } else {
                            viewModel.setSalawatSettings(enabled, prefs.salawatIntervalHours)
                        }
                    },
                    onSelectSalawatInterval = { hours ->
                        viewModel.setSalawatSettings(prefs.salawatReminderEnabled, hours)
                    },
                    onTestSalawat = { viewModel.testSalawatAlert() },
                    dndPolicyGranted = dndPolicyGranted,
                    isSilencedByApp = isSilencedByApp,
                    onTogglePrayerSilent = { enabled ->
                        viewModel.setPrayerSilentModeEnabled(enabled)
                        if (enabled && !PrayerSilentScheduler.hasNotificationPolicyAccess(context)) {
                            PrayerSilentScheduler.openNotificationPolicySettings(context)
                        }
                        isSilencedByApp = PrayerSilentScheduler.isCurrentlySilencedByApp(context)
                    },
                    onGrantDndPermission = {
                        PrayerSilentScheduler.openNotificationPolicySettings(context)
                    },
                    onRestoreSilentNow = {
                        viewModel.restorePhoneFromPrayerSilent()
                        isSilencedByApp = PrayerSilentScheduler.isCurrentlySilencedByApp(context)
                    },
                    onSelectCity = { viewModel.selectCity(it) },
                    onSelectMethod = { viewModel.setCalculationMethod(it) },
                    onSelectMadhab = { viewModel.setAsrMadhab(it) }
                )
            }

            // 3. Last Reading Position Card (matching screenshot)
            item {
                val surahMeta = QuranMetadata.surahByNumber(prefs.lastReadSurah)
                val juzMeta = QuranMetadata.juzForPage(prefs.lastReadPage)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = strings.lastReadTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isArabic) {
                                "سُورَةُ ${surahMeta.nameAr} • ${strings.ayahLabel} ${prefs.lastReadAyah}"
                            } else {
                                "${surahMeta.nameEn} • ${strings.ayahLabel} ${prefs.lastReadAyah}"
                            },
                            fontFamily = AmiriFontFamily,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isArabic) {
                                "${juzMeta.nameAr} • المحفوظات: ${bookmarks.size}"
                            } else {
                                "${juzMeta.nameEn} • Bookmarks: ${bookmarks.size}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.setMushafStudyMode(false)
                                    viewModel.openPageInMushaf(prefs.lastReadPage)
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 42.dp)
                                    .testTag("continue_reading_button")
                            ) {
                                Text(
                                    text = strings.openInMushaf,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            OutlinedButton(
                                onClick = { viewModel.selectTab(AppTab.QIBLA_ADHKAR) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.heightIn(min = 42.dp)
                            ) {
                                Text(
                                    text = strings.adhkarAndQibla,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // 4. Khatma Tracker (30 Juz)
            item {
                KhatmaTrackerCard(
                    completedJuz = prefs.completedJuz,
                    isArabic = isArabic,
                    strings = strings,
                    onToggleJuz = { viewModel.toggleKhatmaJuz(it) }
                )
            }

            // 5. Saved Bookmarks
            item {
                BookmarksSectionCard(
                    bookmarks = bookmarks,
                    isArabic = isArabic,
                    strings = strings,
                    onOpenBookmark = {
                        viewModel.setMushafStudyMode(false)
                        viewModel.openPageInMushaf(it.pageNumber)
                    },
                    onDeleteBookmark = { viewModel.deleteBookmark(it.id) }
                )
            }
        }
    }

    if (showCitySheet) {
        var sheetSearch by rememberSaveable { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { showCitySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.changeCity,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = sheetSearch,
                    onValueChange = { sheetSearch = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("city_search_sheet_input"),
                    placeholder = { Text(strings.searchCityHint) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true
                )
                val filtered = remember(sheetSearch) {
                    val q = sheetSearch.trim().lowercase()
                    if (q.isEmpty()) CitiesData.cities
                    else CitiesData.cities.filter {
                        it.nameAr.contains(q) || it.nameEn.lowercase().contains(q) ||
                            it.countryAr.contains(q) || it.countryEn.lowercase().contains(q)
                    }
                }
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.id }) { city ->
                        val selected = city.id == prefs.selectedCity.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.selectCity(city)
                                    showCitySheet = false
                                },
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = if (isArabic) city.nameAr else city.nameEn,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (isArabic) city.countryAr else city.countryEn,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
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
private fun LocationAndDateBar(
    prefs: UserPrefsState,
    nowMillis: Long,
    strings: UiStrings,
    gpsLoading: Boolean,
    gpsMessage: String?,
    onCityClick: () -> Unit,
    onGpsClick: () -> Unit,
    onNearestMosqueClick: () -> Unit,
    onToggleTheme: () -> Unit
) {
    val isArabic = prefs.language == AppLanguage.AR
    val hijri = remember(nowMillis / 60_000L, prefs.language, prefs.selectedCity.id) {
        PrayerTimeCalculator.formatHijriDate(prefs.language, nowMillis, prefs.selectedCity)
    }
    val gregorian = remember(nowMillis / 60_000L, prefs.language, prefs.selectedCity.id) {
        PrayerTimeCalculator.formatGregorianDate(prefs.language, nowMillis, prefs.selectedCity)
    }
    val cityLocalTime = remember(nowMillis / 60_000L, prefs.language, prefs.selectedCity.id) {
        PrayerTimeCalculator.formatCurrentCityTime(prefs.selectedCity, prefs.language, nowMillis)
    }
    val cityDisplay = if (isArabic) {
        "${prefs.selectedCity.nameAr} — ${prefs.selectedCity.countryAr}"
    } else {
        "${prefs.selectedCity.nameEn} — ${prefs.selectedCity.countryEn}"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Date & City line with (تغيير) link
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "$hijri  •  $gregorian  •  $cityLocalTime  •  $cityDisplay",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            color = MaterialTheme.colorScheme.secondary,
                            textDecoration = TextDecoration.Underline,
                            fontWeight = FontWeight.SemiBold
                        )
                    ) {
                        append("(${strings.changeCity})")
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .clickable(onClick = onCityClick)
                    .testTag("city_chip_button")
            )
        }

        // Action Pills Row: Nearest Mosque (Green), GPS Auto-locate, Day/Night Mode
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onNearestMosqueClick,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .testTag("nearest_mosque_button")
            ) {
                Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                Spacer(Modifier.width(6.dp))
                Text(strings.nearestMosque, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }

            OutlinedButton(
                onClick = onGpsClick,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .testTag("gps_locate_button")
            ) {
                if (gpsLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.GpsFixed, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(6.dp))
                Text(strings.autoLocateGps, maxLines = 1, softWrap = false)
            }

            OutlinedButton(
                onClick = onToggleTheme,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .testTag("theme_toggle_button")
            ) {
                Icon(
                    imageVector = if (prefs.isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.secondary
                )
                Spacer(Modifier.width(6.dp))
                Text(if (prefs.isDarkTheme) strings.dayModeLabel else strings.nightModeLabel, maxLines = 1, softWrap = false)
            }
        }

        if (!gpsMessage.isNullOrBlank()) {
            Text(
                text = gpsMessage,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlarmPermissionWarningBanner(
    needsNotifications: Boolean,
    needsExactAlarm: Boolean,
    needsBatteryExemption: Boolean,
    isArabic: Boolean,
    onGrantNotifications: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onGrantExactAlarm: () -> Unit,
    onGrantBatteryExemption: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("alarm_permission_warning_banner")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (isArabic) {
                        "تفعيل تنبيهات الأذان واستمرار العمل في الخلفية"
                    } else {
                        "Enable Adhan, Alerts & Background Execution"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Text(
                text = if (isArabic) {
                    "لكي يظهر الإشعار ويعمل صوت التذكير والأذان في موعده باستمرار حتى مع إغلاق الشاشة، يرجى منح الأذونات التالية:"
                } else {
                    "To deliver notifications and play reminder & Adhan audio reliably even while the screen is off, allow these permissions:"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (needsNotifications) {
                    Button(
                        onClick = onGrantNotifications,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("grant_notifications_button")
                    ) {
                        Text(
                            text = if (isArabic) "السماح بالإشعارات" else "Allow Notifications",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenNotificationSettings,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Text(
                            text = if (isArabic) "إعدادات الإشعارات" else "Notification Settings",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                if (needsExactAlarm) {
                    Button(
                        onClick = onGrantExactAlarm,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("grant_exact_alarm_button")
                    ) {
                        Text(
                            text = if (isArabic) "تفعيل المنبه الدقيق للأذان" else "Allow Exact Alarms",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (needsBatteryExemption) {
                    Button(
                        onClick = onGrantBatteryExemption,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("grant_battery_exemption_button")
                    ) {
                        Text(
                            text = if (isArabic) "تجاوز قيود البطارية" else "Disable Battery Optimization",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrayerHeroCard(
    prefs: UserPrefsState,
    prayerResult: PrayerTimesResult,
    nowMillis: Long,
    strings: UiStrings,
    settingsExpanded: Boolean,
    isAudioPlaying: Boolean,
    citySearchQuery: String,
    onCitySearchChange: (String) -> Unit,
    onToggleSettings: () -> Unit,
    onTogglePreAlertPrayer: (PrayerType) -> Unit,
    onToggleAdhanPrayer: (PrayerType) -> Unit,
    onSelectPreMinutes: (Int) -> Unit,
    onSetAllPreAlerts: (Boolean) -> Unit,
    onTestPreAlert: () -> Unit,
    onSelectVoice: (MuadhinVoice) -> Unit,
    onSelectFormat: (AdhanFormat) -> Unit,
    onSetAllAdhan: (Boolean) -> Unit,
    onTestAdhan: () -> Unit,
    onStopAudio: () -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleSalawat: (Boolean) -> Unit,
    onSelectSalawatInterval: (Int) -> Unit,
    onTestSalawat: () -> Unit,
    dndPolicyGranted: Boolean,
    isSilencedByApp: Boolean,
    onTogglePrayerSilent: (Boolean) -> Unit,
    onGrantDndPermission: () -> Unit,
    onRestoreSilentNow: () -> Unit,
    onSelectCity: (CityInfo) -> Unit,
    onSelectMethod: (CalculationMethod) -> Unit,
    onSelectMadhab: (AsrMadhab) -> Unit
) {
    val isArabic = prefs.language == AppLanguage.AR
    val remainingMillis = (prayerResult.nextPrayerEpochMillis - nowMillis).coerceAtLeast(0L)
    val countdownText = PrayerTimeCalculator.formatCountdown(remainingMillis)
    val nextPrayerLabel = if (isArabic) prayerResult.nextPrayer.nameAr else prayerResult.nextPrayer.nameEn

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Countdown Header Row (responsive: keeps countdown on a single unbroken line on all phones)
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isCompactWidth = maxWidth < 360.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${strings.remainingForPrayerPrefix} $nextPrayerLabel:",
                            style = if (isCompactWidth) {
                                MaterialTheme.typography.titleSmall
                            } else {
                                MaterialTheme.typography.titleMedium
                            },
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = countdownText,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = if (isCompactWidth) 20.sp else 23.sp,
                            fontFeatureSettings = "tnum",
                            letterSpacing = 0.4.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

            // 6-Slot Prayer Grid (3 columns x 2 rows matching screenshot 1)
            val rows = prayerResult.entries.chunked(3)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { triple ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        triple.forEach { entry ->
                            PrayerSlotTile(
                                entry = entry,
                                isNext = entry.type == prayerResult.nextPrayer,
                                isArabic = isArabic,
                                language = prefs.language,
                                preAlertEnabled = prefs.preAlertEnabledPrayers.contains(entry.type) && prefs.prePrayerMinutes > 0,
                                adhanEnabled = prefs.adhanEnabledPrayers.contains(entry.type),
                                onTogglePreAlert = { onTogglePreAlertPrayer(entry.type) },
                                onToggleAdhan = { onToggleAdhanPrayer(entry.type) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            // Collapsible Settings Bar with Gear icon (collapsed by default)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleSettings)
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = strings.settingsSummaryTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggleSettings)
                        .testTag("toggle_prayer_settings_button"),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (settingsExpanded) strings.collapseSettings else strings.editSettings,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                        Icon(
                            imageVector = if (settingsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Expanded 3 Sub-cards
            AnimatedVisibility(visible = settingsExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Sub-card 1: Before Prayer Time
                    SettingsSubCard(title = strings.beforePrayerTitle) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0, 5, 10, 15, 20, 30).forEach { mins ->
                                FilterChip(
                                    selected = prefs.prePrayerMinutes == mins,
                                    onClick = { onSelectPreMinutes(mins) },
                                    label = {
                                        Text(
                                            if (mins == 0) strings.preAlertOff else "$mins ${strings.minutesShort}"
                                        )
                                    }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onSetAllPreAlerts(true) }) { Text(strings.enableAll) }
                            TextButton(onClick = { onSetAllPreAlerts(false) }) { Text(strings.disableAll) }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PrayerType.entries.forEach { p ->
                                FilterChip(
                                    selected = prefs.preAlertEnabledPrayers.contains(p),
                                    onClick = { onTogglePreAlertPrayer(p) },
                                    label = { Text(if (isArabic) p.nameAr else p.nameEn) }
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { if (isAudioPlaying) onStopAudio() else onTestPreAlert() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                if (isAudioPlaying) Icons.Rounded.Stop else Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (isAudioPlaying) strings.stopAudio else strings.testPreAlert)
                        }
                    }

                    // Sub-card 2: At Prayer Time
                    SettingsSubCard(title = strings.atPrayerTitle) {
                        Text(
                            text = strings.muadhinVoiceLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MuadhinVoice.entries.forEach { voice ->
                                FilterChip(
                                    selected = prefs.muadhinVoice == voice,
                                    onClick = { onSelectVoice(voice) },
                                    label = { Text(if (isArabic) voice.nameAr else voice.nameEn) }
                                )
                            }
                        }
                        Text(
                            text = strings.adhanFormatLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AdhanFormat.entries.forEach { fmt ->
                                FilterChip(
                                    selected = prefs.adhanFormat == fmt,
                                    onClick = { onSelectFormat(fmt) },
                                    label = { Text(if (isArabic) fmt.nameAr else fmt.nameEn) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onSetAllAdhan(true) }) { Text(strings.enableAll) }
                            TextButton(onClick = { onSetAllAdhan(false) }) { Text(strings.disableAll) }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PrayerType.entries.filter { it.supportsAdhan }.forEach { p ->
                                FilterChip(
                                    selected = prefs.adhanEnabledPrayers.contains(p),
                                    onClick = { onToggleAdhanPrayer(p) },
                                    label = { Text(if (isArabic) p.nameAr else p.nameEn) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.notificationsEnabled,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Switch(
                                checked = prefs.notificationsEnabled,
                                onCheckedChange = onToggleNotifications
                            )
                        }
                        Button(
                            onClick = { if (isAudioPlaying) onStopAudio() else onTestAdhan() },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isAudioPlaying) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        ) {
                            Icon(
                                if (isAudioPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.White
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (isAudioPlaying) strings.stopAudio else strings.testAdhan,
                                color = Color.White
                            )
                        }
                    }

                    // Sub-card 2a: Auto-Silent Mode During Prayer (15 min after Adhan for 20 min)
                    SettingsSubCard(title = strings.prayerSilentTitle) {
                        Text(
                            text = strings.prayerSilentDescription,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VolumeOff,
                                    contentDescription = null,
                                    tint = if (prefs.prayerSilentModeEnabled) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = strings.prayerSilentEnableLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Switch(
                                checked = prefs.prayerSilentModeEnabled,
                                onCheckedChange = onTogglePrayerSilent,
                                modifier = Modifier.testTag("prayer_silent_toggle_switch")
                            )
                        }
                        if (prefs.prayerSilentModeEnabled) {
                            if (!dndPolicyGranted) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = strings.prayerSilentPermissionNeeded,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Button(
                                            onClick = onGrantDndPermission,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("grant_dnd_permission_button")
                                        ) {
                                            Text(strings.prayerSilentGrantPermission)
                                        }
                                    }
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = strings.prayerSilentReady,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                                if (isSilencedByApp) {
                                    OutlinedButton(
                                        onClick = onRestoreSilentNow,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("restore_prayer_silent_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.VolumeUp,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            if (isArabic) "إنهاء الوضع الصامت الآن" else "Restore Sound Now"
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Sub-card 2b: Salawat Audio Reminder (1..10 hours)
                    SettingsSubCard(title = strings.salawatReminderTitle) {
                        Text(
                            text = strings.salawatPhraseDisplay,
                            fontFamily = if (isArabic) AmiriFontFamily else null,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.salawatEnableLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = prefs.salawatReminderEnabled,
                                onCheckedChange = onToggleSalawat,
                                modifier = Modifier.testTag("salawat_toggle_switch")
                            )
                        }
                        Text(
                            text = strings.salawatIntervalLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            (1..10).forEach { hrs ->
                                val label = if (isArabic) {
                                    when (hrs) {
                                        1 -> "كل ساعة"
                                        2 -> "كل ساعتين"
                                        else -> "كل $hrs ساعات"
                                    }
                                } else {
                                    if (hrs == 1) "Every 1 hr" else "Every $hrs hrs"
                                }
                                FilterChip(
                                    selected = prefs.salawatIntervalHours == hrs,
                                    onClick = { onSelectSalawatInterval(hrs) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("salawat_interval_$hrs")
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { if (isAudioPlaying) onStopAudio() else onTestSalawat() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("salawat_test_button")
                        ) {
                            Icon(
                                if (isAudioPlaying) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (isAudioPlaying) strings.stopAudio else strings.salawatTestAudio)
                        }
                    }

                    // Sub-card 3: City & Calculation Settings
                    SettingsSubCard(title = strings.cityAstroTitle) {
                        OutlinedTextField(
                            value = citySearchQuery,
                            onValueChange = onCitySearchChange,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text(strings.searchCityHint) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true
                        )
                        val matchingCities = remember(citySearchQuery) {
                            val q = citySearchQuery.trim().lowercase()
                            if (q.isEmpty()) CitiesData.cities.take(8)
                            else CitiesData.cities.filter {
                                it.nameAr.contains(q) || it.nameEn.lowercase().contains(q)
                            }.take(8)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            matchingCities.forEach { city ->
                                FilterChip(
                                    selected = city.id == prefs.selectedCity.id,
                                    onClick = { onSelectCity(city) },
                                    label = { Text(if (isArabic) city.nameAr else city.nameEn) }
                                )
                            }
                        }
                        Text(
                            text = strings.calcMethodLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CalculationMethod.entries.forEach { m ->
                                FilterChip(
                                    selected = prefs.calculationMethod == m,
                                    onClick = { onSelectMethod(m) },
                                    label = { Text(if (isArabic) m.nameAr else m.nameEn) }
                                )
                            }
                        }
                        Text(
                            text = strings.asrMadhabLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AsrMadhab.entries.forEach { madhab ->
                                FilterChip(
                                    selected = prefs.asrMadhab == madhab,
                                    onClick = { onSelectMadhab(madhab) },
                                    label = { Text(if (isArabic) madhab.nameAr else madhab.nameEn) }
                                )
                            }
                        }
                    }

                    // Sub-card 4: Home Screen Widgets
                    SettingsSubCard(title = strings.widgetsTitle) {
                        val widgetContext = LocalContext.current
                        val pinWidget: (Class<*>) -> Unit = { providerClass ->
                            val appWidgetManager = AppWidgetManager.getInstance(widgetContext)
                            val provider = ComponentName(widgetContext, providerClass)
                            val requested = if (
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                appWidgetManager.isRequestPinAppWidgetSupported
                            ) {
                                appWidgetManager.requestPinAppWidget(provider, null, null)
                            } else {
                                false
                            }
                            if (!requested) {
                                Toast.makeText(
                                    widgetContext,
                                    strings.widgetPinUnsupported,
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                        Text(
                            text = strings.widgetsDescription,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { pinWidget(com.example.widgets.PrayerTimesWidgetProvider::class.java) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("pin_widget_prayer_times")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Widgets,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(strings.widgetPinPrayerFull)
                            }
                            OutlinedButton(
                                onClick = { pinWidget(com.example.widgets.NextPrayerCompactWidgetProvider::class.java) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("pin_widget_compact_prayer")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Widgets,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(strings.widgetPinPrayerCompact)
                            }
                            OutlinedButton(
                                onClick = { pinWidget(com.example.widgets.MushafAdhkarWidgetProvider::class.java) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("pin_widget_mushaf_adhkar")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Widgets,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(strings.widgetPinMushafAdhkar)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            // Astronomical Footer (FlowRow keeps each metric intact and prevents vertical letter crushing on phones)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Rounded.Explore,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "${strings.qiblaDirection}: ${prayerResult.qiblaDegrees.roundToInt()}°",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Text(
                    text = "${strings.midnightLabel}: ${
                        PrayerTimeCalculator.formatTime(
                            prayerResult.midnightHour,
                            prayerResult.midnightMinute,
                            prefs.language
                        )
                    }",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "${strings.lastThirdLabel}: ${
                        PrayerTimeCalculator.formatTime(
                            prayerResult.lastThirdHour,
                            prayerResult.lastThirdMinute,
                            prefs.language
                        )
                    }",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun PrayerSlotTile(
    entry: PrayerTimeEntry,
    isNext: Boolean,
    isArabic: Boolean,
    language: AppLanguage,
    preAlertEnabled: Boolean,
    adhanEnabled: Boolean,
    onTogglePreAlert: () -> Unit,
    onToggleAdhan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (isNext) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }
    val borderColor = if (isNext) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(if (isNext) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (isArabic) entry.type.nameAr else entry.type.nameEn,
                style = MaterialTheme.typography.titleSmall,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                color = if (isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = PrayerTimeCalculator.formatTime(entry.hour, entry.minute, language),
                style = MaterialTheme.typography.titleLarge,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                color = if (isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Amber Pre-alert Pill
                Surface(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onTogglePreAlert),
                    color = if (preAlertEnabled) {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (preAlertEnabled) MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (preAlertEnabled) {
                                Icons.Rounded.NotificationsActive
                            } else {
                                Icons.Rounded.NotificationsOff
                            },
                            contentDescription = "Pre-prayer alert",
                            modifier = Modifier.size(16.dp),
                            tint = if (preAlertEnabled) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            }
                        )
                    }
                }

                // Emerald Adhan Sound Pill
                if (entry.type.supportsAdhan) {
                    Surface(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleAdhan),
                        color = if (adhanEnabled) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (adhanEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (adhanEnabled) {
                                    Icons.Rounded.VolumeUp
                                } else {
                                    Icons.Rounded.VolumeOff
                                },
                                contentDescription = "Adhan sound",
                                modifier = Modifier.size(16.dp),
                                tint = if (adhanEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSubCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KhatmaTrackerCard(
    completedJuz: Set<Int>,
    isArabic: Boolean,
    strings: UiStrings,
    onToggleJuz: (Int) -> Unit
) {
    val count = completedJuz.size
    val percent = ((count / 30f) * 100f).roundToInt()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionHeaderPill(
                title = strings.khatmaTitle,
                subtitle = "$percent%"
            )
            LinearProgressIndicator(
                progress = { count / 30f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(8.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (juz in 1..30) {
                    val done = completedJuz.contains(juz)
                    Surface(
                        modifier = Modifier
                            .size(width = 46.dp, height = 38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onToggleJuz(juz) },
                        color = if (done) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        border = BorderStroke(
                            1.dp,
                            if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (isArabic) "ج$juz" else "J$juz",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (done) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarksSectionCard(
    bookmarks: List<BookmarkEntity>,
    isArabic: Boolean,
    strings: UiStrings,
    onOpenBookmark: (BookmarkEntity) -> Unit,
    onDeleteBookmark: (BookmarkEntity) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionHeaderPill(
                title = strings.bookmarksTitle,
                subtitle = "${bookmarks.size}"
            )
            if (bookmarks.isEmpty()) {
                Text(
                    text = strings.noBookmarksYet,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                bookmarks.forEach { bm ->
                    val typeLabel = if (bm.bookmarkType == BookmarkType.MEMORIZATION.id) {
                        if (isArabic) BookmarkType.MEMORIZATION.nameAr else BookmarkType.MEMORIZATION.nameEn
                    } else {
                        if (isArabic) BookmarkType.READING.nameAr else BookmarkType.READING.nameEn
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenBookmark(bm) },
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bookmark,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Column {
                                    Text(
                                        text = "${if (isArabic) bm.surahNameAr else bm.surahNameEn} (${bm.ayahNumber}) • $typeLabel",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = bm.previewText,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onDeleteBookmark(bm) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
