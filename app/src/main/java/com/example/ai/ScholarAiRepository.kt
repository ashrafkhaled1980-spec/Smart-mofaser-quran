package com.example.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.data.model.StudioAspectRatio
import com.example.util.ArabicSpeechTextHelper
import com.example.util.activeAppCheckProviderLabel
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "ScholarAiRepo"
private const val APP_CHECK_TIMEOUT_MS = 12_000L
private const val PRIMARY_STREAM_FIRST_CHUNK_TIMEOUT_MS = 16_000L
private const val LITE_STREAM_FIRST_CHUNK_TIMEOUT_MS = 15_000L
private const val LITE_UNARY_FALLBACK_TIMEOUT_MS = 20_000L
private const val GEMINI_REST_BASE = "https://generativelanguage.googleapis.com/v1beta"
private const val SCHOLAR_SYSTEM_PROMPT =
    "أنت (المُفسّر الذكي)، عالم ومُرشد إسلامي رصين وموثوق متخصص في علوم القرآن الكريم والتفسير والتدبر. " +
        "أجب بلغة عربية فصيحة واضحة وميسرة مع الاستشهاد الدقيق بالآيات القرآنية وأقوال المفسرين المعتبرين " +
        "مثل التفسير الميسر والوسيط للشيخ محمد سيد طنطاوي وابن كثير والطبري. " +
        "احرص عند كتابة لفظ الجلالة (اللَّهُ، اللَّهَ، اللَّهِ) وما يسبقه من أفعال وحروف على ضبطها ضبطاً نحوياً سليماً ما أمكن. " +
        "إذا سُئلت بالإنجليزية فأجب بإنجليزية واضحة رصينة مع ذكر النص القرآني العربي."

sealed interface ApiKeyValidationResult {
    data object Valid : ApiKeyValidationResult
    data object SavedOffline : ApiKeyValidationResult
    data class Invalid(val message: String) : ApiKeyValidationResult
}

class ScholarAiRepository {

    private val restClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(65, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val scholarSystemInstruction = content {
        text(SCHOLAR_SYSTEM_PROMPT)
    }

    private val primaryModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = scholarSystemInstruction
        )
    }

    private val fastFallbackModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-3.5-flash-lite",
            systemInstruction = scholarSystemInstruction
        )
    }

    private val diacritizeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-3.5-flash-lite"
        )
    }

    private val diacritizedSpeechCache = ConcurrentHashMap<String, String>()

    suspend fun diacritizeForSpeech(cleanedArabic: String, customApiKey: String = ""): String? {
        val clean = cleanedArabic.trim()
        if (clean.isEmpty()) return clean
        if (!ArabicSpeechTextHelper.needsSpeechDiacritization(clean)) return clean
        diacritizedSpeechCache[clean]?.let { return it }

        val key = customApiKey.trim()
        if (key.isEmpty()) {
            val tokenResult = try {
                withTimeoutOrNull(2_500L) {
                    awaitTask(FirebaseAppCheck.getInstance().getAppCheckToken(false))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (tokenResult == null || tokenResult.token.isBlank()) {
                return null
            }
        }

        // Split long Tafsir / Scholar responses into bounded chunks so Gemini Flash Lite completes reliably
        val chunks = splitIntoSpeechChunks(clean, maxChunkChars = 650)
        val processedChunks = coroutineScope {
            chunks.map { chunk ->
                async {
                    if (!ArabicSpeechTextHelper.needsSpeechDiacritization(chunk)) {
                        chunk
                    } else {
                        diacritizedSpeechCache[chunk]
                            ?: diacritizeSingleChunk(chunk, key)?.also {
                                diacritizedSpeechCache[chunk] = it
                            }
                    }
                }
            }.awaitAll()
        }

        if (processedChunks.all { it == null }) {
            return null
        }

        val combined = chunks.indices.joinToString("\n") { idx ->
            processedChunks[idx] ?: chunks[idx]
        }.trim()

        if (combined.isNotBlank() && combined.length in (clean.length / 2)..(clean.length * 3)) {
            diacritizedSpeechCache[clean] = combined
            return combined
        }
        return null
    }

    private suspend fun diacritizeSingleChunk(chunk: String, customApiKey: String): String? {
        val prompt = "اضبط النص العربي التالي بالشكل الكامل الدقيق (الحركات والتنوين والشدة والإعراب النحوي الصحيح) " +
            "لتلاوته صوتياً بلغة عربية فصيحة سليمة. التزم بضبط لفظ الجلالة (اللَّهُ، اللَّهَ، اللَّهِ، اللَّهُمَّ) " +
            "بالشدة والفتحة على اللام، مع ضبط آخر كل كلمة تسبقه بالفتحة أو الضمة أو الكسرة ضبطاً نحوياً دقيقاً " +
            "لتصحيح التفخيم والترقيق عند النطق. حافظ على الآيات القرآنية كما هي وأعد النص المشكول فقط دون شرح:\n$chunk"

        val resultText = try {
            if (customApiKey.isNotEmpty()) {
                withTimeoutOrNull(6_500L) {
                    generateGeminiRestUnaryWithInstruction(
                        apiKey = customApiKey,
                        modelId = "gemini-3.5-flash-lite",
                        prompt = prompt
                    )
                }
            } else {
                withTimeoutOrNull(6_500L) {
                    diacritizeModel.generateContent(prompt).text
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Optional speech diacritization chunk skipped: ${e.message}")
            null
        }?.trim()

        return if (!resultText.isNullOrBlank() &&
            resultText.length in (chunk.length / 2)..(chunk.length * 3)
        ) {
            resultText
        } else {
            null
        }
    }

    private fun splitIntoSpeechChunks(text: String, maxChunkChars: Int): List<String> {
        if (text.length <= maxChunkChars) return listOf(text)
        val paragraphs = text.split(Regex("\n+")).map { it.trim() }.filter { it.isNotEmpty() }
        val result = mutableListOf<String>()
        val current = StringBuilder()

        fun flush() {
            if (current.isNotEmpty()) {
                result.add(current.toString().trim())
                current.setLength(0)
            }
        }

        for (para in paragraphs) {
            if (para.length > maxChunkChars) {
                flush()
                val sentences = para.split(Regex("(?<=[.؟!،])\\s+"))
                for (sent in sentences) {
                    if (current.length + sent.length + 1 > maxChunkChars && current.isNotEmpty()) {
                        flush()
                    }
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(sent)
                }
                flush()
            } else {
                if (current.length + para.length + 1 > maxChunkChars && current.isNotEmpty()) {
                    flush()
                }
                if (current.isNotEmpty()) current.append('\n')
                current.append(para)
            }
        }
        flush()
        return result.ifEmpty { listOf(text) }
    }

    private val englishTafsirCache = ConcurrentHashMap<String, String>()

    suspend fun generateEnglishTafsir(
        surahNumber: Int,
        surahNameEn: String,
        ayahNumber: Int,
        englishTranslation: String,
        arabicTafsirReference: String,
        tafsirStyleLabel: String,
        customApiKey: String = ""
    ): String? {
        val cacheKey = "$surahNumber:$ayahNumber:$tafsirStyleLabel"
        englishTafsirCache[cacheKey]?.let { return it }

        val cleanRef = arabicTafsirReference.trim()
        val prompt = buildString {
            append("Translate and explain the following authentic Quranic Tafsir ($tafsirStyleLabel) ")
            append("for Surah $surahNameEn ($surahNumber:$ayahNumber) into clear, dignified, fluent English ")
            append("in 2 to 4 natural sentences suitable for reading and spoken audio narration. ")
            append("Do not use markdown, asterisks, bullet points, or brackets—return plain prose only.\n")
            if (englishTranslation.isNotBlank()) {
                append("Verse meaning: $englishTranslation\n")
            }
            if (cleanRef.isNotBlank()) {
                append("Arabic Tafsir ($tafsirStyleLabel): $cleanRef")
            }
        }

        val key = customApiKey.trim()
        val generated = try {
            if (key.isNotEmpty()) {
                withTimeoutOrNull(8_000L) {
                    generateGeminiRestUnaryWithInstruction(
                        apiKey = key,
                        modelId = "gemini-3.5-flash-lite",
                        prompt = prompt
                    )
                }
            } else {
                val tokenResult = withTimeoutOrNull(2_000L) {
                    awaitTask(FirebaseAppCheck.getInstance().getAppCheckToken(false))
                }
                if (tokenResult == null || tokenResult.token.isBlank()) {
                    null
                } else {
                    withTimeoutOrNull(8_000L) {
                        diacritizeModel.generateContent(prompt).text
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "English Tafsir generation failed: ${e.message}")
            null
        }?.trim()

        if (!generated.isNullOrBlank()) {
            englishTafsirCache[cacheKey] = generated
            return generated
        }
        return null
    }

    private suspend fun generateGeminiRestUnaryWithInstruction(
        apiKey: String,
        modelId: String,
        prompt: String
    ): String = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            )
        }
        val req = Request.Builder()
            .url("$GEMINI_REST_BASE/models/$modelId:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        restClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw mapRestHttpException(resp.code, bodyStr)
            }
            extractTextFromGeminiJson(bodyStr)
        }
    }

    suspend fun validateCustomApiKey(apiKey: String): ApiKeyValidationResult {
        val clean = apiKey.trim()
        if (clean.length < 20 || clean.contains(" ")) {
            return ApiKeyValidationResult.Invalid(
                "صيغة مفتاح API غير صحيحة. تأكد من لصق المفتاح كاملاً بدون مسافات."
            )
        }
        return withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url("$GEMINI_REST_BASE/models?pageSize=1")
                    .header("x-goog-api-key", clean)
                    .get()
                    .build()
                restClient.newCall(req).execute().use { resp ->
                    when {
                        resp.isSuccessful -> ApiKeyValidationResult.Valid
                        resp.code in 400..403 -> ApiKeyValidationResult.Invalid(
                            "مفتاح Gemini API غير صالح أو مرفوض (${resp.code}). تأكد منه في Google AI Studio."
                        )
                        else -> ApiKeyValidationResult.SavedOffline
                    }
                }
            } catch (_: IOException) {
                ApiKeyValidationResult.SavedOffline
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Custom key validation error", e)
                ApiKeyValidationResult.SavedOffline
            }
        }
    }

    fun streamScholarResponse(
        userPrompt: String,
        ayahContext: String? = null,
        customApiKey: String = ""
    ): Flow<String> = channelFlow {
        val fullPrompt = if (!ayahContext.isNullOrBlank()) {
            "سياق الآية الكريمة:\n$ayahContext\n\nسؤال المستخدم:\n$userPrompt"
        } else {
            userPrompt
        }

        val cleanKey = customApiKey.trim()
        if (cleanKey.isNotEmpty()) {
            streamWithCustomApiKey(cleanKey, fullPrompt) { chunk -> send(chunk) }
            return@channelFlow
        }

        // Phase 1: Ensure App Check token within bounded timeout so stalls never hide behind generic timeout
        val preCheckFailure = ensureFreshAppCheckToken(forceRefresh = false)
        if (preCheckFailure != null) {
            throw preCheckFailure
        }

        // Phase 2: Stream from gemini-3.8-flash, falling back to ultra-fast gemini-3.5-flash-lite if stalled or high demand
        try {
            collectWithFastModelFallback(fullPrompt) { text -> send(text) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isAppCheckError(e)) throw e
            Log.w(TAG, "App Check error during stream, attempting force-refresh retry: ${e.message}")
            val refreshError = ensureFreshAppCheckToken(forceRefresh = true)
            if (refreshError != null) {
                throw refreshError
            }
            try {
                collectWithFastModelFallback(fullPrompt) { text -> send(text) }
            } catch (retryErr: CancellationException) {
                throw retryErr
            } catch (retryErr: Exception) {
                if (isAppCheckError(retryErr)) {
                    throw IllegalStateException(
                        "تعذر التحقق من App Check ($activeAppCheckProviderLabel): ${retryErr.localizedMessage}",
                        retryErr
                    )
                }
                throw retryErr
            }
        }
    }

    private suspend fun streamWithCustomApiKey(
        apiKey: String,
        prompt: String,
        onChunk: suspend (String) -> Unit
    ) {
        val candidateModels = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite", "gemini-4-argon")
        var lastError: Exception? = null

        for (modelId in candidateModels) {
            try {
                val emitted = streamGeminiRestSse(apiKey, modelId, prompt, onChunk)
                if (emitted) return
                val unaryText = generateGeminiRestUnary(apiKey, modelId, prompt)
                if (unaryText.isNotBlank()) {
                    onChunk(unaryText)
                    return
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: CustomKeyInvalidException) {
                throw IllegalStateException(e.message, e)
            } catch (e: Exception) {
                Log.w(TAG, "Custom API key model $modelId failed: ${e.message}")
                lastError = e
            }
        }

        throw lastError ?: IllegalStateException("تعذر الحصول على رد من Gemini API، حاول مجدداً.")
    }

    private suspend fun streamGeminiRestSse(
        apiKey: String,
        modelId: String,
        prompt: String,
        onChunk: suspend (String) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SCHOLAR_SYSTEM_PROMPT)))
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            )
        }
        val req = Request.Builder()
            .url("$GEMINI_REST_BASE/models/$modelId:streamGenerateContent?alt=sse")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        var emittedAny = false
        restClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                throw mapRestHttpException(resp.code, errBody)
            }
            val source = resp.body?.source() ?: return@use
            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (line.startsWith("data:")) {
                    val jsonPart = line.removePrefix("data:").trim()
                    if (jsonPart.isNotEmpty() && jsonPart != "[DONE]") {
                        val text = extractTextFromGeminiJson(jsonPart)
                        if (text.isNotEmpty()) {
                            emittedAny = true
                            onChunk(text)
                        }
                    }
                }
            }
        }
        emittedAny
    }

    private suspend fun generateGeminiRestUnary(
        apiKey: String,
        modelId: String,
        prompt: String
    ): String = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SCHOLAR_SYSTEM_PROMPT)))
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            )
        }
        val req = Request.Builder()
            .url("$GEMINI_REST_BASE/models/$modelId:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        restClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw mapRestHttpException(resp.code, bodyStr)
            }
            extractTextFromGeminiJson(bodyStr)
        }
    }

    private fun extractTextFromGeminiJson(rawJson: String): String {
        return try {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until candidates.length()) {
                val parts = candidates.optJSONObject(i)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts") ?: continue
                for (j in 0 until parts.length()) {
                    val text = parts.optJSONObject(j)?.optString("text").orEmpty()
                    if (text.isNotEmpty()) sb.append(text)
                }
            }
            sb.toString()
        } catch (_: Exception) {
            ""
        }
    }

    private fun mapRestHttpException(code: Int, body: String): Exception {
        val apiMsg = try {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        } catch (_: Exception) {
            ""
        }
        return when (code) {
            400, 401, 403 -> {
                if (apiMsg.contains("API key", ignoreCase = true) ||
                    apiMsg.contains("API_KEY_INVALID", ignoreCase = true) ||
                    code == 401 || code == 403
                ) {
                    CustomKeyInvalidException(
                        "مفتاح Gemini API غير صالح أو غير مفعّل ($code). يرجى التحقق منه من أيقونة المفتاح."
                    )
                } else {
                    IllegalStateException(apiMsg.ifBlank { "خطأ في الطلب ($code)." })
                }
            }
            429 -> IllegalStateException("تم تجاوز الحد المسموح مؤقتاً لمفتاح Gemini API (429)، حاول بعد قليل.")
            503 -> IllegalStateException("خادم Gemini مشغول مؤقتاً (503).")
            else -> IllegalStateException(apiMsg.ifBlank { "خطأ من خادم Gemini ($code)." })
        }
    }

    private class CustomKeyInvalidException(message: String) : IllegalStateException(message)

    private suspend fun tryStreamBeforeFirstChunk(
        targetModel: GenerativeModel,
        prompt: String,
        firstChunkTimeoutMs: Long,
        onChunk: suspend (String) -> Unit
    ): Boolean {
        val receivedAnyChunk = AtomicBoolean(false)
        val timedOutBeforeFirstChunk = AtomicBoolean(false)
        coroutineScope {
            val streamJob = launch {
                targetModel.generateContentStream(prompt).collect { chunk ->
                    val text = chunk.text.orEmpty()
                    if (text.isNotEmpty()) {
                        receivedAnyChunk.set(true)
                        onChunk(text)
                    }
                }
            }
            val watchdog = launch {
                delay(firstChunkTimeoutMs)
                if (!receivedAnyChunk.get() && streamJob.isActive) {
                    timedOutBeforeFirstChunk.set(true)
                    streamJob.cancel()
                }
            }
            streamJob.join()
            watchdog.cancel()
        }
        return !timedOutBeforeFirstChunk.get()
    }

    private fun isTransientDemandOrServerError(e: Throwable): Boolean {
        if (isAppCheckError(e)) return false
        val msg = e.message.orEmpty()
        return msg.contains("high demand", ignoreCase = true) ||
            msg.contains("spikes in demand", ignoreCase = true) ||
            msg.contains("overloaded", ignoreCase = true) ||
            msg.contains("unavailable", ignoreCase = true) ||
            msg.contains("503", ignoreCase = true) ||
            msg.contains("429", ignoreCase = true) ||
            msg.contains("resource exhausted", ignoreCase = true) ||
            msg.contains("try again later", ignoreCase = true)
    }

    private suspend fun collectWithFastModelFallback(
        prompt: String,
        onChunk: suspend (String) -> Unit
    ) {
        val primarySucceeded = try {
            tryStreamBeforeFirstChunk(primaryModel, prompt, PRIMARY_STREAM_FIRST_CHUNK_TIMEOUT_MS, onChunk)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientDemandOrServerError(e)) throw e
            Log.w(TAG, "gemini-3.8-flash unavailable/high-demand (${e.message}); falling back to gemini-3.5-flash-lite")
            false
        }
        if (primarySucceeded) return

        Log.w(TAG, "Trying gemini-3.5-flash-lite stream fallback")
        val liteStreamSucceeded = try {
            tryStreamBeforeFirstChunk(fastFallbackModel, prompt, LITE_STREAM_FIRST_CHUNK_TIMEOUT_MS, onChunk)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientDemandOrServerError(e)) throw e
            Log.w(TAG, "gemini-3.5-flash-lite stream transient error (${e.message}); trying unary")
            false
        }
        if (liteStreamSucceeded) return

        Log.w(TAG, "Trying gemini-3.5-flash-lite unary generateContent fallback")
        val unary = try {
            withTimeout(LITE_UNARY_FALLBACK_TIMEOUT_MS) {
                fastFallbackModel.generateContent(prompt)
            }
        } catch (e: TimeoutCancellationException) {
            throw IllegalStateException(
                "انتهت مهلة رد خادم Gemini (App Check: $activeAppCheckProviderLabel). تأكد من اتصال الإنترنت وحاول مجدداً.",
                e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isTransientDemandOrServerError(e)) {
                throw IllegalStateException(
                    "الخدمة تشهد ضغطاً مؤقتاً حالياً من خادم Gemini، يرجى المحاولة مرة أخرى بعد قليل.",
                    e
                )
            }
            throw e
        }
        val text = unary.text.orEmpty()
        if (text.isNotEmpty()) {
            onChunk(text)
        }
    }

    suspend fun generateStudioArt(
        modelId: String,
        promptText: String,
        ratio: StudioAspectRatio,
        customApiKey: String = ""
    ): Bitmap? {
        val cleanKey = customApiKey.trim()
        if (cleanKey.isNotEmpty()) {
            return generateStudioArtWithCustomApiKey(cleanKey, modelId, promptText, ratio)
        }

        val sdkRatio = when (ratio) {
            StudioAspectRatio.SQUARE -> AspectRatio.SQUARE_1x1
            StudioAspectRatio.PORTRAIT -> AspectRatio.PORTRAIT_3x4
            StudioAspectRatio.CLASSIC -> AspectRatio.LANDSCAPE_4x3
            StudioAspectRatio.LANDSCAPE -> AspectRatio.LANDSCAPE_16x9
            StudioAspectRatio.STORY -> AspectRatio.PORTRAIT_9x16
        }
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(sdkRatio)
                .build()
        }
        val imageModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelId,
            generationConfig = config
        )

        val preCheckFailure = ensureFreshAppCheckToken(forceRefresh = false)
        if (preCheckFailure != null) {
            throw preCheckFailure
        }

        val response = try {
            imageModel.generateContent(promptText)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isAppCheckError(e)) throw e
            val refreshError = ensureFreshAppCheckToken(forceRefresh = true)
            if (refreshError != null) throw refreshError
            imageModel.generateContent(promptText)
        }
        return response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()?.image
    }

    private suspend fun generateStudioArtWithCustomApiKey(
        apiKey: String,
        selectedModelId: String,
        promptText: String,
        ratio: StudioAspectRatio
    ): Bitmap? = withContext(Dispatchers.IO) {
        val candidates = listOf(
            selectedModelId,
            "gemini-nano-banana-2.1",
            "gemini-3.1-flash-lite-image",
            "gemini-3-pro-image"
        ).distinct()

        var lastError: Exception? = null
        for (modelName in candidates) {
            try {
                val payload = JSONObject().apply {
                    put(
                        "contents",
                        JSONArray().put(
                            JSONObject()
                                .put("role", "user")
                                .put("parts", JSONArray().put(JSONObject().put("text", promptText)))
                        )
                    )
                    put(
                        "generationConfig",
                        JSONObject()
                            .put("responseModalities", JSONArray().put("IMAGE"))
                            .put("imageConfig", JSONObject().put("aspectRatio", ratio.id))
                    )
                }
                val req = Request.Builder()
                    .url("$GEMINI_REST_BASE/models/$modelName:generateContent")
                    .header("x-goog-api-key", apiKey)
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                restClient.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        if (resp.code == 404) {
                            lastError = IllegalStateException("النموذج $modelName غير متاح لهذا المفتاح")
                            return@use
                        }
                        throw mapRestHttpException(resp.code, bodyStr)
                    }
                    val bmp = extractBitmapFromGeminiJson(bodyStr)
                    if (bmp != null) return@withContext bmp
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: CustomKeyInvalidException) {
                throw IllegalStateException(e.message, e)
            } catch (e: Exception) {
                Log.w(TAG, "Custom key image model $modelName failed: ${e.message}")
                lastError = e
            }
        }
        lastError?.let { throw it }
        null
    }

    private fun extractBitmapFromGeminiJson(rawJson: String): Bitmap? {
        return try {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates") ?: return null
            for (i in 0 until candidates.length()) {
                val parts = candidates.optJSONObject(i)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts") ?: continue
                for (j in 0 until parts.length()) {
                    val inlineData = parts.optJSONObject(j)?.optJSONObject("inlineData") ?: continue
                    val b64 = inlineData.optString("data")
                    if (b64.isNotBlank()) {
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bmp != null) return bmp
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun isAppCheckError(e: Throwable): Boolean {
        val msg = e.message.orEmpty()
        return msg.contains("App Check", ignoreCase = true) ||
            msg.contains("appcheck", ignoreCase = true) ||
            msg.contains("attestation", ignoreCase = true)
    }

    private suspend fun ensureFreshAppCheckToken(forceRefresh: Boolean): IllegalStateException? {
        return try {
            val result = withTimeout(APP_CHECK_TIMEOUT_MS) {
                awaitTask(FirebaseAppCheck.getInstance().getAppCheckToken(forceRefresh))
            }
            if (result.token.isBlank()) {
                IllegalStateException(
                    "تعذر الحصول على رمز App Check ($activeAppCheckProviderLabel)."
                )
            } else {
                null
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "App Check token fetch timed out ($activeAppCheckProviderLabel)", e)
            IllegalStateException(
                "انتهت مهلة التحقق الأمني App Check ($activeAppCheckProviderLabel) بعد ${APP_CHECK_TIMEOUT_MS / 1000} ثانية. تحقق من اتصال الإنترنت وخدمات Google Play.",
                e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "App Check token fetch failed ($activeAppCheckProviderLabel)", e)
            IllegalStateException(
                "فشل التحقق الأمني App Check. لتجاوز ذلك فوراً وبدون قيود، يرجى الضغط على زر (مفتاح API 🔑) في أعلى الشاشة وإدخال مفتاح Gemini API الشخصي الخاص بك من Google AI Studio.",
                e
            )
        }
    }

    private suspend fun <T> awaitTask(task: Task<T>): T =
        suspendCancellableCoroutine { cont ->
            task.addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }.addOnFailureListener { err ->
                if (cont.isActive) cont.resumeWithException(err)
            }.addOnCanceledListener {
                if (cont.isActive) cont.cancel()
            }
        }
}
