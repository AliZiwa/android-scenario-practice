package dev.aliziwa.dispatchfeed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(viewModel: FeedViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val zone = ZoneId.systemDefault()

    Scaffold(topBar = { TopAppBar(title = { Text("DispatchFeed") }) }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                statusText(state.status),
                style = MaterialTheme.typography.titleMedium,
                color = if (state.status == ConnectionStatus.Connected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                },
            )
            Text(
                state.lastEventAt?.let { "Last event at ${timeText(it, zone)}" } ?: "No events yet",
                style = MaterialTheme.typography.bodySmall,
            )

            Button(onClick = viewModel::reconnectNow) { Text("Reconnect now") }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.events) { event ->
                    Column {
                        Text(event.text)
                        Text("#${event.id} at ${timeText(event.at, zone)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
