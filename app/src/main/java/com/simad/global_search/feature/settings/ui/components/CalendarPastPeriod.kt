package com.simad.global_search.feature.settings.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import com.simad.global_search.R
import com.simad.global_search.core.settings.CalendarDisplay
import com.simad.global_search.feature.settings.catalog.SettingsItem
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.SearchStyledTextFieldShape
import com.simad.global_search.ui.theme.AppDimensions
import kotlin.math.roundToInt

@Composable
internal fun CalendarPastPeriod(
    pastHours: Int,
    onChange: (Int) -> Unit,
    period: SettingsItem,
    hours: SettingsItem,
    apply: SettingsItem,
) {
    val presets = CalendarDisplay.pastHourPresets
    val range = CalendarDisplay.pastHourRange
    val focus = LocalFocusManager.current
    var customHours by rememberSaveable { mutableStateOf(pastHours.takeUnless { it in presets }) }
    var input by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(customHours?.toString().orEmpty())) }
    var pendingHours by remember(pastHours) { mutableStateOf<Int?>(null) }
    val selectedHours = pendingHours ?: pastHours
    val stops = (presets + listOfNotNull(customHours) + selectedHours).distinct().sorted()
    val typedHours = input.text
        .trim()
        .toIntOrNull()
        ?.takeIf { it in range }
    val invalid = input.text.isNotBlank() && typedHours == null
    val errorMessage = if (invalid) stringResource(R.string.calendar_past_hours_error, range.first, range.last) else null

    fun applyCustomHours() {
        val hours = typedHours ?: return
        if (hours !in presets) customHours = hours
        pendingHours = hours
        onChange(hours)
        focus.clearFocus()
    }

    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.BottomSpacing),
    ) {
        SettingsElement(
            title = period.title.resolve(context),
            modifier = Modifier.settingsTarget(period.id),
            subtitle = calendarPastPeriodLabel(hours = selectedHours),
            highlight = settingsTargetHighlight(period.id),
            action = SettingsElementAction.Slider(
                value = stops.indexOf(selectedHours).toFloat(),
                valueRange = 0f..stops.lastIndex.toFloat(),
                steps = stops.size - 2,
                onValueChange = { pendingHours = stops[it.roundToInt()] },
                onValueChangeFinished = { pendingHours?.let(onChange) },
            ),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.BottomSpacing),
        ) {
            SettingsTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f).settingsTarget(hours.id, SearchStyledTextFieldShape),
                label = hours.title.resolve(context),
                errorMessage = errorMessage,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { applyCustomHours() }),
            )
            val applyShape = ButtonDefaults.filledTonalShape
            FilledTonalButton(
                onClick = ::applyCustomHours,
                modifier = Modifier.settingsTarget(apply.id, applyShape).heightIn(min = AppDimensions.ActionMinHeight),
                enabled = typedHours != null,
                shape = applyShape,
            ) {
                AnimatedText(text = apply.title.resolve(context))
            }
        }
        if (errorMessage != null) {
            AnimatedText(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
internal fun calendarPastPeriodLabel(hours: Int): String = if (hours == 0) {
    stringResource(R.string.calendar_display_off)
} else {
    pluralStringResource(R.plurals.calendar_hours, hours, hours)
}
