package com.simad.global_search.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.simad.global_search.R
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.animateLayoutSize
import kotlin.math.roundToInt

private val FieldIconInset = 4.dp

internal val SearchStyledTextFieldShape = RoundedCornerShape(AppDimensions.SearchFieldHeight / 2)

@Composable
internal fun SearchStyledTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    placeholder: String,
    closeDescription: String,
    onClose: (() -> Unit)?,
    keyboardOptions: KeyboardOptions,
    modifier: Modifier = Modifier,
    shape: Shape = SearchStyledTextFieldShape,
    leadingIcon: (@Composable (Dp) -> Unit)? = null,
    iconAlignment: Alignment.Vertical = Alignment.Top,
    animatedHeightAlignment: Alignment? = null,
    maxLines: Int,
    singleLine: Boolean = false,
    horizontalScroll: Boolean = false,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    label: String? = null,
    errorMessage: String? = null,
    interactionSource: MutableInteractionSource? = null,
) {
    val textLayout = remember { mutableStateOf<TextLayoutResult?>(null) }
    val scroll = rememberScrollState()
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .then(if (label == null && value.text.isNotEmpty() && placeholder.isNotBlank()) Modifier.semantics { contentDescription = placeholder } else Modifier)
            .then(if (errorMessage == null) Modifier else Modifier.semantics { error(errorMessage) }),
        interactionSource = interactionSource,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        textStyle = textStyle.copy(color = MaterialTheme.colorScheme.onSurface),
        singleLine = singleLine,
        maxLines = maxLines,
        onTextLayout = {
            if (animatedHeightAlignment != null && !singleLine && !horizontalScroll) textLayout.value = it
        },
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { input ->
            SearchTextFieldDecoration(
                empty = value.text.isEmpty(),
                shape = shape,
                placeholder = placeholder,
                hasTrailingIcon = onClose != null,
                trailingIcon = { buttonModifier ->
                    if (onClose != null) {
                        IconButton(modifier = buttonModifier, onClick = onClose) {
                            AppSymbol(
                                painter = painterResource(R.drawable.symbol_close),
                                contentDescription = closeDescription,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                leadingIcon = leadingIcon,
                iconAlignment = iconAlignment,
                animatedHeightAlignment = animatedHeightAlignment,
                multiline = !singleLine && !horizontalScroll,
                maxLines = maxLines,
                textStyle = textStyle,
                textLayout = textLayout,
                label = label,
                errorMessage = errorMessage,
                inputModifier = if (horizontalScroll) Modifier.fillMaxWidth().horizontalScroll(scroll) else Modifier,
                input = input,
            )
        },
    )
}

@Composable
internal fun SearchStyledTextField(
    state: TextFieldState,
    inputTransformation: InputTransformation,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    placeholder: String,
    hasTrailingIcon: Boolean,
    trailingIcon: @Composable (Modifier) -> Unit,
    keyboardOptions: KeyboardOptions,
    onKeyboardAction: () -> Unit,
    lineLimits: TextFieldLineLimits.MultiLine,
    horizontalScroll: Boolean,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable (Dp) -> Unit)? = null,
    iconAlignment: Alignment.Vertical = Alignment.Top,
    animatedHeightAlignment: Alignment? = null,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    val textLayout = remember { mutableStateOf<TextLayoutResult?>(null) }
    val scroll = rememberScrollState()
    val multiline = !horizontalScroll
    BasicTextField(
        state = state,
        inputTransformation = inputTransformation,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .then(if (state.text.isNotEmpty()) Modifier.semantics { contentDescription = placeholder } else Modifier),
        keyboardOptions = keyboardOptions,
        onKeyboardAction = { onKeyboardAction() },
        textStyle = textStyle.copy(color = MaterialTheme.colorScheme.onSurface),
        lineLimits = lineLimits,
        onTextLayout = { getResult ->
            if (animatedHeightAlignment != null && multiline) textLayout.value = getResult()
        },
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorator = { input ->
            SearchTextFieldDecoration(
                empty = state.text.isEmpty(),
                shape = SearchStyledTextFieldShape,
                placeholder = placeholder,
                hasTrailingIcon = hasTrailingIcon,
                trailingIcon = trailingIcon,
                leadingIcon = leadingIcon,
                iconAlignment = iconAlignment,
                animatedHeightAlignment = animatedHeightAlignment,
                multiline = multiline,
                maxLines = lineLimits.maxHeightInLines,
                textStyle = textStyle,
                textLayout = textLayout,
                label = null,
                errorMessage = null,
                inputModifier = if (horizontalScroll) Modifier.fillMaxWidth().horizontalScroll(scroll) else Modifier,
                input = input,
            )
        },
    )
}

@Composable
private fun SearchTextFieldDecoration(
    empty: Boolean,
    shape: Shape,
    placeholder: String,
    hasTrailingIcon: Boolean,
    trailingIcon: @Composable (Modifier) -> Unit,
    leadingIcon: (@Composable (Dp) -> Unit)?,
    iconAlignment: Alignment.Vertical,
    animatedHeightAlignment: Alignment?,
    multiline: Boolean,
    maxLines: Int,
    textStyle: TextStyle,
    textLayout: State<TextLayoutResult?>,
    label: String?,
    errorMessage: String?,
    inputModifier: Modifier,
    input: @Composable () -> Unit,
) {
    val compact = label == null && !multiline
    val iconPlacement = if (compact) Alignment.CenterVertically else iconAlignment
    val verticalInset = when {
        compact -> {
            0.dp
        }

        label == null && textStyle.lineHeight.isSp -> {
            val firstLine by remember(textLayout) { derivedStateOf { textLayout.value?.getLineBottom(0) } }
            with(LocalDensity.current) {
                val lineHeight = firstLine?.toDp() ?: textStyle.lineHeight.toDp()
                ((AppDimensions.SearchFieldHeight - lineHeight) / 2).coerceIn(0.dp, AppDimensions.ScreenInset)
            }
        }

        else -> {
            AppDimensions.ScreenInset
        }
    }
    val resize = if (animatedHeightAlignment == null) {
        Modifier
    } else {
        Modifier
            .then(if (multiline) Modifier.clipWholeEditorLines(animatedHeightAlignment, maxLines) { textLayout.value } else Modifier)
            .animateLayoutSize(alignment = animatedHeightAlignment, animationSpec = AppMotion.editorResize())
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (errorMessage == null) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.errorContainer)
            .heightIn(min = AppDimensions.SearchFieldHeight),
        verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Top,
    ) {
        if (leadingIcon != null) {
            Box(
                modifier = Modifier.align(iconPlacement).padding(vertical = FieldIconInset),
            ) { leadingIcon(FieldIconInset) }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(
                    start = if (leadingIcon == null) AppDimensions.ScreenInset else FieldIconInset,
                    end = if (hasTrailingIcon) FieldIconInset else AppDimensions.ScreenInset,
                    top = verticalInset,
                    bottom = verticalInset,
                ).then(resize),
            contentAlignment = if (compact) Alignment.CenterStart else Alignment.TopStart,
        ) {
            if (label == null) {
                if (empty) {
                    AnimatedText(text = placeholder, maxLines = 1, style = textStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(
                    modifier = inputModifier,
                    propagateMinConstraints = true,
                ) { input() }
            } else {
                Column {
                    AnimatedText(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box {
                        if (empty && placeholder.isNotEmpty()) {
                            AnimatedText(text = placeholder, maxLines = 1, style = textStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        input()
                    }
                }
            }
        }
        Box(modifier = Modifier.align(iconPlacement)) {
            trailingIcon(
                Modifier
                    .padding(
                        top = FieldIconInset,
                        bottom = FieldIconInset,
                        end = FieldIconInset,
                    ).size(AppDimensions.ActionMinHeight),
            )
        }
    }
}

private fun Modifier.clipWholeEditorLines(
    alignment: Alignment,
    maxLines: Int,
    textLayout: () -> TextLayoutResult?,
): Modifier = drawWithContent {
    val layout = textLayout()
    if (layout == null || layout.lineCount > maxLines || layout.size.height <= size.height) {
        drawContent()
        return@drawWithContent
    }

    val viewport = IntSize(size.width.roundToInt(), size.height.roundToInt())
    val offset = alignment.align(layout.size, viewport, layoutDirection).y
    val start = -offset.toFloat()
    val end = size.height - offset
    val first = layout.getLineForVerticalPosition(start).let { line ->
        if (layout.getLineTop(line) < start) line + 1 else line
    }
    val last = layout.getLineForVerticalPosition(end).let { line ->
        if (layout.getLineBottom(line) > end) line - 1 else line
    }
    if (first <= last) {
        clipRect(top = layout.getLineTop(first) + offset, bottom = layout.getLineBottom(last) + offset) {
            this@drawWithContent.drawContent()
        }
    }
}
