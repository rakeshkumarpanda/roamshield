package com.roamshield.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roamshield.data.ScreenedCallEntity
import com.roamshield.engine.DecisionSource

@Composable
fun HistoryScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val calls by vm.history.collectAsStateWithLifecycle()
    var expanded by remember { mutableLongStateOf(-1L) }
    var seriesFor by remember { mutableStateOf<ScreenedCallEntity?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    Box(modifier.fillMaxSize()) {
        if (calls.isEmpty()) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("No screened calls yet", style = MaterialTheme.typography.titleMedium)
                Text("Calls from numbers outside your contacts appear here with the decision and the reason.")
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${calls.size} calls", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                        TextButton(onClick = { confirmClear = true }) { Text("Clear history") }
                    }
                }
                items(calls, key = { it.id }) { call ->
                    CallRow(
                        call = call,
                        expanded = expanded == call.id,
                        onClick = { expanded = if (expanded == call.id) -1L else call.id },
                        vm = vm,
                        onBlockSeries = { seriesFor = call },
                    )
                }
            }
        }
    }

    seriesFor?.let { call ->
        val options = vm.seriesOptions(call.number)
        AlertDialog(
            onDismissRequest = { seriesFor = null },
            title = { Text("Block a series") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Every number that starts with the prefix you pick is rejected. A shorter prefix blocks more numbers.")
                    options.forEach { prefix ->
                        TextButton(onClick = { vm.blockSeries(prefix); seriesFor = null }) { Text("Block $prefix…") }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { seriesFor = null }) { Text("Cancel") } },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear all history?") },
            text = { Text("This also resets the call counts the spam score uses. Your rules stay.") },
            confirmButton = { TextButton(onClick = { vm.clearHistory(); confirmClear = false }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CallRow(
    call: ScreenedCallEntity,
    expanded: Boolean,
    onClick: () -> Unit,
    vm: AppViewModel,
    onBlockSeries: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    call.number.ifEmpty { "Hidden number" },
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(verdictWord(call.verdict), color = verdictColor(call.verdict), fontWeight = FontWeight.Bold)
            }
            val why = buildString {
                append(call.reason)
                if (call.source == DecisionSource.STRICT_ROAMING.name || call.roaming) append("  ·  roaming")
            }
            Text(why, style = MaterialTheme.typography.bodyMedium)
            Text(formatTime(call.time), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (expanded) {
                call.aiScore?.let { Text("Spam score ${(it * 100).toInt()}%", style = MaterialTheme.typography.bodySmall) }
                call.aiReasons.lines().filter { it.isNotBlank() }.forEach {
                    Text("• $it", style = MaterialTheme.typography.bodySmall)
                }
                if (call.number.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.blockNumber(call.number) }) { Text("Block number") }
                        OutlinedButton(onClick = onBlockSeries) { Text("Block series") }
                        OutlinedButton(onClick = { vm.allowNumber(call.number) }) { Text("Always allow") }
                        OutlinedButton(onClick = { vm.feedback(call, spam = true) }) { Text("Spam") }
                        OutlinedButton(onClick = { vm.feedback(call, spam = false) }) { Text("Not spam") }
                    }
                }
            }
        }
    }
}
