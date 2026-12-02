package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PrayerSilentReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val restoreAtMillis = intent.getLongExtra(PrayerSilentScheduler.EXTRA_RESTORE_AT_MILLIS, 0L)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = UserPreferencesRepository(context).prefsFlow.first()
                when (action) {
                    PrayerSilentScheduler.ACTION_START_SILENT -> {
                        if (prefs.prayerSilentModeEnabled) {
                            val fallbackRestore = System.currentTimeMillis() +
                                PrayerSilentScheduler.SILENT_DURATION_MINUTES * 60_000L
                            PrayerSilentScheduler.activateSilentMode(
                                context,
                                if (restoreAtMillis > 0L) restoreAtMillis else fallbackRestore
                            )
                        }
                    }

                    PrayerSilentScheduler.ACTION_RESTORE_SILENT -> {
                        PrayerSilentScheduler.restoreNormalMode(context)
                    }
                }
                PrayerSilentScheduler.scheduleSilentAlarms(context, prefs)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
