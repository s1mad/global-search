package com.simad.global_search.feature.search.ui.elements

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.feature.search.ui.icons.SearchBadge
import com.simad.global_search.feature.search.ui.layout.SearchElementHeight
import com.simad.global_search.feature.search.ui.layout.SearchElementShape
import com.simad.global_search.feature.search.ui.layout.resultRowHeight
import com.simad.global_search.feature.search.ui.layout.toComposeShape
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.animatedGroupedRowShape
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.motionColorAsState
import com.simad.global_search.ui.theme.searchResultColor

private val CompactLineHeight = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.Both,
    mode = LineHeightStyle.Mode.PerLine,
)

internal fun TextStyle.resultStyle(compact: Boolean): TextStyle = if (compact) copy(lineHeight = 1.em, lineHeightStyle = CompactLineHeight) else this

internal fun resultTextGap(compact: Boolean) = if (compact) 0.dp else AppDimensions.ItemGap

@Composable
internal fun ResultTextSpacing(
    title: String,
    titleStyle: TextStyle,
    availableHeight: Dp,
    modifier: Modifier = Modifier,
    details: List<String> = emptyList(),
    detailStyle: TextStyle = titleStyle,
    gap: Dp = 0.dp,
    content: @Composable (Boolean) -> Unit,
) {
    val density = LocalDensity.current
    if (density.resultRowHeight() == SearchElementHeight) {
        Box(modifier) { content(false) }
        return
    }
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val bounds = Constraints(maxWidth = constraints.maxWidth)
        val height = measurer.measure(title, titleStyle, constraints = bounds).size.height +
            details.sumOf { measurer.measure(it, detailStyle, constraints = bounds).size.height + with(density) { gap.roundToPx() } }
        content(height > with(density) { availableHeight.roundToPx() })
    }
}

internal enum class SearchElementVariant {
    Row,
    Grid,
}

@Composable
internal fun SearchElement(
    variant: SearchElementVariant,
    shape: SearchElementShape,
    title: String,
    subtitle: String?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    copied: Boolean = false,
    preserveGroupShape: Boolean = false,
    shrinkSubtitleToFit: Boolean = false,
    subtitleMatches: List<IntRange> = emptyList(),
    caption: String? = null,
    neighborTitle: String? = null,
    neighborSubtitle: String? = null,
    resultQuery: String? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    leading: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val grid = variant == SearchElementVariant.Grid
    val copyStatus = if (copied) stringResource(R.string.copied) else null
    val container by motionColorAsState(
        AnimationType.SEARCH_RESULTS,
        targetValue = if (selected && preserveGroupShape) colors.primaryContainer else colors.searchResultColor(selected = selected),
        animationSpec = AppMotion.spatial(),
        label = "search element container",
    )
    val foreground by motionColorAsState(
        AnimationType.SEARCH_RESULTS,
        targetValue = if (selected) colors.onPrimaryContainer else colors.onSurface,
        animationSpec = AppMotion.spatial(),
        label = "search element title",
    )
    val subtitleColor by motionColorAsState(
        AnimationType.SEARCH_RESULTS,
        targetValue = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        animationSpec = AppMotion.spatial(),
        label = "search element subtitle",
    )
    val targetShape = if (selected && !preserveGroupShape) SearchElementShape.Single else shape
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = animatedGroupedRowShape(shape = targetShape.toComposeShape()),
        color = container,
        contentColor = foreground,
    ) {
        ResultRowLayout(
            titleStyle = if (grid) typography.bodyMedium else typography.bodyLarge,
            subtitleStyle = if (grid) typography.bodySmall else typography.bodyMedium,
            title = title,
            subtitle = subtitle,
            hasCaption = caption != null,
            neighborTitle = neighborTitle,
            neighborSubtitle = neighborSubtitle,
        ) { height, titleStyle, subtitleStyle, gap ->
            Row(
                modifier = Modifier
                    .height(height)
                    .then(
                        if (onClick == null) {
                            Modifier
                        } else {
                            Modifier
                                .combinedClickable(
                                    role = Role.Button,
                                    onClick = onClick,
                                    onLongClick = onLongClick,
                                    onLongClickLabel = onLongClickLabel,
                                ).semantics {
                                    this.selected = selected
                                    if (copyStatus != null) {
                                        stateDescription = copyStatus
                                        liveRegion = LiveRegionMode.Polite
                                    }
                                }
                        },
                    ).padding(horizontal = AppDimensions.CardInset),
                horizontalArrangement = Arrangement.spacedBy(AppDimensions.CardInset),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchBadge(
                    modifier = Modifier
                        .width(AppDimensions.BadgeSize)
                        .padding(vertical = AppDimensions.CardInset)
                        .fillMaxHeight()
                        .clearAndSetSemantics {},
                    selected = selected,
                    content = leading,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(AppDimensions.CardInset),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnimatedText(
                            text = title,
                            crossfadeKey = resultQuery,
                            style = titleStyle,
                            maxLines = if (subtitle == null && caption == null) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = caption != null),
                        )
                        if (caption != null) SearchElementCaption(caption, subtitleColor)
                    }
                    if (subtitle != null) {
                        SearchElementSubtitle(
                            text = subtitle,
                            resultQuery = resultQuery,
                            matches = subtitleMatches,
                            shrinkToFit = shrinkSubtitleToFit,
                            style = subtitleStyle,
                            color = subtitleColor,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultRowLayout(
    titleStyle: TextStyle,
    subtitleStyle: TextStyle,
    title: String,
    subtitle: String?,
    hasCaption: Boolean,
    neighborTitle: String?,
    neighborSubtitle: String?,
    content: @Composable (Dp, TextStyle, TextStyle, Dp) -> Unit,
) {
    val density = LocalDensity.current
    if (density.resultRowHeight() == SearchElementHeight) {
        content(SearchElementHeight, titleStyle, subtitleStyle, AppDimensions.ItemGap)
        return
    }
    val measurer = rememberTextMeasurer()
    BoxWithConstraints {
        val inset = with(density) { AppDimensions.CardInset.roundToPx() }
        val badge = with(density) { AppDimensions.BadgeSize.roundToPx() }
        val minimum = with(density) { SearchElementHeight.roundToPx() }
        val bounds = Constraints(maxWidth = (constraints.maxWidth - badge - inset * 3).coerceAtLeast(1))

        fun textHeight(
            label: String,
            detail: String?,
            compact: Boolean,
        ): Int {
            val measured = measurer.measure(
                text = label,
                style = titleStyle.resultStyle(compact),
                maxLines = if (detail != null || hasCaption) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                constraints = bounds,
            )
            if (detail == null) return measured.size.height
            val secondary = measurer.measure(
                text = detail,
                style = subtitleStyle.resultStyle(compact),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = bounds,
            )
            return measured.size.height + secondary.size.height + with(density) { resultTextGap(compact).roundToPx() }
        }

        val compact = textHeight(title, subtitle, false) + inset > minimum
        val own = if (compact) textHeight(title, subtitle, true) + inset else minimum
        val other = if (neighborTitle != null && textHeight(neighborTitle, neighborSubtitle, false) + inset > minimum) {
            textHeight(neighborTitle, neighborSubtitle, true) + inset
        } else {
            minimum
        }
        val height = with(density) { maxOf(minimum, own, other).toDp() }
        content(height, titleStyle.resultStyle(compact), subtitleStyle.resultStyle(compact), resultTextGap(compact))
    }
}

@Composable
private fun SearchElementCaption(
    text: String,
    color: Color,
) {
    AnimatedText(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

internal val MinimumSubtitleSize = 10.sp
private val SubtitleSizeStep = 0.5.sp

@Composable
private fun SearchElementSubtitle(
    text: String,
    matches: List<IntRange>,
    shrinkToFit: Boolean,
    style: TextStyle,
    color: Color,
    resultQuery: String?,
) {
    val colors = MaterialTheme.colorScheme
    val highlight = SpanStyle(color = colors.onPrimary)
    val display = remember(text, matches, highlight) {
        highlightedSubtitle(text = text, matches = matches, highlight = highlight)
    }
    BoxWithConstraints {
        AnimatedText(
            text = display,
            roundedHighlight = (highlight to colors.primary).takeIf { matches.isNotEmpty() },
            crossfadeKey = resultQuery,
            style = if (shrinkToFit) fittedSubtitleStyle(display, style, constraints.maxWidth) else style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun fittedSubtitleStyle(
    text: AnnotatedString,
    style: TextStyle,
    maxWidth: Int,
): TextStyle {
    val measurer = rememberTextMeasurer()
    return remember(text, style, maxWidth, measurer) {
        var fittedStyle = style
        while (
            fittedStyle.fontSize > MinimumSubtitleSize &&
            measurer
                .measure(
                    text = text,
                    style = fittedStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    constraints = Constraints(maxWidth = maxWidth),
                ).isLineEllipsized(0)
        ) {
            fittedStyle = style.copy(fontSize = (fittedStyle.fontSize.value - SubtitleSizeStep.value).coerceAtLeast(MinimumSubtitleSize.value).sp)
        }
        fittedStyle
    }
}

internal fun highlightedSubtitle(
    text: String,
    matches: List<IntRange>,
    highlight: SpanStyle,
): AnnotatedString = buildAnnotatedString {
    append(text)
    for (match in matches) {
        if (match.first >= text.length) break
        addStyle(style = highlight, start = match.first, end = minOf(text.length, match.last + 1))
    }
}
