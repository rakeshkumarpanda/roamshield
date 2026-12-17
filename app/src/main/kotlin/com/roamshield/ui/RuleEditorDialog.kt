package com.roamshield.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.roamshield.engine.ActiveIn
import com.roamshield.engine.Rule
import com.roamshield.engine.RuleAction
import com.roamshield.engine.RuleSet
import com.roamshield.engine.RuleType
import com.roamshield.engine.TimeWindow

@Composable
fun RuleEditorDialog(
    initial: Rule?,
    homeRegion: String,
    onDismiss: () -> Unit,
    onSave: (Rule) -> Unit,
    onDelete: (Rule) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: RuleType.PREFIX) }
    var value by remember { mutableStateOf(initial?.value ?: "") }
    var action by remember { mutableStateOf(initial?.action ?: RuleAction.REJECT) }
    var activeIn by remember { mutableStateOf(initial?.activeIn ?: ActiveIn.ALWAYS) }
    var useWindow by remember { mutableStateOf(initial?.timeWindow != null) }
    var start by remember { mutableStateOf(initial?.timeWindow?.let { TimeWindow.hhmm(it.startMinute) } ?: "22:00") }
    var end by remember { mutableStateOf(initial?.timeWindow?.let { TimeWindow.hhmm(it.endMinute) } ?: "07:00") }
    var confirmDelete by remember { mutableStateOf(false) }

    val valueError = if (value.isBlank()) null else RuleSet.validate(type, value, homeRegion)
    val preview = if (valueError == null && value.isNotBlank()) RuleSet.preview(type, value, homeRegion) else null
    val startMinute = TimeWindow.parseMinute(start)
    val endMinute = TimeWindow.parseMinute(end)
    val windowOk = !useWindow || (startMinute != null && endMinute != null)
    val canSave = value.isNotBlank() && valueError == null && windowOk

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New rule" else "Edit rule") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Type", style = MaterialTheme.typography.labelLarge)
                ChoiceChips(RuleType.entries, type, { it.label() }) { type = it }
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text(valueLabel(type)) },
                    supportingText = { Text(valueError ?: preview ?: valueHelp(type)) },
                    isError = valueError != null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = if (type == RuleType.PATTERN) KeyboardType.Text else KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name shown when it blocks") },
                    placeholder = { Text("Jio promo series") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Action", style = MaterialTheme.typography.labelLarge)
                ChoiceChips(RuleAction.entries, action, { it.label() }) { action = it }
                Text(actionHelp(action), style = MaterialTheme.typography.bodySmall)
                Text("Active", style = MaterialTheme.typography.labelLarge)
                ChoiceChips(ActiveIn.entries, activeIn, { it.label() }) { activeIn = it }
                LabeledSwitch("Only at certain times", useWindow, { useWindow = it })
                if (useWindow) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = start, onValueChange = { start = it }, label = { Text("From (HH:mm)") },
                            isError = startMinute == null, singleLine = true, modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = end, onValueChange = { end = it }, label = { Text("To (HH:mm)") },
                            isError = endMinute == null, singleLine = true, modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (initial != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete rule", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    val window = if (useWindow && startMinute != null && endMinute != null) TimeWindow(startMinute, endMinute) else null
                    val finalName = name.trim().ifEmpty { "${type.label()} ${value.trim()}" }
                    onSave(
                        (initial ?: Rule(name = finalName, type = type, value = value, action = action)).copy(
                            name = finalName, type = type, value = value.trim(), action = action,
                            activeIn = activeIn, timeWindow = window,
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

    if (confirmDelete && initial != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this rule?") },
            text = { Text(initial.name) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete(initial) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

private fun valueLabel(type: RuleType) = when (type) {
    RuleType.PREFIX -> "Number starts with"
    RuleType.COUNTRY -> "Country code"
    RuleType.EXACT -> "Phone number"
    RuleType.PATTERN -> "Pattern"
}

private fun valueHelp(type: RuleType) = when (type) {
    RuleType.PREFIX -> "For example +91 140. Without + it is read as a number in your home country."
    RuleType.COUNTRY -> "For example +92"
    RuleType.EXACT -> "For example +91 98765 43210"
    RuleType.PATTERN -> "# is one digit, * is any digits. For example +91 1600 ######"
}

private fun actionHelp(action: RuleAction) = when (action) {
    RuleAction.REJECT -> "The call is rejected before it rings."
    RuleAction.SILENCE -> "The call does not ring but shows as a missed call."
    RuleAction.ALLOW -> "The call always rings. Allow rules win over every block rule."
}
