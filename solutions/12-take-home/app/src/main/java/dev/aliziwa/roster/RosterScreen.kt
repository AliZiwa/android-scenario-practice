package dev.aliziwa.roster

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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

/**
 * The one screen. It draws the state and reports taps; every decision is in the ViewModel or in
 * `RosterRules.kt`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RosterScreen(viewModel: RosterViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(topBar = { TopAppBar(title = { Text("OnCallRoster") }) }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Switch(checked = state.simulateOffline, onCheckedChange = viewModel::onSimulateOffline)
                Text("Simulate offline", style = MaterialTheme.typography.bodySmall)
            }

            when (val list = state.list) {
                RosterList.Loading -> Text("Loading...", style = MaterialTheme.typography.bodySmall)
                is RosterList.Failed -> {
                    Text(list.message, color = MaterialTheme.colorScheme.error)
                    Button(onClick = viewModel::load) { Text("Retry") }
                }
                is RosterList.Ready -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list.rows, key = { it.shift.id }) { row ->
                        ShiftCard(
                            row = row,
                            onRequestSwap = { viewModel.startSwap(row.shift.id) },
                            onColleagueChanged = { viewModel.onColleagueChanged(row.shift.id, it) },
                            onSend = { viewModel.send(row.shift.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShiftCard(
    row: ShiftRow,
    onRequestSwap: () -> Unit,
    onColleagueChanged: (String) -> Unit,
    onSend: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(dayLabel(row.shift.date), style = MaterialTheme.typography.labelLarge)
            Text("${row.shift.start} to ${row.shift.end}", style = MaterialTheme.typography.bodyMedium)

            when (val swap = row.swap) {
                SwapState.NotSwappable -> Unit
                SwapState.Available -> Button(onClick = onRequestSwap) { Text("Request swap") }
                is SwapState.Editing -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = swap.colleague,
                        onValueChange = onColleagueChanged,
                        modifier = Modifier.weight(1f),
                        label = { Text("Colleague") },
                        singleLine = true,
                    )
                    Button(onClick = onSend, enabled = swap.colleague.isNotBlank()) { Text("Send") }
                }
                SwapState.Requested -> Text("Swap requested", style = MaterialTheme.typography.bodyMedium)
            }

            row.message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
