package com.simad.global_search.ui.components

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.animationsEnabled
import com.simad.global_search.ui.theme.withAnimationEnabled
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun InfoDialog(
    title: String,
    text: String,
    dismiss: () -> Unit,
    confirmLabel: String? = null,
    dismissLabel: String? = null,
    selectable: Boolean = false,
    confirm: (() -> Unit)? = null,
    actions: List<InfoDialogAction>? = null,
    overKeyboard: Boolean = false,
    onDismissAccepted: (() -> Unit)? = null,
) {
    val dialogAnimation by rememberUpdatedState(animationsEnabled(AnimationType.APPEARANCE))
    val backAnimation by rememberUpdatedState(animationsEnabled(AnimationType.BACK_PREVIEW))
    val dismissProgress = remember { Animatable(if (dialogAnimation) 1f else 0f) }
    val backProgress = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val latestDismiss by rememberUpdatedState(dismiss)
    val closeLabel = stringResource(R.string.close_help)
    val cancelLabel = stringResource(R.string.cancel)
    val latestActions by rememberUpdatedState(
        actions ?: if (confirm == null) {
            listOf(InfoDialogAction(closeLabel) {})
        } else {
            listOf(InfoDialogAction(confirmLabel.orEmpty(), primary = true, onClick = confirm), InfoDialogAction(dismissLabel ?: cancelLabel) {})
        },
    )

    fun close(actionIndex: Int? = null) {
        if (closing) return
        closing = true
        val action = actionIndex?.let(latestActions::getOrNull)
        (action?.onAccepted ?: onDismissAccepted)?.invoke()
        scope.launch {
            if (dialogAnimation) {
                withAnimationEnabled({ dialogAnimation }) { dismissProgress.animateTo(1f, tween(300)) }
            }
            latestDismiss()
            action?.onClick?.invoke()
        }
    }
    LaunchedEffect(dialogAnimation) {
        if (!closing) {
            if (dialogAnimation) dismissProgress.animateTo(0f, tween(300)) else dismissProgress.snapTo(0f)
        }
    }

    fun slideProgress(): Float = if (dialogAnimation) dismissProgress.value else 0f
    val textInset = AppDimensions.DialogTextInset - AppDimensions.DialogActionInset
    val bottom = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()
        .coerceAtLeast(AppDimensions.DialogBottomInset)
    val content: @Composable () -> Unit = {
        val dim = .22f * (1f - slideProgress())
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (overKeyboard) Modifier.background(MaterialTheme.colorScheme.scrim.copy(alpha = dim)) else Modifier.imePadding())
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { close() })
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                modifier = Modifier
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 16.dp,
                        bottom = bottom,
                    ).widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val progress = CubicBezierEasing(
                            0f,
                            0f,
                            0f,
                            1f,
                        ).transform(
                            (if (backAnimation) backProgress.value else 0f).coerceIn(
                                0f,
                                1f,
                            ),
                        )
                        val scale = 1f - .07f * progress
                        scaleX = scale
                        scaleY = scale
                        translationY = (size.height + 48.dp.toPx()) * slideProgress()
                    }.semantics { paneTitle = title }
                    .pointerInput(Unit) { detectTapGestures {} },
                shape = RoundedCornerShape(AppDimensions.DialogCorner),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                val verticalActions = latestActions.size > 2
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = AppDimensions.DialogActionInset,
                            end = AppDimensions.DialogActionInset,
                            top = AppDimensions.DialogTextInset,
                            bottom = AppDimensions.DialogActionInset,
                        ).then(if (verticalActions) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    AnimatedText(
                        text = title,
                        modifier = Modifier.padding(horizontal = textInset).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (text.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = textInset)
                                .then(if (verticalActions) Modifier else Modifier.weight(weight = 1f, fill = false).verticalScroll(rememberScrollState())),
                        ) {
                            if (selectable) {
                                SelectionContainer {
                                    AnimatedText(text = text, style = MaterialTheme.typography.bodyLarge)
                                }
                            } else {
                                AnimatedText(
                                    text = text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    when (latestActions.size) {
                        1 -> InfoActionButton(latestActions.single(), onClick = { close(0) })

                        2 -> SettingsActions(
                            secondary = latestActions[1].label,
                            primary = latestActions[0].label,
                            onSecondary = { close(1) },
                            onPrimary = { close(0) },
                        )

                        else -> Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.ItemGap)) {
                            latestActions.forEachIndexed { index, action ->
                                InfoActionButton(action, onClick = { close(index) })
                            }
                        }
                    }
                }
            }
        }
    }
    if (overKeyboard) {
        KeyboardOverlayDialog(onBack = { close() }, content = content)
    } else {
        Dialog(
            { close() },
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            val view = LocalView.current
            val dim = .22f * (1f - slideProgress())
            SideEffect {
                (view.parent as? DialogWindowProvider)?.window?.apply {
                    setDimAmount(dim)
                    setWindowAnimations(0)
                }
            }
            BackHandler(enabled = !closing && !backAnimation, onBack = { close() })
            PredictiveBackHandler(enabled = !closing && backAnimation) { events ->
                try {
                    events.collect { if (backAnimation) backProgress.snapTo(it.progress) }
                    close()
                } catch (e: CancellationException) {
                    withContext(NonCancellable) {
                        if (backAnimation) {
                            withAnimationEnabled({ backAnimation }) { backProgress.animateTo(0f, tween(180)) }
                        } else {
                            backProgress.snapTo(0f)
                        }
                    }
                    throw e
                }
            }
            content()
        }
    }
}

@Composable
private fun InfoActionButton(
    action: InfoDialogAction,
    onClick: () -> Unit,
) {
    val modifier = Modifier.fillMaxWidth().heightIn(min = AppDimensions.ActionMinHeight)
    val shape = actionShape(index = 0, count = 1)
    if (action.primary) {
        Button(onClick = onClick, modifier = modifier, shape = shape) { AnimatedText(action.label) }
    } else {
        FilledTonalButton(onClick = onClick, modifier = modifier, shape = shape) { AnimatedText(action.label) }
    }
}

internal data class InfoDialogAction(
    val label: String,
    val primary: Boolean = false,
    val onAccepted: (() -> Unit)? = null,
    val onClick: () -> Unit,
)
