package com.roamshield.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roamshield.data.RoamingMode
import com.roamshield.engine.Rule
import com.roamshield.engine.RuleAction
import com.roamshield.engine.RuleType

@Composable
fun HomeScreen(vm: AppViewModel, actions: RootActions, onOpenRules: () -> Unit, modifier: Modifier = Modifier) {
    val roleHeld by vm.roleHeld.collectAsStateWithLifecycle()
    val notificationsAllowed by vm.notificationsAllowed.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val network by vm.network.collectAsStateWithLifecycle()
    val rules by vm.rules.collectAsStateWithLifecycle()
    val blockedToday by vm.blockedToday.collectAsStateWithLifecycle()
    val blockedWeek by vm.blockedWeek.collectAsStateWithLifecycle()
    val roaming = vm.isRoaming(settings)

    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionCard(if (roleHeld) "Protection is on" else "Protection is off") {
            if (roleHeld) {
                Text("RoamShield screens every call from numbers that are not in your contacts.")
                Text("Blocked today: $blockedToday    This week: $blockedWeek", fontWeight = FontWeight.Medium)
            } else {
                Text("RoamShield is not your \"Caller ID and spam\" app yet, so it cannot screen calls.")
                Button(onClick = actions.requestRole, modifier = Modifier.fillMaxWidth()) { Text("Turn on call screening") }
                Text(
                    "You can also set it in Settings, Apps, Default apps, Caller ID and spam app.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (!notificationsAllowed) {
                OutlinedButton(onClick = actions.requestNotifications, modifier = Modifier.fillMaxWidth()) {
                    Text("Allow notifications for call labels")
                }
            }
        }

        SectionCard("Roaming") {
            val where = buildString {
                append("SIM: ").append(network.simCountry.ifEmpty { "unknown" })
                append("   Network: ").append(network.networkCountry.ifEmpty { "unknown" })
                if (network.networkRoaming) append(" (roaming)")
            }
            Text(where, style = MaterialTheme.typography.bodySmall)
            Text(
                if (roaming) "Roaming rules are active" else "Home rules are active",
                fontWeight = FontWeight.Medium,
                color = if (roaming) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            ChoiceChips(
                options = RoamingMode.entries,
                selected = settings.roamingMode,
                label = {
                    when (it) {
                        RoamingMode.AUTO -> "Detect"
                        RoamingMode.ALWAYS_ON -> "Always roaming"
                        RoamingMode.OFF -> "Never roaming"
                    }
                },
                onSelect = { mode -> vm.updateSettings { it.copy(roamingMode = mode) } },
            )
            LabeledSwitch(
                label = "Strict roaming",
                checked = settings.engine.strictRoaming,
                onChange = { on -> vm.updateSettings { it.copy(engine = it.engine.copy(strictRoaming = on)) } },
                help = "While roaming, block every unknown number unless an allow rule covers it. Contacts still ring.",
            )
        }

        if (rules.isEmpty()) {
            SectionCard("Quick start") {
                Text("Add a first rule. You can change or remove it later.")
                OutlinedButton(
                    onClick = {
                        vm.saveRule(Rule(name = "Telemarketing 140 series", type = RuleType.PREFIX, value = "+91140", action = RuleAction.REJECT))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Block India's 140 telemarketing series") }
                OutlinedButton(
                    onClick = {
                        vm.saveRule(Rule(name = "UAE numbers", type = RuleType.COUNTRY, value = "+971", action = RuleAction.ALLOW))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Always allow UAE numbers (+971)") }
                TextButton(onClick = onOpenRules) { Text("Write my own rule") }
            }
        }

        TestNumberCard(vm)
    }
}

@Composable
private fun TestNumberCard(vm: AppViewModel) {
    var number by rememberSaveable { mutableStateOf("") }
    val result by vm.testResult.collectAsStateWithLifecycle()

    SectionCard("Test a number") {
        Text("See what RoamShield would do if this number called now. Nothing is saved.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            value = number,
            onValueChange = { number = it; vm.clearTest() },
            label = { Text("Phone number") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.testNumber(number, null) }, enabled = number.isNotBlank()) { Text("Check") }
            OutlinedButton(onClick = { vm.testNumber(number, true) }, enabled = number.isNotBlank()) { Text("As if roaming") }
        }
        result?.let { r ->
            val d = r.decision
            Text(d.label, color = verdictColor(d.verdict.name), fontWeight = FontWeight.Bold)
            Text("Read as ${d.number?.e164 ?: "hidden number"}. Decided in ${r.elapsedMs} ms.", style = MaterialTheme.typography.bodySmall)
            d.score?.let { s ->
                Text("Spam score ${s.percent}%", style = MaterialTheme.typography.bodySmall)
                s.reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
