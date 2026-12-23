package dev.aliziwa.fieldnote

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the one screen shows. */
data class UiState(
    val note: String = SampleNotes.all.first().text,
    val loading: Boolean = false,
    /** True while the client waits for a busy service before trying again. */
    val retrying: Boolean = false,
    val summary: String? = null,
    val parts: List<String> = emptyList(),
    /** How many of the model's actions were dropped by the allowlist. Shown when above zero. */
    val ignoredActions: Int = 0,
    val warnings: List<String> = emptyList(),
    val error: String? = null,
)

class SummaryViewModel(private val client: AssistantClient) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** The only place the note changes. The model never reaches it. */
    fun onNoteChanged(text: String) {
        _state.update { it.copy(note = text) }
    }

    fun summarize() {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = true,
                    retrying = false,
                    summary = null,
                    parts = emptyList(),
                    ignoredActions = 0,
                    warnings = emptyList(),
                    error = null,
                )
            }
            val outcome = client.summarize(_state.value.note) { _ ->
                _state.update { it.copy(retrying = true) }
            }
            when (outcome) {
                is Outcome.Ok -> applyAnswer(outcome)
                is Outcome.Failed -> _state.update {
                    it.copy(loading = false, retrying = false, error = outcome.message)
                }
            }
        }
    }

    /**
     * Puts the answer on screen. The actions go through [allowActions] first, so only `add_part`
     * has an effect. `note` is not in the `copy`, so no answer can change it.
     */
    private fun applyAnswer(answer: Outcome.Ok) {
        val allowed = allowActions(answer.output.actions)
        _state.update {
            it.copy(
                loading = false,
                retrying = false,
                summary = answer.output.summary,
                parts = allowed.parts,
                ignoredActions = allowed.ignored,
                warnings = answer.warnings,
            )
        }
    }

    companion object {
        fun factory(client: AssistantClient) = viewModelFactory {
            initializer { SummaryViewModel(client) }
        }
    }
}
