@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.roamshield.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.roamshield.engine.ActiveIn
import com.roamshield.engine.RuleAction
import com.roamshield.engine.RuleType
import com.roamshield.engine.Verdict
import com.roamshield.ui.theme.AllowGreen
import com.roamshield.ui.theme.BlockedRed
import com.roamshield.ui.theme.WarnAmber
import java.text.DateFormat
import java.util.Date

@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
fun LabeledSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit, help: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (help != null) Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun <T> ChoiceChips(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
        }
    }
}

fun verdictColor(verdict: String): Color = when (verdict) {
    Verdict.REJECT.name, Verdict.SILENCE.name -> BlockedRed
    Verdict.WARN.name -> WarnAmber
    else -> AllowGreen
}

fun verdictWord(verdict: String): String = when (verdict) {
    Verdict.REJECT.name -> "Blocked"
    Verdict.SILENCE.name -> "Silenced"
    Verdict.WARN.name -> "Warned"
    else -> "Rang"
}

fun RuleType.label(): String = when (this) {
    RuleType.PREFIX -> "Series (prefix)"
    RuleType.COUNTRY -> "Country code"
    RuleType.EXACT -> "Exact number"
    RuleType.PATTERN -> "Pattern"
}

fun RuleAction.label(): String = when (this) {
    RuleAction.REJECT -> "Reject"
    RuleAction.SILENCE -> "Silence"
    RuleAction.ALLOW -> "Allow"
}

fun ActiveIn.label(): String = when (this) {
    ActiveIn.ALWAYS -> "Always"
    ActiveIn.ROAMING_ONLY -> "Roaming only"
    ActiveIn.HOME_ONLY -> "Home only"
}

fun formatTime(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
