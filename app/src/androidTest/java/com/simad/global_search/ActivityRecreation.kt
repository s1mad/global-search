package com.simad.global_search

import android.app.Instrumentation
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.Assert.assertTrue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

internal fun Instrumentation.recreateSearchActivity(previous: SearchActivity): SearchActivity {
    val resumed = CountDownLatch(1)
    var recreated: SearchActivity? = null
    val monitor = ActivityLifecycleMonitorRegistry.getInstance()
    val callback = ActivityLifecycleCallback { activity, stage ->
        if (stage == Stage.RESUMED && activity is SearchActivity && activity !== previous) {
            recreated = activity
            resumed.countDown()
        }
    }
    runOnMainSync {
        monitor.addLifecycleCallback(callback)
        previous.recreate()
    }
    try {
        assertTrue(
            "SearchActivity did not resume after recreation",
            resumed.await(
                5,
                TimeUnit.SECONDS,
            ),
        )
        return requireNotNull(recreated)
    } finally {
        runOnMainSync { monitor.removeLifecycleCallback(callback) }
    }
}
