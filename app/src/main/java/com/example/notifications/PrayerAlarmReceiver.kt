package com.example.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.PrayerType

class PrayerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val prayerId = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_ID) ?: return
        val isPreAlert = intent.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_PRE_ALERT, false)
        val offsetMinutes = intent.getIntExtra(PrayerAlarmScheduler.EXTRA_OFFSET_MINUTES, 10)
        val voiceId = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_MUADHIN_VOICE) ?: "makkah"
        val formatId = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_ADHAN_FORMAT) ?: "full"
        val lang = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_LANG) ?: "ar"

        val prayer = PrayerType.entries.find { it.id == prayerId } ?: return
        ensureChannel(context)

        val openAppPi = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (lang == "ar") {
            if (isPreAlert) {
                if (prayer == PrayerType.SUNRISE) "اقترب وقت الشروق" else "اقتربت صلاة ${prayer.nameAr}"
            } else {
                "حان الآن موعد صلاة ${prayer.nameAr}"
            }
        } else {
            if (isPreAlert) "${prayer.nameEn} Prayer Approaching" else "Time for ${prayer.nameEn} Prayer"
        }
        val body = if (lang == "ar") {
            if (isPreAlert) "متبقي $offsetMinutes دقائق على الأذان — استعد للصلاة"
            else "حيّ على الصلاة، حيّ على الفلاح"
        } else {
            if (isPreAlert) "$offsetMinutes minutes remaining until ${prayer.nameEn}"
            else "Hayya 'ala-s-Salah — Come to prayer"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openAppPi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(prayer.ordinal + if (isPreAlert) 100 else 200, notification)

        // Play Adhan or chime via ForegroundService
        val serviceIntent = Intent(context, AdhanForegroundService::class.java).apply {
            putExtra(PrayerAlarmScheduler.EXTRA_PRAYER_ID, prayer.id)
            putExtra(PrayerAlarmScheduler.EXTRA_IS_PRE_ALERT, isPreAlert)
            putExtra(PrayerAlarmScheduler.EXTRA_MUADHIN_VOICE, voiceId)
            putExtra(PrayerAlarmScheduler.EXTRA_ADHAN_FORMAT, formatId)
        }
        ContextCompat.startForegroundService(context, serviceIntent)
    }

    companion object {
        const val CHANNEL_ID = "prayer_alerts_channel"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "مواقيت الصلاة والأذان",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "تنبيهات قبل وقت الصلاة وفي وقت الأذان"
                }
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(channel)
            }
        }
    }
}
