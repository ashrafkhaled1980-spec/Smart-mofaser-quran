package com.example.notifications

import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.AdhanFormat
import com.example.data.model.MuadhinVoice
import com.example.data.model.PrayerType
import com.example.util.AppAudioHub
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
    private var wakeLock: PowerManager.WakeLock? = null
    private var hardwareButtonReceiver: BroadcastReceiver? = null
    private var adhanStartedElapsedMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        registerHardwareSilenceReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAdhanAndService()
            return START_NOT_STICKY
        }
        isRunning = true

        PrayerAlarmReceiver.ensureChannels(this)

        val stopIntent = Intent(this, AdhanForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this, 99, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openPi = PendingIntent.getActivity(
            this, 98, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prayerId = intent?.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_ID) ?: "fajr"
        val isPreAlert = intent?.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_PRE_ALERT, false) ?: false
        val voiceId = intent?.getStringExtra(PrayerAlarmScheduler.EXTRA_MUADHIN_VOICE) ?: "makkah"
        val formatId = intent?.getStringExtra(PrayerAlarmScheduler.EXTRA_ADHAN_FORMAT) ?: "full"

        isAdhanActive = !isPreAlert
        adhanStartedElapsedMs = SystemClock.elapsedRealtime()

        val prayer = PrayerType.entries.find { it.id == prayerId } ?: PrayerType.FAJR
        val voice = MuadhinVoice.entries.find { it.id == voiceId } ?: MuadhinVoice.MAKKAH
        val format = AdhanFormat.entries.find { it.id == formatId } ?: AdhanFormat.FULL

        val preAlertPhrase = if (prayer == PrayerType.SUNRISE) {
            "اقترب وقت الشروق"
        } else {
            "اقتربت صلاة ${prayer.nameAr}"
        }

        val notification = NotificationCompat.Builder(this, PrayerAlarmReceiver.CHANNEL_SERVICE_ID)
            .setSmallIcon(R.drawable.ic_stat_mosque)
            .setContentTitle(if (isPreAlert) "تنبيه قبل ${prayer.nameAr}" else "أذان ${prayer.nameAr}")
            .setContentText(if (isPreAlert) preAlertPhrase else voice.nameAr)
            .setContentIntent(openPi)
            .addAction(0, "إيقاف", stopPi)
            .setOngoing(true)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(this, 3001, notification, fgsType)

        val maxDurationMs = when {
            isPreAlert -> 15_000L
            format == AdhanFormat.TWO_TAKBIRS -> 25_000L
            else -> 300_000L
        }
        acquireServiceWakeLock(maxDurationMs + 10_000L)

        if (audioHelper == null) {
            audioHelper = AppAudioHub.getAudioHelper(applicationContext)
        }
        val helper = audioHelper!!

        if (isPreAlert) {
            helper.playPrePrayerChime(prayer.nameAr, isAlarm = true, initialDelayMs = 200L)
        } else {
            helper.playAdhan(voice, format, prayer.nameAr, isAlarm = true)
        }

        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            // Allow TTS / MediaPlayer up to 8s to start, then keep service alive until playback ends
            withTimeoutOrNull(8_000L) {
                helper.isPlaying.first { it }
            }
            withTimeoutOrNull(maxDurationMs) {
                helper.isPlaying.first { !it }
            }
            delay(350L)
            isAdhanActive = false
            isRunning = false
            stopSelf()
        }

        return START_NOT_STICKY
    }

    private fun stopAdhanAndService() {
        monitorJob?.cancel()
        audioHelper?.stopAll()
        isAdhanActive = false
        isRunning = false
        stopSelf()
    }

    private fun registerHardwareSilenceReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (!isAdhanActive) return
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        stopAdhanAndService()
                    }
                    "android.media.VOLUME_CHANGED_ACTION" -> {
                        val streamType = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                        val elapsed = SystemClock.elapsedRealtime() - adhanStartedElapsedMs
                        if (elapsed > 700L && (streamType == AudioManager.STREAM_MUSIC || streamType == AudioManager.STREAM_ALARM)) {
                            stopAdhanAndService()
                        }
                    }
                }
            }
        }
        hardwareButtonReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction("android.media.VOLUME_CHANGED_ACTION")
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    private fun acquireServiceWakeLock(timeoutMs: Long) {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MuadhinMushaf:AdhanServiceLock")
            }
            wakeLock?.let { wl ->
                if (wl.isHeld) wl.release()
                wl.acquire(timeoutMs)
            }
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        isAdhanActive = false
        isRunning = false
        hardwareButtonReceiver?.let { receiver ->
            try {
                unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
        }
        hardwareButtonReceiver = null
        monitorJob?.cancel()
        serviceScope.cancel()
        if (audioHelper?.isAdhanOrPreAlertPlaying() == true) {
            audioHelper?.stopAll()
        }
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.example.notifications.ACTION_STOP_ADHAN"
        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var isAdhanActive: Boolean = false
            private set
    }
}
