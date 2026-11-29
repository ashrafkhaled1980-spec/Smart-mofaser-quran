package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.example.MainActivity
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

    private const val ACTION_PRAYER_ALARM_PREFIX = "com.example.notifications.ACTION_PRAYER_ALARM_"
    private const val MAX_DAY_SLOTS = 36
    private const val INSTALL_PROMPTS_PREFS = "install_permission_prompts"
    private const val KEY_BATTERY_OPT_PROMPTED = "battery_opt_prompted"

    fun canScheduleExactPrayerAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun shouldPromptBatteryOptOnInstall(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        if (isIgnoringBatteryOptimizations(context)) return false
        val prefs = context.getSharedPreferences(INSTALL_PROMPTS_PREFS, Context.MODE_PRIVATE)
        return !prefs.getBoolean(KEY_BATTERY_OPT_PROMPTED, false)
    }

    fun markBatteryOptPrompted(context: Context) {
        context.getSharedPreferences(INSTALL_PROMPTS_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_BATTERY_OPT_PROMPTED, true)
            .apply()
    }

    fun requestIgnoreBatteryOptimizations(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        try {
            val intent = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}")
            ).apply {
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    if (context !is android.app.Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                context.startActivity(fallback)
            } catch (_: Exception) {
            }
        }
    }

    fun scheduleUpcomingAlarms(context: Context, prefs: UserPrefsState) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        cancelAllAlarms(context, alarmManager)

        if (!prefs.notificationsEnabled) return

        val now = System.currentTimeMillis()
        val dayMs = 24L * 60L * 60L * 1000L
        val candidates = (0..2).flatMap { dayOffset ->
            PrayerTimeCalculator.calculateForDate(
                prefs.selectedCity,
                prefs.calculationMethod,
                prefs.asrMadhab,
                now + dayOffset * dayMs
            ).entries
        }

        val canExact = canScheduleExactPrayerAlarms(context)

        for ((index, entry) in candidates.withIndex()) {
            if (index >= MAX_DAY_SLOTS) break

            // 1. Pre-prayer alert
            if (prefs.prePrayerMinutes > 0 && prefs.preAlertEnabledPrayers.contains(entry.type)) {
                val triggerAt = entry.epochMillis - prefs.prePrayerMinutes * 60_000L
                if (triggerAt > now + 5_000L) {
                    val reqCode = 1000 + index * 2
                    scheduleSingle(
                        context = context,
                        alarmManager = alarmManager,
                        requestCode = reqCode,
                        triggerAtMillis = triggerAt,
                        prayer = entry.type,
                        isPreAlert = true,
                        prefs = prefs,
                        canExact = canExact
                    )
                }
            }

            // 2. At-prayer Adhan alert
            if (entry.type.supportsAdhan && prefs.adhanEnabledPrayers.contains(entry.type)) {
                if (entry.epochMillis > now + 5_000L) {
                    val reqCode = 2000 + index * 2
                    scheduleSingle(
                        context = context,
                        alarmManager = alarmManager,
                        requestCode = reqCode,
                        triggerAtMillis = entry.epochMillis,
                        prayer = entry.type,
                        isPreAlert = false,
                        prefs = prefs,
                        canExact = canExact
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
        prefs: UserPrefsState,
        canExact: Boolean
    ) {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            action = "$ACTION_PRAYER_ALARM_PREFIX$requestCode"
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

        if (canExact) {
            // setAlarmClock wakes Doze reliably at exact second & exempts background FGS launch on Android 12+
            val showIntent = Intent(context, MainActivity::class.java)
            val showPi = PendingIntent.getActivity(
                context,
                requestCode + 5000,
                showIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(triggerAtMillis, showPi),
                pi
            )
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    private fun cancelAllAlarms(context: Context, alarmManager: AlarmManager) {
        for (i in 0 until MAX_DAY_SLOTS) {
            for (base in listOf(1000, 2000)) {
                val reqCode = base + i * 2
                // Cancel both new action-keyed and legacy actionless PendingIntents
                for (actionName in listOf("$ACTION_PRAYER_ALARM_PREFIX$reqCode", null)) {
                    val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
                        if (actionName != null) action = actionName
                    }
                    val pi = PendingIntent.getBroadcast(
                        context,
                        reqCode,
                        intent,
                        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                    )
                    if (pi != null) {
                        alarmManager.cancel(pi)
                        pi.cancel()
                    }
                }
            }
        }
    }
}
