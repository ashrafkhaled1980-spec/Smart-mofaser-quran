package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AdhanFormat
import com.example.data.model.AppLanguage
import com.example.data.model.AsrMadhab
import com.example.data.model.CalculationMethod
import com.example.data.model.CityInfo
import com.example.data.model.MuadhinVoice
import com.example.data.model.PrayerType
import com.example.data.model.QuranReciter
import com.example.data.seed.CitiesData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "muadhin_mushaf_prefs")

data class UserPrefsState(
    val language: AppLanguage = AppLanguage.AR,
    val isDarkTheme: Boolean = true,
    val selectedCity: CityInfo = CitiesData.cities.first(),
    val calculationMethod: CalculationMethod = CalculationMethod.UMM_AL_QURA,
    val asrMadhab: AsrMadhab = AsrMadhab.SHAFII,
    val prePrayerMinutes: Int = 10,
    val preAlertEnabledPrayers: Set<PrayerType> = PrayerType.entries.toSet(),
    val adhanEnabledPrayers: Set<PrayerType> = setOf(
        PrayerType.FAJR, PrayerType.DHUHR, PrayerType.ASR, PrayerType.MAGHRIB, PrayerType.ISHA
    ),
    val muadhinVoice: MuadhinVoice = MuadhinVoice.MAKKAH,
    val adhanFormat: AdhanFormat = AdhanFormat.FULL,
    val notificationsEnabled: Boolean = true,
    val lastReadSurah: Int = 1,
    val lastReadAyah: Int = 1,
    val lastReadPage: Int = 1,
    val completedJuz: Set<Int> = emptySet(),
    val tasbihTotalCount: Long = 0L,
    val tasbihCycleTarget: Int = 33,
    val tasbihSelectedPresetIndex: Int = 0,
    val customGeminiApiKey: String = "",
    val selectedReciter: QuranReciter = QuranReciter.ALAFASY,
    val morningAdhkarEnabled: Boolean = true,
    val morningAdhkarHour: Int = 6,
    val morningAdhkarMinute: Int = 0,
    val morningAdhkarSpoken: Boolean = true,
    val eveningAdhkarEnabled: Boolean = true,
    val eveningAdhkarHour: Int = 17,
    val eveningAdhkarMinute: Int = 0,
    val eveningAdhkarSpoken: Boolean = true,
    val salawatReminderEnabled: Boolean = false,
    val salawatIntervalHours: Int = 1,
    val prayerSilentModeEnabled: Boolean = false
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val CITY_ID = stringPreferencesKey("city_id")
        val CITY_NAME_AR = stringPreferencesKey("city_name_ar")
        val CITY_NAME_EN = stringPreferencesKey("city_name_en")
        val CITY_COUNTRY_AR = stringPreferencesKey("city_country_ar")
        val CITY_COUNTRY_EN = stringPreferencesKey("city_country_en")
        val CITY_LAT = doublePreferencesKey("city_lat")
        val CITY_LON = doublePreferencesKey("city_lon")
        val CITY_TZ = doublePreferencesKey("city_tz")
        val CALC_METHOD = stringPreferencesKey("calc_method")
        val ASR_MADHAB = stringPreferencesKey("asr_madhab")
        val PRE_PRAYER_MINUTES = intPreferencesKey("pre_prayer_minutes")
        val PRE_ALERT_PRAYERS = stringSetPreferencesKey("pre_alert_prayers")
        val ADHAN_PRAYERS = stringSetPreferencesKey("adhan_prayers")
        val MUADHIN_VOICE = stringPreferencesKey("muadhin_voice")
        val ADHAN_FORMAT = stringPreferencesKey("adhan_format")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val LAST_READ_SURAH = intPreferencesKey("last_read_surah")
        val LAST_READ_AYAH = intPreferencesKey("last_read_ayah")
        val LAST_READ_PAGE = intPreferencesKey("last_read_page")
        val COMPLETED_JUZ = stringSetPreferencesKey("completed_juz")
        val TASBIH_TOTAL = stringPreferencesKey("tasbih_total")
        val TASBIH_CYCLE = intPreferencesKey("tasbih_cycle")
        val TASBIH_PRESET = intPreferencesKey("tasbih_preset")
        val CUSTOM_GEMINI_API_KEY = stringPreferencesKey("custom_gemini_api_key")
        val SELECTED_RECITER = stringPreferencesKey("selected_reciter")
        val MORNING_ADHIKAR_ENABLED = booleanPreferencesKey("morning_adhkar_enabled")
        val MORNING_ADHIKAR_HOUR = intPreferencesKey("morning_adhkar_hour")
        val MORNING_ADHIKAR_MINUTE = intPreferencesKey("morning_adhkar_minute")
        val MORNING_ADHIKAR_SPOKEN = booleanPreferencesKey("morning_adhkar_spoken")
        val EVENING_ADHIKAR_ENABLED = booleanPreferencesKey("evening_adhkar_enabled")
        val EVENING_ADHIKAR_HOUR = intPreferencesKey("evening_adhkar_hour")
        val EVENING_ADHIKAR_MINUTE = intPreferencesKey("evening_adhkar_minute")
        val EVENING_ADHIKAR_SPOKEN = booleanPreferencesKey("evening_adhkar_spoken")
        val SALAWAT_ENABLED = booleanPreferencesKey("salawat_reminder_enabled")
        val SALAWAT_INTERVAL_HOURS = intPreferencesKey("salawat_interval_hours")
        val PRAYER_SILENT_ENABLED = booleanPreferencesKey("prayer_silent_mode_enabled")
    }

    val prefsFlow: Flow<UserPrefsState> = context.dataStore.data.map { prefs ->
        val defaultCity = CitiesData.cities.first()
        val city = CityInfo(
            id = prefs[Keys.CITY_ID] ?: defaultCity.id,
            nameAr = prefs[Keys.CITY_NAME_AR] ?: defaultCity.nameAr,
            nameEn = prefs[Keys.CITY_NAME_EN] ?: defaultCity.nameEn,
            countryAr = prefs[Keys.CITY_COUNTRY_AR] ?: defaultCity.countryAr,
            countryEn = prefs[Keys.CITY_COUNTRY_EN] ?: defaultCity.countryEn,
            latitude = prefs[Keys.CITY_LAT] ?: defaultCity.latitude,
            longitude = prefs[Keys.CITY_LON] ?: defaultCity.longitude,
            timezoneOffsetHours = prefs[Keys.CITY_TZ] ?: defaultCity.timezoneOffsetHours
        )

        val preAlertSet = prefs[Keys.PRE_ALERT_PRAYERS]?.mapNotNull { id ->
            PrayerType.entries.find { it.id == id }
        }?.toSet() ?: PrayerType.entries.toSet()

        val adhanSet = prefs[Keys.ADHAN_PRAYERS]?.mapNotNull { id ->
            PrayerType.entries.find { it.id == id && it.supportsAdhan }
        }?.toSet() ?: setOf(
            PrayerType.FAJR, PrayerType.DHUHR, PrayerType.ASR, PrayerType.MAGHRIB, PrayerType.ISHA
        )

        val juzSet = prefs[Keys.COMPLETED_JUZ]?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()

        UserPrefsState(
            language = AppLanguage.entries.find { it.code == prefs[Keys.LANGUAGE] } ?: AppLanguage.AR,
            isDarkTheme = prefs[Keys.DARK_THEME] ?: true,
            selectedCity = city,
            calculationMethod = CalculationMethod.entries.find { it.id == prefs[Keys.CALC_METHOD] }
                ?: CalculationMethod.UMM_AL_QURA,
            asrMadhab = AsrMadhab.entries.find { it.id == prefs[Keys.ASR_MADHAB] }
                ?: AsrMadhab.SHAFII,
            prePrayerMinutes = prefs[Keys.PRE_PRAYER_MINUTES] ?: 10,
            preAlertEnabledPrayers = preAlertSet,
            adhanEnabledPrayers = adhanSet,
            muadhinVoice = MuadhinVoice.entries.find { it.id == prefs[Keys.MUADHIN_VOICE] }
                ?: MuadhinVoice.MAKKAH,
            adhanFormat = AdhanFormat.entries.find { it.id == prefs[Keys.ADHAN_FORMAT] }
                ?: AdhanFormat.FULL,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            lastReadSurah = prefs[Keys.LAST_READ_SURAH] ?: 1,
            lastReadAyah = prefs[Keys.LAST_READ_AYAH] ?: 1,
            lastReadPage = prefs[Keys.LAST_READ_PAGE] ?: 1,
            completedJuz = juzSet,
            tasbihTotalCount = prefs[Keys.TASBIH_TOTAL]?.toLongOrNull() ?: 0L,
            tasbihCycleTarget = prefs[Keys.TASBIH_CYCLE] ?: 33,
            tasbihSelectedPresetIndex = prefs[Keys.TASBIH_PRESET] ?: 0,
            customGeminiApiKey = prefs[Keys.CUSTOM_GEMINI_API_KEY].orEmpty(),
            selectedReciter = QuranReciter.entries.find { it.id == prefs[Keys.SELECTED_RECITER] }
                ?: QuranReciter.ALAFASY,
            morningAdhkarEnabled = prefs[Keys.MORNING_ADHIKAR_ENABLED] ?: true,
            morningAdhkarHour = prefs[Keys.MORNING_ADHIKAR_HOUR] ?: 6,
            morningAdhkarMinute = prefs[Keys.MORNING_ADHIKAR_MINUTE] ?: 0,
            morningAdhkarSpoken = prefs[Keys.MORNING_ADHIKAR_SPOKEN] ?: true,
            eveningAdhkarEnabled = prefs[Keys.EVENING_ADHIKAR_ENABLED] ?: true,
            eveningAdhkarHour = prefs[Keys.EVENING_ADHIKAR_HOUR] ?: 17,
            eveningAdhkarMinute = prefs[Keys.EVENING_ADHIKAR_MINUTE] ?: 0,
            eveningAdhkarSpoken = prefs[Keys.EVENING_ADHIKAR_SPOKEN] ?: true,
            salawatReminderEnabled = prefs[Keys.SALAWAT_ENABLED] ?: false,
            salawatIntervalHours = (prefs[Keys.SALAWAT_INTERVAL_HOURS] ?: 1).coerceIn(1, 10),
            prayerSilentModeEnabled = prefs[Keys.PRAYER_SILENT_ENABLED] ?: false
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setDarkTheme(dark: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = dark }
    }

    suspend fun setCity(city: CityInfo) {
        context.dataStore.edit {
            it[Keys.CITY_ID] = city.id
            it[Keys.CITY_NAME_AR] = city.nameAr
            it[Keys.CITY_NAME_EN] = city.nameEn
            it[Keys.CITY_COUNTRY_AR] = city.countryAr
            it[Keys.CITY_COUNTRY_EN] = city.countryEn
            it[Keys.CITY_LAT] = city.latitude
            it[Keys.CITY_LON] = city.longitude
            it[Keys.CITY_TZ] = city.timezoneOffsetHours
        }
    }

    suspend fun setCalculationMethod(method: CalculationMethod) {
        context.dataStore.edit { it[Keys.CALC_METHOD] = method.id }
    }

    suspend fun setAsrMadhab(madhab: AsrMadhab) {
        context.dataStore.edit { it[Keys.ASR_MADHAB] = madhab.id }
    }

    suspend fun setPrePrayerMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.PRE_PRAYER_MINUTES] = minutes }
    }

    suspend fun setPreAlertPrayers(prayers: Set<PrayerType>) {
        context.dataStore.edit { it[Keys.PRE_ALERT_PRAYERS] = prayers.map { p -> p.id }.toSet() }
    }

    suspend fun setAdhanPrayers(prayers: Set<PrayerType>) {
        context.dataStore.edit {
            it[Keys.ADHAN_PRAYERS] = prayers.filter { p -> p.supportsAdhan }.map { p -> p.id }.toSet()
        }
    }

    suspend fun setMuadhinVoice(voice: MuadhinVoice) {
        context.dataStore.edit { it[Keys.MUADHIN_VOICE] = voice.id }
    }

    suspend fun setAdhanFormat(format: AdhanFormat) {
        context.dataStore.edit { it[Keys.ADHAN_FORMAT] = format.id }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setLastReadPosition(surah: Int, ayah: Int, page: Int) {
        context.dataStore.edit {
            it[Keys.LAST_READ_SURAH] = surah
            it[Keys.LAST_READ_AYAH] = ayah
            it[Keys.LAST_READ_PAGE] = page.coerceIn(1, 604)
        }
    }

    suspend fun toggleJuzCompletion(juzNumber: Int) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.COMPLETED_JUZ]?.toMutableSet() ?: mutableSetOf()
            val key = juzNumber.toString()
            if (current.contains(key)) current.remove(key) else current.add(key)
            prefs[Keys.COMPLETED_JUZ] = current
        }
    }

    suspend fun incrementTasbihTotal(delta: Long = 1L) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.TASBIH_TOTAL]?.toLongOrNull() ?: 0L
            prefs[Keys.TASBIH_TOTAL] = (current + delta).toString()
        }
    }

    suspend fun setTasbihCycleTarget(target: Int) {
        context.dataStore.edit { it[Keys.TASBIH_CYCLE] = target }
    }

    suspend fun setTasbihPreset(index: Int) {
        context.dataStore.edit { it[Keys.TASBIH_PRESET] = index }
    }

    suspend fun setCustomGeminiApiKey(apiKey: String) {
        val clean = apiKey.trim()
        context.dataStore.edit { prefs ->
            if (clean.isEmpty()) {
                prefs.remove(Keys.CUSTOM_GEMINI_API_KEY)
            } else {
                prefs[Keys.CUSTOM_GEMINI_API_KEY] = clean
            }
        }
    }

    suspend fun setSelectedReciter(reciter: QuranReciter) {
        context.dataStore.edit { it[Keys.SELECTED_RECITER] = reciter.id }
    }

    suspend fun setMorningAdhkarSettings(enabled: Boolean, hour: Int, minute: Int, spoken: Boolean) {
        context.dataStore.edit {
            it[Keys.MORNING_ADHIKAR_ENABLED] = enabled
            it[Keys.MORNING_ADHIKAR_HOUR] = hour
            it[Keys.MORNING_ADHIKAR_MINUTE] = minute
            it[Keys.MORNING_ADHIKAR_SPOKEN] = spoken
        }
    }

    suspend fun setEveningAdhkarSettings(enabled: Boolean, hour: Int, minute: Int, spoken: Boolean) {
        context.dataStore.edit {
            it[Keys.EVENING_ADHIKAR_ENABLED] = enabled
            it[Keys.EVENING_ADHIKAR_HOUR] = hour
            it[Keys.EVENING_ADHIKAR_MINUTE] = minute
            it[Keys.EVENING_ADHIKAR_SPOKEN] = spoken
        }
    }

    suspend fun setSalawatSettings(enabled: Boolean, intervalHours: Int) {
        context.dataStore.edit {
            it[Keys.SALAWAT_ENABLED] = enabled
            it[Keys.SALAWAT_INTERVAL_HOURS] = intervalHours.coerceIn(1, 10)
        }
    }

    suspend fun setPrayerSilentModeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PRAYER_SILENT_ENABLED] = enabled }
    }
}
