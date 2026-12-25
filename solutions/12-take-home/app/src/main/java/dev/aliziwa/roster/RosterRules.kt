package dev.aliziwa.roster

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * The state of the list and every change to it, as plain functions from values to values. No
 * coroutine, no dispatcher, no API in this file. The ViewModel calls these before and after its
 * API calls; the tests in RosterRulesTest call them with plain lists.
 */

/** What the swap part of one row shows. A row is in exactly one of these. */
sealed interface SwapState {
    /** The shift cannot be swapped. No button. */
    data object NotSwappable : SwapState

    /** The "Request swap" button. */
    data object Available : SwapState

    /** The inline field is open, with what was typed so far. */
    data class Editing(val colleague: String) : SwapState

    /** "Swap requested": sent and waiting for the answer, or confirmed. The screen shows both the same. */
    data object Requested : SwapState
}

/** One row of the list. [message] is the text under the button after a rollback. */
data class ShiftRow(val shift: Shift, val swap: SwapState, val message: String? = null)

/** The list part of the screen. One of three, never two at once. */
sealed interface RosterList {
    data object Loading : RosterList
    data class Failed(val message: String) : RosterList
    data class Ready(val rows: List<ShiftRow>) : RosterList
}

/** The service's answer to a load, as the list state. */
fun ShiftsResult.toRosterList(): RosterList = when (this) {
    is ShiftsResult.Loaded -> RosterList.Ready(shifts.map { it.toRow() })
    is ShiftsResult.ServerError -> RosterList.Failed("Service error $code")
    ShiftsResult.NoConnection -> RosterList.Failed("No connection")
}

fun Shift.toRow(): ShiftRow = ShiftRow(this, if (swappable) SwapState.Available else SwapState.NotSwappable)

/** Spec item 2: "Request swap" opens the inline field. Only an available row can be opened. */
fun List<ShiftRow>.startEditing(id: String): List<ShiftRow> = change(id) { row ->
    if (row.swap is SwapState.Available) row.copy(swap = SwapState.Editing(""), message = null) else row
}

/** Typing in the inline field. Only that row changes. */
fun List<ShiftRow>.editColleague(id: String, name: String): List<ShiftRow> = change(id) { row ->
    if (row.swap is SwapState.Editing) row.copy(swap = SwapState.Editing(name)) else row
}

/**
 * Spec item 3, first half: the optimistic update. The row shows "Swap requested" before the service
 * has answered. Only a row with the field open can be requested; any other row is left alone.
 */
fun List<ShiftRow>.markRequested(id: String): List<ShiftRow> = change(id) { row ->
    if (row.swap is SwapState.Editing) row.copy(swap = SwapState.Requested, message = null) else row
}

/**
 * Spec item 3, second half: the rollback. Only a row that is still waiting goes back. A row that was
 * reloaded in the meantime, or rolled back already, is left alone, so a late answer can never
 * overwrite newer state.
 */
fun List<ShiftRow>.rollback(id: String, message: String): List<ShiftRow> = change(id) { row ->
    if (row.swap is SwapState.Requested) row.copy(swap = SwapState.Available, message = message) else row
}

/** The message a swap answer rolls back with, or null when the row stays "Swap requested". */
fun SwapResult.rollbackMessage(): String? = when (this) {
    SwapResult.Requested -> null
    SwapResult.AlreadySwapped -> "Already swapped by someone else"
    SwapResult.NoConnection -> "No connection, try again"
    is SwapResult.ServerError -> "Swap failed, error $code"
}

/** "Wed 23 Dec" from "2026-12-23". */
fun dayLabel(isoDate: String): String = LocalDate.parse(isoDate).format(DAY_FORMAT)

private val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

private inline fun List<ShiftRow>.change(id: String, transform: (ShiftRow) -> ShiftRow): List<ShiftRow> =
    map { if (it.shift.id == id) transform(it) else it }
