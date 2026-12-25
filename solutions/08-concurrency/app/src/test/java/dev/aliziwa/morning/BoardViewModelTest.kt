package dev.aliziwa.morning

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

/**
 * Tests for [BoardViewModel]. Two things are under the test's control, and nothing else moves:
 *
 *  - The service: [FakeBoardApi], written here. Every call `delay`s in virtual time, records when it
 *    started and when it finished, and answers what the test told it to. A call that is cancelled
 *    during its delay is in `started` and never in `finished`; that is how cancellation is observed.
 *  - Coroutine time: one `StandardTestDispatcher` is both `Dispatchers.Main` and the ViewModel's IO
 *    dispatcher. Nothing runs until the test advances time, and then everything runs on the test
 *    thread, in order. `currentTime` says how long a load took in virtual milliseconds.
 *
 * The whole file runs in well under a second. No test waits for real time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BoardViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule(StandardTestDispatcher())

    private val van7 = Profile("Ali", "Van 7")
    private val van9 = Profile("Ali", "Van 9")
    private val jobs = listOf(
        Job("J-101", "Green Valley Dairy", "14 Mill Road", "08:30"),
        Job("J-102", "Hilltop Clinic", "2 Church Street", "10:00"),
    )
    private val rain = Weather(19, "Light rain")

    /**
     * Answers after [latencyMs] of virtual time per call (a different time per endpoint when
     * [latencies] says so). Answers are read when the call starts, like a server that answers what
     * was true when the request arrived, so a test can change [profile] between two loads and see
     * which load's answer landed. [weatherAnswer] replaces the normal weather answer when set.
     */
    private inner class FakeBoardApi(
        private val latencyMs: Long = 600,
        private val latencies: Map<String, Long> = emptyMap(),
    ) : BoardApi {
        var profile = van7
        var weatherAnswer: ApiResult<Weather>? = null
        val started = mutableListOf<String>()
        val finished = mutableListOf<String>()
        val outageFlags = mutableListOf<Boolean>()

        override suspend fun profile(): ApiResult<Profile> = answer("profile", ApiResult.Ok(profile))

        override suspend fun jobsToday(): ApiResult<List<Job>> = answer("jobs", ApiResult.Ok(jobs))

        override suspend fun weather(simulateOutage: Boolean): ApiResult<Weather> {
            outageFlags += simulateOutage
            val normal = if (simulateOutage) ApiResult.ServerError(503) else ApiResult.Ok(rain)
            return answer("weather", weatherAnswer ?: normal)
        }

        private suspend fun <T> answer(name: String, result: ApiResult<T>): ApiResult<T> {
            started += name
            delay(latencies[name] ?: latencyMs)
            finished += name
            return result
        }
    }

    private fun viewModel(api: BoardApi) = BoardViewModel(api = api, io = mainDispatcher.dispatcher)

    // Fix 1: the three calls run at the same time.

    @Test
    fun `the three calls start together and the load takes 600 ms, not 1800`() = runTest {
        val api = FakeBoardApi()
        viewModel(api)

        runCurrent()
        assertEquals(listOf("profile", "jobs", "weather"), api.started)
        assertEquals(emptyList<String>(), api.finished)

        advanceUntilIdle()
        assertEquals(listOf("profile", "jobs", "weather"), api.finished)
        assertEquals(600L, currentTime)
    }

    @Test
    fun `the three sections show the service's answers`() = runTest {
        val api = FakeBoardApi()
        val viewModel = viewModel(api)

        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(Section.Ready(van7), state.profile)
        assertEquals(Section.Ready(jobs), state.jobs)
        assertEquals(Section.Ready(rain), state.weather)
    }

    // Fix 2: a failed section does not touch the others.

    @Test
    fun `a weather outage fails the weather section and leaves the profile and the jobs on screen`() = runTest {
        val api = FakeBoardApi()
        val viewModel = viewModel(api)
        advanceUntilIdle()

        viewModel.onSimulateWeatherDown(true)
        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(Section.Failed("Service error 503"), state.weather)
        assertEquals(Section.Ready(van7), state.profile)
        assertEquals(Section.Ready(jobs), state.jobs)
        assertEquals(listOf(false, true), api.outageFlags)
    }

    @Test
    fun `a call that fails fast does not cancel the two still running`() = runTest {
        val api = FakeBoardApi(latencies = mapOf("weather" to 50L)).apply { weatherAnswer = ApiResult.NoConnection }
        val viewModel = viewModel(api)

        advanceTimeBy(100)
        assertEquals(listOf("weather"), api.finished)
        assertEquals(Section.Failed("No connection"), viewModel.state.value.weather)
        assertEquals(Section.Loading, viewModel.state.value.profile)
        assertEquals(Section.Loading, viewModel.state.value.jobs)

        advanceUntilIdle()
        assertEquals(listOf("weather", "profile", "jobs"), api.finished)
        assertEquals(Section.Ready(van7), viewModel.state.value.profile)
        assertEquals(Section.Ready(jobs), viewModel.state.value.jobs)
        assertEquals(Section.Failed("No connection"), viewModel.state.value.weather)
        assertEquals(600L, currentTime)
    }

    @Test
    fun `a refresh after an outage loads the weather again`() = runTest {
        val api = FakeBoardApi()
        val viewModel = viewModel(api)
        viewModel.onSimulateWeatherDown(true)
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(Section.Failed("Service error 503"), viewModel.state.value.weather)

        viewModel.onSimulateWeatherDown(false)
        viewModel.refresh()
        runCurrent()
        assertEquals(Section.Loading, viewModel.state.value.weather)

        advanceUntilIdle()
        assertEquals(Section.Ready(rain), viewModel.state.value.weather)
    }

    // Fix 3: one load at a time, in viewModelScope.

    @Test
    fun `a refresh during a load cancels the load, and only the new answers land`() = runTest {
        val api = FakeBoardApi()
        val viewModel = viewModel(api)
        val states = mutableListOf<UiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }

        advanceTimeBy(100)
        api.profile = van9
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(6, api.started.size)
        assertEquals(listOf("profile", "jobs", "weather"), api.finished)
        assertEquals(Section.Ready(van9), viewModel.state.value.profile)
        assertFalse(states.any { it.profile == Section.Ready(van7) })
        assertEquals(700L, currentTime)
    }

    @Test
    fun `two taps on refresh give one set of answers`() = runTest {
        val api = FakeBoardApi()
        val viewModel = viewModel(api)
        advanceUntilIdle()
        assertEquals(3, api.finished.size)

        viewModel.refresh()
        runCurrent()
        viewModel.refresh()
        advanceUntilIdle()

        // The first tap's three calls started and were cancelled; the second tap's three finished.
        assertEquals(9, api.started.size)
        assertEquals(6, api.finished.size)
        assertEquals(Section.Ready(van7), viewModel.state.value.profile)
        assertEquals(1200L, currentTime)
    }

    @Test
    fun `clearing the ViewModel cancels the load`() = runTest {
        // The test cannot see which scope a coroutine was launched in. It can check the one thing
        // viewModelScope is for: when the ViewModel is cleared, the scope is cancelled and the load
        // stops. A load on GlobalScope would finish anyway. The ViewModel is created through a
        // ViewModelStore so the test can clear it the way the framework does.
        val api = FakeBoardApi()
        val store = ViewModelStore()
        val factory = viewModelFactory { initializer { viewModel(api) } }
        val viewModel = ViewModelProvider(store, factory)[BoardViewModel::class.java]
        advanceTimeBy(100)
        assertEquals(3, api.started.size)

        store.clear()
        advanceUntilIdle()

        assertEquals(emptyList<String>(), api.finished)
        assertEquals(Section.Loading, viewModel.state.value.profile)
    }
}
