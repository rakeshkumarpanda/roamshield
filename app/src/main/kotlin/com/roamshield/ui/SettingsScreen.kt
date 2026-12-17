package com.roamshield.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roamshield.BuildConfig
import com.roamshield.engine.BlockAction
import com.roamshield.engine.PhoneNormalizer
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(vm: AppViewModel, actions: RootActions, modifier: Modifier = Modifier) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val e = settings.engine
    var askImport by remember { mutableStateOf(false) }

    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionCard("Spam score") {
            LabeledSwitch(
                "Score unknown numbers", e.aiEnabled,
                { on -> vm.updateSettings { it.copy(engine = it.engine.copy(aiEnabled = on)) } },
                help = "Runs on this phone. Uses the number's series, how often that series called, the network's caller ID check and your Spam or Not spam marks.",
            )
            if (e.aiEnabled) {
                Text("Block at ${(e.blockThreshold * 100).roundToInt()}% or more")
                Slider(
                    value = e.blockThreshold.toFloat(),
                    onValueChange = { v -> vm.updateSettings { s -> s.copy(engine = s.engine.copy(blockThreshold = round2(v), warnThreshold = minOf(s.engine.warnThreshold, round2(v)))) } },
                    valueRange = 0.5f..0.99f,
                )
                Text("Warn at ${(e.warnThreshold * 100).roundToInt()}% or more")
                Slider(
                    value = e.warnThreshold.toFloat(),
                    onValueChange = { v -> vm.updateSettings { s -> s.copy(engine = s.engine.copy(warnThreshold = minOf(round2(v), s.engine.blockThreshold))) } },
                    valueRange = 0.3f..0.95f,
                )
                Text("When the score blocks a call", style = MaterialTheme.typography.labelLarge)
                ChoiceChips(BlockAction.entries, e.aiBlockAction, ::blockActionLabel) { a ->
                    vm.updateSettings { it.copy(engine = it.engine.copy(aiBlockAction = a)) }
                }
            }
        }

        SectionCard("Roaming") {
            Text("When strict roaming blocks a call", style = MaterialTheme.typography.labelLarge)
            ChoiceChips(BlockAction.entries, e.strictRoamingAction, ::blockActionLabel) { a ->
                vm.updateSettings { it.copy(engine = it.engine.copy(strictRoamingAction = a)) }
            }
            LabeledSwitch(
                "Block hidden numbers", e.blockHiddenNumbers,
                { on -> vm.updateSettings { it.copy(engine = it.engine.copy(blockHiddenNumbers = on)) } },
                help = "Calls that show no number. Strict roaming always blocks these.",
            )
            HomeRegionField(settings.homeRegionOverride, vm.homeRegion(settings)) { region ->
                vm.updateSettings { it.copy(homeRegionOverride = region) }
            }
        }

        SectionCard("Notifications") {
            LabeledSwitch("Blocked and silenced calls", settings.notifyBlocked, { on -> vm.updateSettings { it.copy(notifyBlocked = on) } })
            LabeledSwitch("Possible spam warnings", settings.notifyWarned, { on -> vm.updateSettings { it.copy(notifyWarned = on) } })
            LabeledSwitch(
                "Label other unknown callers", settings.notifyAllowedUnknown,
                { on -> vm.updateSettings { it.copy(notifyAllowedUnknown = on) } },
                help = "Shows the number's series while it rings.",
            )
        }

        SectionCard("Backup") {
            Text("Save your rules to a JSON file, or load them back.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = actions.exportRules) { Text("Export rules") }
                OutlinedButton(onClick = { askImport = true }) { Text("Import rules") }
            }
        }

        SectionCard("About") {
            Text("RoamShield ${BuildConfig.VERSION_NAME}")
            Text(
                "Every call decision is made on this phone with no network. RoamShield does not read your contacts, " +
                    "call log or messages, and sends nothing to any server.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    if (askImport) {
        AlertDialog(
            onDismissRequest = { askImport = false },
            title = { Text("Import rules") },
            text = { Text("Add the rules from the file to your current rules, or replace all current rules with them?") },
            confirmButton = { TextButton(onClick = { askImport = false; actions.importRules(false) }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { askImport = false; actions.importRules(true) }) { Text("Replace all") } },
        )
    }
}

@Composable
private fun HomeRegionField(override: String, effective: String, onChange: (String) -> Unit) {
    var text by remember { mutableStateOf(override) }
    LaunchedEffect(override) { text = override }
    val valid = text.isBlank() || (text.length == 2 && PhoneNormalizer.countryCodeFor(text) != 0)
    OutlinedTextField(
        value = text,
        onValueChange = { v ->
            text = v.uppercase().take(2)
            if (text.isBlank() || (text.length == 2 && PhoneNormalizer.countryCodeFor(text) != 0)) onChange(text)
        },
        label = { Text("Home country (2 letters)") },
        placeholder = { Text("From SIM: $effective") },
        supportingText = {
            Text(if (valid) "Numbers without + are read as numbers from $effective (+${PhoneNormalizer.countryCodeFor(effective)})." else "Use a 2 letter code such as IN.")
        },
        isError = !valid,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun blockActionLabel(a: BlockAction) = if (a == BlockAction.REJECT) "Reject" else "Silence"

private fun round2(v: Float): Double = (v * 100).roundToInt() / 100.0
