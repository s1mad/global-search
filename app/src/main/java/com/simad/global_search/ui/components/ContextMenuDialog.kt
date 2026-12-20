package com.simad.global_search.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.animationsEnabled

@Composable
internal fun ContextMenuDialog(
    expanded: Boolean,
    title: String,
    onDismiss: () -> Unit,
    onBack: () -> Unit = onDismiss,
    titleLeading: (@Composable () -> Unit)? = null,
    closeWidth: Dp = AppDimensions.MenuCloseWidth,
    options: List<ContextMenuOption>,
    dismissOnSelection: Boolean = true,
) {
    val visible = expanded && options.isNotEmpty()
    val animated = animationsEnabled(AnimationType.APPEARANCE)
    val stableVisibility = !animated && visible
    val visibility = remember(animated, stableVisibility) { MutableTransitionState(stableVisibility) }
    visibility.targetState = visible
    if (!visibility.currentState && !visibility.targetState) return
    val currentTitle by rememberUpdatedState(title)
    val currentLeading by rememberUpdatedState(titleLeading)
    val currentDismiss by rememberUpdatedState(onDismiss)
    val currentBack by rememberUpdatedState(onBack)
    val currentSelection by rememberUpdatedState<(ContextMenuOption) -> Unit> { option ->
        if (dismissOnSelection) onDismiss()
        option.onClick()
    }
    val currentOptions = remember { mutableStateOf(options) }
    SideEffect {
        if (visible) currentOptions.value = options
    }

    KeyboardOverlayDialog(onBack = { if (visible) currentBack() }) {
        ContextMenuContent(
            visibility = visibility,
            title = currentTitle,
            titleLeading = currentLeading,
            onDismiss = currentDismiss,
            closeWidth = closeWidth,
            options = currentOptions.value,
            onSelect = currentSelection,
        )
    }
}

@Composable
private fun ContextMenuContent(
    visibility: MutableTransitionState<Boolean>,
    title: String,
    titleLeading: (@Composable () -> Unit)?,
    onDismiss: () -> Unit,
    closeWidth: Dp,
    options: List<ContextMenuOption>,
    onSelect: (ContextMenuOption) -> Unit,
) {
    val transition = rememberTransition(transitionState = visibility, label = "contextMenu")
    val reveal by transition.animateFloat(transitionSpec = { AppMotion.spatial() }, label = "menuReveal") {
        if (it) 1f else 0f
    }
    val colors = MaterialTheme.colorScheme
    val bottom = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()
        .coerceAtLeast(AppDimensions.ScreenInset)
    val corner = RoundedCornerShape(AppDimensions.GroupOuterCorner)
    val maxGroupHeight = AppDimensions.MenuTitleHeight + (AppDimensions.MenuRowHeight + AppDimensions.ItemGap) * AppDimensions.MenuVisibleRows
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { alpha = reveal }
                .background(colors.scrim.copy(alpha = 1f / 3f))
                .pointerInput(onDismiss) { detectTapGestures { onDismiss() } },
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .semantics { paneTitle = title }
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(start = AppDimensions.ScreenInset, end = AppDimensions.ScreenInset, bottom = bottom)
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .graphicsLayer { translationY = (size.height + bottom.toPx()) * (1f - reveal) },
            verticalArrangement = Arrangement.spacedBy(AppDimensions.ItemGap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .weight(weight = 1f, fill = false)
                    .heightIn(max = maxGroupHeight)
                    .clip(corner)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppDimensions.ItemGap),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surfaceContainer,
                    shape = RoundedCornerShape(bottomStart = AppDimensions.GroupInnerCorner, bottomEnd = AppDimensions.GroupInnerCorner),
                ) {
                    ContextMenuRowLayout(
                        title = title,
                        minHeight = AppDimensions.MenuTitleHeight,
                        leading = titleLeading,
                        titleWeight = FontWeight.Medium,
                        modifier = Modifier.semantics(mergeDescendants = true) { heading() },
                    ) {}
                }
                options.forEachIndexed { index, option ->
                    ContextMenuRow(
                        title = option.title,
                        subtitle = option.subtitle,
                        selected = option.selected,
                        leadingIcon = option.leadingIcon,
                        last = index == options.lastIndex,
                        onClick = { onSelect(option) },
                    )
                }
            }
            FilledTonalButton(
                onClick = onDismiss,
                modifier = Modifier.widthIn(max = closeWidth).fillMaxWidth().heightIn(min = AppDimensions.MenuCloseHeight),
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                ),
            ) {
                AnimatedText(text = stringResource(R.string.close_help))
            }
        }
    }
}

@Composable
internal fun ContextMenuTitleIcon(content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.size(AppDimensions.MenuTitleIconSize),
        shape = RoundedCornerShape(AppDimensions.MenuTitleIconCorner),
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center, content = { content() })
    }
}

@Composable
private fun ContextMenuRow(
    title: String,
    last: Boolean,
    subtitle: String? = null,
    selected: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val leading: (@Composable () -> Unit)? = if (leadingIcon == null) {
        null
    } else {
        {
            Surface(
                modifier = Modifier.size(AppDimensions.MenuIconSize),
                shape = RoundedCornerShape(AppDimensions.GroupInnerCorner),
                color = if (selected) colors.surfaceContainer else colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) { leadingIcon() }
            }
        }
    }
    val bottom = if (last) AppDimensions.GroupOuterCorner else AppDimensions.GroupInnerCorner
    val shape = animatedGroupedRowShape(
        shape = RoundedCornerShape(
            topStart = AppDimensions.GroupInnerCorner,
            topEnd = AppDimensions.GroupInnerCorner,
            bottomStart = bottom,
            bottomEnd = bottom,
        ),
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = if (selected) colors.primaryContainer else colors.surfaceContainer,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
    ) {
        ContextMenuRowLayout(
            title = title,
            subtitle = subtitle,
            minHeight = AppDimensions.MenuRowHeight,
            leading = leading,
            modifier = Modifier
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { this.selected = selected },
        ) {
            if (selected) {
                Box(modifier = Modifier.size(AppDimensions.MenuActionIconSize), contentAlignment = Alignment.Center) {
                    Icon(painter = painterResource(R.drawable.symbol_check), contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun ContextMenuRowLayout(
    title: String,
    minHeight: Dp,
    leading: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleWeight: FontWeight? = null,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = modifier.heightIn(min = minHeight).padding(
            start = if (leading == null) AppDimensions.ScreenInset else AppDimensions.CardInset,
            end = AppDimensions.ScreenInset,
            top = AppDimensions.CardInset,
            bottom = AppDimensions.CardInset,
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimensions.CardInset),
    ) {
        leading?.invoke()
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.ItemGap),
        ) {
            AnimatedText(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = titleWeight,
            )
            if (!subtitle.isNullOrBlank()) {
                AnimatedText(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing()
    }
}

internal data class ContextMenuOption(
    val title: String,
    val subtitle: String? = null,
    val selected: Boolean = false,
    val leadingIcon: (@Composable () -> Unit)? = null,
    val onClick: () -> Unit,
) {
    constructor(
        title: String,
        @DrawableRes icon: Int,
        onClick: () -> Unit,
    ) : this(
        title = title,
        leadingIcon = { Icon(painter = painterResource(icon), contentDescription = null, modifier = Modifier.size(AppDimensions.MenuActionIconSize)) },
        onClick = onClick,
    )
}
