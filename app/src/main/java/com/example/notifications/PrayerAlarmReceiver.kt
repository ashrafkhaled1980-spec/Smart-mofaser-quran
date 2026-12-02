package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.PrayerType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PrayerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val prayerId = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_ID) ?: return
        val isPreAlert = intent.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_PRE_ALERT, false)
        val offsetMinutes = intent.getIntExtra(PrayerAlarmScheduler.EXTRA_OFFSET_MINUTES, 10)
        val voiceId = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_MUADHIN_VOICE) ?: "makkah"
        val formatId = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_ADHAN_FORMAT) ?: "full"
        val lang = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_LANG) ?: "ar"

        val prayer = PrayerType.entries.find { it.id == prayerId } ?: return
        ensureChannels(context)

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MuadhinMushaf:AlarmReceiverLock")
        try {
            wakeLock?.acquire(15_000L)
        } catch (_: Exception) {
        }

        // Start foreground audio service first; if OS restricts background FGS start, fall back to audible notification channel
        val serviceIntent = Intent(context, AdhanForegroundService::class.java).apply {
            putExtra(PrayerAlarmScheduler.EXTRA_PRAYER_ID, prayer.id)
            putExtra(PrayerAlarmScheduler.EXTRA_IS_PRE_ALERT, isPreAlert)
            putExtra(PrayerAlarmScheduler.EXTRA_MUADHIN_VOICE, voiceId)
            putExtra(PrayerAlarmScheduler.EXTRA_ADHAN_FORMAT, formatId)
        }
        val fgsStarted = try {
            ContextCompat.startForegroundService(context, serviceIntent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start AdhanForegroundService from receiver", e)
            false
        }

        val canPostNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        if (canPostNotifications) {
            val openAppPi = PendingIntent.getActivity(
                context,
                prayer.ordinal + if (isPreAlert) 400 else 500,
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

            val targetChannel = when {
                fgsStarted -> CHANNEL_ALERTS_ID
                isPreAlert -> CHANNEL_PRE_ALERT_ID
                else -> CHANNEL_FALLBACK_SOUND_ID
            }
            val notification = NotificationCompat.Builder(context, targetChannel)
                .setSmallIcon(R.drawable.ic_stat_mosque)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(openAppPi)
                .build()

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(prayer.ordinal + if (isPreAlert) 100 else 200, notification)
        }

        // Keep future days continuously scheduled after every alarm triggers
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = UserPreferencesRepository(context).prefsFlow.first()
                PrayerAlarmScheduler.scheduleUpcomingAlarms(context, prefs)
                com.example.widgets.WidgetUpdateHelper.refreshAllWidgets(context, prefs)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to reschedule upcoming alarms", e)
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
        private const val TAG = "PrayerAlarmReceiver"
        const val CHANNEL_ALERTS_ID = "prayer_alerts_v2"
        const val CHANNEL_PRE_ALERT_ID = "prayer_pre_alert_v3"
        const val CHANNEL_FALLBACK_SOUND_ID = "prayer_alerts_sound_v2"
        const val CHANNEL_SERVICE_ID = "adhan_playback_v2"

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

                // 1. High-priority visual + vibration alert channel for at-prayer (audio handled by AdhanForegroundService)
                val alertChannel = NotificationChannel(
                    CHANNEL_ALERTS_ID,
                    "تنبيهات مواقيت الصلاة والأذان",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "إشعارات في وقت الأذان"
                    enableVibration(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setSound(null, null)
                }
                nm.createNotificationChannel(alertChannel)

                // 2. Dedicated audible pre-prayer reminder channel (chime + alarm audio stream)
                val preAlertChannel = NotificationChannel(
                    CHANNEL_PRE_ALERT_ID,
                    "تذكير ما قبل الصلاة بالصوت",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "تنبيه صوتي ومرئي قبل دخول وقت الصلاة"
                    enableVibration(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                }
                nm.createNotificationChannel(preAlertChannel)

                // 3. Audible fallback channel used if OS prevents starting background ForegroundService
                val fallbackChannel = NotificationChannel(
                    CHANNEL_FALLBACK_SOUND_ID,
                    "رنين تنبيه الصلاة الاحتياطي",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "تنبيه صوتي احتياطي عند تقييد خدمة الأذان في الخلفية"
                    enableVibration(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                }
                nm.createNotificationChannel(fallbackChannel)

                // 4. Low-importance silent channel for the ongoing Adhan playback service bar
                val serviceChannel = NotificationChannel(
                    CHANNEL_SERVICE_ID,
                    "تشغيل الأذان والتنبيه الصوتي",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "شريط التحكم بإيقاف صوت الأذان أثناء التشغيل"
                    setSound(null, null)
                    enableVibration(false)
                }
                nm.createNotificationChannel(serviceChannel)
            }
        }
    }
}
