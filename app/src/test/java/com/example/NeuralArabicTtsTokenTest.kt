package com.example

import com.example.util.ArabicSpeechTextHelper
import com.example.util.NeuralArabicTtsClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NeuralArabicTtsTokenTest {

    @Test
    fun secMsGecV2_matchesReferenceEdgeTtsOutput() {
        val token = NeuralArabicTtsClient.generateSecMsGecV2(unixTimestampSeconds = 1796058000L)
        assertEquals(
            "C8669C37D61F2448-7178CEA27E5819E404C957EA6E006DF8AE647D65D022059CD8984AC301A97888",
            token
        )
    }

    @Test
    fun arabicSpeechTextHelper_cleansParentheticalsAndUthmani() {
        val cleaned = ArabicSpeechTextHelper.prepareForSpeech(
            "أبتدئ قراءة القرآن باسم الله مستعيناً به، فـ(الله) علم على الرب المعبود بحق، و(الرحمن) ذو الرحمة العامة لجميع الخلق، و(الرحيم) ذو الرحمة الخاصة بالمؤمنين."
        )
        assertFalse(cleaned.contains("("))
        assertFalse(cleaned.contains("ـ"))
        assertTrue(cleaned.contains("فَاللهُ"))
        assertTrue(cleaned.contains("عَلَمٌ"))

        val dynamicCleaned = ArabicSpeechTextHelper.prepareForSpeech(
            "مَٰلِكِ يَوْمِ ٱلدِّينِ ۚ نخصك وحدك بالعبادة فـ(الله) معنا"
        )
        assertFalse(dynamicCleaned.contains("ٱ"))
        assertFalse(dynamicCleaned.contains("\u0670"))
        assertTrue(dynamicCleaned.contains("نَخُصُّكَ"))
        assertTrue(dynamicCleaned.contains("وَحْدَكَ"))
        assertTrue(dynamicCleaned.contains("فَاللهُ"))

        val scholarMarkdown = ArabicSpeechTextHelper.prepareForSpeech(
            "### تفسير مختصر\n- **نخصك** وحدك بسم الله."
        )
        assertFalse(scholarMarkdown.contains("#"))
        assertFalse(scholarMarkdown.contains("*"))
        assertTrue(scholarMarkdown.contains("بِسْمِ اللَّهِ"))
    }
}
