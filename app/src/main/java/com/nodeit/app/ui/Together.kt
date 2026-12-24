package com.nodeit.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nodeit.app.R
import com.nodeit.app.couple.Couple
import com.nodeit.app.couple.MAX_NAME_LENGTH
import com.nodeit.app.history.Streak
import com.nodeit.app.history.timeTogether
import kotlinx.coroutines.delay
import java.io.File
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

private const val MAX_LABEL_LENGTH = 30
private val Labels = listOf("girlfriend", "boyfriend", "partner", "fiancée", "fiancé", "wife", "husband")
private val LongDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)

/** Who your partner is to you, and how long you have been together. */
@Composable
fun TogetherCard(couple: Couple, partnerPicture: File?, onEdit: () -> Unit) {
    val since = couple.since
    Surface(onEdit, Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(partnerPicture, couple.partnerName, MaterialTheme.colorScheme.secondary, 52.dp)
                Column {
                    Text(couple.partnerName, style = MaterialTheme.typography.titleLarge)
                    val label = couple.partnerLabel ?: "partner"
                    Text(
                        if (since == null) "is my $label" else "is my $label since ${since.format(LongDate)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (since == null) {
                Text("Add the day you got together", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            } else {
                Counter(since)
            }
        }
    }
}

@Composable
private fun Counter(since: LocalDate) {
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            delay(1_000)
            value = LocalDateTime.now()
        }
    }
    val number = NumberFormat.getIntegerInstance()
    val start = since.atStartOfDay()
    Column {
        Text(timeTogether(since, now.toLocalDate()), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
        val small = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
        Text("or ${number.format(ChronoUnit.MINUTES.between(start, now))} minutes", color = MaterialTheme.colorScheme.onSurfaceVariant, style = small)
        Text("or ${number.format(ChronoUnit.SECONDS.between(start, now))} seconds", color = MaterialTheme.colorScheme.onSurfaceVariant, style = small)
    }
}

@Composable
fun StreakCard(streak: Streak, partnerName: String) {
    val colors = MaterialTheme.colorScheme
    val active = streak.days > 0 && !streak.paused
    val title = when (streak.days) {
        0 -> "Start your streak"
        1 -> "1 day streak"
        else -> "${streak.days} day streak"
    }
    val hint = when {
        streak.mineToday && streak.partnerToday -> "You both shared something today."
        streak.mineToday -> "You shared today. Now it's $partnerName's turn."
        streak.partnerToday -> "$partnerName shared today. Now it's your turn."
        streak.paused -> "Paused. It carries on when you both share something."
        else -> "Today counts when you both share something."
    }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(painterResource(R.drawable.ic_heart), null, Modifier.size(36.dp), tint = if (active) colors.secondary else colors.outlineVariant)
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(hint, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun UnpairDialog(partnerName: String, onUnpair: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Unpair from $partnerName?") },
        text = {
            Text(
                "This ends the pairing for both of you. You can't send each other anything until you pair again with a new code.\n\n" +
                    "Everything already on your phones stays there. Anything not delivered yet won't arrive. " +
                    "Your streak and the date you got together start over.",
            )
        },
        confirmButton = {
            TextButton({
                onUnpair()
                onClose()
            }) { Text("Yes, unpair", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClose) { Text("Stay paired") } },
    )
}

@Composable
fun NameDialog(couple: Couple, onSave: (String) -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf(couple.myName) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Your name") },
        text = {
            OutlinedTextField(
                name, { name = it.take(MAX_NAME_LENGTH) }, Modifier.fillMaxWidth(),
                label = { Text("${couple.partnerName} sees this name") }, singleLine = true,
            )
        },
        confirmButton = {
            TextButton({
                onSave(name.trim())
                onClose()
            }, enabled = name.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TogetherDialog(couple: Couple, onSave: (String, LocalDate?) -> Unit, onClose: () -> Unit) {
    var label by remember { mutableStateOf(couple.partnerLabel ?: "") }
    var since by remember { mutableStateOf(couple.since) }
    var pickingDate by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("You and ${couple.partnerName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    label, { label = it.take(MAX_LABEL_LENGTH) }, Modifier.fillMaxWidth(),
                    label = { Text("${couple.partnerName} is my…") }, singleLine = true,
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Labels.forEach { FilterChip(label == it, { label = it }, { Text(it) }) }
                }
                OutlinedButton({ pickingDate = true }) { Text(since?.let { "Since ${it.format(LongDate)}" } ?: "Pick the day you got together") }
            }
        },
        confirmButton = {
            TextButton({
                onSave(label.trim(), since)
                onClose()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )

    if (pickingDate) {
        // The date picker counts in UTC days.
        val today = LocalDate.now()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (since ?: today).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis.toUtcDate() <= today
                override fun isSelectableYear(year: Int) = year <= today.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton({
                    since = state.selectedDateMillis?.toUtcDate()
                    pickingDate = false
                }) { Text("OK") }
            },
        ) { DatePicker(state) }
    }
}

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
