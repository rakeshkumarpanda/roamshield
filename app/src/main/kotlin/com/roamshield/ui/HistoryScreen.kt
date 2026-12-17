@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.roamshield.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roamshield.data.ScreenedCallEntity
import com.roamshield.engine.DecisionSource

private enum class CallFilter(val label: String) { ALL("All"), BLOCKED("Blocked"), RANG("Rang") }

@Composable
fun HistoryScreen(vm: AppViewModel, actions: RootActions, modifier: Modifier = Modifier) {
    val calls by vm.history.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<ScreenedCallEntity?>(null) }
    var seriesFor by remember { mutableStateOf<ScreenedCallEntity?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(CallFilter.ALL) }

    val shown = calls.filter {
        when (filter) {
            CallFilter.ALL -> true
            CallFilter.BLOCKED -> it.verdict == "REJECT" || it.verdict == "SILENCE"
            CallFilter.RANG -> it.verdict == "ALLOW" || it.verdict == "WARN"
        }
    }
    val groups = shown.groupBy { dayLabel(it.time) }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CallFilter.entries.forEach { f ->
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label, maxLines = 1, softWrap = false) })
                    }
                }
                if (calls.isNotEmpty()) {
                    IconButton(onClick = { confirmClear = true }) { Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear history") }
                }
            }
        }
        if (shown.isEmpty()) {
            item {
                EmptyState(
                    Icons.Filled.History,
                    "No screened calls yet",
                    "Calls from numbers outside your contacts appear here with what RoamShield did and why.",
                )
            }
        }
        groups.forEach { (day, dayCalls) ->
            stickyHeader(key = "h-$day") {
                Text(
                    day,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                        .padding(start = 20.dp, top = 12.dp, bottom = 4.dp),
                )
            }
            items(dayCalls, key = { it.id }) { call ->
                ListItem(
                    modifier = Modifier.clickable { selected = call },
                    leadingContent = { StatusAvatar(statusOf(call.verdict, call.source == DecisionSource.ALLOW_RULE.name)) },
                    headlineContent = { Text(call.callerName ?: call.number.ifEmpty { "Hidden number" }, maxLines = 1) },
                    supportingContent = {
                        Text(
                            buildString {
                                if (call.callerName != null) append(call.number).append("  ·  ")
                                append(call.reason)
                                if (call.roaming) append("  ·  roaming")
                            },
                            maxLines = 1,
                        )
                    },
                    trailingContent = {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(formatTime(call.time), style = MaterialTheme.typography.labelMedium)
                            Text(
                                verdictWord(call.verdict),
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor(statusOf(call.verdict, call.source == DecisionSource.ALLOW_RULE.name)),
                            )
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                )
            }
        }
    }

    selected?.let { call ->
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
                ListItem(
                    leadingContent = { StatusAvatar(statusOf(call.verdict, call.source == DecisionSource.ALLOW_RULE.name), 48.dp) },
                    headlineContent = { Text(call.callerName ?: call.number.ifEmpty { "Hidden number" }, style = MaterialTheme.typography.titleLarge) },
                    supportingContent = {
                        Text("${verdictWord(call.verdict)}  ·  ${call.reason}\n${formatDateTime(call.time)}${if (call.roaming) "  ·  roaming" else ""}")
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                call.aiScore?.let {
                    Text(
                        "Spam score ${(it * 100).toInt()}%" + call.aiReasons.lines().filter { l -> l.isNotBlank() }.joinToString("") { l -> "\n•  $l" },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                    )
                }
                if (call.number.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    SheetAction(Icons.Filled.PersonSearch, "Look up this number") { actions.openLookup(call.number); selected = null }
                    SheetAction(Icons.Filled.Block, "Block this number") { vm.blockNumber(call.number); selected = null }
                    SheetAction(Icons.Filled.ViewModule, "Block a series…") { seriesFor = call; selected = null }
                    SheetAction(Icons.Filled.CheckCircle, "Always allow") { vm.allowNumber(call.number); selected = null }
                    SheetAction(Icons.Filled.ThumbDown, "Mark as spam") { vm.feedback(call, spam = true); selected = null }
                    SheetAction(Icons.Filled.ThumbUp, "Mark as not spam") { vm.feedback(call, spam = false); selected = null }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    seriesFor?.let { call ->
        val options = vm.seriesOptions(call.number)
        AlertDialog(
            onDismissRequest = { seriesFor = null },
            title = { Text("Block a series") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Every number that starts with the prefix you pick is rejected. A shorter prefix blocks more numbers.")
                    options.forEach { prefix ->
                        TextButton(onClick = { vm.blockSeries(prefix); seriesFor = null }) { Text("$prefix…") }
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

@Composable
private fun SheetAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp),
        leadingContent = { Icon(icon, contentDescription = null) },
        headlineContent = { Text(label) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
