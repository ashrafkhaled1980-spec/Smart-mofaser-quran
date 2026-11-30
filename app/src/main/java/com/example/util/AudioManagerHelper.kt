package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.R
import com.example.data.model.AdhanFormat
import com.example.data.model.DhikrCategory
import com.example.data.model.DhikrItem
import com.example.data.model.MuadhinVoice
import com.example.data.model.QuranReciter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

private const val TAG = "AudioManagerHelper"

private data class AdhanAudioSpec(
    val regularCacheName: String,
    val regularUrl: String,
    val fajrCacheName: String,
    val fajrUrl: String,
    val mirrorUrl: String
)

private enum class TtsState {
    INITIALIZING,
    READY,
    FAILED
}

enum class AudioPlaybackKind {
    NONE,
    ADHAN,
    PRE_PRAYER_ALERT,
    QURAN_RECITATION,
    TAFSIR_OR_SPEECH,
    ADHKAR
}

class AudioManagerHelper(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private val neuralTtsClient = NeuralArabicTtsClient(appContext)
    @Volatile
    var speechDiacritizer: (suspend (String) -> String?)? = null
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady = false
    @Volatile
    private var ttsState = TtsState.INITIALIZING
    private val ttsInitSignal = CompletableDeferred<Boolean>()
    private var mediaPlayer: MediaPlayer? = null
    private var fallbackRingtonePlayer: MediaPlayer? = null
    private var chimeJob: Job? = null
    private var twoTakbirJob: Job? = null
    private var prepareTimeoutJob: Job? = null
    private var pendingSpeechJob: Job? = null
    private var ttsWatchdogJob: Job? = null
    private var alarmFallbackJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val cacheDir: File by lazy {
        File(appContext.filesDir, "adhan_cache").apply { mkdirs() }
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val inFlightDownloads = ConcurrentHashMap.newKeySet<String>()

    private var sequenceGeneration: Long = 0L

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPlaybackKind = MutableStateFlow(AudioPlaybackKind.NONE)
    val currentPlaybackKind: StateFlow<AudioPlaybackKind> = _currentPlaybackKind.asStateFlow()

    fun isAdhanPlaying(): Boolean =
        _isPlaying.value && _currentPlaybackKind.value == AudioPlaybackKind.ADHAN

    private val _currentlyPlayingAyah = MutableStateFlow<Pair<Int, Int>?>(null)
    val currentlyPlayingAyah: StateFlow<Pair<Int, Int>?> = _currentlyPlayingAyah.asStateFlow()

    @Volatile
    private var selectedMaleVoice: Voice? = null

    @Volatile
    private var hasConfirmedMaleVoice = false

    @Volatile
    private var activeUtteranceFallback: (() -> Unit)? = null

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: run {
                        ttsState = TtsState.FAILED
                        ttsInitSignal.complete(false)
                        return@TextToSpeech
                    }
                    val resSa = engine.setLanguage(Locale("ar", "SA"))
                    var supported = resSa != TextToSpeech.LANG_MISSING_DATA &&
                        resSa != TextToSpeech.LANG_NOT_SUPPORTED
                    if (!supported) {
                        val resAr = engine.setLanguage(Locale("ar"))
                        supported = resAr != TextToSpeech.LANG_MISSING_DATA &&
                            resAr != TextToSpeech.LANG_NOT_SUPPORTED
                    }
                    ttsReady = supported
                    ttsState = if (supported) TtsState.READY else TtsState.FAILED
                    if (supported) {
                        selectBestMaleArabicVoice(engine)
                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                ttsWatchdogJob?.cancel()
                                ttsWatchdogJob = null
                                _isPlaying.value = true
                            }

                            override fun onDone(utteranceId: String?) {
                                ttsWatchdogJob?.cancel()
                                ttsWatchdogJob = null
                                activeUtteranceFallback = null
                                markPlaybackStopped()
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                ttsWatchdogJob?.cancel()
                                ttsWatchdogJob = null
                                val fallback = activeUtteranceFallback
                                activeUtteranceFallback = null
                                if (fallback != null) {
                                    scope.launch(Dispatchers.Main) { fallback() }
                                } else {
                                    markPlaybackStopped()
                                }
                            }
                        })
                    } else {
                        Log.w(TAG, "Arabic TextToSpeech language unavailable on this device (resSa=$resSa)")
                    }
                    ttsInitSignal.complete(supported)
                } else {
                    ttsReady = false
                    ttsState = TtsState.FAILED
                    ttsInitSignal.complete(false)
                    Log.w(TAG, "TextToSpeech init failed with status=$status")
                }
            }
        } catch (e: Exception) {
            ttsReady = false
            ttsState = TtsState.FAILED
            ttsInitSignal.complete(false)
            Log.w(TAG, "TextToSpeech construction failed: ${e.message}")
        }
    }

    private fun selectBestMaleArabicVoice(engine: TextToSpeech) {
        try {
            val arabicVoices = engine.voices?.filter { v ->
                v.locale?.language?.equals("ar", ignoreCase = true) == true
            }.orEmpty()
            if (arabicVoices.isEmpty()) return

            fun scoreVoice(v: Voice): Int {
                val name = v.name.lowercase(Locale.US)
                val features = v.features.orEmpty().joinToString(" ").lowercase(Locale.US)
                var score = 0

                val isExplicitMale = name.contains("ard") ||
                    name.contains("are") ||
                    name.contains("majed") ||
                    name.contains("maged") ||
                    name.contains("tarik") ||
                    name.contains("omar") ||
                    name.contains("naayf") ||
                    (name.contains("male") && !name.contains("female")) ||
                    (features.contains("male") && !features.contains("female"))

                val isExplicitFemale = name.contains("arc") ||
                    name.contains("arz") ||
                    name.contains("female") ||
                    name.contains("woman") ||
                    name.contains("laila") ||
                    name.contains("salma") ||
                    name.contains("mariam") ||
                    name.contains("noura") ||
                    features.contains("female")

                if (isExplicitMale) score += 120
                if (isExplicitFemale) score -= 200
                if (!v.isNetworkConnectionRequired) score += 25
                if (v.quality >= Voice.QUALITY_NORMAL) score += 10
                return score
            }

            val best = arabicVoices.maxByOrNull { scoreVoice(it) } ?: return
            val bestScore = scoreVoice(best)
            selectedMaleVoice = best
            hasConfirmedMaleVoice = bestScore >= 100
            engine.voice = best
            Log.d(TAG, "Selected Arabic TTS voice: ${best.name} (maleConfirmed=$hasConfirmedMaleVoice, score=$bestScore)")
        } catch (e: Exception) {
            Log.w(TAG, "Could not inspect TTS voices: ${e.message}")
        }
    }

    fun prefetchVoice(voice: MuadhinVoice) {
        val spec = adhanSpecFor(voice)
        prefetchSingle(spec.regularCacheName, listOf(spec.regularUrl, spec.mirrorUrl))
        prefetchSingle(spec.fajrCacheName, listOf(spec.fajrUrl, spec.mirrorUrl))
    }

    private fun prefetchSingle(cacheName: String, urls: List<String>) {
        val target = File(cacheDir, cacheName)
        if (target.exists() && target.length() > MIN_VALID_MP3_BYTES) return
        if (!inFlightDownloads.add(cacheName)) return

        scope.launch(Dispatchers.IO) {
            try {
                for (url in urls) {
                    try {
                        if (downloadToFile(url, target)) break
                    } catch (e: Exception) {
                        Log.w(TAG, "Adhan prefetch failed for $cacheName from $url: ${e.message}")
                    }
                }
            } finally {
                inFlightDownloads.remove(cacheName)
            }
        }
    }

    private fun downloadToFile(url: String, target: File): Boolean {
        val req = Request.Builder().url(url).build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return false
            val body = resp.body ?: return false
            val tmp = File(target.parentFile, "${target.name}.tmp")
            body.byteStream().use { input ->
                tmp.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (tmp.length() > MIN_VALID_MP3_BYTES) {
                if (target.exists()) target.delete()
                return tmp.renameTo(target)
            }
            tmp.delete()
            return false
        }
    }

    fun playPrePrayerChime(
        prayerNameAr: String? = null,
        isAlarm: Boolean = false,
        initialDelayMs: Long = 0L
    ) {
        stopAll()
        val rawRes = prePrayerRawResFor(prayerNameAr)
        chimeJob = scope.launch(Dispatchers.IO) {
            _currentPlaybackKind.value = AudioPlaybackKind.PRE_PRAYER_ALERT
            _isPlaying.value = true
            try {
                if (initialDelayMs > 0L) {
                    delay(initialDelayMs)
                }
                if (!isActive) return@launch
                withContext(Dispatchers.Main) {
                    playRawAudioResource(
                        resId = rawRes,
                        contentType = AudioAttributes.CONTENT_TYPE_SPEECH,
                        playbackKind = AudioPlaybackKind.PRE_PRAYER_ALERT
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Pre-prayer playback error", e)
                markPlaybackStopped()
            }
        }
    }

    private fun prePrayerRawResFor(prayerNameAr: String?): Int {
        val name = prayerNameAr?.trim().orEmpty().lowercase(Locale.US)
        return when {
            name.contains("فجر") || name.contains("fajr") -> R.raw.pre_prayer_fajr
            name.contains("شروق") || name.contains("sunrise") -> R.raw.pre_prayer_sunrise
            name.contains("ظهر") || name.contains("dhuhr") -> R.raw.pre_prayer_dhuhr
            name.contains("عصر") || name.contains("asr") -> R.raw.pre_prayer_asr
            name.contains("مغرب") || name.contains("maghrib") -> R.raw.pre_prayer_maghrib
            name.contains("عشاء") || name.contains("isha") -> R.raw.pre_prayer_isha
            else -> R.raw.pre_prayer_human
        }
    }

    fun playMorningAdhkarNatural(onCompleted: (() -> Unit)? = null) {
        stopAll()
        playRawAudioResource(
            resId = R.raw.morning_adhkar_human,
            contentType = AudioAttributes.CONTENT_TYPE_SPEECH,
            playbackKind = AudioPlaybackKind.ADHKAR,
            onCompleted = onCompleted
        )
    }

    fun playEveningAdhkarNatural(onCompleted: (() -> Unit)? = null) {
        stopAll()
        playRawAudioResource(
            resId = R.raw.evening_adhkar_human,
            contentType = AudioAttributes.CONTENT_TYPE_SPEECH,
            playbackKind = AudioPlaybackKind.ADHKAR,
            onCompleted = onCompleted
        )
    }

    fun playDhikrNatural(dhikr: DhikrItem, onCompleted: (() -> Unit)? = null) {
        stopAll()
        when (dhikr.category) {
            DhikrCategory.MORNING -> {
                playRawAudioResource(
                    resId = R.raw.morning_adhkar_human,
                    contentType = AudioAttributes.CONTENT_TYPE_SPEECH,
                    playbackKind = AudioPlaybackKind.ADHKAR,
                    onCompleted = onCompleted
                )
            }
            DhikrCategory.EVENING -> {
                playRawAudioResource(
                    resId = R.raw.evening_adhkar_human,
                    contentType = AudioAttributes.CONTENT_TYPE_SPEECH,
                    playbackKind = AudioPlaybackKind.ADHKAR,
                    onCompleted = onCompleted
                )
            }
            else -> {
                playRawAudioResource(
                    resId = R.raw.pre_prayer_human,
                    contentType = AudioAttributes.CONTENT_TYPE_SPEECH,
                    playbackKind = AudioPlaybackKind.ADHKAR,
                    onCompleted = onCompleted
                )
            }
        }
    }

    private fun playRawAudioResource(
        resId: Int,
        contentType: Int = AudioAttributes.CONTENT_TYPE_SPEECH,
        playbackKind: AudioPlaybackKind = AudioPlaybackKind.ADHKAR,
        onCompleted: (() -> Unit)? = null
    ) {
        try {
            requestAudioFocus(AudioAttributes.USAGE_MEDIA, contentType)
            _currentPlaybackKind.value = playbackKind
            _isPlaying.value = true
            val afd = appContext.resources.openRawResourceFd(resId)
            if (afd == null) {
                markPlaybackStopped()
                return
            }
            val mp = MediaPlayer().apply {
                setWakeMode(appContext, PowerManager.PARTIAL_WAKE_LOCK)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(contentType)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                afd.use { fd ->
                    setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                }
                setOnCompletionListener { player ->
                    player.release()
                    if (mediaPlayer === player) mediaPlayer = null
                    markPlaybackStopped()
                    onCompleted?.invoke()
                }
                setOnErrorListener { player, what, extra ->
                    Log.w(TAG, "Raw MediaPlayer error ($what/$extra) for resId=$resId")
                    player.release()
                    if (mediaPlayer === player) mediaPlayer = null
                    markPlaybackStopped()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = mp
        } catch (e: Exception) {
            Log.w(TAG, "Failed to play raw audio resource $resId", e)
            markPlaybackStopped()
        }
    }

    fun playAdhan(
        voice: MuadhinVoice,
        format: AdhanFormat,
        prayerNameAr: String? = null,
        isAlarm: Boolean = false
    ) {
        stopAll()
        _currentPlaybackKind.value = AudioPlaybackKind.ADHAN
        val spec = adhanSpecFor(voice)
        val isFajr = prayerNameAr == "الفجر"
        val primaryUrl = if (isFajr) spec.fajrUrl else spec.regularUrl
        val cacheName = if (isFajr) spec.fajrCacheName else spec.regularCacheName
        val cachedFile = File(cacheDir, cacheName)

        // Ensure this voice is cached for reliable offline prayer alarms
        prefetchSingle(cacheName, listOf(primaryUrl, spec.mirrorUrl))

        val sources = buildList {
            if (cachedFile.exists() && cachedFile.length() > MIN_VALID_MP3_BYTES) {
                add(cachedFile.absolutePath)
            }
            add(primaryUrl)
            add(spec.mirrorUrl)
        }

        val ttsFallbackText = if (format == AdhanFormat.TWO_TAKBIRS) {
            "اللهُ أكبر، اللهُ أكبر. حان الآن موعد ${prayerNameAr ?: "الصلاة"}."
        } else {
            "اللهُ أكبر، اللهُ أكبر، اللهُ أكبر، اللهُ أكبر. " +
                "أشهد أن لا إله إلا الله، أشهد أن لا إله إلا الله. " +
                "أشهد أن محمداً رسول الله، أشهد أن محمداً رسول الله. " +
                "حي على الصلاة، حي على الصلاة. حي على الفلاح، حي على الفلاح. " +
                "اللهُ أكبر، اللهُ أكبر، لا إله إلا الله."
        }

        playAdhanFromSources(
            sources = sources,
            index = 0,
            format = format,
            isAlarm = isAlarm,
            ttsFallback = {
                speakArabic(
                    text = ttsFallbackText,
                    pitch = voice.pitch,
                    rate = voice.rate,
                    isAlarm = isAlarm,
                    playbackKind = AudioPlaybackKind.ADHAN,
                    onFallbackIfUnavailable = {
                        if (isAlarm) {
                            playSystemAlarmToneFallback()
                        } else {
                            markPlaybackStopped()
                        }
                    }
                )
            }
        )
    }

    private fun playAdhanFromSources(
        sources: List<String>,
        index: Int,
        format: AdhanFormat,
        isAlarm: Boolean,
        ttsFallback: () -> Unit
    ) {
        prepareTimeoutJob?.cancel()
        prepareTimeoutJob = null

        if (index >= sources.size) {
            Log.w(TAG, "All real Adhan sources failed; falling back to TTS / system alarm")
            ttsFallback()
            return
        }

        val source = sources[index]
        val isLocalFile = !source.startsWith("http")
        try {
            _currentPlaybackKind.value = AudioPlaybackKind.ADHAN
            _isPlaying.value = true
            val usage = AudioAttributes.USAGE_MEDIA
            requestAudioFocus(usage, AudioAttributes.CONTENT_TYPE_MUSIC)
            val mp = MediaPlayer().apply {
                setWakeMode(appContext, PowerManager.PARTIAL_WAKE_LOCK)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(source)
                setOnPreparedListener { player ->
                    prepareTimeoutJob?.cancel()
                    prepareTimeoutJob = null
                    player.start()
                    if (format == AdhanFormat.TWO_TAKBIRS) {
                        scheduleTwoTakbirsFadeOut(player)
                    }
                }
                setOnCompletionListener { player ->
                    prepareTimeoutJob?.cancel()
                    prepareTimeoutJob = null
                    twoTakbirJob?.cancel()
                    twoTakbirJob = null
                    markPlaybackStopped()
                    player.release()
                    if (mediaPlayer === player) mediaPlayer = null
                }
                setOnErrorListener { player, what, extra ->
                    Log.w(TAG, "Adhan MediaPlayer error ($what/$extra) on source #$index: $source")
                    prepareTimeoutJob?.cancel()
                    prepareTimeoutJob = null
                    twoTakbirJob?.cancel()
                    twoTakbirJob = null
                    player.release()
                    if (mediaPlayer === player) mediaPlayer = null
                    playAdhanFromSources(sources, index + 1, format, isAlarm, ttsFallback)
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp

            // Never let an unreachable remote HTTPS stream hang in silence
            val timeoutMs = if (isLocalFile) 3_000L else 5_500L
            prepareTimeoutJob = scope.launch(Dispatchers.Main) {
                delay(timeoutMs)
                if (mediaPlayer === mp) {
                    Log.w(TAG, "Adhan prepareAsync timed out after ${timeoutMs}ms on source #$index: $source")
                    try {
                        mp.reset()
                    } catch (_: Exception) {
                    }
                    try {
                        mp.release()
                    } catch (_: Exception) {
                    }
                    if (mediaPlayer === mp) mediaPlayer = null
                    playAdhanFromSources(sources, index + 1, format, isAlarm, ttsFallback)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start Adhan source #$index ($source): ${e.message}")
            prepareTimeoutJob?.cancel()
            prepareTimeoutJob = null
            playAdhanFromSources(sources, index + 1, format, isAlarm, ttsFallback)
        }
    }

    private fun playSystemAlarmToneFallback() {
        alarmFallbackJob?.cancel()
        alarmFallbackJob = scope.launch(Dispatchers.Main) {
            _currentPlaybackKind.value = AudioPlaybackKind.ADHAN
            _isPlaying.value = true
            requestAudioFocus(AudioAttributes.USAGE_ALARM, AudioAttributes.CONTENT_TYPE_SONIFICATION)

            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

            if (uri != null) {
                try {
                    val player = MediaPlayer().apply {
                        setWakeMode(appContext, PowerManager.PARTIAL_WAKE_LOCK)
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        setDataSource(appContext, uri)
                        isLooping = true
                        prepare()
                        start()
                    }
                    fallbackRingtonePlayer = player
                    delay(12_000L)
                    if (fallbackRingtonePlayer === player) {
                        try {
                            if (player.isPlaying) player.stop()
                            player.release()
                        } catch (_: Exception) {
                        }
                        fallbackRingtonePlayer = null
                    }
                    markPlaybackStopped()
                    return@launch
                } catch (e: Exception) {
                    Log.w(TAG, "System alarm ringtone fallback failed: ${e.message}")
                }
            }

            // Final hardware-independent offline acoustic Takbir chime fallback
            try {
                repeat(2) {
                    if (!isActive) return@repeat
                    playHarmonicTone(587.33, 450, AudioAttributes.USAGE_ALARM, gain = 0.90)
                    delay(90)
                    playHarmonicTone(783.99, 650, AudioAttributes.USAGE_ALARM, gain = 0.90)
                    delay(260)
                }
            } finally {
                markPlaybackStopped()
            }
        }
    }

    private fun scheduleTwoTakbirsFadeOut(player: MediaPlayer) {
        twoTakbirJob?.cancel()
        twoTakbirJob = scope.launch {
            delay(TWO_TAKBIRS_DURATION_MS)
            // Smooth 1.2s fade-out after the opening two Takbirs
            val steps = 12
            for (step in steps downTo 0) {
                if (!isActive || mediaPlayer !== player) return@launch
                val vol = step / steps.toFloat()
                try {
                    player.setVolume(vol, vol)
                } catch (_: Exception) {
                    return@launch
                }
                delay(100L)
            }
            if (mediaPlayer === player) {
                stopAll()
            }
        }
    }

    data class AyahPlayItem(
        val surah: Int,
        val ayah: Int,
        val fallbackArabicText: String
    )

    fun playAyahRecitation(
        surah: Int,
        ayah: Int,
        fallbackArabicText: String,
        reciter: QuranReciter = QuranReciter.ALAFASY,
        localFile: File? = null,
        onStreamedOnline: (() -> Unit)? = null,
        onPlaybackError: ((String) -> Unit)? = null
    ) {
        stopAll()
        playAyahInternal(
            surah = surah,
            ayah = ayah,
            reciter = reciter,
            localFile = localFile,
            fallbackArabicText = fallbackArabicText,
            allowTtsFallback = false,
            onStreamedOnline = onStreamedOnline,
            onCompleted = {
                _currentlyPlayingAyah.value = null
                markPlaybackStopped()
            },
            onError = { msg ->
                _currentlyPlayingAyah.value = null
                markPlaybackStopped()
                onPlaybackError?.invoke(msg)
            }
        )
    }

    fun playAyahSequence(
        items: List<AyahPlayItem>,
        reciter: QuranReciter,
        fileResolver: (Int, Int) -> File?,
        onAyahStreamedOnline: (Int, Int) -> Unit = { _, _ -> },
        onAllCompleted: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        stopAll()
        if (items.isEmpty()) return
        val gen = ++sequenceGeneration

        fun playAt(index: Int) {
            if (gen != sequenceGeneration) return
            if (index >= items.size) {
                _currentlyPlayingAyah.value = null
                markPlaybackStopped()
                onAllCompleted()
                return
            }
            val item = items[index]
            val localFile = fileResolver(item.surah, item.ayah)
            playAyahInternal(
                surah = item.surah,
                ayah = item.ayah,
                reciter = reciter,
                localFile = localFile,
                fallbackArabicText = item.fallbackArabicText,
                allowTtsFallback = false,
                onStreamedOnline = { onAyahStreamedOnline(item.surah, item.ayah) },
                onCompleted = {
                    if (gen == sequenceGeneration) {
                        playAt(index + 1)
                    }
                },
                onError = { msg ->
                    if (gen == sequenceGeneration) {
                        _currentlyPlayingAyah.value = null
                        markPlaybackStopped()
                        onError(msg)
                    }
                }
            )
        }

        playAt(0)
    }

    private fun playAyahInternal(
        surah: Int,
        ayah: Int,
        reciter: QuranReciter,
        localFile: File?,
        fallbackArabicText: String,
        allowTtsFallback: Boolean,
        onStreamedOnline: (() -> Unit)?,
        onCompleted: () -> Unit,
        onError: (String) -> Unit
    ) {
        val hasLocal = localFile != null && localFile.exists() && localFile.length() > 512L
        val sources = if (hasLocal) {
            listOf(localFile.absolutePath)
        } else {
            reciter.ayahCandidateUrls(surah, ayah)
        }

        playAyahFromSources(
            sources = sources,
            index = 0,
            surah = surah,
            ayah = ayah,
            reciter = reciter,
            hasLocal = hasLocal,
            onStreamedOnline = onStreamedOnline,
            onCompleted = onCompleted,
            onError = onError
        )
    }

    private fun playAyahFromSources(
        sources: List<String>,
        index: Int,
        surah: Int,
        ayah: Int,
        reciter: QuranReciter,
        hasLocal: Boolean,
        onStreamedOnline: (() -> Unit)?,
        onCompleted: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (index >= sources.size) {
            _currentlyPlayingAyah.value = null
            markPlaybackStopped()
            onError("تعذر تشغيل تلاوة الآية ($ayah) للقارئ ${reciter.nameAr}. قم بالتحميل للاستماع بدون إنترنت.")
            return
        }

        val source = sources[index]
        try {
            requestAudioFocus(AudioAttributes.USAGE_MEDIA, AudioAttributes.CONTENT_TYPE_SPEECH)
            _currentPlaybackKind.value = AudioPlaybackKind.QURAN_RECITATION
            _isPlaying.value = true
            _currentlyPlayingAyah.value = surah to ayah
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(source)
                setOnPreparedListener { player ->
                    if (mediaPlayer === player) {
                        player.start()
                        if (!hasLocal) onStreamedOnline?.invoke()
                    }
                }
                setOnCompletionListener { player ->
                    player.release()
                    if (mediaPlayer === player) mediaPlayer = null
                    onCompleted()
                }
                setOnErrorListener { player, _, _ ->
                    player.release()
                    if (mediaPlayer === player) mediaPlayer = null
                    playAyahFromSources(
                        sources = sources,
                        index = index + 1,
                        surah = surah,
                        ayah = ayah,
                        reciter = reciter,
                        hasLocal = hasLocal,
                        onStreamedOnline = onStreamedOnline,
                        onCompleted = onCompleted,
                        onError = onError
                    )
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        } catch (e: Exception) {
            Log.w(TAG, "Ayah playback error on source $source: ${e.message}")
            playAyahFromSources(
                sources = sources,
                index = index + 1,
                surah = surah,
                ayah = ayah,
                reciter = reciter,
                hasLocal = hasLocal,
                onStreamedOnline = onStreamedOnline,
                onCompleted = onCompleted,
                onError = onError
            )
        }
    }

    fun speakArabic(
        text: String,
        pitch: Float = 0.85f,
        rate: Float = 0.88f,
        isAlarm: Boolean = false,
        playbackKind: AudioPlaybackKind = AudioPlaybackKind.TAFSIR_OR_SPEECH,
        onFallbackIfUnavailable: (() -> Unit)? = null
    ) {
        stopAll()
        pendingSpeechJob = scope.launch(Dispatchers.Main) {
            _currentPlaybackKind.value = playbackKind
            _isPlaying.value = true
            val cleanedText = ArabicSpeechTextHelper.prepareForSpeech(text)
            if (cleanedText.isEmpty()) {
                markPlaybackStopped()
                return@launch
            }

            // 1. Check if already cached (before or after diacritization)
            var speechText = cleanedText
            val directCache = neuralTtsClient.getCachedAudioFile(speechText)
            val audioFile: File? = if (directCache != null) {
                directCache
            } else {
                // 2. Improve tashkeel accuracy via optional fast diacritizer if not already vowelled
                val enhanced = try {
                    speechDiacritizer?.invoke(cleanedText)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (!enhanced.isNullOrBlank()) {
                    speechText = ArabicSpeechTextHelper.prepareForSpeech(enhanced)
                }
                // 3. Synthesize natural Saudi male human voice (ar-SA-HamedNeural)
                neuralTtsClient.synthesizeToCacheFile(speechText)
            }

            if (!isActive) return@launch

            if (audioFile != null && playCachedMp3File(audioFile, isAlarm, playbackKind)) {
                return@launch
            }

            // 4. Offline fallback to local Android TTS using the prepared/diacritized text
            if (ttsState == TtsState.INITIALIZING) {
                withTimeoutOrNull(3_200L) { ttsInitSignal.await() }
            }
            val engine = tts
            if (ttsState != TtsState.READY || !ttsReady || engine == null) {
                Log.w(TAG, "Arabic TTS unavailable (state=$ttsState); running fallback")
                if (onFallbackIfUnavailable != null) {
                    onFallbackIfUnavailable()
                } else {
                    markPlaybackStopped()
                }
                return@launch
            }

            selectedMaleVoice?.let { voice ->
                if (engine.voice?.name != voice.name) {
                    engine.voice = voice
                }
            }
            val usage = if (isAlarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA
            requestAudioFocus(usage, AudioAttributes.CONTENT_TYPE_SPEECH)
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            val effectivePitch = if (hasConfirmedMaleVoice) {
                pitch.coerceIn(0.82f, 0.96f)
            } else {
                pitch.coerceIn(0.76f, 0.84f)
            }
            engine.setPitch(effectivePitch)
            engine.setSpeechRate(rate)
            activeUtteranceFallback = onFallbackIfUnavailable
            val params = Bundle()
            val uttId = "utt_${System.currentTimeMillis()}"
            val res = engine.speak(speechText, TextToSpeech.QUEUE_FLUSH, params, uttId)
            if (res != TextToSpeech.SUCCESS) {
                activeUtteranceFallback = null
                if (onFallbackIfUnavailable != null) {
                    onFallbackIfUnavailable()
                } else {
                    markPlaybackStopped()
                }
                return@launch
            }

            // Watchdog in case OEM TTS accepts speak() yet silently drops utterance in background
            ttsWatchdogJob = scope.launch(Dispatchers.Main) {
                delay(3_500L)
                if (activeUtteranceFallback != null) {
                    Log.w(TAG, "TTS utterance did not start within 3.5s; triggering fallback")
                    val fb = activeUtteranceFallback
                    activeUtteranceFallback = null
                    fb?.invoke()
                }
            }
        }
    }

    private fun playCachedMp3File(
        file: File,
        isAlarm: Boolean,
        playbackKind: AudioPlaybackKind
    ): Boolean {
        return try {
            val usage = if (isAlarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA
            requestAudioFocus(usage, AudioAttributes.CONTENT_TYPE_SPEECH)
            _currentPlaybackKind.value = playbackKind
            _isPlaying.value = true
            val mp = MediaPlayer().apply {
                setWakeMode(appContext, PowerManager.PARTIAL_WAKE_LOCK)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(usage)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener { player ->
                    player.release()
                    if (mediaPlayer === player) mediaPlayer = null
                    markPlaybackStopped()
                }
                setOnErrorListener { player, what, extra ->
                    Log.w(TAG, "Neural TTS MediaPlayer error ($what/$extra)")
                    player.release()
                    if (mediaPlayer === player) mediaPlayer = null
                    markPlaybackStopped()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = mp
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to play neural TTS file ${file.name}: ${e.message}")
            markPlaybackStopped()
            false
        }
    }

    private fun requestAudioFocus(usage: Int, contentType: Int) {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(usage)
                            .setContentType(contentType)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    if (usage == AudioAttributes.USAGE_ALARM) AudioManager.STREAM_ALARM else AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }
    }

    fun stopAll() {
        sequenceGeneration++
        chimeJob?.cancel()
        chimeJob = null
        twoTakbirJob?.cancel()
        twoTakbirJob = null
        prepareTimeoutJob?.cancel()
        prepareTimeoutJob = null
        pendingSpeechJob?.cancel()
        pendingSpeechJob = null
        ttsWatchdogJob?.cancel()
        ttsWatchdogJob = null
        alarmFallbackJob?.cancel()
        alarmFallbackJob = null
        activeUtteranceFallback = null
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Exception) {
        }
        mediaPlayer = null
        try {
            fallbackRingtonePlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Exception) {
        }
        fallbackRingtonePlayer = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _currentlyPlayingAyah.value = null
        markPlaybackStopped()
    }

    private fun markPlaybackStopped() {
        _isPlaying.value = false
        _currentPlaybackKind.value = AudioPlaybackKind.NONE
        abandonAudioFocus()
    }

    fun release() {
        stopAll()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
    }

    private suspend fun playHarmonicTone(
        freqHz: Double,
        durationMs: Int,
        usage: Int = AudioAttributes.USAGE_NOTIFICATION,
        gain: Double = 0.75
    ) {
        val sampleRate = 22050
        val count = (sampleRate * durationMs / 1000)
        val samples = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = exp(-2.8 * t)
            val wave = 0.65 * sin(2.0 * PI * freqHz * t) + 0.25 * sin(2.0 * PI * freqHz * 2.0 * t)
            samples[i] = (wave * env * Short.MAX_VALUE * gain).toInt().coerceIn(-32767, 32767).toShort()
        }
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(samples.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            track.write(samples, 0, samples.size)
            track.play()
            delay(durationMs.toLong())
        } finally {
            try {
                track.stop()
            } catch (_: Exception) {
            }
            track.release()
        }
    }

    private fun adhanSpecFor(voice: MuadhinVoice): AdhanAudioSpec = when (voice) {
        MuadhinVoice.MAKKAH -> AdhanAudioSpec(
            regularCacheName = "makkah_regular.mp3",
            regularUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Ali_Ibn_Ahmad_Mala_1_-_Al_Haram_Al_Maki_%28%D8%B9%D9%84%D9%8A_%D8%A8%D9%86_%D8%A3%D8%AD%D9%85%D8%AF_%D9%85%D9%84%D8%A7_-_%D8%A7%D9%84%D8%AD%D8%B1%D9%85_%D8%A7%D9%84%D9%85%D9%83%D9%8A%29.mp3",
            fajrCacheName = "makkah_fajr.mp3",
            fajrUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Adhan_Fajr_Al_Haram_Al_Maki_%28%D8%A3%D8%B0%D8%A7%D9%86_%D8%A7%D9%84%D9%81%D8%AC%D8%B1_%D8%A7%D9%84%D8%AD%D8%B1%D9%85_%D8%A7%D9%84%D9%85%D9%83%D9%8A%29.mp3",
            mirrorUrl = "https://cdn.aladhan.com/audio/adhans/a11-mansour-al-zahrani.mp3"
        )
        MuadhinVoice.MADINAH -> AdhanAudioSpec(
            regularCacheName = "madinah_regular.mp3",
            regularUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Adhan_Al_Haram_Al_Madani_-_Al_Madinah_2_%28%D8%A3%D8%B0%D8%A7%D9%86_%D8%A7%D9%84%D8%AD%D8%B1%D9%85_%D8%A7%D9%84%D9%85%D8%AF%D9%86%D9%8A_-_%D8%A7%D9%84%D9%85%D8%AF%D9%8A%D9%86%D8%A9_%D8%A7%D9%84%D9%85%D9%86%D9%88%D8%B1%D8%A9%29.mp3",
            fajrCacheName = "madinah_fajr.mp3",
            fajrUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Adhan_Fajr_Al_Haram_Al_Madani_%28%D8%A3%D8%B0%D8%A7%D9%86_%D8%A7%D9%84%D9%81%D8%AC%D8%B1_%D8%A7%D9%84%D8%AD%D8%B1%D9%85_%D8%A7%D9%84%D9%85%D8%AF%D9%86%D9%8A%29.mp3",
            mirrorUrl = "https://cdn.aladhan.com/audio/adhans/a1.mp3"
        )
        MuadhinVoice.EGYPT -> AdhanAudioSpec(
            regularCacheName = "egypt_regular.mp3",
            regularUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Abdulbasit_Abdusamad_1_-_Egypt_%28%D8%B9%D8%A8%D8%AF_%D8%A7%D9%84%D8%A8%D8%A7%D8%B3%D8%B7_%D8%B9%D8%A8%D8%AF_%D8%A7%D9%84%D8%B5%D9%85%D8%AF_-_%D9%85%D8%B5%D8%B1%29.mp3",
            fajrCacheName = "egypt_fajr.mp3",
            fajrUrl = "https://raw.githubusercontent.com/Kiwifu/adhan-mp3/main/Adhan_Fajr_Cairo_Egypt_%28%D8%A3%D8%B0%D8%A7%D9%86_%D8%A7%D9%84%D9%81%D8%AC%D8%B1_%D8%A7%D9%84%D9%82%D8%A7%D9%87%D8%B1%D8%A9_%D9%85%D8%B5%D8%B1%29.mp3",
            mirrorUrl = "https://cdn.aladhan.com/audio/adhans/a4.mp3"
        )
    }

    companion object {
        private const val MIN_VALID_MP3_BYTES = 16_384L
        private const val TWO_TAKBIRS_DURATION_MS = 12_500L
    }
}
