package com.simad.global_search.feature.search.ui.elements

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.feature.search.presentation.EventAccent
import com.simad.global_search.feature.search.ui.icons.SearchBadge
import com.simad.global_search.feature.search.ui.layout.SearchElementHeight
import com.simad.global_search.feature.search.ui.layout.SearchElementShape
import com.simad.global_search.feature.search.ui.layout.toComposeShape
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.animatedGroupedRowShape
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.animationsEnabled
import com.simad.global_search.ui.theme.calendarBadgeColors
import com.simad.global_search.ui.theme.motionColorAsState
import com.simad.global_search.ui.theme.toneAgainst
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val CalendarProgressSize = 22.dp
private val CalendarDatePadding = 4.dp

private val CalendarTitleWeight = FontWeight(450)
private val CalendarTitleHeight = AppDimensions.BadgeSize - CalendarProgressSize - AppDimensions.ItemGap
private val CalendarDayHeight = 24.dp
private val CalendarMonthHeight = AppDimensions.BadgeSize - CalendarDayHeight - CalendarDatePadding * 2

internal fun ColorScheme.calendarCardColor(
    accent: EventAccent,
): Color = when (accent) {
    EventAccent.DEFAULT -> surfaceContainerLow
    EventAccent.FINISHED -> surfaceContainer
    EventAccent.UPCOMING -> surfaceContainerHigh
    EventAccent.ONGOING -> surfaceContainerHighest
}

@Composable
internal fun CalendarSearchElement(
    title: String,
    date: LocalDate,
    timeLabel: String,
    shape: SearchElementShape,
    modifier: Modifier = Modifier,
    statusLabel: String? = null,
    calendarColor: Color? = null,
    eventAccent: EventAccent = EventAccent.DEFAULT,
    progress: Float? = null,
    selected: Boolean = false,
    resultQuery: String? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val background by motionColorAsState(
        AnimationType.SEARCH_RESULTS,
        targetValue = colors.calendarCardColor(eventAccent),
        animationSpec = AppMotion.spatial(),
        label = "calendarEventBackground",
    )
    val badge = remember(colors, calendarColor, background) { colors.calendarBadgeColors(calendarColor, background) }
    val foreground = if (eventAccent == EventAccent.ONGOING) colors.onPrimaryContainer else colors.onSurface
    val timeColor = if (eventAccent == EventAccent.DEFAULT) {
        colors.onSurfaceVariant
    } else {
        toneAgainst(tint = colors.primary, background = background, fallback = foreground)
    }
    Surface(
        onClick = onClick,
        shape = animatedGroupedRowShape(shape = shape.toComposeShape()),
        color = background,
        border = if (selected) BorderStroke(1.dp, colors.primary) else null,
        contentColor = foreground,
        modifier = modifier
            .fillMaxWidth()
            .height(SearchElementHeight)
            .semantics { this.selected = selected },
    ) {
        CalendarCardBody(
            title = title,
            resultQuery = resultQuery,
            date = date,
            timeLabel = timeLabel,
            statusLabel = statusLabel,
            dateBackground = badge.background,
            dateText = badge.foreground,
            timeColor = timeColor,
            statusColor = colors.onSurfaceVariant,
            progress = progress,
        )
    }
}

@Composable
private fun CalendarCardBody(
    title: String,
    resultQuery: String?,
    date: LocalDate,
    timeLabel: String,
    statusLabel: String?,
    dateBackground: Color,
    dateText: Color,
    timeColor: Color,
    statusColor: Color,
    progress: Float?,
) {
    val locale = LocalConfiguration.current.locales[0]
    val monthLabel = remember(date, locale) {
        val month = date.format(DateTimeFormatter.ofPattern("MMM", locale))
        if (locale.language == "ru") month.trimEnd('.') else month
    }
    Row(
        modifier = Modifier.padding(AppDimensions.CardInset),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(AppDimensions.CardInset),
    ) {
        SearchBadge(
            modifier = Modifier.size(AppDimensions.BadgeSize),
            containerColor = dateBackground,
            contentColor = dateText,
        ) {
            Column(
                modifier = Modifier.padding(vertical = CalendarDatePadding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedText(
                    text = date.dayOfMonth.toString(),
                    crossfadeKey = resultQuery,
                    style = with(LocalDensity.current) {
                        fitCalendarLineStyle(style = MaterialTheme.typography.titleMedium, height = CalendarDayHeight)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                AnimatedText(
                    text = monthLabel,
                    crossfadeKey = resultQuery,
                    style = with(LocalDensity.current) {
                        fitCalendarLineStyle(style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp), height = CalendarMonthHeight)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            AnimatedText(
                text = title,
                crossfadeKey = resultQuery,
                modifier = Modifier.fillMaxWidth(),
                style = with(LocalDensity.current) {
                    fitCalendarLineStyle(style = MaterialTheme.typography.bodyLarge.copy(fontWeight = CalendarTitleWeight), height = CalendarTitleHeight)
                },
                softWrap = false,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(max = CalendarProgressSize),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val textAlignment = if (progress == null) Modifier.alignByBaseline() else Modifier
                AnimatedText(
                    text = timeLabel,
                    crossfadeKey = resultQuery,
                    modifier = Modifier.weight(1f).then(textAlignment),
                    style = with(LocalDensity.current) {
                        fitCalendarLineStyle(style = MaterialTheme.typography.bodyMedium, height = CalendarProgressSize)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = timeColor,
                )
                if (statusLabel != null) {
                    AnimatedText(
                        text = statusLabel,
                        crossfadeKey = resultQuery,
                        modifier = textAlignment,
                        style = with(LocalDensity.current) {
                            fitCalendarLineStyle(style = MaterialTheme.typography.labelMedium, height = CalendarProgressSize)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = statusColor,
                    )
                }
                if (progress != null) {
                    CalendarProgress(
                        progress = progress,
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
    }
}

private fun Density.fitCalendarLineStyle(
    style: TextStyle,
    height: Dp,
): TextStyle {
    val lineHeight = style.lineHeight.toPx()
    val limit = height.roundToPx().toFloat()
    if (lineHeight <= limit) return style
    return style.copy(
        fontSize = (style.fontSize.toPx() * (limit / lineHeight)).toSp(),
        lineHeight = limit.toSp(),
    )
}

@Composable
private fun CalendarProgress(
    progress: Float,
    color: Color,
    trackColor: Color,
) {
    val description = stringResource(R.string.calendar_ongoing)
    val indicator = Modifier.size(CalendarProgressSize).semantics { contentDescription = description }
    if (!animationsEnabled(AnimationType.SEARCH_RESULTS)) {
        CircularProgressIndicator(progress = { progress }, modifier = indicator, color = color, trackColor = trackColor, strokeWidth = 2.dp)
        return
    }
    val value by animateFloatAsState(targetValue = progress, animationSpec = AppMotion.spatial(), label = "calendarElapsed")
    val width = with(LocalDensity.current) { 2.dp.toPx() }
    CircularWavyProgressIndicator(
        progress = { value },
        modifier = indicator,
        color = color,
        trackColor = trackColor,
        stroke = Stroke(width = width, cap = StrokeCap.Round),
        trackStroke = Stroke(width = width, cap = StrokeCap.Round),
        gapSize = 2.dp,
        waveSpeed = 12.dp,
    )
}
