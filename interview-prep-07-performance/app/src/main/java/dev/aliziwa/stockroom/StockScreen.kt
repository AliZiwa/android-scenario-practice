package dev.aliziwa.stockroom

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockScreen(viewModel: StockViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Ask the store for the rows to show.
    val items = viewModel.store.query(state.query, state.sort)

    Scaffold(topBar = { TopAppBar(title = { Text("StockRoom") }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Search name or bin") },
                singleLine = true,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.sort == Sort.NAME,
                    onClick = { viewModel.onSortChanged(Sort.NAME) },
                    label = { Text("By name") },
                )
                FilterChip(
                    selected = state.sort == Sort.QUANTITY,
                    onClick = { viewModel.onSortChanged(Sort.QUANTITY) },
                    label = { Text("By quantity") },
                )
            }

            LazyColumn(modifier = Modifier.weight(1f)) {
                items(items) { item ->
                    StockRow(
                        item = item,
                        selected = item.id == state.selectedId,
                        onClick = { viewModel.onItemSelected(item.id) },
                    )
                }
            }

            val total = items.sumOf { it.quantity.toLong() * it.unitPriceCents }
            Text(
                "${items.size} items, total value ${formatMoney(total)}",
                modifier = Modifier.padding(vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun StockRow(item: StockItem, selected: Boolean, onClick: () -> Unit) {
    val background = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(background)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge)
            Text("${item.id}, bin ${item.bin}", style = MaterialTheme.typography.bodySmall)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("${item.quantity} pcs", style = MaterialTheme.typography.bodyLarge)
            Text(formatMoney(item.unitPriceCents), style = MaterialTheme.typography.bodySmall)
        }
    }
}
