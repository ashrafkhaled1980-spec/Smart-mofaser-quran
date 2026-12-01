package com.example

import com.example.notifications.SalawatAlarmScheduler
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Test

class SalawatAlarmSchedulerTest {

    @Test
    fun nextTriggerMillis_supportsOneToTenHours() {
        val baseMillis = 1_700_000_000_000L
        for (hours in 1..10) {
            val expected = baseMillis + TimeUnit.HOURS.toMillis(hours.toLong())
            assertEquals(expected, SalawatAlarmScheduler.nextTriggerMillis(hours, baseMillis))
        }
    }

    @Test
    fun nextTriggerMillis_clampsOutOfRangeHours() {
        val baseMillis = 1_700_000_000_000L
        assertEquals(
            baseMillis + TimeUnit.HOURS.toMillis(1L),
            SalawatAlarmScheduler.nextTriggerMillis(0, baseMillis)
        )
        assertEquals(
            baseMillis + TimeUnit.HOURS.toMillis(1L),
            SalawatAlarmScheduler.nextTriggerMillis(-5, baseMillis)
        )
        assertEquals(
            baseMillis + TimeUnit.HOURS.toMillis(10L),
            SalawatAlarmScheduler.nextTriggerMillis(15, baseMillis)
        )
    }
}
