package dev.aliziwa.roster

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/**
 * Tests for [RosterViewModel]. Two things are under the test's control, and nothing else moves:
 *
 *  - The service: [FakeRosterApi], written here. Every call `delay`s 800 ms of virtual time, records
 *    what was asked (which shift, which colleague, the offline flag) and answers what the test told
 *    it to. With the offline flag on it answers `NoConnection`, like the real fake.
 *  - Coroutine time: one `StandardTestDispatcher` is both `Dispatchers.Main` and the ViewModel's IO
 *    dispatcher. Nothing runs until the test advances time. That is what makes the optimistic update
 *    visible: `state.value` right after `send()` is the state before the service has answered, and
 *    `state.value` after `advanceUntilIdle()` is the state after.
 *
 * The whole file runs in well under a second. No test waits for real time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RosterViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule(StandardTestDispatcher())

    private val mon = Shift("S-1", "2026-12-21", "08:00", "16:00", "Ali", swappable = false)
    private val wed = Shift("S-3", "2026-12-23", "14:00", "22:00", "Ali", swappable = true)
    private val fri = Shift("S-5", "2026-12-25", "20:00", "08:00", "Ali", swappable = true)
    private val week = listOf(mon, wed, fri)

    private data class SwapCall(val shiftId: String, val with: String, val offline: Boolean)

    /**
     * Answers are read when the call starts, like a server that answers what was true when the
     * request arrived, so a test can change [shiftsAnswer] between two loads and see which load's
     * answer landed.
     */
    private inner class FakeRosterApi(private val latencyMs: Long = 800) : RosterApi {
        var shiftsAnswer: ShiftsResult = ShiftsResult.Loaded(week)
        val swapAnswers = mutableMapOf<String, SwapResult>()
        val loads = mutableListOf<Boolean>()
        val swaps = mutableListOf<SwapCall>()

        override suspend fun shifts(week: String, simulateOffline: Boolean): ShiftsResult {
            loads += simulateOffline
            val answer = if (simulateOffline) ShiftsResult.NoConnection else shiftsAnswer
            delay(latencyMs)
            return answer
        }

        override suspend fun requestSwap(shiftId: String, request: SwapRequest, simulateOffline: Boolean): SwapResult {
            swaps += SwapCall(shiftId, request.with, simulateOffline)
            val answer = if (simulateOffline) SwapResult.NoConnection else swapAnswers[shiftId] ?: SwapResult.Requested
            delay(latencyMs)
            return answer
        }
    }

    private fun viewModel(api: RosterApi) = RosterViewModel(api = api, io = mainDispatcher.dispatcher)

    private fun RosterViewModel.rows(): List<ShiftRow> = (state.value.list as RosterList.Ready).rows

    private fun RosterViewModel.row(id: String): ShiftRow = rows().first { it.shift.id == id }

    /** Taps "Request swap" on [id] and types [name]. */
    private fun RosterViewModel.type(id: String, name: String) {
        startSwap(id)
        onColleagueChanged(id, name)
    }

    // Spec items 1, 4 and 5: the list.

    @Test
    fun `the week loads and shows a button only on swappable shifts`() = runTest {
        val api = FakeRosterApi()
        val viewModel = viewModel(api)
        assertEquals(RosterList.Loading, viewModel.state.value.list)

        advanceUntilIdle()

        assertEquals(week, viewModel.rows().map { it.shift })
        assertEquals(listOf(SwapState.NotSwappable, SwapState.Available, SwapState.Available), viewModel.rows().map { it.swap })
        assertEquals(listOf(false), api.loads)
        assertEquals(800L, currentTime)
    }

    @Test
    fun `a failed load shows a message, and Retry loads again`() = runTest {
        val api = FakeRosterApi().apply { shiftsAnswer = ShiftsResult.ServerError(503) }
        val viewModel = viewModel(api)
        advanceUntilIdle()
        assertEquals(RosterList.Failed("Service error 503"), viewModel.state.value.list)

        api.shiftsAnswer = ShiftsResult.Loaded(week)
        viewModel.load()
        assertEquals(RosterList.Loading, viewModel.state.value.list)

        advanceUntilIdle()
        assertEquals(week, viewModel.rows().map { it.shift })
        assertEquals(2, api.loads.size)
    }

    @Test
    fun `retry during a load drops the first answer`() = runTest {
        // Two taps on Retry while the service is slow: only the second tap's answer may reach the screen.
        val api = FakeRosterApi().apply { shiftsAnswer = ShiftsResult.ServerError(503) }
        val viewModel = viewModel(api)
        val states = mutableListOf<UiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }

        advanceTimeBy(100)
        api.shiftsAnswer = ShiftsResult.Loaded(week)
        viewModel.load()
        advanceUntilIdle()

        assertEquals(2, api.loads.size)
        assertEquals(week, viewModel.rows().map { it.shift })
        assertFalse(states.any { it.list is RosterList.Failed })
    }

    @Test
    fun `simulate offline reaches the load and shows no connection`() = runTest {
        val api = FakeRosterApi()
        val viewModel = viewModel(api)
        advanceUntilIdle()

        viewModel.onSimulateOffline(true)
        viewModel.load()
        advanceUntilIdle()

        assertEquals(RosterList.Failed("No connection"), viewModel.state.value.list)
        assertEquals(listOf(false, true), api.loads)
    }

    // Spec items 2 and 3: the swap.

    @Test
    fun `send shows swap requested at once and keeps it when the service confirms`() = runTest {
        val api = FakeRosterApi()
        val viewModel = viewModel(api)
        advanceUntilIdle()

        viewModel.startSwap("S-3")
        assertEquals(SwapState.Editing(""), viewModel.row("S-3").swap)
        viewModel.onColleagueChanged("S-3", "Sam")
        viewModel.send("S-3")

        // No virtual time has passed: the service has not even received the call.
        assertEquals(SwapState.Requested, viewModel.row("S-3").swap)
        assertEquals(emptyList<SwapCall>(), api.swaps)

        advanceUntilIdle()
        assertEquals(listOf(SwapCall("S-3", "Sam", offline = false)), api.swaps)
        assertEquals(ShiftRow(wed, SwapState.Requested), viewModel.row("S-3"))
        assertEquals(1_600L, currentTime)
    }

    @Test
    fun `a 409 rolls the row back with the message`() = runTest {
        val api = FakeRosterApi().apply { swapAnswers["S-5"] = SwapResult.AlreadySwapped }
        val viewModel = viewModel(api)
        advanceUntilIdle()
        viewModel.type("S-5", "Sam")

        viewModel.send("S-5")
        assertEquals(SwapState.Requested, viewModel.row("S-5").swap)

        advanceUntilIdle()
        assertEquals(ShiftRow(fri, SwapState.Available, "Already swapped by someone else"), viewModel.row("S-5"))
        assertEquals(ShiftRow(wed, SwapState.Available), viewModel.row("S-3"))
    }

    @Test
    fun `no connection rolls the row back with its own message`() = runTest {
        val api = FakeRosterApi()
        val viewModel = viewModel(api)
        advanceUntilIdle()
        viewModel.onSimulateOffline(true)
        viewModel.type("S-3", "Sam")

        viewModel.send("S-3")
        assertEquals(SwapState.Requested, viewModel.row("S-3").swap)

        advanceUntilIdle()
        assertEquals(ShiftRow(wed, SwapState.Available, "No connection, try again"), viewModel.row("S-3"))
        assertEquals(listOf(SwapCall("S-3", "Sam", offline = true)), api.swaps)
    }

    @Test
    fun `a second send while the swap is in flight makes no second call`() = runTest {
        val api = FakeRosterApi()
        val viewModel = viewModel(api)
        advanceUntilIdle()
        viewModel.type("S-3", "Sam")

        viewModel.send("S-3")
        viewModel.send("S-3")
        advanceUntilIdle()
        assertEquals(1, api.swaps.size)

        // After the confirmation the row is still "Swap requested", so a third tap is ignored too.
        viewModel.send("S-3")
        advanceUntilIdle()
        assertEquals(1, api.swaps.size)
        assertEquals(SwapState.Requested, viewModel.row("S-3").swap)
    }

    @Test
    fun `after a rollback the swap can be asked for again`() = runTest {
        val api = FakeRosterApi()
        val viewModel = viewModel(api)
        advanceUntilIdle()
        viewModel.onSimulateOffline(true)
        viewModel.type("S-3", "Sam")
        viewModel.send("S-3")
        advanceUntilIdle()
        assertEquals("No connection, try again", viewModel.row("S-3").message)

        viewModel.onSimulateOffline(false)
        viewModel.type("S-3", "Sam")
        assertNull(viewModel.row("S-3").message)
        viewModel.send("S-3")
        advanceUntilIdle()

        assertEquals(listOf(true, false), api.swaps.map { it.offline })
        assertEquals(ShiftRow(wed, SwapState.Requested), viewModel.row("S-3"))
    }

    @Test
    fun `send with a blank name makes no call and changes nothing`() = runTest {
        val api = FakeRosterApi()
        val viewModel = viewModel(api)
        advanceUntilIdle()
        viewModel.type("S-3", "   ")

        viewModel.send("S-3")
        advanceUntilIdle()

        assertEquals(emptyList<SwapCall>(), api.swaps)
        assertEquals(SwapState.Editing("   "), viewModel.row("S-3").swap)
    }
}
