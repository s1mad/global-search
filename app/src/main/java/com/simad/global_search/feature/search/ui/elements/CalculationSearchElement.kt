package com.simad.global_search.feature.search.ui.elements

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.feature.search.presentation.CalculationAnswerDisplay
import com.simad.global_search.feature.search.ui.icons.SearchBadge
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.AppSymbol
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.MotionCrossfade
import com.simad.global_search.ui.theme.TrackLayoutReflow
import com.simad.global_search.ui.theme.animateLayoutSize
import com.simad.global_search.ui.theme.animationsEnabled
import com.simad.global_search.ui.theme.motionColorAsState
import com.simad.global_search.ui.theme.searchResultColor
import com.simad.global_search.ui.withCompactLineSpacing

internal data class CalculationResponse(
    val answers: List<CalculationAnswerDisplay>,
    val problem: String?,
)

@Composable
internal fun CalculationSearchElement(
    answer: CalculationAnswerDisplay?,
    resultNumber: Int? = null,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    problem: String? = null,
    shape: Shape = RoundedCornerShape(AppDimensions.GroupOuterCorner),
    onClick: (() -> Unit)?,
) {
    CalculationResponseSurface(
        modifier = modifier.semantics { this.selected = selected },
        shape = if (selected) RoundedCornerShape(AppDimensions.GroupOuterCorner) else shape,
        response = CalculationResponse(answers = listOfNotNull(answer), problem = problem),
        selected = selected,
        alignment = Alignment.BottomCenter,
        resultNumber = resultNumber,
        onCopy = { onClick },
    )
}

@Composable
internal fun CalculationResponseSurface(
    shape: Shape,
    response: CalculationResponse,
    alignment: Alignment,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
    selected: Boolean = false,
    draftNumber: Int? = null,
    resultNumber: Int? = null,
    separation: Float = 1f,
    onCopy: (Int) -> (() -> Unit)?,
) {
    val draft = draftNumber != null
    val problem = response.problem != null
    val color by motionColorAsState(
        AnimationType.TEXT,
        targetValue = when {
            problem -> MaterialTheme.colorScheme.errorContainer
            selected -> MaterialTheme.colorScheme.primaryContainer
            draft -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> MaterialTheme.colorScheme.searchResultColor()
        },
        animationSpec = AppMotion.spatial(),
        label = "Calculation background",
    )
    val contentColor by motionColorAsState(
        AnimationType.TEXT,
        targetValue = when {
            problem -> MaterialTheme.colorScheme.onErrorContainer
            selected -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = AppMotion.spatial(),
        label = "Calculation foreground",
    )
    val animated = animationsEnabled(AnimationType.TEXT)
    val answer: @Composable (CalculationResponse) -> Unit = { displayed ->
        Column(
            modifier = Modifier.animateLayoutSize(alignment = alignment, type = AnimationType.TEXT),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.ItemGap),
        ) {
            displayed.answers.forEachIndexed { index, value ->
                val number = if (displayed.answers.size > 1) index + 1 else resultNumber
                CalculationAnswerContent(
                    answer = value,
                    copyDescription = when {
                        draftNumber != null && number != null -> stringResource(R.string.copy_draft_answer, number, draftNumber)
                        draftNumber != null -> stringResource(R.string.copy_draft_result, draftNumber)
                        number != null -> stringResource(R.string.copy_numbered_result, number)
                        else -> stringResource(R.string.copy_result)
                    },
                    selected = selected,
                    onClick = if (displayed == response) onCopy(index) else null,
                )
            }
            displayed.problem?.let { CalculationProblemContent(message = it, compact = draft) }
        }
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = if (draft) lerp(MaterialTheme.colorScheme.surfaceContainer, color, separation) else color,
        contentColor = contentColor,
    ) {
        if (!animated) {
            Box(modifier = contentModifier, contentAlignment = alignment) { answer(response) }
            return@Surface
        }
        val transition = updateTransition(targetState = response, label = "Calculation response")
        val switchingKind = (transition.currentState.problem != null) != problem
        TrackLayoutReflow(running = switchingKind || transition.isRunning)
        transition.AnimatedContent(
            modifier = contentModifier,
            contentAlignment = alignment,
            contentKey = { it.problem != null },
            transitionSpec = {
                (fadeIn(tween(durationMillis = 120, delayMillis = 80)) togetherWith fadeOut(tween(durationMillis = 120)))
                    .using(SizeTransform { _, _ -> AppMotion.spatial() })
            },
        ) { displayed -> answer(displayed) }
    }
}

@Composable
private fun CalculationProblemContent(
    message: String,
    compact: Boolean,
) {
    val height = if (compact) AppDimensions.CalculationDraftProblemHeight else AppDimensions.CalculationProblemHeight
    val style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .padding(
                horizontal = if (compact) AppDimensions.ScreenInset else AppDimensions.CalculationProblemInset,
                vertical = AppDimensions.BottomSpacing,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        ResultTextSpacing(message, style, height - AppDimensions.BottomSpacing * 2) { tight ->
            AnimatedText(text = message, style = style.withCompactLineSpacing(tight))
        }
    }
}

@Composable
private fun CalculationAnswerContent(
    answer: CalculationAnswerDisplay,
    copyDescription: String,
    selected: Boolean = false,
    onClick: (() -> Unit)?,
) {
    val titleStyle = MaterialTheme.typography.bodyLarge.copy(
        fontFamily = if (answer.monospaced) FontFamily.Monospace else MaterialTheme.typography.bodyLarge.fontFamily,
        fontWeight = FontWeight.Medium,
    )
    val detailStyle = if (answer.monospaced) MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace) else MaterialTheme.typography.bodyMedium
    val detailColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true }
            .padding(
                start = AppDimensions.CalculationProblemInset,
                end = AppDimensions.CardInset,
                top = AppDimensions.CardInset,
                bottom = AppDimensions.CardInset,
            ),
        horizontalArrangement = Arrangement.spacedBy(AppDimensions.BottomSpacing),
        verticalAlignment = Alignment.Top,
    ) {
        ResultTextSpacing(
            title = answer.title,
            titleStyle = titleStyle,
            availableHeight = AppDimensions.BadgeSize,
            modifier = Modifier.weight(1f),
            details = listOfNotNull(answer.fraction, answer.subtitle, answer.scientific),
            detailStyle = detailStyle,
            gap = AppDimensions.ItemGap,
        ) { tight ->
            Column(
                modifier = Modifier.heightIn(min = AppDimensions.BadgeSize),
                verticalArrangement = Arrangement.spacedBy(resultTextGap(tight), Alignment.CenterVertically),
            ) {
                CalculationAnswer(
                    title = answer.title,
                    fraction = answer.fraction,
                    titleStyle = titleStyle.withCompactLineSpacing(tight),
                    fractionStyle = detailStyle.withCompactLineSpacing(tight),
                    fractionColor = detailColor,
                )
                if (answer.subtitle != null) {
                    AnimatedText(
                        text = answer.subtitle,
                        color = detailColor,
                        style = detailStyle.withCompactLineSpacing(tight),
                    )
                }
                if (answer.scientific != null) {
                    AnimatedText(
                        text = answer.scientific,
                        color = if (selected) detailColor.copy(alpha = 0.76f) else detailColor,
                        style = detailStyle.withCompactLineSpacing(tight),
                    )
                }
            }
        }
        if (answer.copied != null) {
            CopyFeedback(copyDescription = copyDescription, copied = answer.copied, selected = selected, onCopy = onClick)
        } else {
            AppSymbol(
                painter = painterResource(R.drawable.symbol_arrow_forward),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CopyFeedback(
    copyDescription: String,
    copied: Boolean,
    selected: Boolean,
    onCopy: (() -> Unit)?,
) {
    val description = if (copied) stringResource(R.string.copied) else copyDescription
    val container by motionColorAsState(
        AnimationType.TEXT,
        targetValue = if (copied) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = AppMotion.spatial(),
        label = "Copy background",
    )
    val foreground by motionColorAsState(
        AnimationType.TEXT,
        targetValue = when {
            copied -> MaterialTheme.colorScheme.onSecondaryContainer
            selected -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = AppMotion.spatial(),
        label = "Copy foreground",
    )
    SearchBadge(
        modifier = Modifier.size(AppDimensions.BadgeSize).semantics {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
        },
        corner = AppDimensions.CalculationCopyCorner,
        containerColor = container,
        contentColor = foreground,
        enabled = onCopy != null,
        onClick = { onCopy?.invoke() },
    ) {
        MotionCrossfade(
            AnimationType.TEXT,
            targetState = copied,
            animationSpec = tween(durationMillis = 180),
            label = "copyFeedback",
        ) { isCopied ->
            AppSymbol(
                painter = painterResource(if (isCopied) R.drawable.symbol_check else R.drawable.symbol_content_copy),
                contentDescription = null,
            )
        }
    }
}

private val GroupedNumber = Regex("([+−-]?)([0-9]{1,3})(?: [0-9]{3})+(?:[.,][0-9]+)?")

@Composable
private fun CalculationAnswer(
    title: String,
    fraction: String?,
    titleStyle: TextStyle,
    fractionStyle: TextStyle,
    fractionColor: Color,
) {
    val groups = remember(title) { GroupedNumber.matchEntire(title) }
    BoxWithConstraints {
        val style = if (groups != null && titleStyle.fontFamily == FontFamily.Monospace) {
            titleStyle.copy(
                textIndent = groupedNumberIndent(
                    answer = title,
                    style = titleStyle,
                    leadingDigits = groups.groupValues[2].length,
                    signLength = groups.groupValues[1].length,
                    maxWidth = constraints.maxWidth,
                ),
            )
        } else {
            titleStyle
        }
        AnimatedText(text = title, style = style)
    }
    if (fraction != null) {
        AnimatedText(
            text = fraction,
            style = fractionStyle,
            color = fractionColor,
        )
    }
}

@Composable
private fun groupedNumberIndent(
    answer: String,
    style: TextStyle,
    leadingDigits: Int,
    signLength: Int,
    maxWidth: Int,
): TextIndent {
    val missingDigits = 3 - leadingDigits
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(answer, style, maxWidth, missingDigits, signLength, measurer, density) {
        val layout = measurer.measure(text = answer, style = style, constraints = Constraints(maxWidth = maxWidth))
        if (layout.lineCount == 1 || (missingDigits == 0 && signLength == 0)) {
            TextIndent.None
        } else {
            val sample = measurer.measure(text = "00", style = style, softWrap = false)
            val digitWidth = with(density) { sample.getHorizontalPosition(offset = 1, usePrimaryDirection = true).toSp() }
            TextIndent(firstLine = digitWidth * missingDigits, restLine = if (signLength == 0) 0.sp else digitWidth)
        }
    }
}
