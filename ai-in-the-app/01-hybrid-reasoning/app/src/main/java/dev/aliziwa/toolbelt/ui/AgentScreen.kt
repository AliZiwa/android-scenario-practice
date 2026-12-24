package dev.aliziwa.toolbelt.ui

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
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.aliziwa.toolbelt.agent.AgentEvent
import dev.aliziwa.toolbelt.model.Backend

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentScreen(viewModel: AgentViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Toolbelt") },
                actions = { TextButton(onClick = viewModel::toggleSettings) { Text(if (state.showSettings) "Hide settings" else "Settings") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BackendCard(state)

            if (state.showSettings) {
                OutlinedTextField(
                    value = state.settings.apiKey,
                    onValueChange = viewModel::onApiKeyChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Anthropic API key (kept in memory only)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
                OutlinedTextField(
                    value = state.settings.modelPath,
                    onValueChange = viewModel::onModelPathChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("On-device model file (.litertlm)") },
                    singleLine = true,
                )
                OutlinedButton(onClick = viewModel::refreshBackend) { Text("Check again") }
            }

            Text("Try one of these", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (sample in UiState.SAMPLE_QUESTIONS) {
                    AssistChip(onClick = { viewModel.onQuestionChanged(sample) }, label = { Text(sample.take(28) + if (sample.length > 28) "..." else "") })
                }
            }

            OutlinedTextField(
                value = state.question,
                onValueChange = viewModel::onQuestionChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Question") },
                minLines = 2,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = viewModel::ask, enabled = !state.running) {
                    Text(if (state.running) "Thinking..." else "Ask")
                }
                if (state.running) {
                    OutlinedButton(onClick = viewModel::stop) { Text("Stop") }
                }
            }

            if (state.steps.isNotEmpty()) {
                Text("Steps", style = MaterialTheme.typography.labelLarge)
                for (step in state.steps) StepRow(step)
            }

            state.answer?.let {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Answer", style = MaterialTheme.typography.labelLarge)
                        Text(it)
                        Text("From ${state.modelName}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun BackendCard(state: UiState) {
    val title = when (state.backend) {
        Backend.FRONTIER -> "Frontier model"
        Backend.ON_DEVICE -> "On-device model"
        Backend.DEMO -> "Demo script"
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(state.modelName, style = MaterialTheme.typography.bodyMedium)
            Text(state.backendReason, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun StepRow(step: AgentEvent) {
    val (label, body) = when (step) {
        is AgentEvent.Thought -> "Thought" to step.text
        is AgentEvent.ToolCalled -> "Call ${step.name}" to step.input.toString()
        is AgentEvent.ToolReturned -> (if (step.isError) "${step.name} failed" else "${step.name} returned") to step.output
        is AgentEvent.Answered -> "Answer" to step.text
        is AgentEvent.Failed -> "Failed" to step.reason
    }
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(
            body,
            style = MaterialTheme.typography.bodySmall,
            color = if (step is AgentEvent.Failed || (step is AgentEvent.ToolReturned && step.isError)) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}
