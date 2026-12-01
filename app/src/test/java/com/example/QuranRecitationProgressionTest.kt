package com.example

import com.example.util.AudioManagerHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuranRecitationProgressionTest {

    @Test
    fun nextQuranAyah_advancesWithinSurahAndIntoNextSurah() {
        assertEquals(1 to 2, AudioManagerHelper.nextQuranAyah(1, 1))
        assertEquals(2 to 1, AudioManagerHelper.nextQuranAyah(1, 7))
        assertEquals(114 to 1, AudioManagerHelper.nextQuranAyah(113, 5))
        assertNull(AudioManagerHelper.nextQuranAyah(114, 6))
    }

    @Test
    fun previousQuranAyah_rewindsWithinSurahAndIntoPreviousSurah() {
        assertNull(AudioManagerHelper.previousQuranAyah(1, 1))
        assertEquals(1 to 7, AudioManagerHelper.previousQuranAyah(2, 1))
        assertEquals(113 to 5, AudioManagerHelper.previousQuranAyah(114, 1))
        assertEquals(114 to 5, AudioManagerHelper.previousQuranAyah(114, 6))
    }
}
