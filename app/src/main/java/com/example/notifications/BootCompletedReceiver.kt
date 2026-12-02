package com.example.notifications

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val allowed = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        )
        if (action !in allowed) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = UserPreferencesRepository(context)
                val prefs = repo.prefsFlow.first()
                PrayerAlarmScheduler.scheduleUpcomingAlarms(context, prefs)
                PrayerSilentScheduler.scheduleSilentAlarms(context, prefs)
                AdhkarAlarmScheduler.scheduleAdhkarAlarms(context, prefs)
                SalawatAlarmScheduler.scheduleSalawatAlarm(context, prefs)
                com.example.widgets.WidgetUpdateHelper.refreshAllWidgets(context, prefs)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
