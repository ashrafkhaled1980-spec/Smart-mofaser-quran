package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.UserPreferencesRepository
import com.example.util.AppAudioHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class SalawatAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val lang = intent.getStringExtra(SalawatAlarmScheduler.EXTRA_LANG) ?: "ar"
        ensureSalawatChannel(context)

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MuadhinMushaf:SalawatAlarmLock")
        try {
            wakeLock?.acquire(15_000L)
        } catch (_: Exception) {
        }

        val title = if (lang == "ar") {
            "ﷺ الصلاة على النبي"
        } else {
            "ﷺ Salawat Reminder"
        }
        val body = if (lang == "ar") {
            "اللهم صلِّ وسلّم وبارك على نبينا محمد"
        } else {
            "O Allah, send prayers, peace, and blessings upon our Prophet Muhammad"
        }

        val canPost = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        if (canPost) {
            val openAppPi = PendingIntent.getActivity(
                context,
                9302,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_SALAWAT_ID)
                .setSmallIcon(R.drawable.ic_stat_mosque)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(openAppPi)
                .build()

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, notification)
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val prefs = UserPreferencesRepository(context).prefsFlow.first()
                if (prefs.salawatReminderEnabled) {
                    val audioHelper = AppAudioHub.getAudioHelper(context)
                    val shouldSpeak = !audioHelper.isPlaying.value &&
                        !audioHelper.isPaused.value &&
                        !audioHelper.isAdhanOrPreAlertPlaying()
                    if (shouldSpeak) {
                        audioHelper.playSalawatNatural()
                        // Hold wake lock briefly while natural Salawat phrase plays
                        withTimeoutOrNull(9_000L) {
                            delay(500L)
                            while (audioHelper.isPlaying.value) {
                                delay(250L)
                            }
                        }
                    }
                    SalawatAlarmScheduler.scheduleSalawatAlarm(context, prefs)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Salawat alarm execution failed", e)
            } finally {
                try {
                    if (wakeLock?.isHeld == true) wakeLock.release()
                } catch (_: Exception) {
                }
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "SalawatAlarmReceiver"
        const val CHANNEL_SALAWAT_ID = "salawat_hourly_reminders_v1"
        const val NOTIFICATION_ID = 9601

        fun ensureSalawatChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val channel = NotificationChannel(
                    CHANNEL_SALAWAT_ID,
                    "تذكير الصلاة على النبي ﷺ",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "تذكير صوتي متكرر بالصلاة على النبي محمد ﷺ حسب المدة المحددة"
                    setSound(null, null)
                    enableVibration(true)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }
}
