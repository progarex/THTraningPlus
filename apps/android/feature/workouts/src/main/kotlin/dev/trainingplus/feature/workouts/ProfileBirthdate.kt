package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneOffset

internal fun ageOn(
    birthDate: String,
    today: LocalDate,
): Int = Period.between(LocalDate.parse(birthDate), today).years

@Composable
internal fun BirthdateField(
    birthDate: String?,
    legacyAge: Int?,
    spanish: Boolean,
    enabled: Boolean,
    open: () -> Unit,
    clear: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(wording(spanish, "Birthdate (optional)", "Fecha de nacimiento (opcional)"), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OpenTrainingOutlinedButton(onClick = open, enabled = enabled, modifier = Modifier.weight(1f).testTag("profile-birthdate")) {
                Icon(Icons.Default.DateRange, contentDescription = null)
                Text(" " + (birthDate ?: wording(spanish, "Select date", "Elegir fecha")))
            }
            if (birthDate != null || legacyAge != null) {
                TextButton(onClick = clear, enabled = enabled, modifier = Modifier.testTag("profile-birthdate-clear")) {
                    Text(wording(spanish, "Clear", "Borrar"))
                }
            }
        }
        val age = birthDate?.let { ageOn(it, LocalDate.now()) } ?: legacyAge
        age?.let {
            Text(
                if (birthDate == null) {
                    wording(spanish, "Recorded age: $it. Pick your birthdate to keep it current.", "Edad registrada: $it. Elige tu fecha.")
                } else {
                    wording(spanish, "Age: $it", "Edad: $it")
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("profile-age"),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BirthdatePicker(
    current: String?,
    spanish: Boolean,
    dismiss: () -> Unit,
    pick: (String) -> Unit,
) {
    val today = LocalDate.now()
    val latest = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state =
        rememberDatePickerState(
            initialSelectedDateMillis =
                (current?.let(LocalDate::parse) ?: today.minusYears(30)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = 1900..today.year,
            selectableDates =
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= latest

                    override fun isSelectableYear(year: Int) = year <= today.year
                },
        )
    DatePickerDialog(
        onDismissRequest = dismiss,
        confirmButton = {
            Button(
                onClick = {
                    state.selectedDateMillis?.let { millis ->
                        pick(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString())
                    }
                },
                enabled = state.selectedDateMillis?.let { it <= latest } == true,
                modifier = Modifier.testTag("profile-birthdate-confirm"),
            ) { Text(wording(spanish, "OK", "Aceptar")) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(wording(spanish, "Cancel", "Cancelar")) } },
    ) {
        DatePicker(state, modifier = Modifier.fillMaxWidth().testTag("profile-birthdate-picker"))
    }
}
