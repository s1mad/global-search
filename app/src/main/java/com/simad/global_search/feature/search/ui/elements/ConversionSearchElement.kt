package com.simad.global_search.feature.search.ui.elements

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.feature.search.presentation.SearchConversionStatus
import com.simad.global_search.feature.search.ui.icons.SearchBadge
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.AppSymbol
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.MotionCrossfade
import com.simad.global_search.ui.theme.TrackLayoutReflow
import com.simad.global_search.ui.theme.animationsEnabled
import kotlinx.coroutines.delay

internal data class ConversionCellDisplay(
    val amount: String,
    val unit: String,
    val unitName: String,
    val unitDescription: String,
    val copyDescription: String?,
    val copySequence: Long?,
    val onChoose: (() -> Unit)?,
    val onCopy: (() -> Unit)?,
)

@Composable
internal fun ConversionSearchElement(
    from: ConversionCellDisplay,
    to: ConversionCellDisplay,
    status: SearchConversionStatus?,
    selected: Boolean,
    swapDescription: String,
    onSwap: (() -> Unit)?,
) {
    val amountStyle = MaterialTheme.typography.titleMedium.copy(
        fontSize = 18.sp,
        fontWeight = FontWeight.Medium,
        textDirection = TextDirection.Ltr,
    )
    val horizontalStyle = amountStyle.copy(fontSize = 16.sp)
    val minimumStyle = amountStyle.copy(fontSize = 10.sp)
    val autoSize = remember { TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 18.sp, stepSize = 0.25.sp) }
    val measurer = rememberTextMeasurer()
    Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SearchResultGap)) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val badgeAndGap = AppDimensions.CardInset + AppDimensions.BadgeSize
            val halfWidth = (maxWidth - AppDimensions.ConversionSeam) / 2
            val horizontalTextWidth = with(LocalDensity.current) {
                (halfWidth - AppDimensions.CardInset - AppDimensions.ConversionCenterInset - badgeAndGap).roundToPx()
            }
            val fullTextWidth = with(LocalDensity.current) {
                (maxWidth - AppDimensions.CardInset * 2 - badgeAndGap).roundToPx()
            }

            fun amountWidth(
                amount: String,
                style: TextStyle,
            ) = measurer.measure(amount, style = style, softWrap = false, maxLines = 1).size.width

            val stack = amountWidth(from.amount, horizontalStyle) > horizontalTextWidth || amountWidth(to.amount, horizontalStyle) > horizontalTextWidth
            val fromScrolls = amountWidth(from.amount, minimumStyle) > fullTextWidth
            val toScrolls = amountWidth(to.amount, minimumStyle) > fullTextWidth
            val progress = if (animationsEnabled(AnimationType.TEXT)) {
                val transition = updateTransition(stack, label = "conversionLayout")
                val animated by transition.animateFloat(transitionSpec = { AppMotion.spatial() }, label = "conversionStack") { if (it) 1f else 0f }
                TrackLayoutReflow(transition.currentState != transition.targetState)
                animated
            } else if (stack) {
                1f
            } else {
                0f
            }
            ConversionPairLayout(
                progress = progress,
                from = {
                    ConversionCell(
                        display = from,
                        from = true,
                        amountStyle = if (fromScrolls) minimumStyle else amountStyle,
                        autoSize = autoSize.takeUnless { fromScrolls },
                        progress = progress,
                        emphasized = false,
                    )
                },
                to = {
                    ConversionCell(
                        display = to,
                        from = false,
                        amountStyle = if (toScrolls) minimumStyle else amountStyle,
                        autoSize = autoSize.takeUnless { toScrolls },
                        progress = progress,
                        emphasized = selected && status == null,
                        modifier = Modifier.semantics { this.selected = selected },
                    )
                },
                swap = { ConversionSwap(description = swapDescription, onSwap = onSwap, rotation = 90f * progress) },
            )
        }
        if (status != null) ConversionStatusSearchElement(status)
    }
}

@Composable
private fun ConversionPairLayout(
    progress: Float,
    from: @Composable () -> Unit,
    to: @Composable () -> Unit,
    swap: @Composable () -> Unit,
) {
    Layout(
        content = {
            from()
            to()
            swap()
        },
    ) { measurables, constraints ->
        val gap = AppDimensions.ConversionSeam.roundToPx()
        val available = (constraints.maxWidth - gap).coerceAtLeast(0)
        val fromWidth = lerp(available / 2, constraints.maxWidth, widthProgress(progress))
        val toWidth = lerp(available - available / 2, constraints.maxWidth, widthProgress(progress))
        val fromCell = measurables[0].measure(Constraints.fixedWidth(fromWidth))
        val toCell = measurables[1].measure(Constraints.fixedWidth(toWidth))
        val swapButton = measurables[2].measure(Constraints(maxWidth = constraints.maxWidth))
        val cellHeight = maxOf(fromCell.height, toCell.height)
        val separation = lerp(0, cellHeight + gap, heightProgress(progress))
        val height = cellHeight + separation
        layout(constraints.maxWidth, height) {
            fromCell.placeRelative(0, (cellHeight - fromCell.height) / 2)
            toCell.placeRelative(constraints.maxWidth - toWidth, (cellHeight - toCell.height) / 2 + separation)
            swapButton.placeRelative((constraints.maxWidth - swapButton.width) / 2, (height - swapButton.height) / 2)
        }
    }
}

private const val CONVERSION_SEPARATE_PHASE = 0.58f

private fun heightProgress(progress: Float) = (progress / CONVERSION_SEPARATE_PHASE).coerceAtMost(1f)

private fun widthProgress(progress: Float) = ((progress - CONVERSION_SEPARATE_PHASE) / (1f - CONVERSION_SEPARATE_PHASE)).coerceAtLeast(0f)

private fun conversionCellShape(
    from: Boolean,
    progress: Float,
): Shape {
    val widening = lerp(AppDimensions.GroupInnerCorner, AppDimensions.GroupOuterCorner, progress)
    val narrowing = lerp(AppDimensions.GroupOuterCorner, AppDimensions.GroupInnerCorner, progress)
    return RoundedCornerShape(
        topStart = if (from) AppDimensions.GroupOuterCorner else AppDimensions.GroupInnerCorner,
        topEnd = if (from) widening else narrowing,
        bottomStart = if (from) narrowing else widening,
        bottomEnd = if (from) AppDimensions.GroupInnerCorner else AppDimensions.GroupOuterCorner,
    )
}

@Composable
private fun ConversionSwap(
    description: String,
    onSwap: (() -> Unit)?,
    rotation: Float,
) {
    FilledIconButton(
        onClick = { onSwap?.invoke() },
        modifier = Modifier.size(AppDimensions.CurrencySwapSize),
        enabled = onSwap != null,
        shape = RoundedCornerShape(AppDimensions.BadgeCorner),
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
    ) {
        AppSymbol(
            painter = painterResource(R.drawable.symbol_swap_horiz),
            contentDescription = description,
            modifier = Modifier.rotate(rotation),
        )
    }
}

@Composable
private fun ConversionCell(
    display: ConversionCellDisplay,
    from: Boolean,
    amountStyle: TextStyle,
    autoSize: TextAutoSize?,
    progress: Float,
    emphasized: Boolean,
    modifier: Modifier = Modifier,
) {
    val foreground = if (emphasized) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val horizontalInset = lerp(AppDimensions.ConversionCenterInset, AppDimensions.CardInset, widthProgress(progress))
    val verticalInset = lerp(AppDimensions.CardInset, AppDimensions.ConversionCenterInset, heightProgress(progress))
    Surface(
        onClick = { display.onCopy?.invoke() },
        enabled = display.onCopy != null,
        modifier = modifier.semantics {
            display.copyDescription?.let {
                role = Role.Button
                contentDescription = it
            }
        },
        shape = conversionCellShape(from, progress),
        color = if (emphasized) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = foreground,
    ) {
        Row(
            modifier = Modifier.heightIn(min = AppDimensions.ConversionCellHeight).padding(
                start = if (from) AppDimensions.CardInset else horizontalInset,
                end = if (from) horizontalInset else AppDimensions.CardInset,
                top = if (from) AppDimensions.CardInset else verticalInset,
                bottom = if (from) verticalInset else AppDimensions.CardInset,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.CardInset),
        ) {
            val badge: @Composable () -> Unit = {
                SearchBadge(
                    modifier = Modifier.size(AppDimensions.BadgeSize).semantics { contentDescription = display.unitDescription },
                    selected = emphasized,
                    contentColor = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = display.onChoose,
                ) {
                    ConversionBadge(unit = display.unit, copySequence = display.copySequence)
                }
            }
            if (from) badge()
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = if (from) Alignment.Start else Alignment.End,
            ) {
                AnimatedText(
                    text = display.amount,
                    modifier = if (autoSize == null) Modifier.horizontalScroll(rememberScrollState()) else Modifier,
                    autoSize = autoSize,
                    style = amountStyle,
                    softWrap = false,
                    maxLines = 1,
                )
                AnimatedText(
                    text = display.unitName,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Normal,
                    color = if (emphasized) foreground else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!from) badge()
        }
    }
}

private enum class ConversionBadgeState { UNIT, COPYING, COPIED }

@Composable
private fun ConversionBadge(
    unit: String,
    copySequence: Long?,
) {
    var checked by remember(copySequence) { mutableStateOf(false) }
    val animated = animationsEnabled(AnimationType.TEXT)
    LaunchedEffect(copySequence, animated) {
        if (copySequence != null && animated) {
            delay(140)
            checked = true
        }
    }
    val state = when {
        copySequence == null -> ConversionBadgeState.UNIT
        checked || !animated -> ConversionBadgeState.COPIED
        else -> ConversionBadgeState.COPYING
    }
    val description = when (state) {
        ConversionBadgeState.UNIT -> ""
        ConversionBadgeState.COPYING -> stringResource(R.string.copy_result)
        ConversionBadgeState.COPIED -> stringResource(R.string.copied)
    }
    MotionCrossfade(
        AnimationType.TEXT,
        targetState = state,
        modifier = Modifier.fillMaxSize().semantics {
            if (description.isNotEmpty()) {
                stateDescription = description
                liveRegion = LiveRegionMode.Polite
            }
        },
        animationSpec = tween(durationMillis = 100),
        label = "conversionCopy",
    ) { displayed ->
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when (displayed) {
                ConversionBadgeState.UNIT -> AnimatedText(
                    text = unit,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                    lineHeight = 1.2.em,
                    autoSize = with(LocalDensity.current) { TextAutoSize.StepBased(minFontSize = 9.dp.toSp(), maxFontSize = 13.sp) },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                ConversionBadgeState.COPYING -> AppSymbol(painter = painterResource(R.drawable.symbol_content_copy), contentDescription = null)

                ConversionBadgeState.COPIED -> AppSymbol(painter = painterResource(R.drawable.symbol_check), contentDescription = null)
            }
        }
    }
}
