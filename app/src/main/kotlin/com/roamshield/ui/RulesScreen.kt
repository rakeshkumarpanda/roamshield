package com.roamshield.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roamshield.engine.ActiveIn
import com.roamshield.engine.Rule
import com.roamshield.engine.RuleAction
import com.roamshield.engine.RuleSet
import com.roamshield.ui.theme.AllowGreen
import com.roamshield.ui.theme.BlockedRed
import com.roamshield.ui.theme.WarnAmber

@Composable
fun RulesScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val rules by vm.rules.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Rule?>(null) }
    var creating by remember { mutableStateOf(false) }
    val region = vm.homeRegion(settings)

    Box(modifier.fillMaxSize()) {
        if (rules.isEmpty()) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("No rules yet", style = MaterialTheme.typography.titleMedium)
                Text("Add a series such as +91 140 to reject every telemarketing call, or an allow rule for numbers that must always ring.")
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(rules, key = { it.id }) { rule ->
                RuleRow(rule, region, onClick = { editing = rule }, onToggle = { vm.setRuleEnabled(rule, it) })
            }
        }
        ExtendedFloatingActionButton(
            onClick = { creating = true },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("Add rule") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    if (creating || editing != null) {
        RuleEditorDialog(
            initial = editing,
            homeRegion = region,
            onDismiss = { creating = false; editing = null },
            onSave = { vm.saveRule(it); creating = false; editing = null },
            onDelete = { vm.deleteRule(it); editing = null },
        )
    }
}

@Composable
private fun RuleRow(rule: Rule, region: String, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(rule.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    RuleSet.preview(rule.type, rule.value, region) ?: "Cannot read \"${rule.value}\". This rule never matches.",
                    style = MaterialTheme.typography.bodySmall,
                )
                val color = when (rule.action) {
                    RuleAction.ALLOW -> AllowGreen
                    RuleAction.SILENCE -> WarnAmber
                    RuleAction.REJECT -> BlockedRed
                }
                val extra = buildList {
                    add(rule.type.label())
                    if (rule.activeIn != ActiveIn.ALWAYS) add(rule.activeIn.label())
                    rule.timeWindow?.let { add(it.label()) }
                }.joinToString("  ·  ")
                Text("${rule.action.label()}  ·  $extra", color = color, style = MaterialTheme.typography.labelMedium)
            }
            Switch(checked = rule.enabled, onCheckedChange = onToggle)
        }
    }
}
