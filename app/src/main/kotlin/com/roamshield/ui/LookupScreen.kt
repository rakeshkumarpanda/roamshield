@file:OptIn(ExperimentalLayoutApi::class)

package com.roamshield.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roamshield.engine.DecisionSource
import com.roamshield.engine.Verdict
import com.roamshield.screening.LookupResult

@Composable
fun LookupScreen(vm: AppViewModel, request: String?, onRequestHandled: () -> Unit, modifier: Modifier = Modifier) {
    var query by rememberSaveable { mutableStateOf("") }
    val state by vm.lookup.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current

    LaunchedEffect(request) {
        if (request != null) {
            query = request
            vm.lookup(request)
            onRequestHandled()
        }
    }

    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Enter a phone number") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = ""; vm.clearLookup() }) { Icon(Icons.Filled.Clear, contentDescription = "Clear") }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); vm.lookup(query) }),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { focus.clearFocus(); vm.lookup(query) }, enabled = query.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text("Look up")
        }

        when (val s = state) {
            LookupState.Idle -> EmptyState(
                Icons.Filled.PersonSearch,
                "Who is calling?",
                "Type or paste any number. You can also select a number in any app and pick RoamShield from the menu.",
            )
            LookupState.Loading -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            LookupState.NotANumber -> EmptyState(Icons.Filled.Info, "Not a phone number", "Check the digits and try again.")
            is LookupState.Found -> LookupDetails(s.result, vm)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun LookupDetails(r: LookupResult, vm: AppViewModel) {
    val info = r.info
    val d = r.whatWouldHappen.decision
    val e164 = info.number.e164

    // Header: name, number and quick facts.
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    val initial = r.networkName?.firstOrNull { it.isLetter() }?.uppercaseChar()
                    if (initial != null) {
                        Text(initial.toString(), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(30.dp))
                    }
                }
                Column(Modifier.padding(start = 16.dp)) {
                    Text(
                        r.networkName ?: "Name not known",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(info.international, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = {}, label = { Text(info.type) }, leadingIcon = { Icon(Icons.Filled.PhoneAndroid, null, Modifier.size(18.dp)) })
                info.operator?.let { AssistChip(onClick = {}, label = { Text(it) }, leadingIcon = { Icon(Icons.Filled.CellTower, null, Modifier.size(18.dp)) }) }
                AssistChip(onClick = {}, label = { Text(info.region ?: info.country) }, leadingIcon = { Icon(Icons.Filled.LocationOn, null, Modifier.size(18.dp)) })
            }
        }
    }

    // What would happen if it called now.
    val kind = statusOf(d.verdict.name, d.source == DecisionSource.ALLOW_RULE)
    SectionCard("If this number calls now") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusAvatar(kind, 44.dp)
            Column(Modifier.padding(start = 16.dp)) {
                Text(
                    when (d.verdict) {
                        Verdict.REJECT -> "It is blocked"
                        Verdict.SILENCE -> "It is silenced"
                        Verdict.WARN -> "It rings with a warning"
                        Verdict.ALLOW -> "It rings"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = statusColor(kind),
                )
                Text(d.reason.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyMedium)
            }
        }
        d.score?.let { score ->
            Text("Spam score ${score.percent}%", style = MaterialTheme.typography.labelLarge)
            score.reasons.forEach { Text("•  $it", style = MaterialTheme.typography.bodySmall) }
        }
        r.spamListMatch?.let {
            Text("On the spam list: ${it.reason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }

    SectionCard("Number details") {
        DetailRow(Icons.Filled.Badge, "Name", r.networkName ?: "Not known. Shown when your network sends it during a call from this number.")
        DetailRow(Icons.Filled.CellTower, "Operator", info.operator?.let { "$it (first issued)" } ?: "Not in offline data")
        DetailRow(Icons.Filled.LocationOn, "State or city", info.region ?: "Not in offline data for this number")
        DetailRow(Icons.Filled.Flag, "Country", info.country)
        DetailRow(Icons.Filled.PhoneAndroid, "Type", info.type)
        DetailRow(Icons.Filled.Numbers, "Series", "${info.series}  ·  ${if (info.isValid) "valid number" else "not a valid number"}")
    }

    SectionCard("Your history", icon = Icons.Filled.History) {
        val st = r.stats
        Text(
            buildString {
                append("Called ${st.numberCalls7d} ${if (st.numberCalls7d == 1) "time" else "times"} this week. ")
                append("Its series called ${st.seriesCalls30d} times in 30 days.")
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        r.lastCall?.let { Text("Last call ${formatDateTime(it.time)}: ${verdictWord(it.verdict).lowercase()}", style = MaterialTheme.typography.bodySmall) }
        if (st.numberMarkedSpam > 0) Text("You marked it as spam.", style = MaterialTheme.typography.bodySmall)
        if (st.numberMarkedNotSpam > 0) Text("You marked it as not spam.", style = MaterialTheme.typography.bodySmall)
    }

    if (info.notes.isNotEmpty()) {
        SectionCard("Good to know", icon = Icons.Filled.Info) {
            info.notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { vm.blockNumber(e164) }) {
            Icon(Icons.Filled.Block, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text("Block")
        }
        OutlinedButton(onClick = { vm.blockSeries(info.series) }) { Text("Block ${info.series}…") }
        OutlinedButton(onClick = { vm.allowNumber(e164) }) {
            Icon(Icons.Filled.CheckCircle, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text("Always allow")
        }
        OutlinedButton(onClick = { vm.markNumber(e164, spam = true) }) {
            Icon(Icons.Filled.ThumbDown, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text("Spam")
        }
        OutlinedButton(onClick = { vm.markNumber(e164, spam = false) }) {
            Icon(Icons.Filled.ThumbUp, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text("Not spam")
        }
    }
}

@Composable
private fun DetailRow(icon: ImageVector, label: String, value: String) {
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        overlineContent = { Text(label) },
        headlineContent = { Text(value, style = MaterialTheme.typography.bodyLarge) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
