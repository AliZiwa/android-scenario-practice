package dev.aliziwa.parceltrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The tests the team has today. They pass on a fast machine. Read them with the README open:
 * each one has at least one of the problems the exercise is about.
 */
class TrackingViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @Test
    fun `shows nothing before tracking`() {
        val viewModel = TrackingViewModel()

        assertNull(viewModel.state.value.parcel)
        assertNull(viewModel.state.value.error)
        assertTrue(!viewModel.state.value.loading)
    }

    @Test
    fun `tracking a parcel shows its status`() {
        val viewModel = TrackingViewModel()
        viewModel.onNumberChanged("PT-1001")

        viewModel.track()
        Thread.sleep(800) // the fake carrier answers after 300 ms

        val state = viewModel.state.value
        assertNotNull(state.parcel)
        assertEquals("Label created", state.parcel?.status)
    }

    @Test
    fun `an unknown number shows a message`() {
        val viewModel = TrackingViewModel()
        viewModel.onNumberChanged("NOPE")

        viewModel.track()
        Thread.sleep(800)

        assertEquals("No parcel with that number", viewModel.state.value.error)
    }

    @Test
    fun `shows just now after an update`() {
        val viewModel = TrackingViewModel()
        viewModel.onNumberChanged("PT-1002")
        val before = System.currentTimeMillis()

        viewModel.track()
        Thread.sleep(800)

        val minutes = (System.currentTimeMillis() - before) / 60_000
        val expected = if (minutes == 0L) "just now" else "$minutes minutes ago"
        assertEquals(expected, viewModel.state.value.updatedAgo)
    }
}
