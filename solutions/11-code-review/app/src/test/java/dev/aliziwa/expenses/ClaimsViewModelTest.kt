package dev.aliziwa.expenses

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The two tests that came with the pull request. They pass. They are part of what you review. */
class ClaimsViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @Test
    fun `starts empty`() {
        val viewModel = ClaimsViewModel()

        val state = viewModel.state.value
        assertEquals("", state.amountText)
        assertTrue(state.claims.isEmpty())
        assertFalse(state.submitting)
    }

    @Test
    fun `submitting a claim adds it to the history`() {
        val viewModel = ClaimsViewModel()
        viewModel.onAmountChanged("12.50")
        viewModel.onReceiptNoteChanged("Taxi to the airport")

        viewModel.submit()
        Thread.sleep(500) // the fake service answers after 300 ms

        val claims = viewModel.state.value.claims
        assertEquals(1, claims.size)
        assertEquals(12.5, claims[0].amount, 0.0)
        assertEquals("Pending", claims[0].status)
    }
}
