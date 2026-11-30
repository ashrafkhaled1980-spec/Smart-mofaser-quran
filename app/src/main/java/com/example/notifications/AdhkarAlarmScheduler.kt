package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MainActivity
import com.example.data.local.UserPrefsState
import java.util.Calendar

object AdhkarAlarmScheduler {

    const val EXTRA_ADHKA_TYPE = "extra_adhkar_type" // "morning" or "evening"
    const val EXTRA_SPOKEN = "extra_adhkar_spoken"
    const val EXTRA_LANG = "extra_adhkar_lang"

    private const val REQ_CODE_MORNING = 9101
    private const val REQ_CODE_EVENING = 9102

    fun scheduleAdhkarAlarms(context: Context, prefs: UserPrefsState) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        cancelAdhkarAlarms(context, alarmManager)

        // 1. Morning Adhkar Alarm
        if (prefs.morningAdhkarEnabled) {
            val morningTrigger = getNextAlarmTimeMillis(prefs.morningAdhkarHour, prefs.morningAdhkarMinute)
            scheduleSingle(
                context = context,
                alarmManager = alarmManager,
                requestCode = REQ_CODE_MORNING,
                triggerAtMillis = morningTrigger,
                type = "morning",
                spoken = prefs.morningAdhkarSpoken,
                lang = prefs.language.code
            )
        }

        // 2. Evening Adhkar Alarm
        if (prefs.eveningAdhkarEnabled) {
            val eveningTrigger = getNextAlarmTimeMillis(prefs.eveningAdhkarHour, prefs.eveningAdhkarMinute)
            scheduleSingle(
                context = context,
                alarmManager = alarmManager,
                requestCode = REQ_CODE_EVENING,
                triggerAtMillis = eveningTrigger,
                type = "evening",
                spoken = prefs.eveningAdhkarSpoken,
                lang = prefs.language.code
            )
        }
    }

    private fun getNextAlarmTimeMillis(hour: Int, minute: Int): Long {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (calendar.timeInMillis <= System.currentTimeMillis()) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }
        return calendar.timeInMillis
    }

    private fun scheduleSingle(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        triggerAtMillis: Long,
        type: String,
        spoken: Boolean,
        lang: String
    ) {
        val intent = Intent(context, AdhkarAlarmReceiver::class.java).apply {
            action = "com.example.notifications.ACTION_ADHAKAR_ALARM_$requestCode"
            putExtra(EXTRA_ADHKA_TYPE, type)
            putExtra(EXTRA_SPOKEN, spoken)
            putExtra(EXTRA_LANG, lang)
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
            val showIntent = Intent(context, MainActivity::class.java)
            val showPi = PendingIntent.getActivity(
                context,
                requestCode + 500,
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

    private fun cancelAdhkarAlarms(context: Context, alarmManager: AlarmManager) {
        for (code in listOf(REQ_CODE_MORNING, REQ_CODE_EVENING)) {
            val intent = Intent(context, AdhkarAlarmReceiver::class.java).apply {
                action = "com.example.notifications.ACTION_ADHAKAR_ALARM_$code"
            }
            val pi = PendingIntent.getBroadcast(
                context,
                code,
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
