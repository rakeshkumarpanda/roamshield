@file:OptIn(ExperimentalMaterial3Api::class)

package com.roamshield.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
fun RuleEditorSheet(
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

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(if (initial == null) "New rule" else "Edit rule", style = MaterialTheme.typography.headlineSmall)

            SectionLabel("What to match")
            Segmented(RuleType.entries, type, { it.label() }, { type = it })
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

            SectionLabel("What to do")
            Segmented(RuleAction.entries, action, { it.label() }, { action = it })
            Text(actionHelp(action), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            SectionLabel("When")
            Segmented(ActiveIn.entries, activeIn, { it.label() }, { activeIn = it })
            SwitchRow("Only at certain times", useWindow, { useWindow = it })
            if (useWindow) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = start, onValueChange = { start = it }, label = { Text("From") }, placeholder = { Text("22:00") },
                        isError = startMinute == null, singleLine = true, modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = end, onValueChange = { end = it }, label = { Text("To") }, placeholder = { Text("07:00") },
                        isError = endMinute == null, singleLine = true, modifier = Modifier.weight(1f),
                    )
                }
            }

            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (initial != null) {
                    TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Button(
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
            }
            Spacer(Modifier.height(16.dp))
        }
    }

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
    RuleAction.REJECT -> "Rejected before it rings. It still shows in your call log as blocked."
    RuleAction.SILENCE -> "Does not ring but shows as a missed call."
    RuleAction.ALLOW -> "Always rings. Allow rules win over every block rule."
}
