package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.model.AppLanguage

@Composable
internal fun currentAppLanguage(): AppLanguage = AppLanguage.fromTag(LocalConfiguration.current.locales[0].toLanguageTag())

internal fun appText(
    language: AppLanguage,
    en: String,
    es: String,
    ca: String,
    it: String,
): String =
    when (language) {
        AppLanguage.ENGLISH -> en
        AppLanguage.SPANISH -> es
        AppLanguage.CATALAN -> ca
        AppLanguage.ITALIAN -> it
    }

internal val AppLanguage.nativeName: String
    get() =
        when (this) {
            AppLanguage.ENGLISH -> "English"
            AppLanguage.SPANISH -> "Español"
            AppLanguage.CATALAN -> "Català"
            AppLanguage.ITALIAN -> "Italiano"
        }

@Composable
internal fun LanguageSettings(
    language: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.testTag("settings-language"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.settings_language))
        Box {
            OpenTrainingOutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth().testTag("settings-language-dropdown"),
            ) {
                Text(language.nativeName)
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                AppLanguage.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.nativeName) },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        },
                        modifier = Modifier.testTag("settings-language-${option.tag}").semantics { selected = language == option },
                    )
                }
            }
        }
    }
}
