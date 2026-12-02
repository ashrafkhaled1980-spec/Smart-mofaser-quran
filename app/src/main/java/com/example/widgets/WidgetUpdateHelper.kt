package com.example.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserPrefsState
import com.example.data.model.AppLanguage
import com.example.data.model.DhikrCategory
import com.example.data.model.PrayerTimeEntry
import com.example.data.model.PrayerTimesResult
import com.example.data.model.PrayerType
import com.example.data.seed.AdhkarAndNamesData
import com.example.data.seed.QuranMetadata
import com.example.ui.AppTab
import com.example.util.PrayerTimeCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar

object WidgetUpdateHelper {

    private const val TAG = "WidgetUpdateHelper"
    const val ACTION_REFRESH_WIDGETS = "com.example.widgets.ACTION_REFRESH_WIDGETS"
    private const val ALARM_REQUEST_CODE = 88401

    fun refreshAllWidgetsAsync(context: Context) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = UserPreferencesRepository(appContext).prefsFlow.first()
                refreshAllWidgets(appContext, prefs)
            } catch (e: Exception) {
                Log.w(TAG, "Failed async widget refresh", e)
            }
        }
    }

    fun refreshAllWidgets(context: Context, prefs: UserPrefsState) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val now = System.currentTimeMillis()
        val prayerResult = PrayerTimeCalculator.calculateForDate(
            city = prefs.selectedCity,
            method = prefs.calculationMethod,
            madhab = prefs.asrMadhab,
            nowMillis = now
        )

        val prayerIds = manager.getAppWidgetIds(
            ComponentName(appContext, PrayerTimesWidgetProvider::class.java)
        )
        if (prayerIds.isNotEmpty()) {
            val views = buildPrayerTimesRemoteViews(appContext, prefs, prayerResult, now)
            manager.updateAppWidget(prayerIds, views)
        }

        val compactIds = manager.getAppWidgetIds(
            ComponentName(appContext, NextPrayerCompactWidgetProvider::class.java)
        )
        if (compactIds.isNotEmpty()) {
            val views = buildCompactPrayerRemoteViews(appContext, prefs, prayerResult, now)
            manager.updateAppWidget(compactIds, views)
        }

        val mushafIds = manager.getAppWidgetIds(
            ComponentName(appContext, MushafAdhkarWidgetProvider::class.java)
        )
        if (mushafIds.isNotEmpty()) {
            val views = buildMushafAdhkarRemoteViews(appContext, prefs, now)
            manager.updateAppWidget(mushafIds, views)
        }

        if (prayerIds.isNotEmpty() || compactIds.isNotEmpty()) {
            scheduleNextBoundaryRefresh(appContext, prayerResult.nextPrayerEpochMillis)
        } else {
            cancelBoundaryRefresh(appContext)
        }
    }

    fun buildPrayerTimesRemoteViews(
        context: Context,
        prefs: UserPrefsState,
        prayerResult: PrayerTimesResult,
        nowMillis: Long = System.currentTimeMillis()
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_prayer_times)
        val isDark = prefs.isDarkTheme
        val isAr = prefs.language == AppLanguage.AR

        val bgRes = if (isDark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
        val cardRes = if (isDark) R.drawable.widget_card_dark else R.drawable.widget_card_light
        val inactiveCellRes = if (isDark) R.drawable.widget_pill_inactive_dark else R.drawable.widget_pill_inactive_light

        val primaryText = if (isDark) Color.parseColor("#F0EFEA") else Color.parseColor("#1A1F1C")
        val secondaryText = if (isDark) Color.parseColor("#A1ACA6") else Color.parseColor("#55605B")
        val highlightTitleColor = if (isDark) Color.parseColor("#A7F3D0") else Color.parseColor("#076E4B")
        val highlightValueColor = if (isDark) Color.parseColor("#FFFFFF") else Color.parseColor("#032119")
        val goldAccent = if (isDark) Color.parseColor("#E5A93B") else Color.parseColor("#9A6B12")
        val countdownColor = if (isDark) Color.parseColor("#FFE4A3") else Color.parseColor("#076E4B")
        val iconTint = if (isDark) Color.parseColor("#10B981") else Color.parseColor("#0E9F6E")

        views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)
        views.setInt(R.id.widget_next_card, "setBackgroundResource", cardRes)
        views.setInt(R.id.widget_mosque_icon, "setColorFilter", iconTint)
        views.setInt(R.id.widget_refresh_btn, "setColorFilter", secondaryText)

        val cityTitle = if (isAr) prefs.selectedCity.nameAr else prefs.selectedCity.nameEn
        val hijriDate = PrayerTimeCalculator.formatHijriDate(prefs.language, nowMillis, prefs.selectedCity)
        views.setTextViewText(R.id.widget_city_title, cityTitle)
        views.setTextColor(R.id.widget_city_title, primaryText)
        views.setTextViewText(R.id.widget_date_subtitle, hijriDate)
        views.setTextColor(R.id.widget_date_subtitle, secondaryText)

        val nextEntry = prayerResult.entries.find { it.type == prayerResult.nextPrayer }
            ?: prayerResult.entries.first()
        val nextName = if (isAr) nextEntry.type.nameAr else nextEntry.type.nameEn
        val nextTimeStr = PrayerTimeCalculator.formatTime(nextEntry.hour, nextEntry.minute, prefs.language)
        views.setTextViewText(
            R.id.widget_next_label,
            if (isAr) "الصلاة القادمة" else "Next Prayer"
        )
        views.setTextColor(R.id.widget_next_label, highlightTitleColor)
        views.setTextViewText(R.id.widget_next_prayer_name_time, "$nextName • $nextTimeStr")
        views.setTextColor(R.id.widget_next_prayer_name_time, highlightValueColor)

        views.setTextViewText(
            R.id.widget_remaining_caption,
            if (isAr) "الوقت المتبقي" else "Remaining"
        )
        views.setTextColor(R.id.widget_remaining_caption, goldAccent)

        val remainingMs = (prayerResult.nextPrayerEpochMillis - nowMillis).coerceAtLeast(0L)
        views.setChronometerCountDown(R.id.widget_next_countdown, true)
        views.setChronometer(
            R.id.widget_next_countdown,
            SystemClock.elapsedRealtime() + remainingMs,
            null,
            true
        )
        views.setTextColor(R.id.widget_next_countdown, countdownColor)

        val cellMappings = listOf(
            Triple(PrayerType.FAJR, R.id.widget_cell_fajr, R.id.widget_fajr_name to R.id.widget_fajr_time),
            Triple(PrayerType.DHUHR, R.id.widget_cell_dhuhr, R.id.widget_dhuhr_name to R.id.widget_dhuhr_time),
            Triple(PrayerType.ASR, R.id.widget_cell_asr, R.id.widget_asr_name to R.id.widget_asr_time),
            Triple(PrayerType.MAGHRIB, R.id.widget_cell_maghrib, R.id.widget_maghrib_name to R.id.widget_maghrib_time),
            Triple(PrayerType.ISHA, R.id.widget_cell_isha, R.id.widget_isha_name to R.id.widget_isha_time)
        )

        for ((prayerType, cellId, textIds) in cellMappings) {
            val (nameId, timeId) = textIds
            val entry: PrayerTimeEntry? = prayerResult.entries.find { it.type == prayerType }
            val isNext = prayerResult.nextPrayer == prayerType
            val label = if (isAr) prayerType.nameAr else prayerType.nameEn
            val formatted = entry?.let {
                PrayerTimeCalculator.formatTime(it.hour, it.minute, prefs.language)
            } ?: "--:--"

            views.setTextViewText(nameId, label)
            views.setTextViewText(timeId, formatted)

            if (isNext) {
                views.setInt(cellId, "setBackgroundResource", R.drawable.widget_pill_active)
                views.setTextColor(nameId, Color.WHITE)
                views.setTextColor(timeId, Color.WHITE)
            } else {
                views.setInt(cellId, "setBackgroundResource", inactiveCellRes)
                views.setTextColor(nameId, secondaryText)
                views.setTextColor(timeId, primaryText)
            }
        }

        views.setOnClickPendingIntent(
            R.id.widget_root,
            openTabPendingIntent(context, AppTab.MUADHIN, requestCode = 7101)
        )
        views.setOnClickPendingIntent(
            R.id.widget_refresh_btn,
            refreshBroadcastPendingIntent(context, requestCode = 7201)
        )
        return views
    }

    fun buildCompactPrayerRemoteViews(
        context: Context,
        prefs: UserPrefsState,
        prayerResult: PrayerTimesResult,
        nowMillis: Long = System.currentTimeMillis()
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_next_prayer_compact)
        val isDark = prefs.isDarkTheme
        val isAr = prefs.language == AppLanguage.AR

        val bgRes = if (isDark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
        val primaryText = if (isDark) Color.parseColor("#FFFFFF") else Color.parseColor("#1A1F1C")
        val secondaryText = if (isDark) Color.parseColor("#A1ACA6") else Color.parseColor("#55605B")
        val accentColor = if (isDark) Color.parseColor("#10B981") else Color.parseColor("#076E4B")
        val countdownColor = if (isDark) Color.parseColor("#FFE4A3") else Color.parseColor("#9A6B12")

        views.setInt(R.id.widget_compact_root, "setBackgroundResource", bgRes)
        views.setInt(R.id.widget_compact_mosque_icon, "setColorFilter", accentColor)
        views.setInt(R.id.widget_compact_refresh, "setColorFilter", secondaryText)

        val cityTitle = if (isAr) prefs.selectedCity.nameAr else prefs.selectedCity.nameEn
        views.setTextViewText(R.id.widget_compact_city, cityTitle)
        views.setTextColor(R.id.widget_compact_city, secondaryText)

        val nextEntry = prayerResult.entries.find { it.type == prayerResult.nextPrayer }
            ?: prayerResult.entries.first()
        val nextName = if (isAr) nextEntry.type.nameAr else nextEntry.type.nameEn
        val nextTime = PrayerTimeCalculator.formatTime(nextEntry.hour, nextEntry.minute, prefs.language)
        views.setTextViewText(R.id.widget_compact_prayer, "$nextName • $nextTime")
        views.setTextColor(R.id.widget_compact_prayer, primaryText)

        views.setTextViewText(
            R.id.widget_compact_caption,
            if (isAr) "متبقي" else "In"
        )
        views.setTextColor(R.id.widget_compact_caption, accentColor)

        val remainingMs = (prayerResult.nextPrayerEpochMillis - nowMillis).coerceAtLeast(0L)
        views.setChronometerCountDown(R.id.widget_compact_countdown, true)
        views.setChronometer(
            R.id.widget_compact_countdown,
            SystemClock.elapsedRealtime() + remainingMs,
            null,
            true
        )
        views.setTextColor(R.id.widget_compact_countdown, countdownColor)

        views.setOnClickPendingIntent(
            R.id.widget_compact_root,
            openTabPendingIntent(context, AppTab.MUADHIN, requestCode = 7102)
        )
        views.setOnClickPendingIntent(
            R.id.widget_compact_refresh,
            refreshBroadcastPendingIntent(context, requestCode = 7202)
        )
        return views
    }

    fun buildMushafAdhkarRemoteViews(
        context: Context,
        prefs: UserPrefsState,
        nowMillis: Long = System.currentTimeMillis()
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_mushaf_adhkar)
        val isDark = prefs.isDarkTheme
        val isAr = prefs.language == AppLanguage.AR

        val bgRes = if (isDark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
        val cardRes = if (isDark) R.drawable.widget_card_dark else R.drawable.widget_card_light
        val btnBgRes = if (isDark) R.drawable.widget_pill_inactive_dark else R.drawable.widget_pill_inactive_light

        val primaryText = if (isDark) Color.parseColor("#F0EFEA") else Color.parseColor("#1A1F1C")
        val labelAccent = if (isDark) Color.parseColor("#10B981") else Color.parseColor("#076E4B")
        val goldAccent = if (isDark) Color.parseColor("#E5A93B") else Color.parseColor("#9A6B12")

        views.setInt(R.id.widget_mushaf_root, "setBackgroundResource", bgRes)
        views.setInt(R.id.widget_dhikr_card, "setBackgroundResource", cardRes)
        views.setInt(R.id.widget_action_mushaf, "setBackgroundResource", btnBgRes)
        views.setInt(R.id.widget_action_adhkar, "setBackgroundResource", btnBgRes)
        views.setInt(R.id.widget_action_scholar, "setBackgroundResource", btnBgRes)

        val surah = QuranMetadata.surahByNumber(prefs.lastReadSurah)
        val juz = QuranMetadata.juzForPage(prefs.lastReadPage)
        views.setTextViewText(
            R.id.widget_mushaf_label,
            if (isAr) "آخر موضع قراءة" else "Last Reading Position"
        )
        views.setTextColor(R.id.widget_mushaf_label, labelAccent)

        val posText = if (isAr) {
            "سورة ${surah.nameAr} • ص ${prefs.lastReadPage} • ج ${juz.number}"
        } else {
            "${surah.nameEn} • P.${prefs.lastReadPage} • Juz ${juz.number}"
        }
        views.setTextViewText(R.id.widget_mushaf_position, posText)
        views.setTextColor(R.id.widget_mushaf_position, primaryText)

        views.setTextViewText(
            R.id.widget_continue_btn,
            if (isAr) "متابعة القراءة" else "Continue"
        )

        // Pick a time-appropriate dhikr (Morning before noon, Evening after 15:00, Comprehensive Dua otherwise)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val targetCategory = when {
            hour in 4..11 -> DhikrCategory.MORNING
            hour in 15..20 -> DhikrCategory.EVENING
            else -> DhikrCategory.COMPREHENSIVE_DUA
        }
        val pool = AdhkarAndNamesData.adhkarList.filter { it.category == targetCategory }
        val dayIndex = cal.get(Calendar.DAY_OF_YEAR)
        val pickedDhikr = pool.getOrNull(dayIndex % pool.size.coerceAtLeast(1))
            ?: AdhkarAndNamesData.adhkarList.first()

        val dhikrTitle = if (isAr) {
            when (targetCategory) {
                DhikrCategory.MORNING -> "من أذكار الصباح"
                DhikrCategory.EVENING -> "من أذكار المساء"
                else -> "دعاء وذكر اليوم"
            }
        } else {
            when (targetCategory) {
                DhikrCategory.MORNING -> "Morning Dhikr"
                DhikrCategory.EVENING -> "Evening Dhikr"
                else -> "Daily Dhikr"
            }
        }
        views.setTextViewText(R.id.widget_dhikr_title, dhikrTitle)
        views.setTextColor(R.id.widget_dhikr_title, goldAccent)
        views.setTextViewText(R.id.widget_dhikr_text, pickedDhikr.textAr)
        views.setTextColor(R.id.widget_dhikr_text, primaryText)

        views.setTextViewText(R.id.widget_action_mushaf_text, if (isAr) "المصحف" else "Mushaf")
        views.setTextViewText(R.id.widget_action_adhkar_text, if (isAr) "الأذكار" else "Adhkar")
        views.setTextViewText(R.id.widget_action_scholar_text, if (isAr) "المُفسّر" else "Scholar")
        views.setTextColor(R.id.widget_action_mushaf_text, primaryText)
        views.setTextColor(R.id.widget_action_adhkar_text, primaryText)
        views.setTextColor(R.id.widget_action_scholar_text, primaryText)
        views.setInt(R.id.widget_action_mushaf_icon, "setColorFilter", labelAccent)
        views.setInt(R.id.widget_action_adhkar_icon, "setColorFilter", goldAccent)
        views.setInt(R.id.widget_action_scholar_icon, "setColorFilter", labelAccent)

        val openMushafLastPagePi = openTabPendingIntent(
            context = context,
            tab = AppTab.MUSHAF,
            mushafPage = prefs.lastReadPage,
            requestCode = 7103
        )
        views.setOnClickPendingIntent(R.id.widget_continue_btn, openMushafLastPagePi)
        views.setOnClickPendingIntent(R.id.widget_action_mushaf, openMushafLastPagePi)
        views.setOnClickPendingIntent(
            R.id.widget_dhikr_card,
            openTabPendingIntent(context, AppTab.QIBLA_ADHKAR, requestCode = 7104)
        )
        views.setOnClickPendingIntent(
            R.id.widget_action_adhkar,
            openTabPendingIntent(context, AppTab.QIBLA_ADHKAR, requestCode = 7105)
        )
        views.setOnClickPendingIntent(
            R.id.widget_action_scholar,
            openTabPendingIntent(context, AppTab.AI_SCHOLAR, requestCode = 7106)
        )

        return views
    }

    private fun openTabPendingIntent(
        context: Context,
        tab: AppTab,
        mushafPage: Int? = null,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_TAB, tab.route)
            if (mushafPage != null) {
                putExtra(MainActivity.EXTRA_OPEN_MUSHAF_PAGE, mushafPage)
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun refreshBroadcastPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, PrayerTimesWidgetProvider::class.java).apply {
            action = ACTION_REFRESH_WIDGETS
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleNextBoundaryRefresh(context: Context, nextPrayerEpochMillis: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = (nextPrayerEpochMillis + 1_500L).coerceAtLeast(System.currentTimeMillis() + 5_000L)
        val pi = refreshBroadcastPendingIntent(context, ALARM_REQUEST_CODE)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC, triggerAt, pi)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, triggerAt, pi)
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC, triggerAt, pi)
            }
        } catch (_: SecurityException) {
            try {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, triggerAt, pi)
            } catch (_: Exception) {
            }
        } catch (_: Exception) {
        }
    }

    private fun cancelBoundaryRefresh(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = refreshBroadcastPendingIntent(context, ALARM_REQUEST_CODE)
        try {
            alarmManager.cancel(pi)
        } catch (_: Exception) {
        }
    }
}
