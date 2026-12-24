package dev.aliziwa.toolbelt.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.aliziwa.toolbelt.Ready
import dev.aliziwa.toolbelt.Settings
import dev.aliziwa.toolbelt.agent.AgentEvent
import dev.aliziwa.toolbelt.model.Backend
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the one screen shows. */
data class UiState(
    val question: String = SAMPLE_QUESTIONS.first(),
    val settings: Settings = Settings(),
    val showSettings: Boolean = false,
    val backend: Backend = Backend.DEMO,
    val backendReason: String = "",
    val modelName: String = "",
    val running: Boolean = false,
    val steps: List<AgentEvent> = emptyList(),
    val answer: String? = null,
    val error: String? = null,
) {
    companion object {
        val SAMPLE_QUESTIONS = listOf(
            "What parts did job J-44 use and what do they cost in total?",
            "How much is a TAP-0210?",
            "What is 24.50 * 2 + 9.75?",
            "What is today's date?",
        )
    }
}

/**
 * Holds the screen state and runs one question at a time. It does not know which model is behind
 * [ready]; it shows whatever name and reason it is given.
 */
class AgentViewModel(private val ready: (Settings) -> Ready) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var run: Job? = null

    init {
        refreshBackend()
    }

    fun onQuestionChanged(text: String) = _state.update { it.copy(question = text) }

    fun onApiKeyChanged(text: String) {
        _state.update { it.copy(settings = it.settings.copy(apiKey = text)) }
        refreshBackend()
    }

    fun onModelPathChanged(text: String) {
        _state.update { it.copy(settings = it.settings.copy(modelPath = text)) }
        refreshBackend()
    }

    fun toggleSettings() = _state.update { it.copy(showSettings = !it.showSettings) }

    /** Re-reads key, network and model file. Called when settings change and before every question. */
    fun refreshBackend() {
        val built = ready(_state.value.settings)
        _state.update {
            it.copy(backend = built.choice.backend, backendReason = built.choice.reason, modelName = built.agent.modelName)
        }
    }

    fun ask() {
        val question = _state.value.question.trim()
        if (question.isEmpty()) return
        run?.cancel()
        val built = ready(_state.value.settings)
        _state.update {
            it.copy(
                backend = built.choice.backend,
                backendReason = built.choice.reason,
                modelName = built.agent.modelName,
                running = true,
                steps = emptyList(),
                answer = null,
                error = null,
            )
        }
        run = viewModelScope.launch {
            built.agent.run(question).collect { event ->
                _state.update { s ->
                    when (event) {
                        is AgentEvent.Answered -> s.copy(steps = s.steps + event, answer = event.text, running = false)
                        is AgentEvent.Failed -> s.copy(steps = s.steps + event, error = event.reason, running = false)
                        else -> s.copy(steps = s.steps + event)
                    }
                }
            }
            _state.update { it.copy(running = false) }
        }
    }

    fun stop() {
        run?.cancel()
        _state.update { if (it.running) it.copy(running = false, error = "Stopped.") else it }
    }

    companion object {
        fun factory(ready: (Settings) -> Ready) = viewModelFactory {
            initializer { AgentViewModel(ready) }
        }
    }
}
