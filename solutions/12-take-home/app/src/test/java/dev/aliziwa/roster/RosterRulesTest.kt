package dev.aliziwa.roster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The state transitions, tested with plain lists. No ViewModel, no dispatcher, no fake API.
 * Expected values are typed by hand.
 */
class RosterRulesTest {

    private val mon = Shift("S-1", "2026-12-21", "08:00", "16:00", "Ali", swappable = false)
    private val wed = Shift("S-3", "2026-12-23", "14:00", "22:00", "Ali", swappable = true)
    private val fri = Shift("S-5", "2026-12-25", "20:00", "08:00", "Ali", swappable = true)

    /** Monday not swappable, Wednesday and Friday with the "Request swap" button. */
    private val rows = listOf(mon, wed, fri).map { it.toRow() }

    private fun List<ShiftRow>.typed(id: String, name: String) = startEditing(id).editColleague(id, name)

    // The list state.

    @Test
    fun `a loaded week becomes rows, with a button only on swappable shifts`() {
        val list = ShiftsResult.Loaded(listOf(mon, wed)).toRosterList()

        val expected = RosterList.Ready(listOf(ShiftRow(mon, SwapState.NotSwappable), ShiftRow(wed, SwapState.Available)))
        assertEquals(expected, list)
    }

    @Test
    fun `a failed load becomes a message`() {
        assertEquals(RosterList.Failed("Service error 503"), ShiftsResult.ServerError(503).toRosterList())
        assertEquals(RosterList.Failed("No connection"), ShiftsResult.NoConnection.toRosterList())
    }

    // Opening the field and typing.

    @Test
    fun `request swap opens the field on an available row and on no other`() {
        val opened = rows.startEditing("S-3")

        assertEquals(SwapState.Editing(""), opened[1].swap)
        assertEquals(rows[0], opened[0])
        assertEquals(rows[2], opened[2])
        assertEquals(rows, rows.startEditing("S-1"))
    }

    @Test
    fun `opening the field clears the message of an earlier rollback`() {
        val rolledBack = rows.typed("S-3", "Sam").markRequested("S-3").rollback("S-3", "Already swapped by someone else")
        assertEquals("Already swapped by someone else", rolledBack[1].message)

        assertNull(rolledBack.startEditing("S-3")[1].message)
    }

    @Test
    fun `typing changes the name of that row only`() {
        val typed = rows.startEditing("S-3").startEditing("S-5").editColleague("S-3", "Sam")

        assertEquals(SwapState.Editing("Sam"), typed[1].swap)
        assertEquals(SwapState.Editing(""), typed[2].swap)
    }

    // The optimistic update.

    @Test
    fun `markRequested moves the row to requested and leaves the others alone`() {
        val requested = rows.typed("S-3", "Sam").markRequested("S-3")

        assertEquals(ShiftRow(wed, SwapState.Requested), requested[1])
        assertEquals(rows[0], requested[0])
        assertEquals(rows[2], requested[2])
    }

    @Test
    fun `markRequested does nothing to a row whose field is not open`() {
        assertEquals(rows, rows.markRequested("S-3"))
        assertEquals(rows, rows.markRequested("S-1"))
    }

    // The rollback.

    @Test
    fun `rollback puts a requested row back with the message`() {
        val back = rows.typed("S-5", "Sam").markRequested("S-5").rollback("S-5", "Already swapped by someone else")

        assertEquals(ShiftRow(fri, SwapState.Available, "Already swapped by someone else"), back[2])
        assertEquals(rows[1], back[1])
    }

    @Test
    fun `rollback leaves alone a row that is not waiting for an answer`() {
        // The list was reloaded while the swap was in flight, so the row is available again. A late
        // answer must not touch it. An unknown id must not touch anything.
        assertEquals(rows, rows.rollback("S-3", "No connection, try again"))
        assertEquals(rows, rows.rollback("S-9", "No connection, try again"))
    }

    @Test
    fun `each swap answer has the message the spec asks for`() {
        assertNull(SwapResult.Requested.rollbackMessage())
        assertEquals("Already swapped by someone else", SwapResult.AlreadySwapped.rollbackMessage())
        assertEquals("No connection, try again", SwapResult.NoConnection.rollbackMessage())
        assertEquals("Swap failed, error 500", SwapResult.ServerError(500).rollbackMessage())
    }

    // The day label.

    @Test
    fun `the day label is weekday, day and month`() {
        assertEquals("Wed 23 Dec", dayLabel("2026-12-23"))
        assertEquals("Sun 27 Dec", dayLabel("2026-12-27"))
    }
}
