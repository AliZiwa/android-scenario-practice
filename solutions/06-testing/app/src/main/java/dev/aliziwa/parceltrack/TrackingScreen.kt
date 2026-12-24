package dev.aliziwa.parceltrack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
fun TrackingScreen(viewModel: TrackingViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(topBar = { TopAppBar(title = { Text("ParcelTrack") }) }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = state.number,
                onValueChange = viewModel::onNumberChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Tracking number") },
                singleLine = true,
            )

            Button(onClick = viewModel::track, enabled = !state.loading) {
                Text(if (state.loading) "Checking..." else "Track")
            }

            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            state.parcel?.let { parcel ->
                Text(parcel.number, style = MaterialTheme.typography.labelLarge)
                Text(parcel.status, style = MaterialTheme.typography.headlineSmall)
                Text(parcel.location)
            }
            state.updatedAgo?.let { Text("Updated $it", style = MaterialTheme.typography.bodySmall) }
        }
    }
}
