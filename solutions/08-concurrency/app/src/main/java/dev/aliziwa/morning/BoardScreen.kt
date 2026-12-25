package dev.aliziwa.morning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardScreen(viewModel: BoardViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(topBar = { TopAppBar(title = { Text("MorningBoard") }) }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = viewModel::refresh) { Text("Refresh") }
                Switch(checked = state.simulateWeatherDown, onCheckedChange = viewModel::onSimulateWeatherDown)
                Text("Simulate weather outage", style = MaterialTheme.typography.bodySmall)
            }

            SectionCard("Technician") {
                SectionBody(state.profile) { profile ->
                    Text("${profile.name}, ${profile.van}", style = MaterialTheme.typography.headlineSmall)
                }
            }

            SectionCard("Today's jobs") {
                SectionBody(state.jobs) { jobs ->
                    Text(jobsHeadline(jobs), style = MaterialTheme.typography.bodyMedium)
                    jobs.forEach { job -> JobRow(job) }
                }
            }

            SectionCard("Weather") {
                SectionBody(state.weather) { weather ->
                    val text = "${weather.temperatureC}°C, ${weather.condition}"
                    Text(text, style = MaterialTheme.typography.headlineSmall)
                }
            }
        }
    }
}

/** Fix 2. Each section draws its own state: a loading line, an error line, or its content. */
@Composable
private fun <T> SectionBody(section: Section<T>, ready: @Composable (T) -> Unit) {
    when (section) {
        Section.Loading -> Text("Loading...", style = MaterialTheme.typography.bodySmall)
        is Section.Failed -> Text(section.message, color = MaterialTheme.colorScheme.error)
        is Section.Ready -> ready(section.value)
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            content()
        }
    }
}

@Composable
private fun JobRow(job: Job) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(job.time, style = MaterialTheme.typography.bodyMedium)
        Column {
            Text(job.customer, style = MaterialTheme.typography.bodyMedium)
            Text(job.address, style = MaterialTheme.typography.bodySmall)
        }
    }
}
