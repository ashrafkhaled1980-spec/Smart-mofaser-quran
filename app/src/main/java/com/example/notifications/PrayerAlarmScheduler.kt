package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.local.UserPrefsState
import com.example.data.model.PrayerType
import com.example.util.PrayerTimeCalculator

object PrayerAlarmScheduler {

    const val EXTRA_PRAYER_ID = "extra_prayer_id"
    const val EXTRA_IS_PRE_ALERT = "extra_is_pre_alert"
    const val EXTRA_OFFSET_MINUTES = "extra_offset_minutes"
    const val EXTRA_MUADHIN_VOICE = "extra_muadhin_voice"
    const val EXTRA_ADHAN_FORMAT = "extra_adhan_format"
    const val EXTRA_LANG = "extra_lang"

    fun scheduleUpcomingAlarms(context: Context, prefs: UserPrefsState) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelAllAlarms(context, alarmManager)

        if (!prefs.notificationsEnabled) return

        val now = System.currentTimeMillis()
        val todayResult = PrayerTimeCalculator.calculateForDate(
            prefs.selectedCity, prefs.calculationMethod, prefs.asrMadhab, now
        )
        val tomorrowMillis = now + 24L * 60L * 60L * 1000L
        val tomorrowResult = PrayerTimeCalculator.calculateForDate(
            prefs.selectedCity, prefs.calculationMethod, prefs.asrMadhab, tomorrowMillis
        )

        val candidates = todayResult.entries + tomorrowResult.entries

        for ((index, entry) in candidates.withIndex()) {
            // 1. Pre-prayer alert
            if (prefs.prePrayerMinutes > 0 && prefs.preAlertEnabledPrayers.contains(entry.type)) {
                val triggerAt = entry.epochMillis - prefs.prePrayerMinutes * 60_000L
                if (triggerAt > now + 5_000L) {
                    val reqCode = 1000 + index * 2
                    scheduleSingle(
                        context, alarmManager, reqCode, triggerAt,
                        entry.type, isPreAlert = true, prefs = prefs
                    )
                    // Schedule only next 24h cycle per prayer
                }
            }

            // 2. At-prayer Adhan alert
            if (entry.type.supportsAdhan && prefs.adhanEnabledPrayers.contains(entry.type)) {
                if (entry.epochMillis > now + 5_000L) {
                    val reqCode = 2000 + index * 2
                    scheduleSingle(
                        context, alarmManager, reqCode, entry.epochMillis,
                        entry.type, isPreAlert = false, prefs = prefs
                    )
                }
            }
        }
    }

    private fun scheduleSingle(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        triggerAtMillis: Long,
        prayer: PrayerType,
        isPreAlert: Boolean,
        prefs: UserPrefsState
    ) {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            putExtra(EXTRA_PRAYER_ID, prayer.id)
            putExtra(EXTRA_IS_PRE_ALERT, isPreAlert)
            putExtra(EXTRA_OFFSET_MINUTES, prefs.prePrayerMinutes)
            putExtra(EXTRA_MUADHIN_VOICE, prefs.muadhinVoice.id)
            putExtra(EXTRA_ADHAN_FORMAT, prefs.adhanFormat.id)
            putExtra(EXTRA_LANG, prefs.language.code)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    private fun cancelAllAlarms(context: Context, alarmManager: AlarmManager) {
        for (i in 0..24) {
            for (base in listOf(1000, 2000)) {
                val intent = Intent(context, PrayerAlarmReceiver::class.java)
                val pi = PendingIntent.getBroadcast(
                    context,
                    base + i * 2,
                    intent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (pi != null) {
                    alarmManager.cancel(pi)
                }
            }
        }
    }
}
