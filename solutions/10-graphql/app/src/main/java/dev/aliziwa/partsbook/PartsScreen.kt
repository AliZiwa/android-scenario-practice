package dev.aliziwa.partsbook

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
fun PartsScreen(viewModel: PartsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(topBar = { TopAppBar(title = { Text("PartsBook") }) }) { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.search, onValueChange = viewModel::onSearchChanged, modifier = Modifier.weight(1f),
                    label = { Text("Search parts") }, singleLine = true,
                )
                Button(onClick = viewModel::search) { Text("Search") }
            }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (state.loading) Text("Loading...", style = MaterialTheme.typography.bodySmall)

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.parts) { part ->
                    Column {
                        Text("${part.number}  ${part.name}", style = MaterialTheme.typography.titleMedium)
                        Text("%.2f  ·  %d in stock  ·  %s".format(part.price, part.stock, part.supplierLabel), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (state.hasMore) {
                    item {
                        Button(onClick = viewModel::loadMore, enabled = !state.loading, modifier = Modifier.fillMaxWidth()) { Text("Load more") }
                    }
                }
            }
        }
    }
}
