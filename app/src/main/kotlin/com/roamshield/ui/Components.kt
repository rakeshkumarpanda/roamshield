@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.roamshield.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roamshield.engine.ActiveIn
import com.roamshield.engine.RuleAction
import com.roamshield.engine.RuleType
import com.roamshield.engine.Verdict
import com.roamshield.ui.theme.LocalStatusColors
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date

/** Card with a title row, used for every section on the scrolling screens. */
@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (title != null) {
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    if (icon != null) {
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 12.dp).size(22.dp))
                    }
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
            }
            content()
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp),
    )
}

/** A settings row with a switch on the right. The whole row toggles. */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    supporting: String? = null,
    icon: ImageVector? = null,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = supporting?.let { { Text(it) } },
        leadingContent = icon?.let { { Icon(it, contentDescription = null) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Material 3 segmented buttons for a small set of options. */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { i, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                icon = {},
                label = { Text(label(option), maxLines = 1, softWrap = false) },
            )
        }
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

/** Round icon whose colours show the outcome of a call or the action of a rule. */
@Composable
fun StatusAvatar(kind: StatusKind, size: Dp = 40.dp) {
    val c = LocalStatusColors.current
    val (bg, fg, icon) = when (kind) {
        StatusKind.BLOCKED -> Triple(c.blockedContainer, c.onBlockedContainer, Icons.Filled.Block)
        StatusKind.SILENCED -> Triple(c.blockedContainer, c.onBlockedContainer, Icons.Filled.NotificationsOff)
        StatusKind.WARNED -> Triple(c.warnContainer, c.onWarnContainer, Icons.Filled.ReportProblem)
        StatusKind.ALLOWED -> Triple(c.allowedContainer, c.onAllowedContainer, Icons.Filled.CheckCircle)
        StatusKind.RANG -> Triple(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant, Icons.Filled.Call)
    }
    Box(Modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(size * 0.55f))
    }
}

enum class StatusKind { BLOCKED, SILENCED, WARNED, ALLOWED, RANG }

fun statusOf(verdict: String, allowedByRule: Boolean = false): StatusKind = when (verdict) {
    Verdict.REJECT.name -> StatusKind.BLOCKED
    Verdict.SILENCE.name -> StatusKind.SILENCED
    Verdict.WARN.name -> StatusKind.WARNED
    else -> if (allowedByRule) StatusKind.ALLOWED else StatusKind.RANG
}

fun statusOf(action: RuleAction): StatusKind = when (action) {
    RuleAction.REJECT -> StatusKind.BLOCKED
    RuleAction.SILENCE -> StatusKind.SILENCED
    RuleAction.ALLOW -> StatusKind.ALLOWED
}

@Composable
fun statusColor(kind: StatusKind): Color {
    val c = LocalStatusColors.current
    return when (kind) {
        StatusKind.BLOCKED, StatusKind.SILENCED -> c.blocked
        StatusKind.WARNED -> c.warn
        StatusKind.ALLOWED -> c.allowed
        StatusKind.RANG -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(44.dp))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

fun verdictWord(verdict: String): String = when (verdict) {
    Verdict.REJECT.name -> "Blocked"
    Verdict.SILENCE.name -> "Silenced"
    Verdict.WARN.name -> "Warned"
    else -> "Rang"
}

fun RuleType.label(): String = when (this) {
    RuleType.PREFIX -> "Series"
    RuleType.COUNTRY -> "Country"
    RuleType.EXACT -> "Number"
    RuleType.PATTERN -> "Pattern"
}

fun RuleAction.label(): String = when (this) {
    RuleAction.REJECT -> "Reject"
    RuleAction.SILENCE -> "Silence"
    RuleAction.ALLOW -> "Allow"
}

fun ActiveIn.label(): String = when (this) {
    ActiveIn.ALWAYS -> "Always"
    ActiveIn.ROAMING_ONLY -> "Roaming"
    ActiveIn.HOME_ONLY -> "At home"
}

fun formatTime(millis: Long): String =
    DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(millis))

fun formatDateTime(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

/** "Today", "Yesterday" or a date, for history headers. */
fun dayLabel(millis: Long, today: LocalDate = LocalDate.now()): String {
    val day = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    return when (day) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    }
}

/** "5 min ago", "3 h ago", "2 days ago". */
fun ago(millis: Long, now: Long = System.currentTimeMillis()): String {
    val mins = (now - millis) / 60_000
    return when {
        millis <= 0 -> "never"
        mins < 1 -> "just now"
        mins < 60 -> "$mins min ago"
        mins < 60 * 24 -> "${mins / 60} h ago"
        else -> "${mins / (60 * 24)} days ago"
    }
}
