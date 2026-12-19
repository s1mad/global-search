package com.simad.global_search

import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class InputFrameTimingTest {
    private fun findRoot(view: View): ViewRootForTest? {
        if (view is ViewRootForTest) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findRoot(view.getChildAt(index))?.let {
                    return it
                }
            }
        }
        return null
    }

    private fun descendants(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::descendants)

    @Test
    fun matchingAppReachesADrawnFrameNearTheInput() {
        val instrument = InstrumentationRegistry.getInstrumentation()
        val enforceFrameBudget = InstrumentationRegistry.getArguments().getString("enforceSearchFrameBudget").toBoolean()
        val activity = instrument.startActivitySync(
            Intent(
                instrument.targetContext,
                SearchWindowActivity::class.java,
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as SearchWindowActivity
        try {
            instrument.waitForIdleSync()
            lateinit var root: ViewRootForTest
            instrument.runOnMainSync {
                root = findRoot(activity.window.decorView)!!
            }
            val deadline = SystemClock.uptimeMillis() + 5000
            var ready = false
            while (!ready && SystemClock.uptimeMillis() < deadline) {
                instrument.runOnMainSync {
                    val nodes = descendants(root.semanticsOwner.rootSemanticsNode)
                    ready = nodes.any { it.config.contains(SemanticsActions.OnLongClick) } &&
                        nodes.none {
                            it.config.contains(
                                SemanticsProperties.ProgressBarRangeInfo,
                            )
                        }
                }
                if (!ready) SystemClock.sleep(10)
            }
            assertTrue(
                "Apps were not drawn",
                ready,
            )
            SystemClock.sleep(250)
            listOf(
                "camera" to "Camera",
                "settings" to "Settings",
                "yotube" to "YouTube",
            ).forEach { (query, title) ->
                val finished = CountDownLatch(1)
                val started = AtomicLong(0)
                val elapsed = AtomicLong(0)
                var gap = Float.MAX_VALUE
                val listener = ViewTreeObserver.OnDrawListener {
                    val drawStarted = SystemClock.elapsedRealtimeNanos()
                    if (started.get() > 0) {
                        val nodes = descendants(root.semanticsOwner.rootSemanticsNode)
                        val result = nodes.find { node ->
                            node.config.contains(SemanticsActions.OnLongClick) &&
                                node.config.getOrNull(
                                    SemanticsProperties.Selected,
                                ) == true &&
                                node.config.getOrNull(SemanticsProperties.Text)?.any {
                                    it.text ==
                                        title
                                } ==
                                true
                        }
                        val input = nodes.find {
                            it.config.getOrNull(SemanticsProperties.EditableText)?.text ==
                                query
                        }
                        val resultBounds = result?.boundsInRoot
                        if (resultBounds != null && !resultBounds.isEmpty && input != null &&
                            elapsed.compareAndSet(
                                0,
                                drawStarted - started.get(),
                            )
                        ) {
                            val observerNanos = SystemClock.elapsedRealtimeNanos() - drawStarted
                            gap = input.boundsInRoot.top - resultBounds.bottom
                            Log.i(
                                "SearchPerformance",
                                "$query real callback to matching OnDraw entry: ${elapsed.get() / 1_000_000.0} ms; semantics observer=${observerNanos / 1_000_000.0} ms; result/input gap=$gap px",
                            )
                            finished.countDown()
                        }
                    }
                }
                instrument.runOnMainSync {
                    val field = descendants(root.semanticsOwner.rootSemanticsNode).single {
                        it.config.contains(SemanticsActions.SetText)
                    }
                    root.view.viewTreeObserver.addOnDrawListener(listener)
                    started.set(SystemClock.elapsedRealtimeNanos())
                    assertTrue(
                        field.config[SemanticsActions.SetText].action!!(AnnotatedString(query)),
                    )
                }
                try {
                    assertTrue(
                        "Matching result was not drawn for $query",
                        finished.await(
                            5,
                            TimeUnit.SECONDS,
                        ),
                    )
                } finally {
                    instrument.runOnMainSync {
                        root.view.viewTreeObserver.removeOnDrawListener(
                            listener,
                        )
                    }
                }
                if (enforceFrameBudget) {
                    assertTrue(
                        "Input to draw was ${elapsed.get() / 1_000_000.0} ms for $query",
                        elapsed.get() < 100_000_000,
                    )
                }
                assertTrue(
                    "Best result was not next to the bottom input: $gap px",
                    gap >= -1 && gap <= 36 * activity.resources.displayMetrics.density,
                )
                SystemClock.sleep(150)
            }
        } finally {
            instrument.runOnMainSync { activity.finish() }
        }
    }
}
