package dev.aliziwa.expenses

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClaimsScreen(viewModel: ClaimsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    val context = LocalContext.current
    LaunchedEffect(Unit) { viewModel.attach(context) }

    Scaffold(topBar = { TopAppBar(title = { Text("ExpenseClaim") }) }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = state.amountText,
                onValueChange = viewModel::onAmountChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Amount (EUR)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Category.entries.forEach { category ->
                    FilterChip(
                        selected = state.category == category,
                        onClick = { viewModel.onCategoryChanged(category) },
                        label = { Text(category.label) },
                    )
                }
            }

            OutlinedTextField(
                value = state.receiptNote,
                onValueChange = viewModel::onReceiptNoteChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Receipt note") },
                singleLine = true,
            )

            Button(onClick = viewModel::submit) { Text("Submit") }
            if (state.submitting) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            HorizontalDivider()
            Text("Total: ${state.claims.sumOf { it.amount }} EUR", style = MaterialTheme.typography.titleMedium)

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.claims, key = { it.id }) { claim -> ClaimRow(claim) }
            }
        }
    }
}

@Composable
private fun ClaimRow(claim: Claim) {
    Column {
        Text("${claim.category.label}: ${claim.amount} EUR", style = MaterialTheme.typography.bodyLarge)
        if (claim.receiptNote.isNotEmpty()) Text(claim.receiptNote, style = MaterialTheme.typography.bodyMedium)
        Text("${claim.id}, ${claim.status}", style = MaterialTheme.typography.bodySmall)
    }
}
