package com.roamshield.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roamshield.data.RoamingMode
import com.roamshield.engine.Rule
import com.roamshield.engine.RuleAction
import com.roamshield.engine.RuleType

@Composable
fun HomeScreen(vm: AppViewModel, actions: RootActions, onTab: (Int) -> Unit, modifier: Modifier = Modifier) {
    val roleHeld by vm.roleHeld.collectAsStateWithLifecycle()
    val notificationsAllowed by vm.notificationsAllowed.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val network by vm.network.collectAsStateWithLifecycle()
    val rules by vm.rules.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val blockedToday by vm.blockedToday.collectAsStateWithLifecycle()
    val blockedWeek by vm.blockedWeek.collectAsStateWithLifecycle()
    val spamSize by vm.spamListSize.collectAsStateWithLifecycle()
    val spamUpdating by vm.spamUpdating.collectAsStateWithLifecycle()
    val roaming = vm.isRoaming(settings)

    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ProtectionHero(roleHeld, blockedToday, actions.requestRole)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("Blocked this week", blockedWeek.toString(), Modifier.weight(1f))
            StatTile("Active rules", rules.count { it.enabled }.toString(), Modifier.weight(1f))
            StatTile("Spam list", spamSize.toString(), Modifier.weight(1f))
        }

        if (!notificationsAllowed) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer), shape = MaterialTheme.shapes.large) {
                ListItem(
                    leadingContent = { Icon(Icons.Filled.NotificationsActive, contentDescription = null) },
                    headlineContent = { Text("Turn on call labels") },
                    supportingContent = { Text("See \"Blocked: Telemarketing 140 series\" each time a call is stopped.") },
                    trailingContent = { TextButton(onClick = actions.requestNotifications) { Text("Allow") } },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }

        SectionCard("Roaming", icon = if (roaming) Icons.Filled.FlightTakeoff else Icons.Filled.Public) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (roaming) "Roaming rules are on" else "Home rules are on",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (roaming) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        "SIM ${network.simCountry.ifEmpty { "unknown" }}  ·  network ${network.networkCountry.ifEmpty { "unknown" }}" +
                            if (network.networkRoaming) "  ·  roaming" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Segmented(
                options = RoamingMode.entries,
                selected = settings.roamingMode,
                label = {
                    when (it) {
                        RoamingMode.AUTO -> "Detect"
                        RoamingMode.ALWAYS_ON -> "Roaming"
                        RoamingMode.OFF -> "At home"
                    }
                },
                onSelect = { mode -> vm.updateSettings { it.copy(roamingMode = mode) } },
            )
            SwitchRow(
                title = "Strict roaming",
                checked = settings.engine.strictRoaming,
                onChange = { on -> vm.updateSettings { it.copy(engine = it.engine.copy(strictRoaming = on)) } },
                supporting = "While roaming, only contacts and allow rules ring.",
            )
        }

        SectionCard("Spam list", icon = Icons.Filled.CloudDownload) {
            val st = settings.spamList
            Text(
                buildString {
                    append(if (spamSize == 1) "1 entry" else "$spamSize entries")
                    append("  ·  checked ").append(ago(st.lastChecked))
                    if (st.lastError.isNotBlank()) append("  ·  last try failed")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Updates by itself whenever the phone is online. Calls are checked against the saved copy, so it also works offline.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(onClick = { vm.updateSpamList() }, enabled = !spamUpdating) {
                if (spamUpdating) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.size(8.dp))
                Text(if (spamUpdating) "Updating" else "Update now")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShortcutTile("Look up a number", Icons.Filled.PersonSearch, Modifier.weight(1f)) { onTab(MainActivity.TAB_LOOKUP) }
            ShortcutTile("Add a rule", Icons.Filled.Add, Modifier.weight(1f)) { onTab(MainActivity.TAB_RULES) }
        }

        if (rules.isEmpty()) {
            SectionCard("Quick start") {
                Text("Add a first rule. You can change or remove it later.", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(
                    onClick = { vm.saveRule(Rule(name = "Telemarketing 140 series", type = RuleType.PREFIX, value = "+91140", action = RuleAction.REJECT)) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Block India's 140 telemarketing series") }
                OutlinedButton(
                    onClick = { vm.saveRule(Rule(name = "UAE numbers", type = RuleType.COUNTRY, value = "+971", action = RuleAction.ALLOW)) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Always allow UAE numbers (+971)") }
            }
        }

        if (history.isNotEmpty()) {
            SectionCard("Recent calls") {
                history.take(3).forEach { call ->
                    ListItem(
                        leadingContent = { StatusAvatar(statusOf(call.verdict, call.source == "ALLOW_RULE")) },
                        headlineContent = { Text(call.callerName ?: call.number.ifEmpty { "Hidden number" }, maxLines = 1) },
                        supportingContent = { Text("${verdictWord(call.verdict)}  ·  ${call.reason}", maxLines = 1) },
                        trailingContent = { Text(ago(call.time), style = MaterialTheme.typography.labelSmall) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
                TextButton(onClick = { onTab(MainActivity.TAB_HISTORY) }) {
                    Text("See all")
                    Spacer(Modifier.size(4.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ProtectionHero(on: Boolean, blockedToday: Int, requestRole: () -> Unit) {
    val container = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
    val onContainer = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
    Card(
        colors = CardDefaults.cardColors(containerColor = container, contentColor = onContainer),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(onContainer.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (on) Icons.Filled.VerifiedUser else Icons.Filled.GppBad, contentDescription = null, modifier = Modifier.size(32.dp))
            }
            Text(
                if (on) "You are protected" else "Protection is off",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                if (on) {
                    if (blockedToday == 0) "No unwanted calls today. Calls from your contacts always ring."
                    else "$blockedToday unwanted ${if (blockedToday == 1) "call" else "calls"} stopped today. Calls from your contacts always ring."
                } else {
                    "Choose RoamShield as your Caller ID and spam app so it can screen calls."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!on) {
                Button(
                    onClick = requestRole,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                ) { Text("Turn on call screening") }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

@Composable
private fun ShortcutTile(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.clip(MaterialTheme.shapes.large).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}
