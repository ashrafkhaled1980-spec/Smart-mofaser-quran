package com.example

import com.example.data.model.AsrMadhab
import com.example.data.model.CalculationMethod
import com.example.data.seed.AdhkarAndNamesData
import com.example.data.seed.CitiesData
import com.example.data.seed.QuranMetadata
import com.example.util.ArabicNormalizer
import com.example.util.PrayerTimeCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun quranMetadata_hasAll114SurahsAnd30Juz() {
        assertEquals(114, QuranMetadata.surahs.size)
        assertEquals(30, QuranMetadata.juzList.size)
        assertEquals(6236, QuranMetadata.surahs.sumOf { it.ayahCount })
    }

    @Test
    fun allahNames_has99Names() {
        assertEquals(99, AdhkarAndNamesData.allahNames.size)
    }

    @Test
    fun prayerTimes_orderedChronologicallyForCairo() {
        val cairo = CitiesData.cities.first { it.id == "cairo" }
        val result = PrayerTimeCalculator.calculateForDate(
            cairo,
            CalculationMethod.EGYPTIAN,
            AsrMadhab.SHAFII
        )
        assertEquals(6, result.entries.size)
        for (i in 0 until result.entries.lastIndex) {
            assertTrue(result.entries[i].epochMillis < result.entries[i + 1].epochMillis)
        }
        // Cairo Qibla bearing should be ~136 degrees (southeast)
        assertTrue(result.qiblaDegrees in 130.0..142.0)
    }

    @Test
    fun arabicNormalizer_stripsTashkeelAndNormalizesAlef() {
        val normalized = ArabicNormalizer.stripDiacritics("بِسْمِ اللَّهِ الرَّحْمَٰنِ")
        assertEquals("بسم الله الرحمن", normalized)
    }
}
