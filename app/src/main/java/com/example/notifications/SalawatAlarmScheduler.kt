package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.local.UserPrefsState
import java.util.concurrent.TimeUnit

object SalawatAlarmScheduler {

    const val EXTRA_INTERVAL_HOURS = "extra_salawat_interval_hours"
    const val EXTRA_LANG = "extra_salawat_lang"

    private const val ACTION_SALAWAT_ALARM = "com.example.notifications.ACTION_SALAWAT_REMINDER"
    private const val REQ_CODE_SALAWAT = 9301

    fun nextTriggerMillis(intervalHours: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        val safeHours = intervalHours.coerceIn(1, 10)
        return nowMillis + TimeUnit.HOURS.toMillis(safeHours.toLong())
    }

    fun scheduleSalawatAlarm(context: Context, prefs: UserPrefsState) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        cancelSalawatAlarm(context, alarmManager)

        if (!prefs.salawatReminderEnabled) return

        val safeHours = prefs.salawatIntervalHours.coerceIn(1, 10)
        val triggerAtMillis = nextTriggerMillis(safeHours)

        val intent = Intent(context, SalawatAlarmReceiver::class.java).apply {
            action = ACTION_SALAWAT_ALARM
            putExtra(EXTRA_INTERVAL_HOURS, safeHours)
            putExtra(EXTRA_LANG, prefs.language.code)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_CODE_SALAWAT,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        try {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    fun cancelSalawatAlarm(
        context: Context,
        alarmManager: AlarmManager? = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    ) {
        if (alarmManager == null) return
        val intent = Intent(context, SalawatAlarmReceiver::class.java).apply {
            action = ACTION_SALAWAT_ALARM
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_CODE_SALAWAT,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }
}
