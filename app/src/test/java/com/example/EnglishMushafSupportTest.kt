package com.example

import com.example.data.seed.QuranStarterData
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishMushafSupportTest {

    @Test
    fun starterAyahs_allContainNonBlankEnglishTranslationAndBothEnglishTafsirs() {
        assertTrue(QuranStarterData.starterAyahs.isNotEmpty())
        for (ayah in QuranStarterData.starterAyahs) {
            assertTrue(
                "Missing textEn for ${ayah.surahNumber}:${ayah.ayahNumber}",
                ayah.textEn.isNotBlank()
            )
            assertTrue(
                "Missing tafsirMuyassarEn for ${ayah.surahNumber}:${ayah.ayahNumber}",
                ayah.tafsirMuyassarEn.isNotBlank()
            )
            assertTrue(
                "Missing tafsirTantawiEn for ${ayah.surahNumber}:${ayah.ayahNumber}",
                ayah.tafsirTantawiEn.isNotBlank()
            )
        }
    }
}
