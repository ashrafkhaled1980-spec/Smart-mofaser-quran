package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.StudioAspectRatio
import com.example.util.activeAppCheckProviderLabel
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "ScholarAiRepo"

class ScholarAiRepository {

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content {
                text(
                    "أنت (المُفسّر الذكي)، عالم ومُرشد إسلامي رصين وموثوق متخصص في علوم القرآن الكريم والتفسير والتدبر. " +
                        "أجب بلغة عربية فصيحة واضحة وميسرة مع الاستشهاد الدقيق بالآيات القرآنية وأقوال المفسرين المعتبرين " +
                        "مثل التفسير الميسر والوسيط للشيخ محمد سيد طنطاوي وابن كثير والطبري. " +
                        "إذا سُئلت بالإنجليزية فأجب بإنجليزية واضحة رصينة مع ذكر النص القرآني العربي."
                )
            }
        )
    }

    fun streamScholarResponse(
        userPrompt: String,
        ayahContext: String? = null
    ): Flow<String> = flow {
        val fullPrompt = if (!ayahContext.isNullOrBlank()) {
            "سياق الآية الكريمة:\n$ayahContext\n\nسؤال المستخدم:\n$userPrompt"
        } else {
            userPrompt
        }

        // Ensure an attested App Check token is available before starting the stream
        val preCheckFailure = ensureFreshAppCheckToken(forceRefresh = false)
        if (preCheckFailure != null) {
            throw preCheckFailure
        }

        try {
            model.generateContentStream(fullPrompt).collect { chunk ->
                emit(chunk.text.orEmpty())
            }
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
                model.generateContentStream(fullPrompt).collect { chunk ->
                    emit(chunk.text.orEmpty())
                }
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
        val imageModel = Firebase.ai.generativeModel(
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
            val result = awaitTask(FirebaseAppCheck.getInstance().getAppCheckToken(forceRefresh))
            if (result.token.isBlank()) {
                IllegalStateException(
                    "تعذر الحصول على رمز App Check ($activeAppCheckProviderLabel)."
                )
            } else {
                null
            }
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
