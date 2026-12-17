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
    val summary: String? = null,
    val parts: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val error: String? = null,
)

class SummaryViewModel(private val client: AssistantClient) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun onNoteChanged(text: String) {
        _state.update { it.copy(note = text) }
    }

    fun summarize() {
        viewModelScope.launch {
            _state.update {
                it.copy(loading = true, summary = null, parts = emptyList(), warnings = emptyList(), error = null)
            }
            when (val outcome = client.summarize(_state.value.note)) {
                is Outcome.Ok -> applyAnswer(outcome)
                is Outcome.Failed -> _state.update { it.copy(loading = false, error = outcome.message) }
            }
        }
    }

    private fun applyAnswer(answer: Outcome.Ok) {
        val parts = mutableListOf<String>()
        var note = _state.value.note
        for (action in answer.output.actions) {
            when (action.type) {
                "add_part" -> parts += action.value
                "clear_note" -> note = ""
            }
        }
        _state.update {
            it.copy(
                loading = false,
                note = note,
                summary = answer.output.summary,
                parts = parts,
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
