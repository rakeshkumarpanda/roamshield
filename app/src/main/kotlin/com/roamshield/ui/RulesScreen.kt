@file:OptIn(ExperimentalMaterial3Api::class)

package com.roamshield.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Rule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roamshield.engine.ActiveIn
import com.roamshield.engine.Rule
import com.roamshield.engine.RuleAction
import com.roamshield.engine.RuleSet

private enum class RuleFilter(val label: String) { ALL("All"), BLOCK("Block"), ALLOW("Allow"), ROAMING("Roaming") }

@Composable
fun RulesScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val rules by vm.rules.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Rule?>(null) }
    var creating by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(RuleFilter.ALL) }
    val region = vm.homeRegion(settings)

    val shown = rules.filter {
        when (filter) {
            RuleFilter.ALL -> true
            RuleFilter.BLOCK -> it.action != RuleAction.ALLOW
            RuleFilter.ALLOW -> it.action == RuleAction.ALLOW
            RuleFilter.ROAMING -> it.activeIn == ActiveIn.ROAMING_ONLY
        }
    }

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 4.dp)) {
                    RuleFilter.entries.forEach { f ->
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label, maxLines = 1, softWrap = false) })
                    }
                }
            }
            if (shown.isEmpty()) {
                item {
                    EmptyState(
                        Icons.Filled.Rule,
                        if (rules.isEmpty()) "No rules yet" else "No rules here",
                        "Block a series such as +91 140, a country code or one number. Allow rules make sure a number always rings.",
                    )
                }
            }
            items(shown, key = { it.id }) { rule ->
                RuleCard(rule, region, onClick = { editing = rule }, onToggle = { vm.setRuleEnabled(rule, it) })
            }
        }
        ExtendedFloatingActionButton(
            onClick = { creating = true },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("New rule") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    if (creating || editing != null) {
        RuleEditorSheet(
            initial = editing,
            homeRegion = region,
            onDismiss = { creating = false; editing = null },
            onSave = { vm.saveRule(it); creating = false; editing = null },
            onDelete = { vm.deleteRule(it); editing = null },
        )
    }
}

@Composable
private fun RuleCard(rule: Rule, region: String, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.large,
    ) {
        ListItem(
            modifier = Modifier.clickable(onClick = onClick),
            leadingContent = { StatusAvatar(statusOf(rule.action)) },
            headlineContent = { Text(rule.name, maxLines = 1) },
            supportingContent = {
                val preview = RuleSet.preview(rule.type, rule.value, region) ?: "Cannot read \"${rule.value}\". This rule never matches."
                val tags = buildList {
                    add(rule.action.label())
                    add(rule.type.label())
                    if (rule.activeIn != ActiveIn.ALWAYS) add(rule.activeIn.label())
                    rule.timeWindow?.let { add(it.label()) }
                }.joinToString("  ·  ")
                Text("$preview\n$tags", maxLines = 2)
            },
            trailingContent = { Switch(checked = rule.enabled, onCheckedChange = onToggle) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}
