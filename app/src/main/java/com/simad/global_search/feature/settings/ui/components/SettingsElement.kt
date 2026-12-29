package com.simad.global_search.feature.settings.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.simad.global_search.R
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.AppSymbol
import com.simad.global_search.ui.components.animatedGroupedRowShape
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.withCompactLineSpacing

internal sealed interface SettingsElementAction {
    data class Chevron(
        val navigationLabel: String? = null,
        val onClick: () -> Unit,
    ) : SettingsElementAction

    data class Delete(val onClick: () -> Unit) : SettingsElementAction

    data class Switch(
        val checked: Boolean,
        val enabled: Boolean = true,
        val onCheckedChange: (Boolean) -> Unit,
    ) : SettingsElementAction

    data class Radio(
        val selected: Boolean,
        val onClick: () -> Unit,
    ) : SettingsElementAction

    data class Checkbox(
        val checked: Boolean,
        val onCheckedChange: (Boolean) -> Unit,
    ) : SettingsElementAction

    data class SwitchWithChevron(
        val checked: Boolean,
        val onCheckedChange: (Boolean) -> Unit,
        val onClick: () -> Unit,
        val navigationLabel: String,
    ) : SettingsElementAction

    data class Slider(
        val value: Float,
        val valueRange: ClosedFloatingPointRange<Float>,
        val steps: Int,
        val onValueChange: (Float) -> Unit,
        val enabled: Boolean = true,
        val onValueChangeFinished: () -> Unit,
    ) : SettingsElementAction
}

internal enum class SettingsElementShape {
    Single,
    TopEdge,
    Middle,
    BottomEdge,
    ;

    companion object {
        fun inGroup(
            index: Int,
            count: Int,
        ): SettingsElementShape = when {
            count <= 1 -> Single
            index == 0 -> TopEdge
            index == count - 1 -> BottomEdge
            else -> Middle
        }
    }
}

internal fun SettingsElementShape.toComposeShape(): RoundedCornerShape = when (this) {
    SettingsElementShape.Single -> RoundedCornerShape(AppDimensions.GroupOuterCorner)

    SettingsElementShape.TopEdge -> RoundedCornerShape(
        topStart = AppDimensions.GroupOuterCorner,
        topEnd = AppDimensions.GroupOuterCorner,
        bottomStart = AppDimensions.GroupInnerCorner,
        bottomEnd = AppDimensions.GroupInnerCorner,
    )

    SettingsElementShape.Middle -> RoundedCornerShape(AppDimensions.GroupInnerCorner)

    SettingsElementShape.BottomEdge -> RoundedCornerShape(
        topStart = AppDimensions.GroupInnerCorner,
        topEnd = AppDimensions.GroupInnerCorner,
        bottomStart = AppDimensions.GroupOuterCorner,
        bottomEnd = AppDimensions.GroupOuterCorner,
    )
}

@Composable
internal fun SettingsElement(
    title: String,
    action: SettingsElementAction?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    shape: SettingsElementShape = SettingsElementShape.Single,
    leading: (@Composable () -> Unit)? = null,
    help: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    highlight: State<Float>? = null,
    endInset: Dp = AppDimensions.ScreenInset,
) {
    val animatedShape = animatedGroupedRowShape(shape = shape.toComposeShape())
    Surface(
        modifier = modifier.fillMaxWidth().clip(animatedShape).settingsRowInteraction(action),
        shape = animatedShape,
        color = lerp(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.primary, highlight?.value ?: 0f),
        contentColor = if (action is SettingsElementAction.Delete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    ) {
        if (action is SettingsElementAction.Slider) {
            Column(
                modifier = Modifier.padding(
                    start = if (leading == null) AppDimensions.ScreenInset else AppDimensions.CardInset,
                    end = endInset,
                    top = AppDimensions.CardInset,
                    bottom = AppDimensions.CardInset,
                ),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppDimensions.CardInset),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    leading?.invoke()
                    SettingsElementText(title = title, subtitle = subtitle, modifier = Modifier.weight(1f))
                    if (help != null) SettingsAccessory { SettingsHelpButton(title = title, text = help) }
                    trailing?.invoke()
                }
                val slider = remember(action.steps, action.valueRange) {
                    SliderState(value = action.value, steps = action.steps, trackRange = action.valueRange)
                }
                slider.value = action.value
                Slider(
                    state = slider,
                    enabled = action.enabled,
                    onValueChange = action.onValueChange,
                    onValueChangeFinished = action.onValueChangeFinished,
                    modifier = Modifier.fillMaxWidth().semantics {
                        contentDescription = title
                        if (subtitle != null) stateDescription = subtitle
                    },
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .heightIn(min = AppDimensions.GroupedLinkMinHeight)
                    .padding(
                        start = if (leading == null) AppDimensions.ScreenInset else AppDimensions.CardInset,
                        end = endInset,
                        top = AppDimensions.CardInset,
                        bottom = AppDimensions.CardInset,
                    ),
                horizontalArrangement = Arrangement.spacedBy(AppDimensions.CardInset),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                leading?.invoke()
                SettingsElementText(title = title, subtitle = subtitle, modifier = Modifier.weight(1f))
                if (help != null) SettingsAccessory { SettingsHelpButton(title = title, text = help) }
                trailing?.invoke()
                if (action != null) SettingsActionControl(title = title, action = action)
            }
        }
    }
}

@Composable
private fun SettingsAccessory(content: @Composable () -> Unit) {
    Box(modifier = Modifier.width(AppDimensions.SettingsAccessoryWidth), contentAlignment = Alignment.Center) {
        content()
    }
}

@Composable
private fun SettingsActionControl(
    title: String,
    action: SettingsElementAction,
) {
    when (action) {
        is SettingsElementAction.Chevron -> {
            SettingsAccessory { SettingsChevron() }
        }

        is SettingsElementAction.Delete -> {
            SettingsAccessory {
                AppSymbol(
                    painter = painterResource(R.drawable.symbol_delete),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }

        is SettingsElementAction.Switch -> {
            SettingsAccessory {
                Switch(
                    checked = action.checked,
                    enabled = action.enabled,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(uncheckedBorderColor = Color.Transparent),
                )
            }
        }

        is SettingsElementAction.Radio -> {
            SettingsAccessory { RadioButton(selected = action.selected, onClick = null) }
        }

        is SettingsElementAction.Checkbox -> {
            SettingsAccessory { Checkbox(checked = action.checked, onCheckedChange = null) }
        }

        is SettingsElementAction.SwitchWithChevron -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(AppDimensions.CardInset),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SettingsAccessory {
                    Switch(
                        checked = action.checked,
                        onCheckedChange = action.onCheckedChange,
                        modifier = Modifier.semantics { contentDescription = title },
                    )
                }
                VerticalDivider(
                    modifier = Modifier.height(AppDimensions.SettingsActionDividerHeight),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                SettingsAccessory { SettingsChevron() }
            }
        }

        is SettingsElementAction.Slider -> {
            Unit
        }
    }
}

private fun Modifier.settingsRowInteraction(action: SettingsElementAction?): Modifier = when (action) {
    is SettingsElementAction.Chevron -> {
        clickable(role = Role.Button, onClick = action.onClick).semantics {
            action.navigationLabel?.let { contentDescription = it }
        }
    }

    is SettingsElementAction.Delete -> {
        clickable(role = Role.Button, onClick = action.onClick)
    }

    is SettingsElementAction.Switch -> {
        toggleable(value = action.checked, enabled = action.enabled, role = Role.Switch, onValueChange = action.onCheckedChange)
    }

    is SettingsElementAction.Radio -> {
        selectable(
            selected = action.selected,
            role = Role.RadioButton,
            onClick = action.onClick,
        )
    }

    is SettingsElementAction.Checkbox -> {
        toggleable(
            value = action.checked,
            role = Role.Checkbox,
            onValueChange = action.onCheckedChange,
        )
    }

    is SettingsElementAction.SwitchWithChevron -> {
        clickable(role = Role.Button, onClick = action.onClick)
            .semantics { contentDescription = action.navigationLabel }
    }

    is SettingsElementAction.Slider, null -> {
        this
    }
}

@Composable
private fun SettingsElementText(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AppDimensions.ItemGap)) {
        SettingsRowLabel(text = title, style = MaterialTheme.typography.bodyLarge)
        if (!subtitle.isNullOrBlank()) {
            SettingsRowLabel(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsRowLabel(
    text: String,
    style: TextStyle,
    color: Color = Color.Unspecified,
) {
    if (LocalDensity.current.fontScale <= 1f) {
        AnimatedText(text = text, style = style, color = color)
        return
    }

    val measurer = rememberTextMeasurer()
    BoxWithConstraints {
        val wrapped = measurer
            .measure(
                text = text,
                style = style,
                constraints = Constraints(maxWidth = constraints.maxWidth),
            ).lineCount > 1
        AnimatedText(text = text, style = style.withCompactLineSpacing(wrapped), color = color)
    }
}

@Composable
private fun SettingsChevron() {
    AppSymbol(
        painter = painterResource(R.drawable.symbol_chevron_right),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
