package com.roamshield.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roamshield.BuildConfig
import com.roamshield.data.ThemeMode
import com.roamshield.engine.BlockAction
import com.roamshield.engine.PhoneNormalizer
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(vm: AppViewModel, actions: RootActions, modifier: Modifier = Modifier) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val spamSize by vm.spamListSize.collectAsStateWithLifecycle()
    val spamUpdating by vm.spamUpdating.collectAsStateWithLifecycle()
    val guardServiceOn by vm.guardServiceOn.collectAsStateWithLifecycle()
    val e = settings.engine
    var askImport by remember { mutableStateOf(false) }

    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionCard("Lock screen guard", icon = Icons.Filled.Lock) {
            SwitchRow(
                "Guard the lock screen", settings.lockGuard,
                { on ->
                    vm.updateSettings { it.copy(lockGuard = on) }
                    if (on && !guardServiceOn) actions.openAccessibilitySettings()
                },
                supporting = "While the phone is locked, Quick Settings and the power menu close as soon as they open.",
            )
            if (settings.lockGuard) {
                val status = if (guardServiceOn) "Active" else "Needs one more step"
                Text(
                    status,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (guardServiceOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
                if (!guardServiceOn) {
                    Text(
                        "Open Accessibility settings, tap RoamShield lock screen guard and turn it on. " +
                            "If Android says the setting is restricted, open App info for RoamShield, tap the three-dot menu, " +
                            "choose Allow restricted settings, then try again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(onClick = actions.openAccessibilitySettings) { Text("Open Accessibility settings") }
                }
                Text(
                    "A forced restart with the hardware buttons and safe mode can't be blocked by any app. " +
                        "The guard keeps working after a restart, before the phone is first unlocked.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        SectionCard("Appearance", icon = Icons.Filled.Palette) {
            Segmented(ThemeMode.entries, settings.themeMode, {
                when (it) {
                    ThemeMode.SYSTEM -> "System"
                    ThemeMode.LIGHT -> "Light"
                    ThemeMode.DARK -> "Dark"
                }
            }, { m -> vm.updateSettings { it.copy(themeMode = m) } })
            SwitchRow(
                "Match wallpaper colours", settings.dynamicColor,
                { on -> vm.updateSettings { it.copy(dynamicColor = on) } },
                supporting = "Off uses RoamShield's teal colours.",
            )
        }

        SectionCard("Spam list", icon = Icons.Filled.CloudDownload) {
            SwitchRow(
                "Block numbers on the spam list", e.communityEnabled,
                { on -> vm.updateSettings { it.copy(engine = it.engine.copy(communityEnabled = on)) } },
                supporting = "$spamSize entries  ·  checked ${ago(settings.spamList.lastChecked)}",
            )
            if (e.communityEnabled) {
                Text("Blocked calls show in your call log as blocked.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Segmented(BlockAction.entries, e.communityAction, ::blockActionLabel, { a ->
                    vm.updateSettings { it.copy(engine = it.engine.copy(communityAction = a)) }
                })
            }
            if (settings.spamList.lastError.isNotBlank()) {
                Text("Last update failed: ${settings.spamList.lastError}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            TextButton(onClick = { vm.updateSpamList() }, enabled = !spamUpdating) { Text(if (spamUpdating) "Updating…" else "Update now") }
        }

        SectionCard("Spam score", icon = Icons.Filled.Insights) {
            SwitchRow(
                "Score unknown numbers", e.aiEnabled,
                { on -> vm.updateSettings { it.copy(engine = it.engine.copy(aiEnabled = on)) } },
                supporting = "Runs on this phone. Uses the number's series, how often it called, the network's caller ID check and your Spam marks.",
            )
            if (e.aiEnabled) {
                ThresholdSlider("Block at", e.blockThreshold, 0.5f..0.99f) { v ->
                    vm.updateSettings { s -> s.copy(engine = s.engine.copy(blockThreshold = v, warnThreshold = minOf(s.engine.warnThreshold, v))) }
                }
                ThresholdSlider("Warn at", e.warnThreshold, 0.3f..0.95f) { v ->
                    vm.updateSettings { s -> s.copy(engine = s.engine.copy(warnThreshold = minOf(v, s.engine.blockThreshold))) }
                }
                Text("When the score blocks a call", style = MaterialTheme.typography.labelLarge)
                Segmented(BlockAction.entries, e.aiBlockAction, ::blockActionLabel, { a ->
                    vm.updateSettings { it.copy(engine = it.engine.copy(aiBlockAction = a)) }
                })
            }
        }

        SectionCard("Roaming", icon = Icons.Filled.Public) {
            Text("When strict roaming blocks a call", style = MaterialTheme.typography.labelLarge)
            Segmented(BlockAction.entries, e.strictRoamingAction, ::blockActionLabel, { a ->
                vm.updateSettings { it.copy(engine = it.engine.copy(strictRoamingAction = a)) }
            })
            SwitchRow(
                "Block hidden numbers", e.blockHiddenNumbers,
                { on -> vm.updateSettings { it.copy(engine = it.engine.copy(blockHiddenNumbers = on)) } },
                supporting = "Calls that show no number. Strict roaming always blocks these.",
            )
            HomeRegionField(settings.homeRegionOverride, vm.homeRegion(settings)) { region ->
                vm.updateSettings { it.copy(homeRegionOverride = region) }
            }
        }

        SectionCard("Notifications", icon = Icons.Filled.Notifications) {
            SwitchRow("Blocked and silenced calls", settings.notifyBlocked, { on -> vm.updateSettings { it.copy(notifyBlocked = on) } })
            SwitchRow("Possible spam warnings", settings.notifyWarned, { on -> vm.updateSettings { it.copy(notifyWarned = on) } })
            SwitchRow(
                "Label other unknown callers", settings.notifyAllowedUnknown,
                { on -> vm.updateSettings { it.copy(notifyAllowedUnknown = on) } },
                supporting = "Shows the number's series while it rings.",
            )
        }

        SectionCard("Backup", icon = Icons.Filled.SaveAlt) {
            ClickRow(Icons.Filled.FileUpload, "Export rules", "Save all rules to a JSON file", actions.exportRules)
            ClickRow(Icons.Filled.FileDownload, "Import rules", "Load rules from a JSON file") { askImport = true }
        }

        SectionCard("About", icon = Icons.Filled.Info) {
            Text("RoamShield ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
            Text(
                "Every call decision is made on this phone with no network. RoamShield never reads your contacts, " +
                    "call log or messages. It only goes online to download the spam list.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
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

/** Slider that only saves when the finger lifts, so it moves smoothly. */
@Composable
private fun ThresholdSlider(label: String, value: Double, range: ClosedFloatingPointRange<Float>, onCommit: (Double) -> Unit) {
    var local by remember { mutableFloatStateOf(value.toFloat()) }
    LaunchedEffect(value) { local = value.toFloat() }
    Text("$label ${(local * 100).roundToInt()}% or more", style = MaterialTheme.typography.bodyMedium)
    Slider(
        value = local,
        onValueChange = { local = it },
        onValueChangeFinished = { onCommit((local * 100).roundToInt() / 100.0) },
        valueRange = range,
    )
}

@Composable
private fun ClickRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, supporting: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { Icon(icon, contentDescription = null) },
        headlineContent = { Text(title) },
        supportingContent = { Text(supporting) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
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
        label = { Text("Home country") },
        placeholder = { Text("From SIM: $effective") },
        supportingText = {
            Text(if (valid) "Numbers without + are read as $effective numbers (+${PhoneNormalizer.countryCodeFor(effective)})." else "Use a 2 letter code such as IN.")
        },
        isError = !valid,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun blockActionLabel(a: BlockAction) = if (a == BlockAction.REJECT) "Reject" else "Silence"
