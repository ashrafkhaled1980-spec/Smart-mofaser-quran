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
import com.example.data.seed.QuranMetadata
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
    @Volatile
    var preferArabicUi: Boolean = true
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

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _isContinuousRecitation = MutableStateFlow(false)
    val isContinuousRecitation: StateFlow<Boolean> = _isContinuousRecitation.asStateFlow()

    private val _activeReciter = MutableStateFlow(QuranReciter.ALAFASY)
    val activeReciter: StateFlow<QuranReciter> = _activeReciter.asStateFlow()

    private val _currentPlaybackKind = MutableStateFlow(AudioPlaybackKind.NONE)
    val currentPlaybackKind: StateFlow<AudioPlaybackKind> = _currentPlaybackKind.asStateFlow()

    private val _activeSpeechId = MutableStateFlow<String?>(null)
    val activeSpeechId: StateFlow<String?> = _activeSpeechId.asStateFlow()

    @Volatile
    private var activeUtteranceId: String? = null

    fun isAdhanPlaying(): Boolean =
        _isPlaying.value && _currentPlaybackKind.value == AudioPlaybackKind.ADHAN

    fun isAdhanOrPreAlertPlaying(): Boolean =
        _isPlaying.value && (
            _currentPlaybackKind.value == AudioPlaybackKind.ADHAN ||
                _currentPlaybackKind.value == AudioPlaybackKind.PRE_PRAYER_ALERT
            )

    private val _currentlyPlayingAyah = MutableStateFlow<Pair<Int, Int>?>(null)
    val currentlyPlayingAyah: StateFlow<Pair<Int, Int>?> = _currentlyPlayingAyah.asStateFlow()

    private var activeContinuousSession: ContinuousQuranSession? = null

    @Volatile
    private var isAyahPlayerPrepared = false

    private data class ContinuousQuranSession(
        val reciter: QuranReciter,
        val fileResolver: (Int, Int) -> File?,
        val onAyahStreamedOnline: (Int, Int) -> Unit,
        val onPrefetchNext: (Int, Int) -> Unit,
        val onAllCompleted: () -> Unit,
        val onError: (String) -> Unit
    )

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
                                if (utteranceId != null && activeUtteranceId != null && utteranceId != activeUtteranceId) return
                                ttsWatchdogJob?.cancel()
                                ttsWatchdogJob = null
                                _isPlaying.value = true
                            }

                            override fun onDone(utteranceId: String?) {
                                if (utteranceId != null && utteranceId != activeUtteranceId) return
                                activeUtteranceId = null
                                ttsWatchdogJob?.cancel()
                                ttsWatchdogJob = null
                                activeUtteranceFallback = null
                                markPlaybackStopped()
                            }

                            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                                if (utteranceId != null && utteranceId != activeUtteranceId) return
                                activeUtteranceId = null
                                ttsWatchdogJob?.cancel()
                                ttsWatchdogJob = null
                                activeUtteranceFallback = null
                                markPlaybackStopped()
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                if (utteranceId != null && utteranceId != activeUtteranceId) return
                                activeUtteranceId = null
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

    fun playMorningAdhkarNatural(allowSynthesis: Boolean = false, onCompleted: (() -> Unit)? = null) {
        if (allowSynthesis) {
            speakArabic(
                text = MORNING_ADHKAR_SPEECH_TEXT,
                pitch = 0.86f,
                rate = 0.86f,
                isAlarm = false,
                playbackKind = AudioPlaybackKind.ADHKAR,
                speechId = "adhkar_morning_alert",
                onFallbackIfUnavailable = {
                    playRawAudioResource(
                        resId = R.raw.morning_adhkar_human,
                        contentType = AudioAttributes.CONTENT_TYPE_SPEECH,
                        playbackKind = AudioPlaybackKind.ADHKAR,
                        onCompleted = onCompleted
                    )
                }
            )
            return
        }
        stopAll()
        val cached = neuralTtsClient.getCachedAudioFile(
            ArabicSpeechTextHelper.prepareForNeuralSpeech(MORNING_ADHKAR_SPEECH_TEXT)
        )
        if (cached != null && playCachedMp3File(cached, isAlarm = false, playbackKind = AudioPlaybackKind.ADHKAR, onCompleted = onCompleted)) {
            return
        }
        playRawAudioResource(
            resId = R.raw.morning_adhkar_human,
            contentType = AudioAttributes.CONTENT_TYPE_SPEECH,
            playbackKind = AudioPlaybackKind.ADHKAR,
            onCompleted = onCompleted
        )
    }

    fun playEveningAdhkarNatural(allowSynthesis: Boolean = false, onCompleted: (() -> Unit)? = null) {
        if (allowSynthesis) {
            speakArabic(
                text = EVENING_ADHKAR_SPEECH_TEXT,
                pitch = 0.86f,
                rate = 0.86f,
                isAlarm = false,
                playbackKind = AudioPlaybackKind.ADHKAR,
                speechId = "adhkar_evening_alert",
                onFallbackIfUnavailable = {
                    playRawAudioResource(
                        resId = R.raw.evening_adhkar_human,
                        contentType = AudioAttributes.CONTENT_TYPE_SPEECH,
                        playbackKind = AudioPlaybackKind.ADHKAR,
                        onCompleted = onCompleted
                    )
                }
            )
            return
        }
        stopAll()
        val cached = neuralTtsClient.getCachedAudioFile(
            ArabicSpeechTextHelper.prepareForNeuralSpeech(EVENING_ADHKAR_SPEECH_TEXT)
        )
        if (cached != null && playCachedMp3File(cached, isAlarm = false, playbackKind = AudioPlaybackKind.ADHKAR, onCompleted = onCompleted)) {
            return
        }
        playRawAudioResource(
            resId = R.raw.evening_adhkar_human,
            contentType = AudioAttributes.CONTENT_TYPE_SPEECH,
            playbackKind = AudioPlaybackKind.ADHKAR,
            onCompleted = onCompleted
        )
    }

    fun playSalawatNatural(onCompleted: (() -> Unit)? = null) {
        stopAll()
        try {
            playRawAudioResource(
                resId = R.raw.salawat_human,
                contentType = AudioAttributes.CONTENT_TYPE_SPEECH,
                playbackKind = AudioPlaybackKind.ADHKAR,
                onCompleted = onCompleted
            )
        } catch (e: Exception) {
            Log.w(TAG, "Falling back to neural speech for Salawat", e)
            speakArabic(
                text = SALAWAT_SPEECH_TEXT,
                pitch = 0.88f,
                rate = 0.88f,
                isAlarm = false,
                playbackKind = AudioPlaybackKind.ADHKAR
            )
        }
    }

    fun prefetchSalawat() {
        scope.launch(Dispatchers.IO) {
            try {
                listOf(
                    SALAWAT_SPEECH_TEXT,
                    MORNING_ADHKAR_SPEECH_TEXT,
                    EVENING_ADHKAR_SPEECH_TEXT
                ).forEach { phrase ->
                    val prepared = ArabicSpeechTextHelper.prepareForNeuralSpeech(phrase)
                    if (neuralTtsClient.getCachedAudioFile(prepared) == null) {
                        neuralTtsClient.synthesizeToCacheFile(prepared)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun playDhikrNatural(dhikr: DhikrItem, onCompleted: (() -> Unit)? = null) {
        val fallbackRes = when (dhikr.category) {
            DhikrCategory.MORNING -> R.raw.morning_adhkar_human
            DhikrCategory.EVENING -> R.raw.evening_adhkar_human
            else -> R.raw.pre_prayer_human
        }
        speakArabic(
            text = dhikr.textAr,
            pitch = 0.86f,
            rate = 0.86f,
            isAlarm = false,
            playbackKind = AudioPlaybackKind.ADHKAR,
            speechId = "dhikr_${dhikr.id}",
            onFallbackIfUnavailable = {
                playRawAudioResource(
                    resId = fallbackRes,
                    contentType = AudioAttributes.CONTENT_TYPE_SPEECH,
                    playbackKind = AudioPlaybackKind.ADHKAR,
                    onCompleted = onCompleted
                )
            }
        )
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
            "اللَّهُ أَكْبَرُ، اللَّهُ أَكْبَرُ. حَانَ الْآنَ مَوْعِدُ صَلَاةِ ${prayerNameAr ?: "الصَّلَاةِ"}."
        } else {
            "اللَّهُ أَكْبَرُ، اللَّهُ أَكْبَرُ، اللَّهُ أَكْبَرُ، اللَّهُ أَكْبَرُ. " +
                "أَشْهَدُ أَنْ لَا إِلَهَ إِلَّا اللَّهُ، أَشْهَدُ أَنْ لَا إِلَهَ إِلَّا اللَّهُ. " +
                "أَشْهَدُ أَنَّ مُحَمَّدًا رَسُولُ اللَّهِ، أَشْهَدُ أَنَّ مُحَمَّدًا رَسُولُ اللَّهِ. " +
                "حَيَّ عَلَى الصَّلَاةِ، حَيَّ عَلَى الصَّلَاةِ. حَيَّ عَلَى الْفَلَاحِ، حَيَّ عَلَى الْفَلَاحِ. " +
                "اللَّهُ أَكْبَرُ، اللَّهُ أَكْبَرُ، لَا إِلَهَ إِلَّا اللَّهُ."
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
        _activeReciter.value = reciter
        _isContinuousRecitation.value = false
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

    /**
     * Plays Quran continuously from (startSurah, startAyah) across pages and Surahs
     * until Surah 114:6 finishes or the user pauses/stops playback.
     */
    fun playContinuousQuran(
        startSurah: Int,
        startAyah: Int,
        reciter: QuranReciter,
        fileResolver: (Int, Int) -> File?,
        onAyahStreamedOnline: (Int, Int) -> Unit = { _, _ -> },
        onPrefetchNext: (Int, Int) -> Unit = { _, _ -> },
        onAllCompleted: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        stopAll()
        val session = ContinuousQuranSession(
            reciter = reciter,
            fileResolver = fileResolver,
            onAyahStreamedOnline = onAyahStreamedOnline,
            onPrefetchNext = onPrefetchNext,
            onAllCompleted = onAllCompleted,
            onError = onError
        )
        activeContinuousSession = session
        _activeReciter.value = reciter
        _isContinuousRecitation.value = true
        _isPaused.value = false
        val gen = ++sequenceGeneration
        playContinuousStep(startSurah, startAyah, session, gen)
    }

    private fun playContinuousStep(
        surah: Int,
        ayah: Int,
        session: ContinuousQuranSession,
        gen: Long
    ) {
        if (gen != sequenceGeneration) return
        val localFile = session.fileResolver(surah, ayah)
        nextQuranAyah(surah, ayah)?.let { (ns, na) ->
            session.onPrefetchNext(ns, na)
        }
        playAyahInternal(
            surah = surah,
            ayah = ayah,
            reciter = session.reciter,
            localFile = localFile,
            fallbackArabicText = "",
            allowTtsFallback = false,
            onStreamedOnline = { session.onAyahStreamedOnline(surah, ayah) },
            onCompleted = {
                if (gen == sequenceGeneration) {
                    val next = nextQuranAyah(surah, ayah)
                    if (next != null) {
                        playContinuousStep(next.first, next.second, session, gen)
                    } else {
                        _currentlyPlayingAyah.value = null
                        _isContinuousRecitation.value = false
                        activeContinuousSession = null
                        markPlaybackStopped()
                        session.onAllCompleted()
                    }
                }
            },
            onError = { msg ->
                if (gen == sequenceGeneration) {
                    _currentlyPlayingAyah.value = null
                    _isContinuousRecitation.value = false
                    activeContinuousSession = null
                    markPlaybackStopped()
                    session.onError(msg)
                }
            }
        )
    }

    fun pauseRecitation() {
        if (_currentPlaybackKind.value != AudioPlaybackKind.QURAN_RECITATION) return
        _isPaused.value = true
        _isPlaying.value = false
        try {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        } catch (_: Exception) {
        }
    }

    fun resumeRecitation() {
        if (!_isPaused.value) return
        val mp = mediaPlayer
        if (mp != null && _currentPlaybackKind.value == AudioPlaybackKind.QURAN_RECITATION) {
            if (!isAyahPlayerPrepared) {
                // Still buffering: clear pause flag so setOnPreparedListener starts automatically
                requestAudioFocus(AudioAttributes.USAGE_MEDIA, AudioAttributes.CONTENT_TYPE_SPEECH)
                _isPaused.value = false
                _isPlaying.value = true
                return
            }
            try {
                requestAudioFocus(AudioAttributes.USAGE_MEDIA, AudioAttributes.CONTENT_TYPE_SPEECH)
                _isPaused.value = false
                _isPlaying.value = true
                mp.start()
                return
            } catch (_: Exception) {
            }
        }
        val current = _currentlyPlayingAyah.value
        val session = activeContinuousSession
        if (current != null && session != null) {
            _isPaused.value = false
            val gen = ++sequenceGeneration
            playContinuousStep(current.first, current.second, session, gen)
        }
    }

    fun toggleRecitationPauseResume() {
        if (_isPlaying.value && _currentPlaybackKind.value == AudioPlaybackKind.QURAN_RECITATION) {
            pauseRecitation()
        } else if (_isPaused.value) {
            resumeRecitation()
        }
    }

    fun skipToNextQuranAyah() {
        val current = _currentlyPlayingAyah.value ?: return
        val next = nextQuranAyah(current.first, current.second) ?: return
        val session = activeContinuousSession ?: return
        sequenceGeneration++
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Exception) {
        }
        mediaPlayer = null
        _isPaused.value = false
        playContinuousStep(next.first, next.second, session, sequenceGeneration)
    }

    fun skipToPreviousQuranAyah() {
        val current = _currentlyPlayingAyah.value ?: return
        val prev = previousQuranAyah(current.first, current.second) ?: return
        val session = activeContinuousSession ?: return
        sequenceGeneration++
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Exception) {
        }
        mediaPlayer = null
        _isPaused.value = false
        playContinuousStep(prev.first, prev.second, session, sequenceGeneration)
    }

    fun playAyahSequence(
        items: List<AyahPlayItem>,
        reciter: QuranReciter,
        fileResolver: (Int, Int) -> File?,
        onAyahStreamedOnline: (Int, Int) -> Unit = { _, _ -> },
        onAllCompleted: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val first = items.firstOrNull() ?: return
        playContinuousQuran(
            startSurah = first.surah,
            startAyah = first.ayah,
            reciter = reciter,
            fileResolver = fileResolver,
            onAyahStreamedOnline = onAyahStreamedOnline,
            onAllCompleted = onAllCompleted,
            onError = onError
        )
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
            _activeReciter.value = reciter
            _isPaused.value = false
            _isPlaying.value = true
            _currentlyPlayingAyah.value = surah to ayah
            isAyahPlayerPrepared = false
            val mp = MediaPlayer().apply {
                setWakeMode(appContext, PowerManager.PARTIAL_WAKE_LOCK)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(source)
                setOnPreparedListener { player ->
                    if (mediaPlayer === player) {
                        isAyahPlayerPrepared = true
                        if (!_isPaused.value) {
                            player.start()
                        }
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

    fun beginSpeechPreparation(
        speechId: String?,
        playbackKind: AudioPlaybackKind = AudioPlaybackKind.TAFSIR_OR_SPEECH
    ) {
        stopAll()
        _currentPlaybackKind.value = playbackKind
        _activeSpeechId.value = speechId
        _isPlaying.value = true
    }

    fun speakArabic(
        text: String,
        pitch: Float = 0.85f,
        rate: Float = 0.88f,
        isAlarm: Boolean = false,
        playbackKind: AudioPlaybackKind = AudioPlaybackKind.TAFSIR_OR_SPEECH,
        speechId: String? = null,
        onFallbackIfUnavailable: (() -> Unit)? = null
    ) {
        stopAll()
        _currentPlaybackKind.value = playbackKind
        _activeSpeechId.value = speechId
        _isPlaying.value = true
        pendingSpeechJob = scope.launch(Dispatchers.Main) {
            val cleanedText = ArabicSpeechTextHelper.prepareForSpeech(text)
            if (cleanedText.isEmpty()) {
                markPlaybackStopped()
                return@launch
            }

            // 1. Resolve diacritized text first (from offline diacritized cache or Gemini) before synthesizing/playing MP3
            var speechText = cleanedText
            var neuralSpeechText = ArabicSpeechTextHelper.prepareForNeuralSpeech(speechText)
            val needsDiacritization = ArabicSpeechTextHelper.needsSpeechDiacritization(cleanedText)

            val audioFile: File? = if (!needsDiacritization) {
                neuralTtsClient.getCachedAudioFile(neuralSpeechText)
                    ?: neuralTtsClient.synthesizeToCacheFile(neuralSpeechText)
            } else {
                val cachedEnhanced = neuralTtsClient.getCachedDiacritizedText(cleanedText)
                val enhanced = if (!cachedEnhanced.isNullOrBlank()) {
                    cachedEnhanced
                } else {
                    try {
                        speechDiacritizer?.invoke(cleanedText)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }?.takeIf { it.isNotBlank() }?.also {
                        neuralTtsClient.saveDiacritizedText(cleanedText, it)
                    }
                }
                if (!enhanced.isNullOrBlank()) {
                    speechText = ArabicSpeechTextHelper.prepareForSpeech(enhanced)
                    neuralSpeechText = ArabicSpeechTextHelper.prepareForNeuralSpeech(speechText)
                }
                neuralTtsClient.getCachedAudioFile(neuralSpeechText)
                    ?: neuralTtsClient.synthesizeToCacheFile(neuralSpeechText)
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

            if (engine.voice?.languageNotAr() == true) {
                val resSa = engine.setLanguage(Locale("ar", "SA"))
                if (resSa == TextToSpeech.LANG_MISSING_DATA || resSa == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale("ar"))
                }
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
            activeUtteranceId = uttId
            val res = engine.speak(speechText, TextToSpeech.QUEUE_FLUSH, params, uttId)
            if (res != TextToSpeech.SUCCESS) {
                activeUtteranceId = null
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

    private fun Voice.languageNotAr(): Boolean =
        locale?.language?.equals("ar", ignoreCase = true) != true

    fun speakEnglish(
        text: String,
        pitch: Float = 0.92f,
        rate: Float = 0.94f,
        isAlarm: Boolean = false,
        playbackKind: AudioPlaybackKind = AudioPlaybackKind.TAFSIR_OR_SPEECH,
        speechId: String? = null,
        onFallbackIfUnavailable: (() -> Unit)? = null
    ) {
        stopAll()
        _currentPlaybackKind.value = playbackKind
        _activeSpeechId.value = speechId
        _isPlaying.value = true
        pendingSpeechJob = scope.launch(Dispatchers.Main) {
            val speechText = prepareEnglishSpeechText(text)
            if (speechText.isEmpty()) {
                markPlaybackStopped()
                return@launch
            }

            // 1. Check neural cache or synthesize with natural male English voice (en-US-AndrewNeural)
            val cached = neuralTtsClient.getCachedAudioFile(
                text = speechText,
                voice = NeuralArabicTtsClient.DEFAULT_ENGLISH_MALE_VOICE,
                rate = NeuralArabicTtsClient.DEFAULT_ENGLISH_SPEECH_RATE
            )
            val audioFile: File? = cached ?: neuralTtsClient.synthesizeToCacheFile(
                text = speechText,
                voice = NeuralArabicTtsClient.DEFAULT_ENGLISH_MALE_VOICE,
                rate = NeuralArabicTtsClient.DEFAULT_ENGLISH_SPEECH_RATE,
                languageTag = "en-US"
            )

            if (!isActive) return@launch

            if (audioFile != null && playCachedMp3File(audioFile, isAlarm, playbackKind)) {
                return@launch
            }

            // 2. Offline fallback via Android local TextToSpeech in English
            if (ttsState == TtsState.INITIALIZING) {
                withTimeoutOrNull(3_200L) { ttsInitSignal.await() }
            }
            val engine = tts
            if (engine == null || ttsState == TtsState.FAILED) {
                if (onFallbackIfUnavailable != null) onFallbackIfUnavailable() else markPlaybackStopped()
                return@launch
            }
            val enSupport = engine.setLanguage(Locale.US)
            if (enSupport == TextToSpeech.LANG_MISSING_DATA || enSupport == TextToSpeech.LANG_NOT_SUPPORTED) {
                if (onFallbackIfUnavailable != null) onFallbackIfUnavailable() else markPlaybackStopped()
                return@launch
            }

            selectBestMaleEnglishVoice(engine)?.let { enVoice ->
                if (engine.voice?.name != enVoice.name) {
                    engine.voice = enVoice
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
            engine.setPitch(pitch.coerceIn(0.84f, 1.0f))
            engine.setSpeechRate(rate)
            activeUtteranceFallback = onFallbackIfUnavailable
            val uttId = "utt_en_${System.currentTimeMillis()}"
            activeUtteranceId = uttId
            val res = engine.speak(speechText, TextToSpeech.QUEUE_FLUSH, Bundle(), uttId)
            if (res != TextToSpeech.SUCCESS) {
                activeUtteranceId = null
                activeUtteranceFallback = null
                if (onFallbackIfUnavailable != null) onFallbackIfUnavailable() else markPlaybackStopped()
                return@launch
            }

            ttsWatchdogJob = scope.launch(Dispatchers.Main) {
                delay(3_500L)
                if (activeUtteranceFallback != null) {
                    val fb = activeUtteranceFallback
                    activeUtteranceFallback = null
                    fb?.invoke()
                }
            }
        }
    }

    fun speakNatural(
        text: String,
        preferArabic: Boolean,
        playbackKind: AudioPlaybackKind = AudioPlaybackKind.TAFSIR_OR_SPEECH,
        speechId: String? = null
    ) {
        val arabicChars = text.count { it in '\u0600'..'\u06FF' }
        val latinChars = text.count { it in 'a'..'z' || it in 'A'..'Z' }
        val useArabic = when {
            latinChars > arabicChars * 2 -> false
            arabicChars > latinChars -> true
            else -> preferArabic
        }
        if (useArabic) {
            speakArabic(text, playbackKind = playbackKind, speechId = speechId)
        } else {
            speakEnglish(text, playbackKind = playbackKind, speechId = speechId)
        }
    }

    private fun prepareEnglishSpeechText(raw: String): String {
        return raw
            .replace(Regex("[*_`#~]+"), " ")
            .replace(Regex("\\[(.*?)\\]"), "$1")
            .replace("﴿", " ")
            .replace("﴾", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun selectBestMaleEnglishVoice(engine: TextToSpeech): Voice? {
        return try {
            val enVoices = engine.voices?.filter { v ->
                v.locale?.language?.equals("en", ignoreCase = true) == true
            }.orEmpty()
            enVoices.maxByOrNull { v ->
                val name = v.name.lowercase(Locale.US)
                val features = v.features.orEmpty().joinToString(" ").lowercase(Locale.US)
                var score = 0
                if (v.locale?.country.equals("US", ignoreCase = true)) score += 10
                if (name.contains("male") || name.contains("andrew") || name.contains("guy") ||
                    name.contains("daniel") || name.contains("ryan") || name.contains("iom") ||
                    features.contains("male")
                ) score += 25
                if (name.contains("female") || name.contains("aria") || name.contains("jenny") ||
                    name.contains("samantha") || features.contains("female")
                ) score -= 25
                if (!v.isNetworkConnectionRequired) score += 5
                score
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun playCachedMp3File(
        file: File,
        isAlarm: Boolean,
        playbackKind: AudioPlaybackKind,
        onCompleted: (() -> Unit)? = null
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
                    onCompleted?.invoke()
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
        activeUtteranceId = null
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
        activeContinuousSession = null
        markPlaybackStopped()
    }

    private fun markPlaybackStopped() {
        _isPlaying.value = false
        _isPaused.value = false
        _isContinuousRecitation.value = false
        _currentPlaybackKind.value = AudioPlaybackKind.NONE
        _activeSpeechId.value = null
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
        const val SALAWAT_SPEECH_TEXT = "اللَّهُمَّ صَلِّ، وَسَلِّمْ، وَبَارِكْ، عَلَىٰ نَبِيِّنَا مُحَمَّدٍ."
        const val MORNING_ADHKAR_SPEECH_TEXT =
            "أَصْبَحْنَا وَأَصْبَحَ الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ."
        const val EVENING_ADHKAR_SPEECH_TEXT =
            "أَمْسَيْنَا وَأَمْسَى الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ."

        fun nextQuranAyah(surah: Int, ayah: Int): Pair<Int, Int>? {
            val safeSurah = surah.coerceIn(1, 114)
            val meta = QuranMetadata.surahByNumber(safeSurah)
            return if (ayah < meta.ayahCount) {
                safeSurah to (ayah + 1)
            } else if (safeSurah < 114) {
                (safeSurah + 1) to 1
            } else {
                null
            }
        }

        fun previousQuranAyah(surah: Int, ayah: Int): Pair<Int, Int>? {
            val safeSurah = surah.coerceIn(1, 114)
            return if (ayah > 1) {
                safeSurah to (ayah - 1)
            } else if (safeSurah > 1) {
                val prevMeta = QuranMetadata.surahByNumber(safeSurah - 1)
                (safeSurah - 1) to prevMeta.ayahCount
            } else {
                null
            }
        }
    }
}
