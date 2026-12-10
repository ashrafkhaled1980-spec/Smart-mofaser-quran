package com.example.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.location.LocationCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ApiKeyValidationResult
import com.example.ai.ScholarAiRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AyahEntity
import com.example.data.local.BookmarkEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserPrefsState
import com.example.data.model.AdhanFormat
import com.example.data.model.AiImageModelOption
import com.example.data.model.AppLanguage
import com.example.data.model.AsrMadhab
import com.example.data.model.BookmarkType
import com.example.data.model.CalculationMethod
import com.example.data.model.CityInfo
import com.example.data.model.MuadhinVoice
import com.example.data.model.PrayerTimesResult
import com.example.data.model.PrayerType
import com.example.data.model.QuranReciter
import com.example.data.model.ScholarMessage
import com.example.data.model.StudioAspectRatio
import com.example.data.model.StudioTheme
import com.example.data.model.TafsirType
import com.example.data.network.NearbyMosque
import com.example.data.network.NearbyMosquesRepository
import com.example.data.network.OfflineDownloadState
import com.example.data.network.QuranOfflineSyncRepository
import com.example.data.network.RecitationDownloadState
import com.example.data.network.RecitationOfflineRepository
import com.example.data.network.ReciterStorageStats
import com.example.data.seed.CitiesData
import com.example.data.seed.QuranMetadata
import com.example.notifications.AdhkarAlarmScheduler
import com.example.notifications.PrayerAlarmScheduler
import com.example.notifications.PrayerSilentScheduler
import com.example.notifications.QuranRecitationService
import com.example.notifications.SalawatAlarmScheduler
import com.example.util.AppAudioHub
import com.example.util.ArabicNormalizer
import com.example.util.AudioManagerHelper
import com.example.util.PrayerTimeCalculator
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task
import com.google.firebase.ai.type.QuotaExceededException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAG = "MainViewModel"

sealed interface ScholarUiState {
    data object Idle : ScholarUiState
    data object Loading : ScholarUiState
    data class Error(val message: String) : ScholarUiState
}

sealed interface StudioAiImageState {
    data object Idle : StudioAiImageState
    data object Loading : StudioAiImageState
    data class Error(val message: String) : StudioAiImageState
}

sealed interface ApiKeySaveState {
    data object Idle : ApiKeySaveState
    data object Validating : ApiKeySaveState
    data class Saved(val message: String) : ApiKeySaveState
    data class Error(val message: String) : ApiKeySaveState
}

sealed interface NearbyMosquesUiState {
    data object Idle : NearbyMosquesUiState
    data object Loading : NearbyMosquesUiState
    data class Success(
        val mosques: List<NearbyMosque>,
        val userLat: Double,
        val userLon: Double,
        val usedLiveGps: Boolean,
        val isCustomPin: Boolean,
        val accuracyMeters: Int?,
        val radiusMeters: Int,
        val locationLabel: String
    ) : NearbyMosquesUiState

    data class Error(
        val message: String,
        val userLat: Double,
        val userLon: Double,
        val usedLiveGps: Boolean,
        val isCustomPin: Boolean,
        val radiusMeters: Int,
        val locationLabel: String
    ) : NearbyMosquesUiState
}

enum class AppTab(val route: String) {
    MUADHIN("muadhin"),
    MUSHAF("mushaf"),
    QIBLA_ADHKAR("qibla_adhkar"),
    AI_SCHOLAR("ai_scholar"),
    AYAH_STUDIO("ayah_studio")
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val ayahDao = db.ayahDao()
    private val bookmarkDao = db.bookmarkDao()
    private val chatDao = db.chatDao()

    private val prefsRepo = UserPreferencesRepository(application)
    private val syncRepo = QuranOfflineSyncRepository(ayahDao)
    private val recitationRepo = AppAudioHub.getRecitationRepo(application)
    private val nearbyMosquesRepo = NearbyMosquesRepository()
    private val scholarRepo = ScholarAiRepository()
    val audioHelper = AppAudioHub.getAudioHelper(application).apply {
        speechDiacritizer = { text ->
            val key = prefs.value.customGeminiApiKey.ifBlank {
                prefsRepo.prefsFlow.first().customGeminiApiKey
            }
            scholarRepo.diacritizeForSpeech(text, key)
        }
    }

    val prefs: StateFlow<UserPrefsState> = prefsRepo.prefsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserPrefsState()
    )

    private val _activeTab = MutableStateFlow(AppTab.MUADHIN)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _mushafStudyMode = MutableStateFlow(false)
    val mushafStudyMode: StateFlow<Boolean> = _mushafStudyMode.asStateFlow()

    private val _nowMillis = MutableStateFlow(System.currentTimeMillis())
    val nowMillis: StateFlow<Long> = _nowMillis.asStateFlow()

    val prayerResult: StateFlow<PrayerTimesResult> = combine(
        prefs,
        _nowMillis.map { it / 60_000L }.distinctUntilChanged()
    ) { p, _ ->
        PrayerTimeCalculator.calculateForDate(p.selectedCity, p.calculationMethod, p.asrMadhab, _nowMillis.value)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        PrayerTimeCalculator.calculateForDate(
            prefs.value.selectedCity, prefs.value.calculationMethod, prefs.value.asrMadhab
        )
    )

    // Mushaf State
    private val _currentMushafPage = MutableStateFlow(1)
    val currentMushafPage: StateFlow<Int> = _currentMushafPage.asStateFlow()

    private val _currentStudySurah = MutableStateFlow(1)
    val currentStudySurah: StateFlow<Int> = _currentStudySurah.asStateFlow()

    val currentPageAyahs: StateFlow<List<AyahEntity>> = _currentMushafPage
        .flatMapLatest { page -> ayahDao.getAyahsByPage(page) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _pagesCache = MutableStateFlow<Map<Int, List<AyahEntity>>>(emptyMap())
    val pagesCache: StateFlow<Map<Int, List<AyahEntity>>> = _pagesCache.asStateFlow()

    fun getAyahsForPageFlow(page: Int): Flow<List<AyahEntity>> =
        ayahDao.getAyahsByPage(page.coerceIn(1, 604))

    fun preloadPagesAround(centerPage: Int) {
        val safe = centerPage.coerceIn(1, 604)
        viewModelScope.launch(Dispatchers.IO) {
            val orderedOffsets = listOf(0, 1, -1, 2, -2, 3, -3, 4, -4)
            val targets = orderedOffsets.map { safe + it }.filter { it in 1..604 }
            val current = _pagesCache.value
            val toFetch = targets.filter { !current.containsKey(it) }
            if (toFetch.isEmpty()) return@launch

            val immediateBatch = mutableMapOf<Int, List<AyahEntity>>()
            val outerBatch = mutableMapOf<Int, List<AyahEntity>>()
            for (p in toFetch) {
                val list = ayahDao.getAyahsByPage(p).firstOrNull() ?: emptyList()
                if (list.isNotEmpty()) {
                    if (kotlin.math.abs(p - safe) <= 1) {
                        immediateBatch[p] = list
                    } else {
                        outerBatch[p] = list
                    }
                }
            }
            if (immediateBatch.isNotEmpty()) {
                _pagesCache.update { cache -> cache + immediateBatch }
            }
            if (outerBatch.isNotEmpty()) {
                _pagesCache.update { cache -> cache + outerBatch }
            }
        }
    }

    val currentStudySurahAyahs: StateFlow<List<AyahEntity>> = _currentStudySurah
        .flatMapLatest { surah -> ayahDao.getAyahsBySurah(surah) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cachedPageCount: StateFlow<Int> = syncRepo.cachedPageCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val offlineDownloadState: StateFlow<OfflineDownloadState> = syncRepo.downloadState

    val recitationDownloadState: StateFlow<RecitationDownloadState> = recitationRepo.downloadState

    val reciterStatsMap: StateFlow<Map<QuranReciter, ReciterStorageStats>> =
        recitationRepo.storageVersion
            .map {
                withContext(Dispatchers.IO) {
                    QuranReciter.entries.associateWith { recitationRepo.getReciterStats(it) }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val currentlyPlayingAyah: StateFlow<Pair<Int, Int>?> = audioHelper.currentlyPlayingAyah
    val isAudioPaused: StateFlow<Boolean> = audioHelper.isPaused
    val isContinuousRecitation: StateFlow<Boolean> = audioHelper.isContinuousRecitation

    private val _recitationStatusMessage = MutableStateFlow<String?>(null)
    val recitationStatusMessage: StateFlow<String?> = _recitationStatusMessage.asStateFlow()

    private val _generatingEnglishTafsirKeys = MutableStateFlow<Set<String>>(emptySet())
    val generatingEnglishTafsirKeys: StateFlow<Set<String>> = _generatingEnglishTafsirKeys.asStateFlow()

    private var tafsirSpeechJob: kotlinx.coroutines.Job? = null

    val bookmarks: StateFlow<List<BookmarkEntity>> = bookmarkDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _searchResults = MutableStateFlow<List<AyahEntity>>(emptyList())
    val searchResults: StateFlow<List<AyahEntity>> = _searchResults.asStateFlow()

    // Scholar State
    val scholarMessages: StateFlow<List<ScholarMessage>> = chatDao.observeAll()
        .map { list ->
            list.map { ScholarMessage(it.id, it.isUser, it.text, it.timestampMillis) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _scholarUiState = MutableStateFlow<ScholarUiState>(ScholarUiState.Idle)
    val scholarUiState: StateFlow<ScholarUiState> = _scholarUiState.asStateFlow()

    private val _scholarAyahContext = MutableStateFlow<String?>(null)
    val scholarAyahContext: StateFlow<String?> = _scholarAyahContext.asStateFlow()

    // Ayah Studio State
    private val _studioAyahText = MutableStateFlow("اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ الْحَيُّ الْقَيُّومُ")
    val studioAyahText: StateFlow<String> = _studioAyahText.asStateFlow()

    private val _studioSurahBadge = MutableStateFlow("سورة البقرة • آية 255")
    val studioSurahBadge: StateFlow<String> = _studioSurahBadge.asStateFlow()

    private val _studioTafsirSnippet = MutableStateFlow("الله وحده المستحق للعبادة، الحي حياة كاملة أبدية، القيوم القائم على تدبير كل شيء.")
    val studioTafsirSnippet: StateFlow<String> = _studioTafsirSnippet.asStateFlow()

    private val _studioTheme = MutableStateFlow(StudioTheme.EMERALD_ILLUMINATION)
    val studioTheme: StateFlow<StudioTheme> = _studioTheme.asStateFlow()

    private val _studioRatio = MutableStateFlow(StudioAspectRatio.SQUARE)
    val studioRatio: StateFlow<StudioAspectRatio> = _studioRatio.asStateFlow()

    private val _studioAiModel = MutableStateFlow(AiImageModelOption.FLASH_IMAGE)
    val studioAiModel: StateFlow<AiImageModelOption> = _studioAiModel.asStateFlow()

    private val _studioAiImageState = MutableStateFlow<StudioAiImageState>(StudioAiImageState.Idle)
    val studioAiImageState: StateFlow<StudioAiImageState> = _studioAiImageState.asStateFlow()

    private val _apiKeySaveState = MutableStateFlow<ApiKeySaveState>(ApiKeySaveState.Idle)
    val apiKeySaveState: StateFlow<ApiKeySaveState> = _apiKeySaveState.asStateFlow()

    private val _generatedArtGallery = MutableStateFlow<List<Bitmap>>(emptyList())
    val generatedArtGallery: StateFlow<List<Bitmap>> = _generatedArtGallery.asStateFlow()

    private val _gpsLoading = MutableStateFlow(false)
    val gpsLoading: StateFlow<Boolean> = _gpsLoading.asStateFlow()

    private val _gpsMessage = MutableStateFlow<String?>(null)
    val gpsMessage: StateFlow<String?> = _gpsMessage.asStateFlow()

    private val _nearbyMosquesState = MutableStateFlow<NearbyMosquesUiState>(NearbyMosquesUiState.Idle)
    val nearbyMosquesState: StateFlow<NearbyMosquesUiState> = _nearbyMosquesState.asStateFlow()

    // Cached last known accurate live GPS coordinates so repeated radius switches are instant
    private var lastLiveLocation: Location? = null

    // Adhkar session counts
    private val _dhikrCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val dhikrCounts: StateFlow<Map<String, Int>> = _dhikrCounts.asStateFlow()

    // Tasbih current cycle count
    private val _tasbihCurrentCount = MutableStateFlow(0)
    val tasbihCurrentCount: StateFlow<Int> = _tasbihCurrentCount.asStateFlow()

    init {
        viewModelScope.launch {
            syncRepo.ensureStarterSeeded()
        }
        viewModelScope.launch {
            while (true) {
                _nowMillis.value = System.currentTimeMillis()
                delay(1000L)
            }
        }
        var cleanedEmulatorPlaceholder = false
        var prefetchedSalawat = false
        viewModelScope.launch {
            prefs.collect { p ->
                if (!cleanedEmulatorPlaceholder && isRunningOnEmulator() && isAccidentalEmulatorCity(p.selectedCity)) {
                    cleanedEmulatorPlaceholder = true
                    prefsRepo.setCity(CitiesData.cities.first())
                    return@collect
                }
                cleanedEmulatorPlaceholder = true
                audioHelper.preferArabicUi = (p.language == AppLanguage.AR)
                PrayerAlarmScheduler.scheduleUpcomingAlarms(getApplication(), p)
                PrayerSilentScheduler.scheduleSilentAlarms(getApplication(), p)
                launch(Dispatchers.IO) {
                    com.example.widgets.WidgetUpdateHelper.refreshAllWidgets(getApplication(), p)
                }
                audioHelper.prefetchVoice(p.muadhinVoice)
                if (p.salawatReminderEnabled && !prefetchedSalawat) {
                    prefetchedSalawat = true
                    audioHelper.prefetchSalawat()
                }
            }
        }
        viewModelScope.launch {
            audioHelper.currentlyPlayingAyah
                .collect { pair ->
                    val (surah, ayah) = pair ?: return@collect
                    if (audioHelper.isContinuousRecitation.value) {
                        syncUiToPlayingAyah(surah, ayah)
                    }
                }
        }
        viewModelScope.launch {
            currentPageAyahs.collect { list ->
                if (list.isNotEmpty()) {
                    val page = list.first().pageNumber
                    _pagesCache.update { cache ->
                        if (cache[page] == list) cache else cache + (page to list)
                    }
                }
            }
        }
        viewModelScope.launch {
            _currentMushafPage.collect { page ->
                preloadPagesAround(page)
            }
        }
    }

    private suspend fun syncUiToPlayingAyah(surah: Int, ayah: Int) {
        if (_currentStudySurah.value != surah) {
            _currentStudySurah.value = surah
        }
        var entity = ayahDao.getAyah(surah, ayah)
        if (entity == null) {
            val surahStartPage = QuranMetadata.surahByNumber(surah).startPage
            val currentPage = _currentMushafPage.value
            val currentPageSurah = QuranMetadata.surahForPage(currentPage).number
            if (surah == currentPageSurah || surah == currentPageSurah + 1) {
                syncRepo.fetchPageIfMissing((currentPage + 1).coerceIn(1, 604))
            }
            syncRepo.fetchPageIfMissing(surahStartPage)
            entity = ayahDao.getAyah(surah, ayah)
        }
        val targetPage = entity?.pageNumber ?: run {
            val curPageSurah = QuranMetadata.surahForPage(_currentMushafPage.value).number
            if (surah != curPageSurah) QuranMetadata.surahByNumber(surah).startPage else _currentMushafPage.value
        }
        if (_currentMushafPage.value != targetPage) {
            _currentMushafPage.value = targetPage
        }
        prefsRepo.setLastReadPosition(surah, ayah, targetPage)
    }

    fun selectTab(tab: AppTab) {
        _activeTab.value = tab
    }

    fun toggleLanguage() {
        viewModelScope.launch {
            val next = if (prefs.value.language == AppLanguage.AR) AppLanguage.EN else AppLanguage.AR
            prefsRepo.setLanguage(next)
            if (next == AppLanguage.EN) {
                launch { syncRepo.fetchEnglishForPageIfMissing(_currentMushafPage.value) }
                launch { syncRepo.fetchEnglishForSurahIfMissing(_currentStudySurah.value) }
            }
        }
    }

    fun toggleDarkTheme() {
        viewModelScope.launch {
            prefsRepo.setDarkTheme(!prefs.value.isDarkTheme)
        }
    }

    fun selectCity(city: CityInfo) {
        viewModelScope.launch { prefsRepo.setCity(city) }
    }

    fun setCalculationMethod(method: CalculationMethod) {
        viewModelScope.launch { prefsRepo.setCalculationMethod(method) }
    }

    fun setAsrMadhab(madhab: AsrMadhab) {
        viewModelScope.launch { prefsRepo.setAsrMadhab(madhab) }
    }

    fun setPrePrayerMinutes(minutes: Int) {
        viewModelScope.launch { prefsRepo.setPrePrayerMinutes(minutes) }
    }

    fun togglePreAlertForPrayer(prayer: PrayerType) {
        viewModelScope.launch {
            val current = prefs.value.preAlertEnabledPrayers.toMutableSet()
            if (current.contains(prayer)) current.remove(prayer) else current.add(prayer)
            prefsRepo.setPreAlertPrayers(current)
        }
    }

    fun setAllPreAlerts(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setPreAlertPrayers(if (enabled) PrayerType.entries.toSet() else emptySet())
        }
    }

    fun toggleAdhanForPrayer(prayer: PrayerType) {
        if (!prayer.supportsAdhan) return
        viewModelScope.launch {
            val current = prefs.value.adhanEnabledPrayers.toMutableSet()
            if (current.contains(prayer)) current.remove(prayer) else current.add(prayer)
            prefsRepo.setAdhanPrayers(current)
        }
    }

    fun setAllAdhan(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setAdhanPrayers(
                if (enabled) PrayerType.entries.filter { it.supportsAdhan }.toSet() else emptySet()
            )
        }
    }

    fun setMuadhinVoice(voice: MuadhinVoice) {
        audioHelper.prefetchVoice(voice)
        viewModelScope.launch { prefsRepo.setMuadhinVoice(voice) }
    }

    fun setAdhanFormat(format: AdhanFormat) {
        viewModelScope.launch { prefsRepo.setAdhanFormat(format) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setNotificationsEnabled(enabled) }
    }

    fun setPrayerSilentModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setPrayerSilentModeEnabled(enabled)
            if (!enabled) {
                PrayerSilentScheduler.restoreNormalMode(getApplication())
            }
        }
    }

    fun restorePhoneFromPrayerSilent() {
        PrayerSilentScheduler.restoreNormalMode(getApplication())
    }

    fun rescheduleAlarms() {
        PrayerAlarmScheduler.scheduleUpcomingAlarms(getApplication(), prefs.value)
        PrayerSilentScheduler.scheduleSilentAlarms(getApplication(), prefs.value)
    }

    @SuppressLint("MissingPermission")
    fun detectGpsLocation() {
        viewModelScope.launch {
            _gpsLoading.value = true
            _gpsMessage.value = null
            val isAr = prefs.value.language == AppLanguage.AR
            try {
                val app = getApplication<Application>()
                val locationManager = app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                val locationEnabled = locationManager?.let { LocationManagerCompat.isLocationEnabled(it) } ?: true

                // 1. Only use real device location (FusedLocation -> LocationManager GPS/Network)
                val deviceLocation: Location? = if (locationEnabled) {
                    (acquireFusedLocation(app) ?: acquireLocationManagerFix(app, locationManager))
                        ?.takeIf { isValidCoordinate(it.latitude, it.longitude) }
                } else {
                    null
                }

                if (deviceLocation != null) {
                    if (isRunningOnEmulator() && (isEmulatorDefaultCoordinate(deviceLocation.latitude, deviceLocation.longitude) || LocationCompat.isMock(deviceLocation))) {
                        if (isAccidentalEmulatorCity(prefs.value.selectedCity)) {
                            prefsRepo.setCity(CitiesData.cities.first())
                        }
                        _gpsLoading.value = false
                        _gpsMessage.value = if (isAr) {
                            "المحاكي يعطي موقعاً افتراضياً في الولايات المتحدة — اختر مدينتك يدوياً من القائمة"
                        } else {
                            "Emulator reports a default US location — please choose your city manually"
                        }
                        return@launch
                    }
                    val resolved = resolveCityFromCoordinates(deviceLocation.latitude, deviceLocation.longitude)
                    prefsRepo.setCity(resolved)
                    _gpsLoading.value = false
                    _gpsMessage.value = if (isAr) {
                        "تم تحديد الموقع: ${resolved.nameAr}"
                    } else {
                        "Location updated: ${resolved.nameEn}"
                    }
                    return@launch
                }

                // Never fall back to server/IP geolocation because cloud emulators & VPNs resolve to another country
                _gpsLoading.value = false
                _gpsMessage.value = if (isAr) {
                    if (!locationEnabled) {
                        "خدمة الموقع (GPS) متوقفة في الجهاز — فعّلها أو اختر مدينتك يدوياً"
                    } else {
                        "تعذر التقاط إشارة GPS من الجهاز حالياً — اختر مدينتك يدوياً (وفي المحاكي قد لا تتوفر إشارة GPS)"
                    }
                } else {
                    if (!locationEnabled) {
                        "Device location service is off — enable GPS or select city manually"
                    } else {
                        "Unable to acquire device GPS fix right now — please select your city manually"
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "detectGpsLocation error", e)
                _gpsLoading.value = false
                _gpsMessage.value = if (isAr) {
                    "تعذر تحديد الموقع حالياً"
                } else {
                    e.localizedMessage ?: "Unable to detect location"
                }
            }
        }
    }

    private fun isRunningOnEmulator(): Boolean {
        return Build.FINGERPRINT.startsWith("generic") ||
            Build.FINGERPRINT.startsWith("unknown") ||
            Build.MODEL.contains("google_sdk") ||
            Build.MODEL.contains("Emulator") ||
            Build.MODEL.contains("Android SDK built for") ||
            Build.MANUFACTURER.contains("Genymotion") ||
            Build.HARDWARE.contains("goldfish") ||
            Build.HARDWARE.contains("ranchu") ||
            Build.PRODUCT.contains("sdk_gphone") ||
            Build.PRODUCT.contains("emulator") ||
            (Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic"))
    }

    private fun isEmulatorDefaultCoordinate(lat: Double, lon: Double): Boolean =
        abs(lat - 37.422) < 0.15 && abs(lon - (-122.084)) < 0.15

    private fun isAccidentalEmulatorCity(city: CityInfo): Boolean =
        city.id.startsWith("gps_") && (
            isEmulatorDefaultCoordinate(city.latitude, city.longitude) ||
                city.countryEn.equals("United States", ignoreCase = true) ||
                city.countryEn.equals("United Kingdom", ignoreCase = true)
            )

    private fun isValidCoordinate(lat: Double, lon: Double): Boolean =
        !lat.isNaN() && !lon.isNaN() && (lat != 0.0 || lon != 0.0) &&
            lat in -90.0..90.0 && lon in -180.0..180.0

    fun loadNearbyMosques(
        radiusMeters: Int = 2000,
        forceRefreshGps: Boolean = false,
        customLat: Double? = null,
        customLon: Double? = null
    ) {
        viewModelScope.launch {
            _nearbyMosquesState.value = NearbyMosquesUiState.Loading
            val app = getApplication<Application>()
            val isAr = prefs.value.language == AppLanguage.AR

            val isCustomPin = customLat != null && customLon != null && isValidCoordinate(customLat, customLon)
            val liveLoc = if (!isCustomPin) {
                acquirePreciseDeviceLocation(app, forceRefresh = forceRefreshGps)
            } else null

            val useLive = !isCustomPin && liveLoc != null
            val lat = when {
                isCustomPin -> customLat!!
                liveLoc != null -> liveLoc.latitude
                else -> prefs.value.selectedCity.latitude
            }
            val lon = when {
                isCustomPin -> customLon!!
                liveLoc != null -> liveLoc.longitude
                else -> prefs.value.selectedCity.longitude
            }
            val accMeters = liveLoc?.takeIf { it.hasAccuracy() }?.accuracy?.roundToInt()

            val resolvedCity = if (isCustomPin || liveLoc != null) {
                resolveCityFromCoordinates(lat, lon)
            } else {
                prefs.value.selectedCity
            }

            if (!isCustomPin && liveLoc != null) {
                lastLiveLocation = liveLoc
                prefsRepo.setCity(resolvedCity)
            }

            val locationLabel = if (isAr) {
                listOf(resolvedCity.nameAr, resolvedCity.countryAr).filter { it.isNotBlank() }.joinToString(" — ")
            } else {
                listOf(resolvedCity.nameEn, resolvedCity.countryEn).filter { it.isNotBlank() }.joinToString(" — ")
            }

            var effectiveRadius = radiusMeters
            var result = nearbyMosquesRepo.findNearbyMosques(lat, lon, effectiveRadius)
            // If tight search returns < 2 mosques, automatically widen to 5km once
            if (result.isSuccess && result.getOrNull().orEmpty().size < 2 && effectiveRadius < 5000) {
                effectiveRadius = 5000
                val widened = nearbyMosquesRepo.findNearbyMosques(lat, lon, effectiveRadius)
                if (widened.isSuccess) {
                    result = widened
                }
            }

            result.onSuccess { list ->
                _nearbyMosquesState.value = NearbyMosquesUiState.Success(
                    mosques = list,
                    userLat = lat,
                    userLon = lon,
                    usedLiveGps = useLive,
                    isCustomPin = isCustomPin,
                    accuracyMeters = accMeters,
                    radiusMeters = effectiveRadius,
                    locationLabel = locationLabel
                )
            }.onFailure { err ->
                Log.w(TAG, "loadNearbyMosques failed", err)
                _nearbyMosquesState.value = NearbyMosquesUiState.Error(
                    message = if (isAr) {
                        "تعذر جلب قائمة المساجد القريبة حالياً — يمكنك تحديث البحث أو فتح خرائط جوجل بالأسفل"
                    } else {
                        err.localizedMessage ?: "Unable to fetch nearby mosques right now"
                    },
                    userLat = lat,
                    userLon = lon,
                    usedLiveGps = useLive,
                    isCustomPin = isCustomPin,
                    radiusMeters = effectiveRadius,
                    locationLabel = locationLabel
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun acquirePreciseDeviceLocation(
        context: Context,
        forceRefresh: Boolean
    ): Location? {
        val fineGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!fineGranted && !coarseGranted) return null

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val locationEnabled = locationManager?.let { LocationManagerCompat.isLocationEnabled(it) } ?: true
        if (!locationEnabled) return null

        val cachedFresh = lastLiveLocation?.takeIf {
            !forceRefresh && (System.currentTimeMillis() - it.time) < 90_000L &&
                (!it.hasAccuracy() || it.accuracy <= 65f)
        }
        if (cachedFresh != null) return cachedFresh

        // Prefer HIGH_ACCURACY first so street-level nearest mosque distance is accurate
        val client = LocationServices.getFusedLocationProviderClient(context)
        val highCts = CancellationTokenSource()
        val fusedHigh = withTimeoutOrNull(4_500L) {
            awaitTask(client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, highCts.token))
        }?.takeIf { isValidCoordinate(it.latitude, it.longitude) }
        highCts.cancel()

        val lmFix = if (fusedHigh == null || (fusedHigh.hasAccuracy() && fusedHigh.accuracy > 100f)) {
            acquireLocationManagerFix(context, locationManager)
        } else null

        val lastFused = if (fusedHigh == null && lmFix == null) {
            withTimeoutOrNull(1_200L) { awaitTask(client.lastLocation) }
                ?.takeIf { isValidCoordinate(it.latitude, it.longitude) }
        } else null

        val candidates = listOfNotNull(fusedHigh, lmFix, lastFused)
            .filterNot { isRunningOnEmulator() && (isEmulatorDefaultCoordinate(it.latitude, it.longitude) || LocationCompat.isMock(it)) }

        return candidates.minByOrNull { if (it.hasAccuracy()) it.accuracy else Float.MAX_VALUE }
    }

    @SuppressLint("MissingPermission")
    private suspend fun acquireFusedLocation(context: Context): Location? {
        val client = LocationServices.getFusedLocationProviderClient(context)

        val lastLoc = withTimeoutOrNull(1_500L) {
            awaitTask(client.lastLocation)
        }?.takeIf { isValidCoordinate(it.latitude, it.longitude) }

        val highCts = CancellationTokenSource()
        val highFix = withTimeoutOrNull(4_500L) {
            awaitTask(client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, highCts.token))
        }?.takeIf { isValidCoordinate(it.latitude, it.longitude) }
        highCts.cancel()
        if (highFix != null) return highFix

        val balCts = CancellationTokenSource()
        val balFix = withTimeoutOrNull(3_500L) {
            awaitTask(client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, balCts.token))
        }?.takeIf { isValidCoordinate(it.latitude, it.longitude) }
        balCts.cancel()
        return balFix ?: lastLoc
    }

    @SuppressLint("MissingPermission")
    private suspend fun acquireLocationManagerFix(
        context: Context,
        locationManager: LocationManager?
    ): Location? {
        if (locationManager == null) return null
        val allProviders = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        val lastKnown = allProviders.mapNotNull { provider ->
            try {
                if (locationManager.isProviderEnabled(provider)) {
                    locationManager.getLastKnownLocation(provider)
                } else null
            } catch (_: Exception) {
                null
            }
        }
            .filter { isValidCoordinate(it.latitude, it.longitude) }
            .maxByOrNull { it.time }

        // Query both Network (Wi-Fi/Cell) and GPS concurrently so indoor fixes succeed fast
        val activeProviders = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { p ->
                try {
                    locationManager.isProviderEnabled(p)
                } catch (_: Exception) {
                    false
                }
            }

        if (activeProviders.isEmpty()) return lastKnown

        val liveFix = coroutineScope {
            val jobs = activeProviders.map { provider ->
                async {
                    requestSingleProviderFix(context, locationManager, provider, timeoutMs = 5_500L)
                }
            }
            val results = jobs.mapNotNull { it.await() }
                .filter { isValidCoordinate(it.latitude, it.longitude) }
            results.firstOrNull { it.provider == LocationManager.GPS_PROVIDER }
                ?: results.firstOrNull()
        }
        return liveFix ?: lastKnown
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleProviderFix(
        context: Context,
        locationManager: LocationManager,
        provider: String,
        timeoutMs: Long
    ): Location? {
        val signal = CancellationSignal()
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                cont.invokeOnCancellation { signal.cancel() }
                try {
                    LocationManagerCompat.getCurrentLocation(
                        locationManager,
                        provider,
                        signal,
                        context.mainExecutor
                    ) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }.also { signal.cancel() }
    }

    private suspend fun <T> awaitTask(task: Task<T>): T? =
        suspendCancellableCoroutine { cont ->
            task.addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }.addOnFailureListener {
                if (cont.isActive) cont.resume(null)
            }.addOnCanceledListener {
                if (cont.isActive) cont.resume(null)
            }
        }

    private suspend fun resolveCityFromCoordinates(
        lat: Double,
        lon: Double
    ): CityInfo =
        withContext(Dispatchers.IO) {
            val nearestCity = CitiesData.cities.minByOrNull { c ->
                distanceKm(lat, lon, c.latitude, c.longitude)
            }
            val nearestDistKm = nearestCity?.let { distanceKm(lat, lon, it.latitude, it.longitude) } ?: Double.MAX_VALUE
            if (nearestCity != null && nearestDistKm <= 45.0) {
                return@withContext nearestCity.copy(latitude = lat, longitude = lon)
            }

            val tzHours = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / (1000.0 * 3600.0)
            var cityAr = "موقعي الحالي"
            var cityEn = "Current Location"
            var countryAr = ""
            var countryEn = ""
            try {
                if (Geocoder.isPresent()) {
                    @Suppress("DEPRECATION")
                    val addresses = Geocoder(getApplication(), Locale("ar")).getFromLocation(lat, lon, 1)
                    val first = addresses?.firstOrNull()
                    if (first != null) {
                        cityAr = first.locality ?: first.subAdminArea ?: first.adminArea ?: cityAr
                        countryAr = first.countryName ?: countryAr
                    }
                    @Suppress("DEPRECATION")
                    val addressesEn = Geocoder(getApplication(), Locale.ENGLISH).getFromLocation(lat, lon, 1)
                    val firstEn = addressesEn?.firstOrNull()
                    if (firstEn != null) {
                        cityEn = firstEn.locality ?: firstEn.subAdminArea ?: firstEn.adminArea ?: cityEn
                        countryEn = firstEn.countryName ?: countryEn
                    }
                }
            } catch (_: Exception) {
            }

            if (cityAr == "موقعي الحالي" && nearestCity != null && nearestDistKm <= 150.0) {
                cityAr = "قرب ${nearestCity.nameAr}"
                cityEn = "Near ${nearestCity.nameEn}"
                if (countryAr.isBlank()) countryAr = nearestCity.countryAr
                if (countryEn.isBlank()) countryEn = nearestCity.countryEn
            }

            CityInfo(
                id = "gps_${(lat * 100).roundToInt()}_${(lon * 100).roundToInt()}",
                nameAr = cityAr,
                nameEn = cityEn,
                countryAr = countryAr,
                countryEn = countryEn,
                latitude = lat,
                longitude = lon,
                timezoneOffsetHours = tzHours
            )
        }

    private fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    // Mushaf Navigation & Actions
    fun openPageInMushaf(page: Int) {
        val safePage = page.coerceIn(1, 604)
        _currentMushafPage.value = safePage
        _activeTab.value = AppTab.MUSHAF
        viewModelScope.launch {
            syncRepo.fetchPageIfMissing(safePage)
            if (prefs.value.language == AppLanguage.EN) {
                syncRepo.fetchEnglishForPageIfMissing(safePage)
            }
            val surah = QuranMetadata.surahForPage(safePage)
            prefsRepo.setLastReadPosition(surah.number, 1, safePage)
        }
    }

    fun selectStudySurah(surahNumber: Int) {
        val safe = surahNumber.coerceIn(1, 114)
        _currentStudySurah.value = safe
        val meta = QuranMetadata.surahByNumber(safe)
        viewModelScope.launch {
            syncRepo.fetchPageIfMissing(meta.startPage)
            if (prefs.value.language == AppLanguage.EN) {
                syncRepo.fetchEnglishForSurahIfMissing(safe)
            }
        }
    }

    fun ensureEnglishForPage(page: Int) {
        viewModelScope.launch {
            syncRepo.fetchEnglishForPageIfMissing(page.coerceIn(1, 604))
        }
    }

    fun ensureEnglishForSurah(surahNumber: Int) {
        viewModelScope.launch {
            syncRepo.fetchEnglishForSurahIfMissing(surahNumber.coerceIn(1, 114))
        }
    }

    fun ensureEnglishTafsir(ayah: AyahEntity, tafsirType: TafsirType) {
        viewModelScope.launch {
            resolveOrGenerateEnglishTafsir(ayah, tafsirType)
        }
    }

    private suspend fun resolveOrGenerateEnglishTafsir(ayah: AyahEntity, tafsirType: TafsirType): String {
        val existing = if (tafsirType == TafsirType.MUYASSAR) {
            ayah.tafsirMuyassarEn
        } else {
            ayah.tafsirTantawiEn
        }
        if (existing.isNotBlank()) return existing

        val dbAyah = ayahDao.getAyah(ayah.surahNumber, ayah.ayahNumber)
        val cachedInDb = dbAyah?.let {
            if (tafsirType == TafsirType.MUYASSAR) it.tafsirMuyassarEn else it.tafsirTantawiEn
        }.orEmpty()
        if (cachedInDb.isNotBlank()) return cachedInDb

        val key = "${ayah.surahNumber}:${ayah.ayahNumber}:${tafsirType.name}"
        if (_generatingEnglishTafsirKeys.value.contains(key)) {
            return dbAyah?.textEn?.ifBlank { ayah.textEn }.orEmpty()
        }

        _generatingEnglishTafsirKeys.value = _generatingEnglishTafsirKeys.value + key
        return try {
            val surahMeta = QuranMetadata.surahByNumber(ayah.surahNumber)
            val arabicRef = if (tafsirType == TafsirType.MUYASSAR) ayah.tafsirMuyassar else ayah.tafsirTantawi
            val styleLabel = if (tafsirType == TafsirType.MUYASSAR) "Tafsir Al-Muyassar" else "Tafsir Al-Wasit by Tantawi"
            val enTranslation = (dbAyah?.textEn?.takeIf { it.isNotBlank() } ?: ayah.textEn)
            val apiKey = prefs.value.customGeminiApiKey.ifBlank {
                prefsRepo.prefsFlow.first().customGeminiApiKey
            }
            val generated = scholarRepo.generateEnglishTafsir(
                surahNumber = ayah.surahNumber,
                surahNameEn = surahMeta.nameEn,
                ayahNumber = ayah.ayahNumber,
                englishTranslation = enTranslation,
                arabicTafsirReference = arabicRef,
                tafsirStyleLabel = styleLabel,
                customApiKey = apiKey
            )
            if (!generated.isNullOrBlank()) {
                ayahDao.updateEnglishFields(
                    surahNumber = ayah.surahNumber,
                    ayahNumber = ayah.ayahNumber,
                    textEn = enTranslation,
                    tafsirMuyassarEn = if (tafsirType == TafsirType.MUYASSAR) generated else "",
                    tafsirTantawiEn = if (tafsirType == TafsirType.TANTAWI) generated else ""
                )
                generated
            } else {
                if (enTranslation.isNotBlank()) {
                    "Surah ${surahMeta.nameEn}, Ayah ${ayah.ayahNumber}. $enTranslation"
                } else {
                    "English commentary for Surah ${surahMeta.nameEn}, Ayah ${ayah.ayahNumber}."
                }
            }
        } finally {
            _generatingEnglishTafsirKeys.value = _generatingEnglishTafsirKeys.value - key
        }
    }

    fun tafsirSpeechId(ayah: AyahEntity, tafsirType: TafsirType): String =
        "tafsir_${ayah.surahNumber}_${ayah.ayahNumber}_${tafsirType.name}"

    fun toggleTafsirSpeechForAyah(ayah: AyahEntity, tafsirType: TafsirType, isArabic: Boolean) {
        val speechId = tafsirSpeechId(ayah, tafsirType)
        if (audioHelper.isPlaying.value && audioHelper.activeSpeechId.value == speechId) {
            stopSpeech()
        } else {
            speakTafsirForAyah(ayah, tafsirType, isArabic)
        }
    }

    fun speakTafsirForAyah(ayah: AyahEntity, tafsirType: TafsirType, isArabic: Boolean) {
        tafsirSpeechJob?.cancel()
        val speechId = tafsirSpeechId(ayah, tafsirType)
        if (isArabic) {
            val arabicBody = if (tafsirType == TafsirType.MUYASSAR) {
                ayah.tafsirMuyassar
            } else {
                ayah.tafsirTantawi
            }.ifBlank { ayah.textUthmani }
            audioHelper.speakArabic(arabicBody, speechId = speechId)
        } else {
            audioHelper.beginSpeechPreparation(speechId)
            tafsirSpeechJob = viewModelScope.launch {
                val surahMeta = QuranMetadata.surahByNumber(ayah.surahNumber)
                val englishTafsir = resolveOrGenerateEnglishTafsir(ayah, tafsirType)
                val spoken = if (englishTafsir.startsWith("Surah ", ignoreCase = true)) {
                    englishTafsir
                } else {
                    "Surah ${surahMeta.nameEn}, Ayah ${ayah.ayahNumber}. $englishTafsir"
                }
                audioHelper.speakEnglish(spoken, speechId = speechId)
            }
        }
    }

    fun stopSpeech() {
        tafsirSpeechJob?.cancel()
        tafsirSpeechJob = null
        audioHelper.stopAll()
    }

    fun saveLastReadAyah(ayah: AyahEntity) {
        viewModelScope.launch {
            prefsRepo.setLastReadPosition(ayah.surahNumber, ayah.ayahNumber, ayah.pageNumber)
        }
    }

    fun addBookmark(ayah: AyahEntity, type: BookmarkType) {
        viewModelScope.launch {
            val surah = QuranMetadata.surahByNumber(ayah.surahNumber)
            bookmarkDao.insert(
                BookmarkEntity(
                    surahNumber = ayah.surahNumber,
                    surahNameAr = surah.nameAr,
                    surahNameEn = surah.nameEn,
                    ayahNumber = ayah.ayahNumber,
                    pageNumber = ayah.pageNumber,
                    bookmarkType = type.id,
                    previewText = ayah.textUthmani.take(70)
                )
            )
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { bookmarkDao.deleteById(id) }
    }

    fun toggleKhatmaJuz(juzNumber: Int) {
        viewModelScope.launch { prefsRepo.toggleJuzCompletion(juzNumber) }
    }

    fun searchVerses(query: String) {
        viewModelScope.launch {
            val clean = ArabicNormalizer.stripDiacritics(query)
            if (clean.length < 2) {
                _searchResults.value = emptyList()
            } else {
                _searchResults.value = ayahDao.searchAyahs(clean)
            }
        }
    }

    fun startFullOfflineDownload() {
        viewModelScope.launch {
            syncRepo.downloadFullQuranWithTafsirs()
        }
    }

    fun resetOfflineDownloadState() {
        syncRepo.resetDownloadState()
    }

    // Reciter Selection, Playback & Offline Recitation Downloads
    fun setSelectedReciter(reciter: QuranReciter) {
        viewModelScope.launch {
            prefsRepo.setSelectedReciter(reciter)
        }
    }

    fun setMorningAdhkarSettings(enabled: Boolean, hour: Int, minute: Int, spoken: Boolean) {
        viewModelScope.launch {
            prefsRepo.setMorningAdhkarSettings(enabled, hour, minute, spoken)
            AdhkarAlarmScheduler.scheduleAdhkarAlarms(getApplication(), prefs.value)
        }
    }

    fun setEveningAdhkarSettings(enabled: Boolean, hour: Int, minute: Int, spoken: Boolean) {
        viewModelScope.launch {
            prefsRepo.setEveningAdhkarSettings(enabled, hour, minute, spoken)
            AdhkarAlarmScheduler.scheduleAdhkarAlarms(getApplication(), prefs.value)
        }
    }

    fun testAdhkarAlert(isMorning: Boolean) {
        if (isMorning) {
            audioHelper.playMorningAdhkarNatural(allowSynthesis = true)
        } else {
            audioHelper.playEveningAdhkarNatural(allowSynthesis = true)
        }
    }

    fun setSalawatSettings(enabled: Boolean, intervalHours: Int) {
        val safeHours = intervalHours.coerceIn(1, 10)
        viewModelScope.launch {
            prefsRepo.setSalawatSettings(enabled, safeHours)
            SalawatAlarmScheduler.scheduleSalawatAlarm(
                getApplication(),
                prefs.value.copy(
                    salawatReminderEnabled = enabled,
                    salawatIntervalHours = safeHours
                )
            )
            if (enabled) {
                audioHelper.prefetchSalawat()
            }
        }
    }

    fun testSalawatAlert() {
        audioHelper.playSalawatNatural()
    }

    fun playDhikr(dhikr: com.example.data.model.DhikrItem) {
        audioHelper.playDhikrNatural(dhikr)
    }

    fun clearRecitationStatusMessage() {
        _recitationStatusMessage.value = null
    }

    fun isAyahAudioCached(surah: Int, ayah: Int, reciter: QuranReciter = prefs.value.selectedReciter): Boolean =
        recitationRepo.isAyahDownloaded(reciter, surah, ayah)

    fun playSingleAyah(ayah: AyahEntity) {
        val reciter = prefs.value.selectedReciter
        val localFile = recitationRepo.cachedFileOrNull(reciter, ayah.surahNumber, ayah.ayahNumber)
        audioHelper.playAyahRecitation(
            surah = ayah.surahNumber,
            ayah = ayah.ayahNumber,
            fallbackArabicText = ayah.textUthmani,
            reciter = reciter,
            localFile = localFile,
            onStreamedOnline = {
                recitationRepo.cacheAyahInBackground(reciter, ayah.surahNumber, ayah.ayahNumber)
            },
            onPlaybackError = { msg ->
                _recitationStatusMessage.value = msg
            }
        )
        QuranRecitationService.syncForeground(getApplication())
    }

    fun playAyahList(ayahs: List<AyahEntity>, startFromAyah: AyahEntity? = null) {
        val startTarget = startFromAyah ?: ayahs.firstOrNull()
        val startSurah = startTarget?.surahNumber ?: _currentStudySurah.value
        val startAyah = startTarget?.ayahNumber ?: 1
        playContinuousFrom(startSurah, startAyah)
    }

    fun playContinuousFrom(startSurah: Int, startAyah: Int) {
        val reciter = prefs.value.selectedReciter
        audioHelper.playContinuousQuran(
            startSurah = startSurah,
            startAyah = startAyah,
            reciter = reciter,
            fileResolver = { s, a -> recitationRepo.cachedFileOrNull(reciter, s, a) },
            onAyahStreamedOnline = { s, a ->
                recitationRepo.cacheAyahInBackground(reciter, s, a)
            },
            onPrefetchNext = { ns, na ->
                recitationRepo.cacheAyahInBackground(reciter, ns, na)
            },
            onError = { msg ->
                _recitationStatusMessage.value = msg
            }
        )
        QuranRecitationService.syncForeground(getApplication())
    }

    fun pauseOrResumeRecitation() {
        audioHelper.toggleRecitationPauseResume()
    }

    fun skipToNextAyah() {
        audioHelper.skipToNextQuranAyah()
    }

    fun skipToPreviousAyah() {
        audioHelper.skipToPreviousQuranAyah()
    }

    fun stopRecitation() {
        tafsirSpeechJob?.cancel()
        tafsirSpeechJob = null
        audioHelper.stopAll()
    }

    fun downloadPageRecitation(
        pageNumber: Int,
        ayahs: List<AyahEntity>,
        reciter: QuranReciter = prefs.value.selectedReciter
    ) {
        val pairs = ayahs.map { it.surahNumber to it.ayahNumber }
        if (pairs.isEmpty()) return
        recitationRepo.startDownloadAyahs(
            reciter = reciter,
            ayahs = pairs,
            scopeLabelAr = "صفحة $pageNumber — ${reciter.nameAr}",
            scopeLabelEn = "Page $pageNumber — ${reciter.nameEn}"
        )
    }

    fun downloadSurahRecitation(
        surahNumber: Int,
        reciter: QuranReciter = prefs.value.selectedReciter
    ) {
        recitationRepo.startDownloadSurah(reciter, surahNumber)
    }

    fun downloadFullQuranRecitation(reciter: QuranReciter = prefs.value.selectedReciter) {
        recitationRepo.startDownloadFullQuran(reciter)
    }

    fun cancelRecitationDownload() {
        recitationRepo.cancelActiveDownload()
    }

    fun resetRecitationDownloadState() {
        recitationRepo.resetDownloadState()
    }

    fun deleteReciterDownloads(reciter: QuranReciter) {
        viewModelScope.launch {
            recitationRepo.deleteReciterDownloads(reciter)
        }
    }

    fun deleteSurahDownloads(reciter: QuranReciter, surahNumber: Int) {
        viewModelScope.launch {
            recitationRepo.deleteSurahDownloads(reciter, surahNumber)
        }
    }

    // Adhkar & Tasbih
    fun setMushafStudyMode(study: Boolean) {
        _mushafStudyMode.value = study
    }

    fun incrementDhikr(id: String, maxCount: Int) {
        val current = _dhikrCounts.value[id] ?: 0
        if (current < maxCount) {
            _dhikrCounts.value = _dhikrCounts.value + (id to current + 1)
        }
    }

    fun resetDhikr(id: String) {
        _dhikrCounts.value = _dhikrCounts.value - id
    }

    fun resetAllDhikr() {
        _dhikrCounts.value = emptyMap()
    }

    fun setStudioAiModel(option: AiImageModelOption) {
        _studioAiModel.value = option
    }

    fun generateStudioArt(customPrompt: String) {
        val prompt = customPrompt.trim().ifEmpty {
            "Serene Islamic geometric illumination art inspired by: $_studioSurahBadge — $_studioAyahText, warm gold and emerald arabesque, museum manuscript quality, no readable gibberish text"
        }
        viewModelScope.launch {
            _studioAiImageState.value = StudioAiImageState.Loading
            try {
                val apiKey = prefs.value.customGeminiApiKey.ifBlank {
                    prefsRepo.prefsFlow.first().customGeminiApiKey
                }
                val bmp = withTimeout(60_000L) {
                    scholarRepo.generateStudioArt(
                        modelId = _studioAiModel.value.modelId,
                        promptText = prompt,
                        ratio = _studioRatio.value,
                        customApiKey = apiKey
                    )
                }
                if (bmp != null) {
                    _generatedArtGallery.value = listOf(bmp) + _generatedArtGallery.value
                    _studioAiImageState.value = StudioAiImageState.Idle
                } else {
                    _studioAiImageState.value = StudioAiImageState.Error("لم يُرجع النموذج صورة صالحة.")
                }
            } catch (e: TimeoutCancellationException) {
                _studioAiImageState.value = StudioAiImageState.Error("انتهت مهلة توليد اللوحة (60 ثانية).")
            } catch (e: QuotaExceededException) {
                _studioAiImageState.value = StudioAiImageState.Error(
                    "تجاوزت حصة التوليد أو يلزم تفعيل خطة Blaze لتوليد الصور عبر Gemini."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Studio image generation failed", e)
                _studioAiImageState.value = StudioAiImageState.Error(
                    e.localizedMessage ?: "تعذر توليد اللوحة البصرية."
                )
            }
        }
    }

    fun incrementTasbih() {
        val target = prefs.value.tasbihCycleTarget
        val next = _tasbihCurrentCount.value + 1
        _tasbihCurrentCount.value = if (target > 0 && next > target) 1 else next
        viewModelScope.launch { prefsRepo.incrementTasbihTotal(1L) }
    }

    fun resetTasbihCycle() {
        _tasbihCurrentCount.value = 0
    }

    fun setTasbihCycleTarget(target: Int) {
        _tasbihCurrentCount.value = 0
        viewModelScope.launch { prefsRepo.setTasbihCycleTarget(target) }
    }

    fun setTasbihPreset(index: Int) {
        _tasbihCurrentCount.value = 0
        viewModelScope.launch { prefsRepo.setTasbihPreset(index) }
    }

    // Cross-screen jumps from Mushaf
    fun askScholarAboutAyah(ayah: AyahEntity) {
        val surah = QuranMetadata.surahByNumber(ayah.surahNumber)
        val isArabic = prefs.value.language == AppLanguage.AR
        _scholarAyahContext.value = if (isArabic) {
            "سورة ${surah.nameAr} (${ayah.surahNumber}:${ayah.ayahNumber}): ${ayah.textUthmani}"
        } else {
            "Surah ${surah.nameEn} (${ayah.surahNumber}:${ayah.ayahNumber}): ${ayah.textEn.ifBlank { ayah.textUthmani }}"
        }
        _activeTab.value = AppTab.AI_SCHOLAR
    }

    fun clearScholarContext() {
        _scholarAyahContext.value = null
    }

    fun openAyahInStudio(ayah: AyahEntity, tafsirType: TafsirType) {
        val surah = QuranMetadata.surahByNumber(ayah.surahNumber)
        val isArabic = prefs.value.language == AppLanguage.AR
        _studioAyahText.value = if (isArabic) ayah.textUthmani else ayah.textEn.ifBlank { ayah.textUthmani }
        _studioSurahBadge.value = if (isArabic) {
            "سورة ${surah.nameAr} • آية ${ayah.ayahNumber}"
        } else {
            "Surah ${surah.nameEn} • Ayah ${ayah.ayahNumber}"
        }
        _studioTafsirSnippet.value = if (isArabic) {
            if (tafsirType == TafsirType.MUYASSAR) ayah.tafsirMuyassar else ayah.tafsirTantawi
        } else {
            if (tafsirType == TafsirType.MUYASSAR) {
                ayah.tafsirMuyassarEn.ifBlank { ayah.textEn }
            } else {
                ayah.tafsirTantawiEn.ifBlank { ayah.textEn }
            }
        }
        _activeTab.value = AppTab.AYAH_STUDIO
    }

    fun updateStudioContent(ayahText: String, badge: String, tafsir: String) {
        _studioAyahText.value = ayahText
        _studioSurahBadge.value = badge
        _studioTafsirSnippet.value = tafsir
    }

    fun setStudioTheme(theme: StudioTheme) {
        _studioTheme.value = theme
    }

    fun setStudioRatio(ratio: StudioAspectRatio) {
        _studioRatio.value = ratio
    }

    // AI Scholar Chat
    fun sendScholarPrompt(promptText: String) {
        val trimmed = promptText.trim()
        if (trimmed.isEmpty() || _scholarUiState.value is ScholarUiState.Loading) return

        val contextNote = _scholarAyahContext.value
        _scholarAyahContext.value = null

        viewModelScope.launch {
            val userMsg = ChatMessageEntity(
                id = UUID.randomUUID().toString(),
                isUser = true,
                text = if (contextNote != null) "$trimmed\n\n[$contextNote]" else trimmed,
                timestampMillis = System.currentTimeMillis()
            )
            chatDao.insert(userMsg)
            _scholarUiState.value = ScholarUiState.Loading
            _streamingReply.value = ""

            val accumulator = StringBuilder()
            try {
                val apiKey = prefs.value.customGeminiApiKey.ifBlank {
                    prefsRepo.prefsFlow.first().customGeminiApiKey
                }
                withTimeout(75_000L) {
                    scholarRepo.streamScholarResponse(
                        userPrompt = trimmed,
                        ayahContext = contextNote,
                        customApiKey = apiKey
                    ).collect { chunk ->
                        accumulator.append(chunk)
                        _streamingReply.value = accumulator.toString()
                    }
                }
                val finalAnswer = accumulator.toString().trim()
                if (finalAnswer.isNotEmpty()) {
                    chatDao.insert(
                        ChatMessageEntity(
                            id = UUID.randomUUID().toString(),
                            isUser = false,
                            text = finalAnswer,
                            timestampMillis = System.currentTimeMillis()
                        )
                    )
                    _scholarUiState.value = ScholarUiState.Idle
                } else {
                    _scholarUiState.value = ScholarUiState.Error("لم يتم استلام رد من النموذج، يرجى المحاولة مرة أخرى.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI Scholar request timed out", e)
                _scholarUiState.value = ScholarUiState.Error("انتهت مهلة الاتصال (75 ثانية). يرجى المحاولة مجدداً.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Scholar generation failed", e)
                _scholarUiState.value = ScholarUiState.Error(
                    e.localizedMessage ?: "تعذر الاتصال بالمُفسّر الذكي."
                )
            } finally {
                _streamingReply.value = null
            }
        }
    }

    fun clearScholarChat() {
        viewModelScope.launch {
            chatDao.clearAll()
            _scholarUiState.value = ScholarUiState.Idle
        }
    }

    fun saveCustomGeminiApiKey(rawKey: String) {
        val clean = rawKey.trim()
        if (clean.isEmpty()) {
            clearCustomGeminiApiKey()
            return
        }
        viewModelScope.launch {
            _apiKeySaveState.value = ApiKeySaveState.Validating
            when (val res = scholarRepo.validateCustomApiKey(clean)) {
                is ApiKeyValidationResult.Valid -> {
                    prefsRepo.setCustomGeminiApiKey(clean)
                    _scholarUiState.value = ScholarUiState.Idle
                    _studioAiImageState.value = StudioAiImageState.Idle
                    _apiKeySaveState.value = ApiKeySaveState.Saved("تم التحقق من المفتاح وحفظه بنجاح.")
                }
                is ApiKeyValidationResult.SavedOffline -> {
                    prefsRepo.setCustomGeminiApiKey(clean)
                    _scholarUiState.value = ScholarUiState.Idle
                    _studioAiImageState.value = StudioAiImageState.Idle
                    _apiKeySaveState.value = ApiKeySaveState.Saved("تم حفظ المفتاح على جهازك بنجاح.")
                }
                is ApiKeyValidationResult.Invalid -> {
                    _apiKeySaveState.value = ApiKeySaveState.Error(res.message)
                }
            }
        }
    }

    fun clearCustomGeminiApiKey() {
        viewModelScope.launch {
            prefsRepo.setCustomGeminiApiKey("")
            _apiKeySaveState.value = ApiKeySaveState.Saved("تم مسح المفتاح والعودة للوضع الافتراضي.")
        }
    }

    fun resetApiKeySaveState() {
        _apiKeySaveState.value = ApiKeySaveState.Idle
    }

    override fun onCleared() {
        // Keep AppAudioHub alive across activity recreations/backgrounding so QuranRecitationService keeps playing
        super.onCleared()
    }
}
