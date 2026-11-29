package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.StudioAspectRatio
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
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "ScholarAiRepo"
private const val APP_CHECK_TIMEOUT_MS = 12_000L
private const val PRIMARY_STREAM_FIRST_CHUNK_TIMEOUT_MS = 16_000L
private const val LITE_STREAM_FIRST_CHUNK_TIMEOUT_MS = 15_000L
private const val LITE_UNARY_FALLBACK_TIMEOUT_MS = 20_000L

class ScholarAiRepository {

    private val scholarSystemInstruction = content {
        text(
            "أنت (المُفسّر الذكي)، عالم ومُرشد إسلامي رصين وموثوق متخصص في علوم القرآن الكريم والتفسير والتدبر. " +
                "أجب بلغة عربية فصيحة واضحة وميسرة مع الاستشهاد الدقيق بالآيات القرآنية وأقوال المفسرين المعتبرين " +
                "مثل التفسير الميسر والوسيط للشيخ محمد سيد طنطاوي وابن كثير والطبري. " +
                "إذا سُئلت بالإنجليزية فأجب بإنجليزية واضحة رصينة مع ذكر النص القرآني العربي."
        )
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

    fun streamScholarResponse(
        userPrompt: String,
        ayahContext: String? = null
    ): Flow<String> = channelFlow {
        val fullPrompt = if (!ayahContext.isNullOrBlank()) {
            "سياق الآية الكريمة:\n$ayahContext\n\nسؤال المستخدم:\n$userPrompt"
        } else {
            userPrompt
        }

        // Phase 1: Ensure App Check token within bounded timeout so stalls never hide behind generic timeout
        val preCheckFailure = ensureFreshAppCheckToken(forceRefresh = false)
        if (preCheckFailure != null) {
            throw preCheckFailure
        }

        // Phase 2: Stream from gemini-3.8-flash, falling back to ultra-fast gemini-3.5-flash-lite if stalled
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

    private suspend fun collectWithFastModelFallback(
        prompt: String,
        onChunk: suspend (String) -> Unit
    ) {
        if (tryStreamBeforeFirstChunk(primaryModel, prompt, PRIMARY_STREAM_FIRST_CHUNK_TIMEOUT_MS, onChunk)) {
            return
        }

        Log.w(TAG, "gemini-3.8-flash stream stalled (${PRIMARY_STREAM_FIRST_CHUNK_TIMEOUT_MS}ms); falling back to gemini-3.5-flash-lite stream")
        if (tryStreamBeforeFirstChunk(fastFallbackModel, prompt, LITE_STREAM_FIRST_CHUNK_TIMEOUT_MS, onChunk)) {
            return
        }

        Log.w(TAG, "gemini-3.5-flash-lite stream stalled (${LITE_STREAM_FIRST_CHUNK_TIMEOUT_MS}ms); falling back to unary generateContent")
        val unary = try {
            withTimeout(LITE_UNARY_FALLBACK_TIMEOUT_MS) {
                fastFallbackModel.generateContent(prompt)
            }
        } catch (e: TimeoutCancellationException) {
            throw IllegalStateException(
                "انتهت مهلة رد خادم Gemini (App Check: $activeAppCheckProviderLabel). تأكد من اتصال الإنترنت وحاول مجدداً.",
                e
            )
        }
        val text = unary.text.orEmpty()
        if (text.isNotEmpty()) {
            onChunk(text)
        }
    }

    suspend fun generateStudioArt(
        modelId: String,
        promptText: String,
        ratio: StudioAspectRatio
    ): Bitmap? {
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
                "فشل التحقق عبر App Check ($activeAppCheckProviderLabel): ${e.localizedMessage ?: e.javaClass.simpleName}",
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
