package dev.aliziwa.fieldnote

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(viewModel: SummaryViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(topBar = { TopAppBar(title = { Text("FieldNote") }) }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Sample notes", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (sample in SampleNotes.all) {
                    AssistChip(onClick = { viewModel.onNoteChanged(sample.text) }, label = { Text(sample.name) })
                }
            }

            OutlinedTextField(
                value = state.note,
                onValueChange = viewModel::onNoteChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Job note") },
                minLines = 4,
            )

            Button(onClick = viewModel::summarize, enabled = !state.loading) {
                Text(if (state.loading) "Asking the assistant..." else "Summarize")
            }

            if (state.retrying) {
                Text("Assistant busy, retrying", color = MaterialTheme.colorScheme.secondary)
            }

            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            if (state.ignoredActions > 0) {
                Text(
                    "Ignored ${state.ignoredActions} unsupported actions",
                    color = MaterialTheme.colorScheme.error,
                )
            }

            state.summary?.let {
                Text("Summary", style = MaterialTheme.typography.labelLarge)
                Text(it)
            }
            if (state.parts.isNotEmpty()) {
                Text("Parts to bill", style = MaterialTheme.typography.labelLarge)
                Text(state.parts.joinToString(", "))
            }
            for (warning in state.warnings) {
                Text("Service warning: $warning", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
