package com.recall.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.recall.app.reminders.ParsedReminder
import com.recall.app.ui.components.PrimaryButton
import com.recall.app.ui.components.RecallCard
import com.recall.app.ui.components.RecallTextField
import com.recall.app.ui.components.VoiceInputButton
import com.recall.app.ui.theme.RecallTheme
import com.recall.app.ui.theme.cardTitle
import com.recall.app.ui.util.formatPickedDate
import com.recall.app.ui.util.formatPickedTime
import java.time.LocalDate
import java.time.LocalTime

/** Presentation only. Typed and dictated text take the same ViewModel action. */
@Composable
internal fun NaturalReminderInput(
    input: String,
    onInput: (String) -> Unit,
    parsed: ParsedReminder?,
    is24Hour: Boolean,
    busy: Boolean,
    canSave: Boolean,
    error: String?,
    onEdit: () -> Unit,
    onChooseDate: () -> Unit,
    onChooseTime: () -> Unit,
    onSave: () -> Unit,
    highPriority: Boolean = false,
    onHighPriority: ((Boolean) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RecallTextField(input, onInput,
            label = "What should I remind you about?",
            placeholder = "Remind me to buy eggs at 8pm tonight",
            minLines = 3)
        if (!busy) {
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                VoiceInputButton(onText = onInput, animated = true)
            }
        }
        if (input.isNotBlank() && parsed != null) {
            RecallCard(Modifier.fillMaxWidth()) {
                Text("UNDERSTOOD", style = MaterialTheme.typography.labelSmall, color = colors.primary)
                Spacer(Modifier.height(8.dp))
                Text(parsed.title.ifBlank { "What should I remind you about?" }, style = MaterialTheme.typography.cardTitle)
                val today = LocalDate.now()
                val day = when (parsed.date) {
                    null -> "Date needed"
                    today -> "Today"
                    today.plusDays(1) -> "Tomorrow"
                    else -> formatPickedDate(parsed.date)
                }
                val time = parsed.time?.let { formatPickedTime(it, is24Hour) } ?: "Time needed"
                Text("$day · $time", color = colors.onSurfaceVariant)
                parsed.repeat?.let { Text("Repeats ${it.label.lowercase()}", style = MaterialTheme.typography.bodySmall, color = colors.primary) }
                parsed.explanation?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
                parsed.problem?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.error) }
                if (parsed.missingDate) TextButton(onClick = onChooseDate, enabled = !busy) { Text("Choose date") }
                if (parsed.missingTime) TextButton(onClick = onChooseTime, enabled = !busy) { Text("Choose time") }
            }
        }
        if (onHighPriority != null) HighPriorityRow(highPriority, onHighPriority)
        error?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodyMedium) }
        TextButton(onClick = onEdit, enabled = !busy) { Text("Edit details") }
        PrimaryButton(if (busy) "Saving…" else "Save reminder", onClick = onSave, enabled = canSave && !busy)
        Text("Nothing is saved until you confirm.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF07080C)
@Composable
private fun NaturalReminderPreview() {
    RecallTheme {
        Column(Modifier.padding(20.dp)) {
            NaturalReminderInput("Remind me to buy eggs at 8pm tonight", {},
                ParsedReminder("Buy eggs", date = LocalDate.now(), time = LocalTime.of(20, 0), scheduledAt = null),
                false, false, true, null, {}, {}, {}, {})
        }
    }
}
