package dev.aliziwa.morning

import org.junit.Assert.assertEquals
import org.junit.Test

/** Tests for the pure functions in `BoardRules.kt`. Small hand-written inputs, expected text typed by hand. */
class BoardRulesTest {

    private val early = Job("J-1", "Green Valley Dairy", "14 Mill Road", "08:30")
    private val late = Job("J-2", "Hilltop Clinic", "2 Church Street", "10:00")

    @Test
    fun `no jobs says so`() {
        assertEquals("No jobs today", jobsHeadline(emptyList()))
    }

    @Test
    fun `one job is singular and shows its time`() {
        assertEquals("1 job, at 10:00", jobsHeadline(listOf(late)))
    }

    @Test
    fun `several jobs show the count and the earliest time, whatever the order`() {
        assertEquals("2 jobs, first at 08:30", jobsHeadline(listOf(late, early)))
    }
}
