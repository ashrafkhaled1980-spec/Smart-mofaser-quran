package com.example.notifications

import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.data.model.AdhanFormat
import com.example.data.model.MuadhinVoice
import com.example.data.model.PrayerType
import com.example.util.AudioManagerHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class AdhanForegroundService : Service() {

    private var audioHelper: AudioManagerHelper? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            monitorJob?.cancel()
            audioHelper?.stopAll()
            stopSelf()
            return START_NOT_STICKY
        }

        PrayerAlarmReceiver.ensureChannel(this)

        val stopIntent = Intent(this, AdhanForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this, 99, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prayerId = intent?.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_ID) ?: "fajr"
        val isPreAlert = intent?.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_PRE_ALERT, false) ?: false
        val voiceId = intent?.getStringExtra(PrayerAlarmScheduler.EXTRA_MUADHIN_VOICE) ?: "makkah"
        val formatId = intent?.getStringExtra(PrayerAlarmScheduler.EXTRA_ADHAN_FORMAT) ?: "full"

        val prayer = PrayerType.entries.find { it.id == prayerId } ?: PrayerType.FAJR
        val voice = MuadhinVoice.entries.find { it.id == voiceId } ?: MuadhinVoice.MAKKAH
        val format = AdhanFormat.entries.find { it.id == formatId } ?: AdhanFormat.FULL

        val preAlertPhrase = if (prayer == PrayerType.SUNRISE) {
            "اقترب وقت الشروق"
        } else {
            "اقتربت صلاة ${prayer.nameAr}"
        }

        val notification = NotificationCompat.Builder(this, PrayerAlarmReceiver.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(if (isPreAlert) "تنبيه قبل ${prayer.nameAr}" else "أذان ${prayer.nameAr}")
            .setContentText(if (isPreAlert) preAlertPhrase else voice.nameAr)
            .addAction(0, "إيقاف", stopPi)
            .setOngoing(true)
            .build()

        startForeground(3001, notification)

        if (audioHelper == null) {
            audioHelper = AudioManagerHelper(this)
        }
        val helper = audioHelper!!

        if (isPreAlert) {
            helper.playPrePrayerChime(prayer.nameAr, isAlarm = true)
        } else {
            helper.playAdhan(voice, format, prayer.nameAr, isAlarm = true)
        }

        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            // Allow MediaPlayer up to 5s to start, then keep service alive until playback ends
            withTimeoutOrNull(5_000L) {
                helper.isPlaying.first { it }
            }
            val maxDurationMs = when {
                isPreAlert -> 12_000L
                format == AdhanFormat.TWO_TAKBIRS -> 22_000L
                else -> 300_000L
            }
            withTimeoutOrNull(maxDurationMs) {
                helper.isPlaying.first { !it }
            }
            delay(300L)
            stopSelf()
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        audioHelper?.release()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.example.notifications.ACTION_STOP_ADHAN"
    }
}
