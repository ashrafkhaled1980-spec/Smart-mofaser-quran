package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.seed.QuranMetadata
import com.example.util.AppAudioHub
import com.example.util.ArabicNormalizer
import com.example.util.AudioPlaybackKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Foreground MediaPlayback service keeping Quran recitation alive when switching apps or
 * locking the phone screen, with a rich notification-shade & lock-screen MediaStyle shortcut.
 */
class QuranRecitationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var stateObserverJob: Job? = null
    private var mediaSession: MediaSession? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var isForegroundActive = false

    private val audioHelper by lazy { AppAudioHub.getAudioHelper(applicationContext) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureRecitationChannel(this)
        setupMediaSession()
        observePlaybackState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureRecitationChannel(this)
        when (intent?.action) {
            ACTION_TOGGLE_PLAY_PAUSE -> audioHelper.toggleRecitationPauseResume()
            ACTION_PAUSE -> audioHelper.pauseRecitation()
            ACTION_PLAY -> audioHelper.resumeRecitation()
            ACTION_NEXT -> audioHelper.skipToNextQuranAyah()
            ACTION_PREVIOUS -> audioHelper.skipToPreviousQuranAyah()
            ACTION_STOP -> {
                audioHelper.stopAll()
                stopServiceAndNotification()
                return START_NOT_STICKY
            }
            ACTION_SYNC_FOREGROUND, null -> {
                val playing = audioHelper.isPlaying.value
                val paused = audioHelper.isPaused.value
                val kind = audioHelper.currentPlaybackKind.value
                if (kind == AudioPlaybackKind.QURAN_RECITATION || playing || paused) {
                    syncNotification(isPlaying = playing, isPaused = paused)
                } else {
                    stopServiceAndNotification()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun setupMediaSession() {
        val session = MediaSession(this, "MuadhinMushafRecitation").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    audioHelper.resumeRecitation()
                }

                override fun onPause() {
                    audioHelper.pauseRecitation()
                }

                override fun onSkipToNext() {
                    audioHelper.skipToNextQuranAyah()
                }

                override fun onSkipToPrevious() {
                    audioHelper.skipToPreviousQuranAyah()
                }

                override fun onStop() {
                    audioHelper.stopAll()
                    stopServiceAndNotification()
                }
            })
            isActive = true
        }
        mediaSession = session
    }

    private fun observePlaybackState() {
        stateObserverJob?.cancel()
        stateObserverJob = serviceScope.launch {
            combine(
                audioHelper.isPlaying,
                audioHelper.isPaused,
                audioHelper.currentPlaybackKind,
                audioHelper.currentlyPlayingAyah,
                audioHelper.activeReciter
            ) { isPlaying, isPaused, kind, ayahPair, reciter ->
                RecitationUiSnapshot(isPlaying, isPaused, kind, ayahPair, reciter)
            }.collect { snap ->
                val isQuranActive = snap.kind == AudioPlaybackKind.QURAN_RECITATION ||
                    (snap.isPaused && snap.ayahPair != null)

                if (!isQuranActive || (!snap.isPlaying && !snap.isPaused)) {
                    stopServiceAndNotification()
                } else {
                    syncNotification(isPlaying = snap.isPlaying, isPaused = snap.isPaused)
                }
            }
        }
    }

    private data class RecitationUiSnapshot(
        val isPlaying: Boolean,
        val isPaused: Boolean,
        val kind: AudioPlaybackKind,
        val ayahPair: Pair<Int, Int>?,
        val reciter: com.example.data.model.QuranReciter
    )

    private fun syncNotification(isPlaying: Boolean, isPaused: Boolean) {
        val ayahPair = audioHelper.currentlyPlayingAyah.value
        val reciter = audioHelper.activeReciter.value
        val surahNum = ayahPair?.first ?: 1
        val ayahNum = ayahPair?.second ?: 1
        val surahMeta = QuranMetadata.surahByNumber(surahNum)
        val isArabic = audioHelper.preferArabicUi

        val title = if (isArabic) {
            "سُورَةُ ${surahMeta.nameAr} • الآية ${ArabicNormalizer.toArabicDigits(ayahNum)}"
        } else {
            "${surahMeta.nameEn} • Ayah $ayahNum"
        }
        val subtitle = if (isPaused) {
            if (isArabic) "${reciter.nameAr} • متوقف مؤقتاً" else "${reciter.nameEn} • Paused"
        } else {
            if (isArabic) reciter.nameAr else reciter.nameEn
        }

        updateMediaSessionMetadataAndState(title, subtitle, isPlaying, isPaused, isArabic)

        val notification = buildMediaNotification(
            title = title,
            subtitle = subtitle,
            isPlaying = isPlaying,
            isArabic = isArabic
        )

        if (isPlaying) {
            acquireRecitationWakeLock()
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            isForegroundActive = true
        } else if (isPaused) {
            releaseWakeLock()
            if (isForegroundActive) {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
                isForegroundActive = false
            }
            notifyIfAllowed(notification)
        }
    }

    private fun updateMediaSessionMetadataAndState(
        title: String,
        artist: String,
        isPlaying: Boolean,
        isPaused: Boolean,
        isArabic: Boolean
    ) {
        val session = mediaSession ?: return
        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, if (isArabic) "المصحف الشريف" else "The Holy Quran")
            .build()
        session.setMetadata(metadata)

        val stateCode = when {
            isPlaying -> PlaybackState.STATE_PLAYING
            isPaused -> PlaybackState.STATE_PAUSED
            else -> PlaybackState.STATE_STOPPED
        }
        val actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlaybackState.ACTION_STOP

        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(stateCode, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1.0f)
                .build()
        )
    }

    private fun buildMediaNotification(
        title: String,
        subtitle: String,
        isPlaying: Boolean,
        isArabic: Boolean
    ): Notification {
        val openMushafIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_MUSHAF, true)
        }
        val openMushafPi = PendingIntent.getActivity(
            this,
            401,
            openMushafIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevAction = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_media_previous),
            if (isArabic) "السابق" else "Previous",
            servicePendingIntent(ACTION_PREVIOUS, 402)
        ).build()

        val playPauseAction = Notification.Action.Builder(
            Icon.createWithResource(
                this,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            ),
            if (isPlaying) (if (isArabic) "إيقاف مؤقت" else "Pause") else (if (isArabic) "تشغيل" else "Play"),
            servicePendingIntent(ACTION_TOGGLE_PLAY_PAUSE, 403)
        ).build()

        val nextAction = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_media_next),
            if (isArabic) "التالي" else "Next",
            servicePendingIntent(ACTION_NEXT, 404)
        ).build()

        val stopPi = servicePendingIntent(ACTION_STOP, 405)
        val stopAction = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
            if (isArabic) "إيقاف" else "Stop",
            stopPi
        ).build()

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_RECITATION_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this).setPriority(Notification.PRIORITY_LOW)
        }

        val mediaStyle = Notification.MediaStyle()
            .setShowActionsInCompactView(1, 2, 3)
        mediaSession?.sessionToken?.let { token ->
            mediaStyle.setMediaSession(token)
        }

        builder
            .setSmallIcon(R.drawable.ic_stat_mosque)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setSubText(if (isArabic) "تلاوة متصلة" else "Continuous Recitation")
            .setContentIntent(openMushafPi)
            .setDeleteIntent(stopPi)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .addAction(prevAction)
            .addAction(playPauseAction)
            .addAction(nextAction)
            .addAction(stopAction)
            .setStyle(mediaStyle)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }

        return builder.build()
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, QuranRecitationService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notifyIfAllowed(notification: Notification) {
        val allowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (allowed) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun acquireRecitationWakeLock() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MuadhinMushaf:QuranRecitationLock")
            }
            wakeLock?.let { wl ->
                if (!wl.isHeld) {
                    // Safety max 4 hours per continuous session; released immediately on pause/stop
                    wl.acquire(4 * 60 * 60 * 1000L)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
    }

    private fun stopServiceAndNotification() {
        releaseWakeLock()
        if (isForegroundActive) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            isForegroundActive = false
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(NOTIFICATION_ID)
        stopSelf()
    }

    override fun onDestroy() {
        releaseWakeLock()
        stateObserverJob?.cancel()
        serviceScope.cancel()
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 3002
        const val CHANNEL_RECITATION_ID = "quran_recitation_media_v1"
        const val EXTRA_OPEN_MUSHAF = "extra_open_mushaf"

        const val ACTION_SYNC_FOREGROUND = "com.example.notifications.ACTION_RECITATION_SYNC"
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.example.notifications.ACTION_RECITATION_TOGGLE"
        const val ACTION_PLAY = "com.example.notifications.ACTION_RECITATION_PLAY"
        const val ACTION_PAUSE = "com.example.notifications.ACTION_RECITATION_PAUSE"
        const val ACTION_NEXT = "com.example.notifications.ACTION_RECITATION_NEXT"
        const val ACTION_PREVIOUS = "com.example.notifications.ACTION_RECITATION_PREV"
        const val ACTION_STOP = "com.example.notifications.ACTION_RECITATION_STOP"

        fun ensureRecitationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val channel = NotificationChannel(
                    CHANNEL_RECITATION_ID,
                    "تشغيل تلاوة القرآن الكريم",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "عناصر التحكم بالتلاوة في شريط الإشعارات وشاشة القفل"
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                nm.createNotificationChannel(channel)
            }
        }

        fun syncForeground(context: Context) {
            ensureRecitationChannel(context)
            val intent = Intent(context, QuranRecitationService::class.java).apply {
                action = ACTION_SYNC_FOREGROUND
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
            }
        }
    }
}
