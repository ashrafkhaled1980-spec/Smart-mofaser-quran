package com.example.ai

import android.graphics.Bitmap
import com.example.data.model.StudioAspectRatio
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
    ): Flow<String> {
        val fullPrompt = if (!ayahContext.isNullOrBlank()) {
            "سياق الآية الكريمة:\n$ayahContext\n\nسؤال المستخدم:\n$userPrompt"
        } else {
            userPrompt
        }
        return model.generateContentStream(fullPrompt).map { chunk ->
            chunk.text.orEmpty()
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
        val response = imageModel.generateContent(promptText)
        return response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()?.image
    }
}
