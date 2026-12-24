package dev.aliziwa.toolbelt

import dev.aliziwa.toolbelt.agent.AgentEvent
import dev.aliziwa.toolbelt.agent.ReasoningAgent
import dev.aliziwa.toolbelt.agent.tools.CalculatorTool
import dev.aliziwa.toolbelt.agent.tools.JobsTool
import dev.aliziwa.toolbelt.agent.tools.PartsPriceTool
import dev.aliziwa.toolbelt.model.Backend
import dev.aliziwa.toolbelt.model.BackendChoice
import dev.aliziwa.toolbelt.model.ScriptedModel
import dev.aliziwa.toolbelt.ui.AgentViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The ViewModel with a demo agent behind it. No Android, no network. */
@OptIn(ExperimentalCoroutinesApi::class)
class AgentViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule(StandardTestDispatcher())

    private val tools = listOf(JobsTool(), PartsPriceTool(), CalculatorTool())

    /** Pretends the API key decides the backend, the way the real Assembly does, but always runs the demo agent. */
    private val settingsSeen = mutableListOf<Settings>()
    private fun ready(settings: Settings): Ready {
        settingsSeen += settings
        val choice = if (settings.apiKey.isNotBlank()) {
            BackendChoice(Backend.FRONTIER, "API key set and online.")
        } else {
            BackendChoice(Backend.DEMO, "No API key and no model file. The demo script answers.")
        }
        return Ready(choice, ReasoningAgent(ScriptedModel(), tools))
    }

    @Test
    fun `the backend is chosen at start and again when the key changes`() = runTest {
        val viewModel = AgentViewModel(::ready)

        assertEquals(Backend.DEMO, viewModel.state.value.backend)
        assertEquals("Demo (scripted, not a real model)", viewModel.state.value.modelName)

        viewModel.onApiKeyChanged("sk-live")

        assertEquals(Backend.FRONTIER, viewModel.state.value.backend)
        assertEquals("sk-live", settingsSeen.last().apiKey)
    }

    @Test
    fun `ask streams the steps and ends with the answer`() = runTest {
        val viewModel = AgentViewModel(::ready)
        viewModel.onQuestionChanged("What parts did job J-43 use and what do they cost in total?")

        viewModel.ask()
        assertTrue(viewModel.state.value.running)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.running)
        assertNull(state.error)
        assertEquals(listOf("search_jobs", "part_price", "part_price", "calculator"), state.steps.filterIsInstance<AgentEvent.ToolCalled>().map { it.name })
        assertEquals("J-43 uses TAP-0210, HSE-0300. The parts total is 34.25 USD.", state.answer)
        assertTrue(state.steps.last() is AgentEvent.Answered)
    }

    @Test
    fun `an empty question does nothing`() = runTest {
        val viewModel = AgentViewModel(::ready)
        viewModel.onQuestionChanged("   ")

        viewModel.ask()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.running)
        assertTrue(viewModel.state.value.steps.isEmpty())
    }

    @Test
    fun `asking again clears the previous steps and answer`() = runTest {
        val viewModel = AgentViewModel(::ready)
        viewModel.onQuestionChanged("What is 2 + 2?")
        viewModel.ask()
        advanceUntilIdle()
        assertEquals("The result is 4.", viewModel.state.value.answer)

        viewModel.onQuestionChanged("How much is a TAP-0210?")
        viewModel.ask()

        assertTrue(viewModel.state.value.steps.isEmpty())
        assertNull(viewModel.state.value.answer)
        advanceUntilIdle()
        assertEquals("TAP-0210: Kitchen tap cartridge, 24.50 USD each", viewModel.state.value.answer)
    }
}
