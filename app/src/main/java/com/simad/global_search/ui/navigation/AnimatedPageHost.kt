package com.simad.global_search.ui.navigation

import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.animationsEnabled
import com.simad.global_search.ui.theme.withAnimationEnabled
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class BackPreview<Route>(val stack: List<Route>) {
    val departing = stack.last()
    val destination = stack[stack.lastIndex - 1]
    var progress by mutableFloatStateOf(0f)
    var exit by mutableFloatStateOf(0f)
    var committed by mutableStateOf(false)
    var deltaY by mutableFloatStateOf(0f)
        private set
    var fromRight by mutableStateOf(false)
        private set
    private var touchStart: Float? = null

    fun update(event: BackEventCompat) {
        val start = touchStart ?: event.touchY.also { touchStart = it }
        deltaY = event.touchY - start
        fromRight = event.swipeEdge == BackEventCompat.EDGE_RIGHT
        progress = event.progress
    }
}

private class ForwardPage<Route>(val destination: Route) {
    var offset by mutableFloatStateOf(1.035f)
    var scale by mutableFloatStateOf(BACK_PREVIEW_SCALE)
    var placed by mutableStateOf(false)
}

private class PageTransitions<Route>(initial: Route) {
    var visiblePage by mutableStateOf(initial)
    var forwardPage by mutableStateOf<ForwardPage<Route>?>(null)
    var backPreview by mutableStateOf<BackPreview<Route>?>(null)
    var queuedBack by mutableIntStateOf(0)
    var backInProgress by mutableStateOf(false)
}

@Composable
internal fun <Route : NavKey> AnimatedPageHost(
    backStack: MutableList<Route>,
    sessionId: Int? = null,
    onRootBack: (() -> Unit)? = null,
    entryDecorators: List<NavEntryDecorator<Route>> = emptyList(),
    keepKeyboardBetween: (Route, Route) -> Boolean = { _, _ -> false },
    content: @Composable (Route, () -> Unit) -> Unit,
) {
    val parentActive = LocalScreenActive.current
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val latestRootBack by rememberUpdatedState(onRootBack)
    val latestKeepKeyboardBetween by rememberUpdatedState(keepKeyboardBetween)
    val keyboard = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    val current = backStack.last()
    val scope = key(sessionId) { rememberCoroutineScope() }
    val corners = rememberScreenCorners()
    val transitions = remember(sessionId) { PageTransitions(current) }
    val pageAnimation by rememberUpdatedState(animationsEnabled(AnimationType.PAGE_TRANSITIONS))
    val backAnimation by rememberUpdatedState(animationsEnabled(AnimationType.BACK_PREVIEW))

    fun pop(stack: List<Route>) {
        if (stack.size > 1 && backStack.toList() == stack) {
            transitions.visiblePage = stack[stack.lastIndex - 1]
            backStack.removeAt(backStack.lastIndex)
        }
    }

    suspend fun navigateBack(
        previewGesture: Boolean,
        collectEvents: suspend ((BackEventCompat) -> Unit) -> Unit,
    ) {
        if (transitions.backInProgress) {
            var gesturing = false
            collectEvents { gesturing = true }
            if (!gesturing) transitions.queuedBack++
            return
        }
        val stack = backStack.toList()
        if (stack.size <= 1) {
            collectEvents {}
            return
        }
        transitions.backInProgress = true
        val preview = BackPreview(stack)
        var openedKeyboardForPreview = false
        try {
            if (previewGesture && backAnimation) {
                transitions.visiblePage = preview.departing
                transitions.forwardPage = null
                transitions.backPreview = preview
                if (latestKeepKeyboardBetween(preview.departing, preview.destination) &&
                    ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.ime()) == false
                ) {
                    openedKeyboardForPreview = true
                    keyboard?.show()
                }
            }
            collectEvents { if (backAnimation) preview.update(it) }
            withContext(NonCancellable) {
                if (backStack.toList() != stack) return@withContext
                if (pageAnimation) {
                    preview.committed = true
                    transitions.visiblePage = preview.departing
                    transitions.forwardPage = null
                    transitions.backPreview = preview
                    withAnimationEnabled({ pageAnimation }) {
                        animate(
                            initialValue = preview.progress,
                            targetValue = 1f,
                            animationSpec = tween(80),
                        ) { value, _ -> preview.progress = value }
                        animate(
                            initialValue = 0f,
                            targetValue = 1f,
                            animationSpec = AppMotion.spatial(),
                        ) { value, _ -> preview.exit = value }
                    }
                }
                pop(stack)
            }
        } catch (cancelled: CancellationException) {
            if (transitions.backPreview === preview && backAnimation && backStack.toList() == stack) {
                if (openedKeyboardForPreview) keyboard?.hide()
                withContext(NonCancellable) {
                    withAnimationEnabled({ backAnimation }) {
                        animate(
                            initialValue = preview.progress,
                            targetValue = 0f,
                            animationSpec = tween(180),
                        ) { value, _ -> preview.progress = value }
                    }
                }
            }
            throw cancelled
        } finally {
            transitions.backPreview = null
            transitions.backInProgress = false
        }
    }

    fun requestBack() {
        when {
            transitions.backInProgress -> transitions.queuedBack++
            backStack.size > 1 && pageAnimation -> scope.launch { navigateBack(previewGesture = false) {} }
            backStack.size > 1 -> pop(backStack.toList())
            else -> latestRootBack?.invoke()
        }
    }

    val latestContent by rememberUpdatedState(content)
    val latestBack by key(sessionId) { rememberUpdatedState(::requestBack) }
    val pagesInStack = backStack.toList()
    val entries = rememberDecoratedNavEntries(
        entries = remember(pagesInStack, sessionId) {
            pagesInStack.map { page ->
                val contentKey = if (sessionId == null) page.toString() else "$sessionId:$page"
                NavEntry(key = page, contentKey = contentKey) { latestContent(it, latestBack) }
            }
        },
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator<Route>()) + entryDecorators,
    )

    val preview = transitions.backPreview?.takeIf { if (it.committed) pageAnimation else backAnimation }
    LaunchedEffect(transitions, current, preview, pageAnimation) {
        if (!pageAnimation) {
            transitions.visiblePage = current
            return@LaunchedEffect
        }
        if (preview != null || transitions.visiblePage == current) return@LaunchedEffect
        val forward = ForwardPage(destination = current)
        transitions.forwardPage = forward
        try {
            snapshotFlow { forward.placed }.first { it }
            withFrameNanos { }
            animate(
                initialValue = forward.offset,
                targetValue = 0f,
                animationSpec = AppMotion.spatial(),
            ) { value, _ ->
                forward.offset = value
            }
            animate(
                initialValue = BACK_PREVIEW_SCALE,
                targetValue = 1f,
                animationSpec = tween(80),
            ) { value, _ ->
                forward.scale = value
            }
            transitions.visiblePage = current
        } finally {
            if (transitions.forwardPage === forward) transitions.forwardPage = null
        }
    }
    LaunchedEffect(transitions, current, transitions.backInProgress, transitions.queuedBack) {
        if (!transitions.backInProgress && transitions.queuedBack > 0) {
            transitions.queuedBack--
            requestBack()
        }
    }
    key(sessionId) {
        val canGoBack = parentActive && backStack.size > 1
        BackHandler(enabled = canGoBack && !backAnimation, onBack = ::requestBack)
        PredictiveBackHandler(enabled = canGoBack && backAnimation) { events ->
            navigateBack(previewGesture = true) { update -> events.collect { update(it) } }
        }
    }

    val forward = transitions.forwardPage?.takeIf { pageAnimation }
    val pages = when {
        preview != null -> listOf(preview.destination, preview.departing)
        forward != null -> listOf(transitions.visiblePage, forward.destination)
        else -> listOf(if (pageAnimation) transitions.visiblePage else current)
    }
    Box(
        modifier = Modifier.fillMaxSize().clipToBounds().background(
            MaterialTheme.colorScheme.background,
        ),
    ) {
        pages.forEach { page ->
            val entry = entries[pagesInStack.indexOf(page)]
            key(entry.contentKey) {
                val active = parentActive && lifecycle == Lifecycle.State.RESUMED &&
                    preview == null && forward == null && page == current
                val receivingInput = parentActive && lifecycle == Lifecycle.State.RESUMED && when {
                    preview?.committed == true -> page == preview.destination && keepKeyboardBetween(preview.departing, page)
                    forward != null -> page == forward.destination && keepKeyboardBetween(transitions.visiblePage, page)
                    else -> false
                }
                val motion = when {
                    preview?.departing == page -> {
                        Modifier.graphicsLayer {
                            val pose = backMotion(
                                progress = preview.progress,
                                width = size.width,
                                height = size.height,
                                touchDeltaY = preview.deltaY,
                                fromRight = preview.fromRight,
                                edgeGap = 8.dp.toPx(),
                                maxTravelY = 32.dp.toPx(),
                            )
                            val frame = exitBackMotion(
                                motion = pose,
                                progress = preview.exit,
                                width = size.width,
                            )
                            scaleX = frame.scale
                            scaleY = frame.scale
                            translationX = frame.x
                            translationY = frame.y
                            shape = corners.shape(scale = frame.scale)
                            clip = true
                        }
                    }

                    forward?.destination == page -> {
                        Modifier
                            .onPlaced { forward.placed = true }
                            .graphicsLayer {
                                translationX = size.width * forward.offset
                                scaleX = forward.scale
                                scaleY = forward.scale
                            }
                    }

                    else -> {
                        Modifier
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            motion,
                        ).background(MaterialTheme.colorScheme.background),
                ) {
                    CompositionLocalProvider(
                        LocalScreenActive provides active,
                        LocalScreenReceivingInput provides receivingInput,
                    ) {
                        entry.Content()
                    }
                    if (!active) {
                        Box(
                            modifier = Modifier.matchParentSize().pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        awaitPointerEvent(
                                            PointerEventPass.Initial,
                                        ).changes.forEach { it.consume() }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
