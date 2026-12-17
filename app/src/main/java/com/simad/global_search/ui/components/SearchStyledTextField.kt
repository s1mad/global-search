package com.simad.global_search.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.painterResource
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
private val FieldIconSize = 48.dp
private val FieldContentInset = AppDimensions.ScreenInset
private val FieldMinimumHeight = AppDimensions.SearchFieldHeight

internal val SearchStyledTextFieldShape = RoundedCornerShape(FieldMinimumHeight / 2)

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
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    label: String? = null,
    errorMessage: String? = null,
    interactionSource: MutableInteractionSource? = null,
) {
    val colors = MaterialTheme.colorScheme
    val textLayout = remember { mutableStateOf<TextLayoutResult?>(null) }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .then(if (errorMessage == null) Modifier else Modifier.semantics { error(errorMessage) }),
        interactionSource = interactionSource,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        textStyle = textStyle.copy(color = colors.onSurface),
        singleLine = singleLine,
        maxLines = maxLines,
        onTextLayout = {
            if (animatedHeightAlignment != null && !singleLine) textLayout.value = it
        },
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { input ->
            val resize = if (animatedHeightAlignment == null) {
                Modifier
            } else {
                Modifier
                    .then(
                        if (singleLine) Modifier else Modifier.clipWholeEditorLines(animatedHeightAlignment, maxLines) { textLayout.value },
                    ).animateLayoutSize(alignment = animatedHeightAlignment, animationSpec = AppMotion.editorResize())
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(if (errorMessage == null) colors.surfaceContainer else colors.errorContainer)
                    .heightIn(min = FieldMinimumHeight),
                verticalAlignment = Alignment.Top,
            ) {
                if (leadingIcon != null) {
                    Box(
                        modifier = Modifier.align(iconAlignment).padding(vertical = FieldIconInset),
                    ) { leadingIcon(FieldIconInset) }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(
                            start = if (leadingIcon == null) FieldContentInset else FieldIconInset,
                            end = if (onClose == null) FieldContentInset else FieldIconInset,
                            top = FieldContentInset,
                            bottom = FieldContentInset,
                        ).then(resize),
                ) {
                    if (label == null) {
                        if (value.text.isEmpty()) {
                            AnimatedText(text = placeholder, maxLines = 1, style = textStyle, color = colors.onSurfaceVariant)
                        }
                        input()
                    } else {
                        Column {
                            AnimatedText(text = label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            Box {
                                if (value.text.isEmpty() && placeholder.isNotEmpty()) {
                                    AnimatedText(text = placeholder, maxLines = 1, style = textStyle, color = colors.onSurfaceVariant)
                                }
                                input()
                            }
                        }
                    }
                }
                if (onClose != null) {
                    IconButton(
                        modifier = Modifier
                            .align(iconAlignment)
                            .padding(
                                top = FieldIconInset,
                                bottom = FieldIconInset,
                                end = FieldIconInset,
                            ).size(FieldIconSize),
                        onClick = onClose,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.symbol_close),
                            contentDescription = closeDescription,
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        },
    )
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
