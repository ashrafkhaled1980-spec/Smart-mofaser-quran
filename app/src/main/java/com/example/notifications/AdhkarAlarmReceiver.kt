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
import com.example.util.AudioManagerHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AdhkarAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val type = intent.getStringExtra(AdhkarAlarmScheduler.EXTRA_ADHKA_TYPE) ?: "morning"
        val spoken = intent.getBooleanExtra(AdhkarAlarmScheduler.EXTRA_SPOKEN, true)
        val lang = intent.getStringExtra(AdhkarAlarmScheduler.EXTRA_LANG) ?: "ar"

        ensureAdhkarChannel(context)

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MuadhinMushaf:AdhkarAlarmLock")
        try {
            wakeLock?.acquire(15_000L)
        } catch (_: Exception) {
        }

        val isMorning = type == "morning"
        val title = if (lang == "ar") {
            if (isMorning) "☀️ وقت أذكار الصباح" else "🌙 وقت أذكار المساء"
        } else {
            if (isMorning) "☀️ Morning Adhkar Reminder" else "🌙 Evening Adhkar Reminder"
        }
        val body = if (lang == "ar") {
            if (isMorning) "أصبحنا وأصبح الملك لله، والحمد لله... حصن يومك بالأذكار."
            else "أمسينا وأمسينا الملك لله، والحمد لله... حصن ليلتك بالأذكار."
        } else {
            if (isMorning) "We have reached the morning and the kingdom belongs to Allah..."
            else "We have reached the evening and the kingdom belongs to Allah..."
        }

        val canPost = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        if (canPost) {
            val openAppPi = PendingIntent.getActivity(
                context,
                if (isMorning) 9201 else 9202,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ADHIKAR_ID)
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
            nm.notify(if (isMorning) 9501 else 9502, notification)
        }

        if (spoken) {
            val audioHelper = AudioManagerHelper(context)
            if (isMorning) {
                audioHelper.playMorningAdhkarNatural()
            } else {
                audioHelper.playEveningAdhkarNatural()
            }
        }

        // Reschedule for next day
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = UserPreferencesRepository(context).prefsFlow.first()
                AdhkarAlarmScheduler.scheduleAdhkarAlarms(context, prefs)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to reschedule adhkar alarms", e)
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
        private const val TAG = "AdhkarAlarmReceiver"
        const val CHANNEL_ADHIKAR_ID = "adhkar_daily_reminders_v1"

        fun ensureAdhkarChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val channel = NotificationChannel(
                    CHANNEL_ADHIKAR_ID,
                    "تنبيهات أذكار الصباح والمساء اليومية",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "تنبيهات منتظمة لأذكار الصباح والمساء في الأوقات المحددة"
                    enableVibration(true)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }
}
