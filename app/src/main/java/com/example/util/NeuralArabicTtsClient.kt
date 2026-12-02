package com.example.util

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "NeuralArabicTts"

/**
 * Synthesizes natural male Arabic speech (ar-SA-HamedNeural) via Microsoft Edge ReadAloud
 * neural TTS WebSocket using OkHttp, caching MP3 files locally in app cacheDir for instant
 * offline replay and zero-robotic pronunciation.
 */
class NeuralArabicTtsClient(context: Context) {

    private val ttsCacheDir = File(context.applicationContext.cacheDir, "neural_tts").apply { mkdirs() }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var clockSkewSeconds: Long = 0L

    fun getCachedDiacritizedText(rawCleanedText: String): String? {
        val clean = rawCleanedText.trim()
        if (clean.isEmpty()) return null
        val file = File(ttsCacheDir, "diac_v2_${cacheKey(clean, "diac", "v2")}.txt")
        if (!file.exists() || file.length() == 0L) return null
        return try {
            file.readText(Charsets.UTF_8).takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    fun saveDiacritizedText(rawCleanedText: String, diacritizedText: String) {
        val clean = rawCleanedText.trim()
        val enhanced = diacritizedText.trim()
        if (clean.isEmpty() || enhanced.isEmpty()) return
        try {
            val file = File(ttsCacheDir, "diac_v2_${cacheKey(clean, "diac", "v2")}.txt")
            file.writeText(enhanced, Charsets.UTF_8)
        } catch (_: Exception) {
        }
    }

    fun getCachedAudioFile(
        text: String,
        voice: String = DEFAULT_ARABIC_MALE_VOICE,
        rate: String = DEFAULT_SPEECH_RATE
    ): File? {
        val cacheFile = File(ttsCacheDir, "${cacheKey(text, voice, rate)}.mp3")
        return if (cacheFile.exists() && cacheFile.length() > 512L) cacheFile else null
    }

    suspend fun synthesizeToCacheFile(
        text: String,
        voice: String = DEFAULT_ARABIC_MALE_VOICE,
        rate: String = DEFAULT_SPEECH_RATE,
        languageTag: String = "ar-SA",
        timeoutMs: Long = 15_000L
    ): File? = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty()) return@withContext null

        val target = File(ttsCacheDir, "${cacheKey(clean, voice, rate)}.mp3")
        if (target.exists() && target.length() > 512L) {
            return@withContext target
        }

        val audioBytes = withTimeoutOrNull(timeoutMs) {
            var bytes = requestSynthesisOnce(clean, voice, rate, languageTag)
            if (bytes == null) {
                // Retry once in case clock skew was just adjusted from server Date header
                bytes = requestSynthesisOnce(clean, voice, rate, languageTag)
            }
            bytes
        } ?: return@withContext null

        if (audioBytes.size <= 512) return@withContext null

        val tmp = File(ttsCacheDir, "${target.name}.tmp")
        tmp.writeBytes(audioBytes)
        if (target.exists()) target.delete()
        if (tmp.renameTo(target)) target else tmp
    }

    private suspend fun requestSynthesisOnce(
        text: String,
        voice: String,
        rate: String,
        languageTag: String
    ): ByteArray? {
        val deferred = CompletableDeferred<ByteArray?>()
        val connId = uuidNoDashes()
        val secMsGec = generateSecMsGecV2(clockSkewSeconds = clockSkewSeconds)
        val url = "wss://$BASE_URL/edge/v1?TrustedClientToken=$TRUSTED_CLIENT_TOKEN" +
            "&ConnectionId=$connId" +
            "&Sec-MS-GEC=$secMsGec" +
            "&Sec-MS-GEC-Version=$SEC_MS_GEC_VERSION"

        val request = Request.Builder()
            .url(url)
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Cookie", "muid=${randomMuidHex()};")
            .build()

        val audioStream = ByteArrayOutputStream()
        var wsRef: WebSocket? = null

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                try {
                    val dateStr = edgeDateString()
                    val configFrame = buildString {
                        append("X-Timestamp:$dateStr\r\n")
                        append("Content-Type:application/json; charset=utf-8\r\n")
                        append("Path:speech.config\r\n\r\n")
                        append("{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{")
                        append("\"sentenceBoundaryEnabled\":\"true\",\"wordBoundaryEnabled\":\"false\"")
                        append("},\"outputFormat\":\"audio-24khz-48kbitrate-mono-mp3\"}}}}\r\n")
                    }
                    webSocket.send(configFrame)

                    val ssml = "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='$languageTag'>" +
                        "<voice name='$voice'>" +
                        "<prosody pitch='+0Hz' rate='$rate' volume='+0%'>" +
                        escapeXml(text) +
                        "</prosody>" +
                        "</voice>" +
                        "</speak>"
                    val ssmlFrame = buildString {
                        append("X-RequestId:${uuidNoDashes()}\r\n")
                        append("Content-Type:application/ssml+xml\r\n")
                        append("X-Timestamp:$dateStr\r\n")
                        append("Path:ssml\r\n\r\n")
                        append(ssml)
                    }
                    webSocket.send(ssmlFrame)
                } catch (e: Exception) {
                    Log.w(TAG, "Error sending Edge TTS frames: ${e.message}")
                    if (!deferred.isCompleted) deferred.complete(null)
                    webSocket.cancel()
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text.contains("Path:turn.end")) {
                    val out = audioStream.toByteArray()
                    if (!deferred.isCompleted) deferred.complete(if (out.isNotEmpty()) out else null)
                    webSocket.close(1000, "done")
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val arr = bytes.toByteArray()
                if (arr.size < 2) return
                val headerLen = ((arr[0].toInt() and 0xFF) shl 8) or (arr[1].toInt() and 0xFF)
                val payloadStart = 2 + headerLen
                if (payloadStart <= arr.size) {
                    val headerText = String(arr, 2, headerLen, Charsets.US_ASCII)
                    if (headerText.contains("Path:audio")) {
                        audioStream.write(arr, payloadStart, arr.size - payloadStart)
                    }
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                val out = audioStream.toByteArray()
                if (!deferred.isCompleted) deferred.complete(if (out.size > 512) out else null)
                webSocket.close(code, reason)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val serverDate = response?.header("Date")
                if (!serverDate.isNullOrBlank()) {
                    adjustClockSkewFromHeader(serverDate)
                }
                Log.w(TAG, "Edge TTS WebSocket failure (${response?.code}): ${t.message}")
                if (!deferred.isCompleted) deferred.complete(null)
            }
        }

        wsRef = client.newWebSocket(request, listener)
        return try {
            deferred.await()
        } finally {
            if (!deferred.isCompleted) {
                wsRef.cancel()
            }
        }
    }

    private fun adjustClockSkewFromHeader(rfcDate: String) {
        try {
            val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("GMT")
            }
            val parsed = fmt.parse(rfcDate) ?: return
            val serverSec = parsed.time / 1000L
            val nowSec = System.currentTimeMillis() / 1000L
            clockSkewSeconds = serverSec - nowSec
        } catch (_: Exception) {
        }
    }

    private fun cacheKey(text: String, voice: String, rate: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest("v2|$voice|$rate|$text".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun uuidNoDashes(): String = UUID.randomUUID().toString().replace("-", "")

    private fun randomMuidHex(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02X".format(it) }
    }

    private fun edgeDateString(): String {
        val sdf = SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(System.currentTimeMillis() + clockSkewSeconds * 1000L))
    }

    private fun escapeXml(input: String): String = buildString(input.length + 16) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\n' || ch == '\r' || ch == '\t') append(ch)
            }
        }
    }

    @OptIn(ExperimentalUnsignedTypes::class)
    companion object {
        const val DEFAULT_ARABIC_MALE_VOICE = "ar-SA-HamedNeural"
        const val DEFAULT_SPEECH_RATE = "-6%"
        const val DEFAULT_ENGLISH_MALE_VOICE = "en-US-AndrewNeural"
        const val DEFAULT_ENGLISH_SPEECH_RATE = "-4%"

        fun generateSecMsGecV2(
            unixTimestampSeconds: Long? = null,
            clockSkewSeconds: Long = 0L
        ): String {
            val nowSec = unixTimestampSeconds ?: ((System.currentTimeMillis() / 1000L) + clockSkewSeconds)
            var ticksSec = nowSec + WIN_EPOCH
            ticksSec -= (ticksSec % 300L)
            val ticks = ticksSec * 10_000_000L
            val data = "${ticks}${TRUSTED_CLIENT_TOKEN}".toByteArray(Charsets.US_ASCII)
            val digest = customSha256Digest(data)
            val (csA, csB) = cs64Digest(data, digest)
            val csBuf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(csA.toInt())
                .putInt(csB.toInt())
                .array()
            val csHex = csBuf.joinToString("") { "%02X".format(it) }
            val shaHex = digest.joinToString("") { "%02X".format(it) }
            return "$csHex-$shaHex"
        }

        private const val BASE_URL = "speech.platform.bing.com/consumer/speech/synthesize/readaloud"
        private const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
        private const val CHROMIUM_FULL_VERSION = "143.0.3650.75"
        private const val CHROMIUM_MAJOR_VERSION = "143"
        private const val SEC_MS_GEC_VERSION = "2-$CHROMIUM_FULL_VERSION"
        private const val WIN_EPOCH = 11_644_473_600L
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/$CHROMIUM_MAJOR_VERSION.0.0.0 Safari/537.36 " +
                "Edg/$CHROMIUM_MAJOR_VERSION.0.0.0"

        private val SHA256_INITIAL = uintArrayOf(
            0x6A09E667u, 0xBB67AE85u, 0x3C6EF372u, 0xA54FF53Au,
            0x510E527Fu, 0x9B05688Cu, 0x1F83D9ABu, 0x5BE0CD19u
        )

        private val SHA256_STATE = uintArrayOf(
            0xFD9FBEA2u, 0x91243CE7u, 0xBE499094u, 0xCD2E1E0Au,
            0x6C006F49u, 0x04BD35ABu, 0xFEB0A7E4u, 0x03EFFBD2u
        )

        private val SHA256_SCHEDULE = uintArrayOf(
            0xEB24BF9Eu, 0x1558691Fu, 0xA0C09EE2u, 0x0CFA32BAu,
            0xA622EE8Cu, 0xD1DD9491u, 0xC0DD25A0u, 0xF9E70AB6u,
            0xF0C31573u, 0x7058CE4Eu, 0x7188E606u, 0x00E5AB33u,
            0xD258B060u, 0x72766564u
        )

        private val SHA256_ROUND_CONSTANTS = uintArrayOf(
            0x428A2F98u, 0x71374491u, 0xB5C0FBCFu, 0xE9B5DBA5u, 0x3956C25Bu, 0x59F111F1u, 0x923F82A4u, 0xAB1C5ED5u,
            0xD807AA98u, 0x12835B01u, 0x243185BEu, 0x550C7DC3u, 0x72BE5D74u, 0x80DEB1FEu, 0x9BDC06A7u, 0xC19BF174u,
            0xE49B69C1u, 0xEFBE4786u, 0x0FC19DC6u, 0x240CA1CCu, 0x2DE92C6Fu, 0x4A7484AAu, 0x5CB0A9DCu, 0x76F988DAu,
            0x983E5152u, 0xA831C66Du, 0xB00327C8u, 0xBF597FC7u, 0xC6E00BF3u, 0xD5A79147u, 0x06CA6351u, 0x14292967u,
            0x27B70A85u, 0x2E1B2138u, 0x4D2C6DFCu, 0x53380D13u, 0x650A7354u, 0x766A0ABBu, 0x81C2C92Eu, 0x92722C85u,
            0xA2BFE8A1u, 0xA81A664Bu, 0xC24B8B70u, 0xC76C51A3u, 0xD192E819u, 0xD6990624u, 0xF40E3585u, 0x106AA070u,
            0x19A4C116u, 0x1E376C08u, 0x2748774Cu, 0x34B0BCB5u, 0x391C0CB3u, 0x4ED8AA4Au, 0x5B9CCA4Fu, 0x682E6FF3u,
            0x748F82EEu, 0x78A5636Fu, 0x84C87814u, 0x8CC70208u, 0x90BEFFFAu, 0xA4506CEBu, 0xBEF9A3F7u, 0xC67178F2u
        )

        private const val SHA256_ADJUSTMENT = 0xC9DC06A7u
        private val SHA256_BLOCK_CONSTANTS = UIntArray(64) { idx ->
            if (idx == 14) SHA256_ADJUSTMENT else SHA256_ROUND_CONSTANTS[idx]
        }

        private const val SHA256_SIGMA0_ADJUSTMENT = 0x059C0B80u
        private const val SHA256_SIGMA1_ADJUSTMENT = 0x000B92C0u

        private val CS64_COEFFICIENTS = arrayOf(
            0xE82E91B1u to 0xB32700D0u,
            0x44DE24C6u to 0x88DFF51Du,
            0x3BEB65BCu to 0x29514038u,
            0xC89C5933u to 0xB328CBDFu,
            0x8D1EC211u to 0xD405B4D5u,
            0x314EF5D5u to 0x26E55F3Cu,
            0xE92491B1u to 0x607801C6u,
            0xF0A5B9D5u to 0x82B2C1FBu,
            0x06064CF3u to 0xFA51A3DAu,
            0xDA79FA60u to 0x207CC464u,
            0xBED20560u to 0x3C3C74F3u,
            0x89F9C9F8u to 0xD2D14B61u,
            0x35FA38C6u to 0xBB04A2C1u,
            0xCB49E3C6u to 0xC5626167u
        )

        private const val CS64_FACTOR = 0x82893933u
        private const val CS64_ADJUSTMENT0 = 0xF2F90B1Au
        private const val CS64_ADJUSTMENT1 = 0x0B1A0000u

        private fun rotr32(v: UInt, n: Int): UInt = (v shr n) or (v shl (32 - n))
        private fun rol16(v: UInt): UInt = (v shl 16) or (v shr 16)

        private fun sigma0(v: UInt): UInt = rotr32(v, 7) xor rotr32(v, 18) xor (v shr 3)
        private fun sigma1(v: UInt): UInt = rotr32(v, 17) xor rotr32(v, 19) xor (v shr 10)
        private fun bigSigma0(v: UInt): UInt = rotr32(v, 2) xor rotr32(v, 13) xor rotr32(v, 22)
        private fun bigSigma1(v: UInt): UInt = rotr32(v, 6) xor rotr32(v, 11) xor rotr32(v, 25)

        private fun expandSha256Schedule(words: UIntArray, firstWord: Int = 16) {
            for (i in firstWord until 64) {
                words[i] = sigma1(words[i - 2]) + words[i - 7] + sigma0(words[i - 15]) + words[i - 16]
            }
        }

        private fun sha256Rounds(state: UIntArray, words: UIntArray, firstRound: Int = 0): UIntArray {
            var a = state[0]
            var b = state[1]
            var c = state[2]
            var d = state[3]
            var e = state[4]
            var f = state[5]
            var g = state[6]
            var h = state[7]
            val constants = if (firstRound == 14) SHA256_BLOCK_CONSTANTS else SHA256_ROUND_CONSTANTS
            for (i in firstRound until 64) {
                val t1 = h + bigSigma1(e) + (g xor (e and (f xor g))) + constants[i] + words[i]
                val t2 = bigSigma0(a) + ((a and b) or (c and (a or b)))
                h = g
                g = f
                f = e
                e = d + t1
                d = c
                c = b
                b = a
                a = t1 + t2
            }
            return uintArrayOf(a, b, c, d, e, f, g, h)
        }

        private fun sha256Init(dataFirst7: ByteArray): UIntArray {
            val words = UIntArray(64)
            words[14] = ((dataFirst7[0].toUInt() and 0xFFu) shl 16) or
                ((dataFirst7[1].toUInt() and 0xFFu) shl 8) or
                (dataFirst7[2].toUInt() and 0xFFu)
            words[15] = ((dataFirst7[3].toUInt() and 0xFFu) shl 24) or
                ((dataFirst7[4].toUInt() and 0xFFu) shl 16) or
                ((dataFirst7[5].toUInt() and 0xFFu) shl 8) or
                (dataFirst7[6].toUInt() and 0xFFu)

            for (i in 16 until 30) {
                var v = SHA256_SCHEDULE[i - 16]
                if (i - 2 >= 14) {
                    v += if (i == 16) (sigma1(words[i - 2]) xor SHA256_SIGMA1_ADJUSTMENT) else sigma1(words[i - 2])
                }
                if (i - 7 >= 14) {
                    v += words[i - 7]
                }
                if (i - 15 >= 14) {
                    v += if (i == 29) (sigma0(words[i - 15]) xor SHA256_SIGMA0_ADJUSTMENT) else sigma0(words[i - 15])
                }
                words[i] = v
            }
            words[30] = sigma1(words[28]) + words[23] + sigma0(words[15]) + words[14] +
                SHA256_ADJUSTMENT - SHA256_ROUND_CONSTANTS[14]
            expandSha256Schedule(words, 31)
            val working = sha256Rounds(SHA256_STATE, words, 14)
            return UIntArray(8) { idx -> SHA256_INITIAL[idx] + working[idx] }
        }

        private fun customSha256Digest(data: ByteArray): ByteArray {
            require(data.size >= 7) { "Token data too short" }
            val totalLen = 57 + data.size
            val zeroPadLen = (55 - totalLen).mod(64)
            val tailSize = (data.size - 7) + 1 + zeroPadLen + 8
            val padded = ByteArray(tailSize)
            System.arraycopy(data, 7, padded, 0, data.size - 7)
            padded[data.size - 7] = 0x80.toByte()
            val bitLen = totalLen.toLong() * 8L
            ByteBuffer.wrap(padded, tailSize - 8, 8).order(ByteOrder.BIG_ENDIAN).putLong(bitLen)

            var state = sha256Init(data.copyOfRange(0, 7))
            val words = UIntArray(64)
            var offset = 0
            while (offset < padded.size) {
                val bb = ByteBuffer.wrap(padded, offset, 64).order(ByteOrder.BIG_ENDIAN)
                for (i in 0 until 16) {
                    words[i] = bb.getInt().toUInt()
                }
                expandSha256Schedule(words, 16)
                val working = sha256Rounds(state, words, 0)
                state = UIntArray(8) { idx -> state[idx] + working[idx] }
                offset += 64
            }
            val out = ByteBuffer.allocate(32).order(ByteOrder.BIG_ENDIAN)
            for (w in state) out.putInt(w.toInt())
            return out.array()
        }

        private fun wordsLe4Even(data: ByteArray): List<UInt> {
            val padRem = (-data.size).mod(4)
            val padded = ByteArray(data.size + padRem)
            System.arraycopy(data, 0, padded, 0, data.size)
            val words = mutableListOf<UInt>()
            val bb = ByteBuffer.wrap(padded).order(ByteOrder.LITTLE_ENDIAN)
            while (bb.hasRemaining()) {
                words.add(bb.getInt().toUInt())
            }
            if (words.size % 2 != 0) words.add(0u)
            return words
        }

        private fun cs64Digest(data: ByteArray, digest: ByteArray): Pair<UInt, UInt> {
            val bb = ByteBuffer.wrap(digest).order(ByteOrder.LITTLE_ENDIAN)
            val keyA = bb.getInt().toUInt() or 1u
            val keyB = bb.getInt().toUInt() or 1u
            val factor0 = keyA * CS64_FACTOR
            val factor1 = keyB * CS64_FACTOR

            val terms = mutableListOf<UInt>()
            val offsets = mutableListOf<UInt>()
            for ((idx, pair) in CS64_COEFFICIENTS.withIndex()) {
                terms.add(pair.first * if (idx % 2 == 0) factor0 else factor1)
                offsets.add(pair.second)
            }

            val prefixed = ByteArray(1 + data.size)
            System.arraycopy(data, 0, prefixed, 1, data.size)
            val dataWords = wordsLe4Even(prefixed)
            for ((idx, word) in dataWords.withIndex()) {
                var term = word * if (idx % 2 == 0) keyA else keyB
                var off = rol16(word) * if (idx % 2 == 0) 0xEF0569FBu else 0xC31713DBu
                if (idx == 0) {
                    term += CS64_ADJUSTMENT0 * factor0
                    off += CS64_ADJUSTMENT1
                }
                terms.add(term)
                offsets.add(off)
            }

            var swapAcc = 0u
            var swapLast = 0u
            var state = 0u
            var acc = 0u
            var idx = 0
            while (idx < terms.size) {
                val x = terms[idx]
                val y = terms[idx + 1]

                var t = rol16(offsets[idx] + x)
                var q = t * 0x76F50F34u
                swapAcc += rol16(q) * 0xC3EFEA97u + q

                t = rol16(offsets[idx + 1] + y)
                q = t * 0x1881CE3Cu
                swapLast = rol16(q) * 0x35BD1EC9u + q
                swapAcc += swapLast

                state = state * keyA + x
                state = rol16(state) * 0xCF98B111u
                state = rol16(state) * 0x87085B9Fu
                state = rol16(state) * 0x12CEB96Du
                state = rol16(state) * 0x257E1D83u
                acc += state

                t = state * keyB + y
                t = rol16(t) * 0xA27416F5u
                t = rol16(t) * 0xD38396FFu
                state = rol16(rol16(t) * 0x7C932B89u) * 0xBFA49F69u
                acc += state

                idx += 2
            }
            return (swapLast xor state) to (swapAcc xor acc)
        }
    }
}
