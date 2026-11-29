package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.data.model.AdhanFormat
import com.example.data.model.MuadhinVoice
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

class AudioManagerHelper(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var chimeJob: Job? = null
    private var twoTakbirJob: Job? = null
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

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private data class PendingSpeech(
        val text: String,
        val pitch: Float,
        val rate: Float,
        val isAlarm: Boolean
    )

    @Volatile
    private var pendingSpeech: PendingSpeech? = null

    @Volatile
    private var selectedMaleVoice: Voice? = null

    @Volatile
    private var hasConfirmedMaleVoice = false

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                val res = engine.setLanguage(Locale("ar", "SA"))
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
                if (!ttsReady) {
                    engine.setLanguage(Locale("ar"))
                    ttsReady = true
                }
                selectBestMaleArabicVoice(engine)
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isPlaying.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isPlaying.value = false
                        abandonAudioFocus()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isPlaying.value = false
                        abandonAudioFocus()
                    }
                })
                pendingSpeech?.let { pending ->
                    pendingSpeech = null
                    scope.launch(Dispatchers.Main) {
                        speakArabic(pending.text, pending.pitch, pending.rate, pending.isAlarm)
                    }
                }
            } else {
                ttsReady = false
                pendingSpeech = null
                _isPlaying.value = false
                abandonAudioFocus()
                Log.w(TAG, "TextToSpeech init failed with status=$status")
            }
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
        prefetchSingle(spec.regularCacheName, spec.regularUrl)
        prefetchSingle(spec.fajrCacheName, spec.fajrUrl)
    }

    private fun prefetchSingle(cacheName: String, url: String) {
        val target = File(cacheDir, cacheName)
        if (target.exists() && target.length() > MIN_VALID_MP3_BYTES) return
        if (!inFlightDownloads.add(cacheName)) return

        scope.launch(Dispatchers.IO) {
            try {
                downloadToFile(url, target)
            } catch (e: Exception) {
                Log.w(TAG, "Adhan prefetch skipped for $cacheName: ${e.message}")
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

    fun playPrePrayerChime(prayerNameAr: String? = null, isAlarm: Boolean = false) {
        stopAll()
        val announcement = when {
            prayerNameAr.isNullOrBlank() -> "اقتربت الصلاة"
            prayerNameAr == "الشروق" -> "اقترب وقت الشروق"
            else -> "اقتربت صلاة $prayerNameAr"
        }
        val usage = if (isAlarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA

        chimeJob = scope.launch(Dispatchers.IO) {
            requestAudioFocus(usage, AudioAttributes.CONTENT_TYPE_SONIFICATION)
            _isPlaying.value = true
            var handedOffToTts = false
            try {
                // Gentle 3-note Islamic harmonic chime (C5 -> E5 -> G5)
                playHarmonicTone(523.25, 320, usage)
                delay(60)
                playHarmonicTone(659.25, 320, usage)
                delay(60)
                playHarmonicTone(783.99, 500, usage)
                delay(120)
                if (isActive) {
                    handedOffToTts = true
                    scope.launch(Dispatchers.Main) {
                        speakArabic(announcement, pitch = 0.94f, rate = 0.88f, isAlarm = isAlarm)
                    }
                }
            } finally {
                if (!handedOffToTts) {
                    _isPlaying.value = false
                    abandonAudioFocus()
                }
            }
        }
    }

    fun playAdhan(
        voice: MuadhinVoice,
        format: AdhanFormat,
        prayerNameAr: String? = null,
        isAlarm: Boolean = false
    ) {
        stopAll()
        val spec = adhanSpecFor(voice)
        val isFajr = prayerNameAr == "الفجر"
        val primaryUrl = if (isFajr) spec.fajrUrl else spec.regularUrl
        val cacheName = if (isFajr) spec.fajrCacheName else spec.regularCacheName
        val cachedFile = File(cacheDir, cacheName)

        // Ensure this voice is cached for reliable offline prayer alarms
        prefetchSingle(cacheName, primaryUrl)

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
                speakArabic(ttsFallbackText, pitch = voice.pitch, rate = voice.rate, isAlarm = isAlarm)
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
        if (index >= sources.size) {
            Log.w(TAG, "All real Adhan sources failed; falling back to TTS")
            ttsFallback()
            return
        }

        val source = sources[index]
        try {
            _isPlaying.value = true
            val usage = if (isAlarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA
            requestAudioFocus(usage, AudioAttributes.CONTENT_TYPE_MUSIC)
            val mp = MediaPlayer().apply {
                setWakeMode(appContext, PowerManager.PARTIAL_WAKE_LOCK)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(usage)
                        .build()
                )
                setDataSource(source)
                setOnPreparedListener { player ->
                    player.start()
                    if (format == AdhanFormat.TWO_TAKBIRS) {
                        scheduleTwoTakbirsFadeOut(player)
                    }
                }
                setOnCompletionListener { player ->
                    twoTakbirJob?.cancel()
                    twoTakbirJob = null
                    _isPlaying.value = false
                    abandonAudioFocus()
                    player.release()
                    if (mediaPlayer === player) mediaPlayer = null
                }
                setOnErrorListener { player, what, extra ->
                    Log.w(TAG, "Adhan MediaPlayer error ($what/$extra) on source #$index: $source")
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
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start Adhan source #$index ($source): ${e.message}")
            playAdhanFromSources(sources, index + 1, format, isAlarm, ttsFallback)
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

    fun playAyahRecitation(surah: Int, ayah: Int, fallbackArabicText: String) {
        stopAll()
        val s3 = surah.toString().padStart(3, '0')
        val a3 = ayah.toString().padStart(3, '0')
        val url = "https://verses.everyayah.com/data/Alafasy_128kbps/$s3$a3.mp3"

        try {
            _isPlaying.value = true
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(url)
                setOnPreparedListener { it.start() }
                setOnCompletionListener {
                    _isPlaying.value = false
                    it.release()
                    if (mediaPlayer === it) mediaPlayer = null
                }
                setOnErrorListener { player, _, _ ->
                    player.release()
                    if (mediaPlayer === player) mediaPlayer = null
                    speakArabic(fallbackArabicText, pitch = 1.0f, rate = 0.85f)
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        } catch (e: Exception) {
            Log.w(TAG, "Streaming ayah fallback to TTS: ${e.message}")
            speakArabic(fallbackArabicText, pitch = 1.0f, rate = 0.85f)
        }
    }

    fun speakArabic(
        text: String,
        pitch: Float = 0.94f,
        rate: Float = 0.88f,
        isAlarm: Boolean = false
    ) {
        if (!ttsReady) {
            pendingSpeech = PendingSpeech(text, pitch, rate, isAlarm)
            _isPlaying.value = true
            return
        }
        val engine = tts ?: run {
            _isPlaying.value = false
            return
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
            pitch.coerceAtMost(0.96f)
        } else {
            // Shift pitch down into a natural male vocal register if no dedicated male voice pack is installed
            pitch.coerceAtMost(0.72f)
        }
        engine.setPitch(effectivePitch)
        engine.setSpeechRate(rate)
        val params = Bundle()
        _isPlaying.value = true
        val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "utt_${System.currentTimeMillis()}")
        if (res != TextToSpeech.SUCCESS) {
            _isPlaying.value = false
            abandonAudioFocus()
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
        chimeJob?.cancel()
        chimeJob = null
        twoTakbirJob?.cancel()
        twoTakbirJob = null
        pendingSpeech = null
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Exception) {
        }
        mediaPlayer = null
        tts?.stop()
        abandonAudioFocus()
        _isPlaying.value = false
    }

    fun release() {
        stopAll()
        tts?.shutdown()
    }

    private suspend fun playHarmonicTone(
        freqHz: Double,
        durationMs: Int,
        usage: Int = AudioAttributes.USAGE_NOTIFICATION
    ) {
        val sampleRate = 22050
        val count = (sampleRate * durationMs / 1000)
        val samples = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = exp(-3.5 * t)
            val wave = 0.65 * sin(2.0 * PI * freqHz * t) + 0.25 * sin(2.0 * PI * freqHz * 2.0 * t)
            samples[i] = (wave * env * Short.MAX_VALUE * 0.45).toInt().toShort()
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
