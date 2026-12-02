package com.example.notifications

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.example.data.local.UserPrefsState
import com.example.util.PrayerTimeCalculator

object PrayerSilentScheduler {

    private const val TAG = "PrayerSilentScheduler"

    const val AFTER_ADHAN_DELAY_MINUTES = 15L
    const val SILENT_DURATION_MINUTES = 20L
    private const val RESTORE_AFTER_ADHAN_MINUTES = AFTER_ADHAN_DELAY_MINUTES + SILENT_DURATION_MINUTES // 35 min

    const val ACTION_START_SILENT = "com.example.notifications.ACTION_PRAYER_SILENT_START"
    const val ACTION_RESTORE_SILENT = "com.example.notifications.ACTION_PRAYER_SILENT_RESTORE"
    const val EXTRA_RESTORE_AT_MILLIS = "extra_restore_at_millis"

    private const val ACTION_PREFIX = "com.example.notifications.PRAYER_SILENT_"
    private const val REQUEST_CODE_BASE = 6000
    private const val MAX_SILENT_SLOTS = 30

    private const val PREFS_NAME = "prayer_silent_state"
    private const val KEY_SILENCED_BY_APP = "silenced_by_app"
    private const val KEY_PREV_RINGER_MODE = "prev_ringer_mode"
    private const val KEY_PREV_INTERRUPTION_FILTER = "prev_interruption_filter"
    private const val KEY_RESTORE_AT_MILLIS = "restore_at_millis"

    fun hasNotificationPolicyAccess(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return nm.isNotificationPolicyAccessGranted
    }

    fun openNotificationPolicySettings(context: Context) {
        val targetIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        } else {
            Intent(Settings.ACTION_SOUND_SETTINGS)
        }.apply {
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        try {
            context.startActivity(targetIntent)
        } catch (_: Exception) {
            try {
                val fallback = Intent(Settings.ACTION_SOUND_SETTINGS).apply {
                    if (context !is android.app.Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                context.startActivity(fallback)
            } catch (_: Exception) {
            }
        }
    }

    fun isCurrentlySilencedByApp(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_SILENCED_BY_APP, false)
    }

    fun activateSilentMode(context: Context, restoreAtMillis: Long) {
        if (!hasNotificationPolicyAccess(context)) {
            Log.w(TAG, "Cannot activate prayer silent mode: notification policy access not granted")
            return
        }
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val statePrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val alreadySilencedByApp = statePrefs.getBoolean(KEY_SILENCED_BY_APP, false)

        if (!alreadySilencedByApp) {
            val currentRinger = audioManager.ringerMode
            val currentFilter = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                notificationManager.currentInterruptionFilter
            } else {
                NotificationManager.INTERRUPTION_FILTER_ALL
            }
            statePrefs.edit()
                .putBoolean(KEY_SILENCED_BY_APP, true)
                .putInt(KEY_PREV_RINGER_MODE, currentRinger)
                .putInt(KEY_PREV_INTERRUPTION_FILTER, currentFilter)
                .putLong(KEY_RESTORE_AT_MILLIS, restoreAtMillis)
                .apply()
        } else {
            statePrefs.edit()
                .putLong(KEY_RESTORE_AT_MILLIS, restoreAtMillis)
                .apply()
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
            }
            audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException activating silent mode", se)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to activate silent mode", e)
        }
    }

    fun restoreNormalMode(context: Context) {
        val statePrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!statePrefs.getBoolean(KEY_SILENCED_BY_APP, false)) return

        val prevRinger = statePrefs.getInt(KEY_PREV_RINGER_MODE, AudioManager.RINGER_MODE_NORMAL)
        val prevFilter = statePrefs.getInt(
            KEY_PREV_INTERRUPTION_FILTER,
            NotificationManager.INTERRUPTION_FILTER_ALL
        )

        if (hasNotificationPolicyAccess(context)) {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && notificationManager != null) {
                    val safeFilter = if (prevFilter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) {
                        NotificationManager.INTERRUPTION_FILTER_ALL
                    } else {
                        prevFilter
                    }
                    notificationManager.setInterruptionFilter(safeFilter)
                }
                if (audioManager != null) {
                    audioManager.ringerMode = prevRinger
                }
            } catch (se: SecurityException) {
                Log.w(TAG, "SecurityException restoring ringer mode", se)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to restore ringer mode", e)
            }
        }

        statePrefs.edit()
            .putBoolean(KEY_SILENCED_BY_APP, false)
            .putLong(KEY_RESTORE_AT_MILLIS, 0L)
            .apply()
    }

    fun scheduleSilentAlarms(context: Context, prefs: UserPrefsState) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        cancelAllSilentAlarms(context, alarmManager)

        if (!prefs.prayerSilentModeEnabled) {
            if (isCurrentlySilencedByApp(context)) {
                restoreNormalMode(context)
            }
            return
        }

        val now = System.currentTimeMillis()
        val dayMs = 24L * 60L * 60L * 1000L
        val adhanPrayers = (0..2).flatMap { dayOffset ->
            PrayerTimeCalculator.calculateForDate(
                prefs.selectedCity,
                prefs.calculationMethod,
                prefs.asrMadhab,
                now + dayOffset * dayMs
            ).entries.filter { it.type.supportsAdhan }
        }

        val canExact = PrayerAlarmScheduler.canScheduleExactPrayerAlarms(context)
        var currentlyInsideAnyWindow = false

        for ((index, entry) in adhanPrayers.withIndex()) {
            if (index >= MAX_SILENT_SLOTS) break

            val startSilentAt = entry.epochMillis + AFTER_ADHAN_DELAY_MINUTES * 60_000L
            val restoreAt = entry.epochMillis + RESTORE_AFTER_ADHAN_MINUTES * 60_000L

            if (now in startSilentAt until restoreAt) {
                currentlyInsideAnyWindow = true
                activateSilentMode(context, restoreAt)
            }

            if (startSilentAt > now + 2_000L) {
                scheduleSingle(
                    context = context,
                    alarmManager = alarmManager,
                    requestCode = REQUEST_CODE_BASE + index * 2,
                    triggerAtMillis = startSilentAt,
                    isRestore = false,
                    restoreAtMillis = restoreAt,
                    canExact = canExact
                )
            }

            if (restoreAt > now + 2_000L) {
                scheduleSingle(
                    context = context,
                    alarmManager = alarmManager,
                    requestCode = REQUEST_CODE_BASE + index * 2 + 1,
                    triggerAtMillis = restoreAt,
                    isRestore = true,
                    restoreAtMillis = restoreAt,
                    canExact = canExact
                )
            }
        }

        // If device was powered off past the scheduled restore deadline, restore immediately
        if (!currentlyInsideAnyWindow && isCurrentlySilencedByApp(context)) {
            val statePrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val deadline = statePrefs.getLong(KEY_RESTORE_AT_MILLIS, 0L)
            if (deadline == 0L || now >= deadline) {
                restoreNormalMode(context)
            }
        }
    }

    private fun scheduleSingle(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        triggerAtMillis: Long,
        isRestore: Boolean,
        restoreAtMillis: Long,
        canExact: Boolean
    ) {
        val intent = Intent(context, PrayerSilentReceiver::class.java).apply {
            action = if (isRestore) ACTION_RESTORE_SILENT else ACTION_START_SILENT
            putExtra(EXTRA_RESTORE_AT_MILLIS, restoreAtMillis)
            // Unique data URI ensures PendingIntent extras & slots never collide
            data = android.net.Uri.parse("silent://slot/$requestCode")
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    private fun cancelAllSilentAlarms(context: Context, alarmManager: AlarmManager) {
        for (i in 0 until MAX_SILENT_SLOTS) {
            for ((offset, actionName) in listOf(0 to ACTION_START_SILENT, 1 to ACTION_RESTORE_SILENT)) {
                val reqCode = REQUEST_CODE_BASE + i * 2 + offset
                val intent = Intent(context, PrayerSilentReceiver::class.java).apply {
                    action = actionName
                    data = android.net.Uri.parse("silent://slot/$reqCode")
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
