package dev.aliziwa.morning

import org.junit.Assert.assertEquals
import org.junit.Test

/** Tests for the pure functions in `BoardRules.kt`. Small hand-written inputs, expected values typed by hand. */
class BoardRulesTest {

    private val early = Job("J-1", "Green Valley Dairy", "14 Mill Road", "08:30")
    private val late = Job("J-2", "Hilltop Clinic", "2 Church Street", "10:00")

    // toSection: an answer becomes what the section shows.

    @Test
    fun `an ok answer is a ready section with the value`() {
        assertEquals(Section.Ready(Weather(19, "Light rain")), ApiResult.Ok(Weather(19, "Light rain")).toSection())
    }

    @Test
    fun `a server error is a failed section that names the code`() {
        assertEquals(Section.Failed("Service error 503"), ApiResult.ServerError(503).toSection())
    }

    @Test
    fun `no connection is a failed section that says so`() {
        assertEquals(Section.Failed("No connection"), ApiResult.NoConnection.toSection())
    }

    // jobsHeadline.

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
