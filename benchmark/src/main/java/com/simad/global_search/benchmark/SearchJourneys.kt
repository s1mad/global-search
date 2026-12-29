package com.simad.global_search.benchmark

import android.app.SearchManager
import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.SearchCondition
import androidx.test.uiautomator.Searchable
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.util.regex.Pattern

internal const val SEARCH_PACKAGE = BuildConfig.SEARCH_PACKAGE
internal const val SEARCH_ACTIVITY = "com.simad.global_search.SearchActivity"
private const val TIMEOUT = 5_000L

internal fun MacrobenchmarkScope.openSearch(query: String = "") {
    startActivityAndWait(
        Intent(SearchManager.INTENT_ACTION_GLOBAL_SEARCH)
            .setClassName(
                SEARCH_PACKAGE,
                SEARCH_ACTIVITY,
            ).putExtra(
                SearchManager.QUERY,
                query,
            ),
    )
    device.searchInput()
    if (query.isBlank()) {
        device.awaitText(
            "Apps",
            "Приложения",
        )
    }
}

internal fun UiDevice.searchInput(): UiObject2 = await(By.clazz("android.widget.EditText").focused(true))

internal fun UiDevice.await(selector: BySelector): UiObject2 = requireNotNull(
    wait(
        Until.findObject(selector.pkg(SEARCH_PACKAGE)),
        TIMEOUT,
    ),
) {
    "Search UI was not found: $selector"
}

internal fun UiDevice.awaitText(
    english: String,
    russian: String = english,
): UiObject2 = await(By.text(Pattern.compile("${Pattern.quote(english)}|${Pattern.quote(russian)}")))

internal fun UiDevice.enterQuery(
    query: String,
    expected: String,
) {
    searchInput().text = query
    assertTrue(
        "The search field did not accept: $query",
        wait(
            Until.hasObject(
                By
                    .clazz("android.widget.EditText")
                    .focused(true)
                    .text(query)
                    .pkg(SEARCH_PACKAGE),
            ),
            TIMEOUT,
        ),
    )
    awaitText(expected)
}

internal fun UiDevice.searchAndNavigate() {
    enterAppQuery(
        "settings",
        "Settings",
    )
    enterAppQuery(
        "camera",
        "Camera",
    )
    enterAppQuery(
        "yotube",
        "YouTube",
    )
    enterQuery(
        "2+2",
        "4",
    )
    enterQuery(
        "1 m3 in cm3",
        "1 000 000",
    )
    await(By.desc("To unit: cm³"))
    enterQuery(
        "app settings",
        "Global Search settings",
    )
    val previousQuery = searchInput().text
    clickAndWait(By.text("Global Search settings"))
    awaitText(
        "Search sources",
        "Источники поиска",
    )
    clickAndWait(By.text(Pattern.compile("Appearance & controls|Оформление и управление")))
    awaitText(
        "Icon size",
        "Размер иконок",
    )
    clickAndWait(By.desc(Pattern.compile("Back|Назад")))
    awaitText(
        "Search sources",
        "Источники поиска",
    )
    clickAndWait(By.desc(Pattern.compile("Back|Назад")))
    assertEquals(
        "The search query was lost after settings",
        previousQuery,
        searchInput().text,
    )
}

internal fun UiDevice.clickAndWait(selector: BySelector) {
    waitForIdle()
    selector.pkg(SEARCH_PACKAGE)
    val bounds = requireNotNull(
        wait(
            object : SearchCondition<Rect>() {
                private var previous: Rect? = null
                private var stableSince = 0L

                override fun apply(root: Searchable): Rect? = try {
                    val bounds = root.findObject(selector)?.visibleBounds
                    val now = SystemClock.uptimeMillis()
                    if (bounds == null || bounds.isEmpty || bounds != previous) {
                        previous = bounds
                        stableSince = now
                        null
                    } else {
                        bounds.takeIf { now - stableSince >= 300 }
                    }
                } catch (_: StaleObjectException) {
                    previous = null
                    null
                }
            },
            TIMEOUT,
        ),
    ) {
        "The click target was not found: $selector"
    }
    assertTrue(
        "The click was not injected",
        click(
            bounds.centerX(),
            bounds.centerY(),
        ),
    )
    waitForIdle()
}

internal fun UiDevice.enterAppQuery(
    query: String,
    title: String,
): UiObject2 {
    enterQuery(
        query,
        title,
    )
    val selector = By.pkg(SEARCH_PACKAGE).clickable(true).hasDescendant(By.text(title))
    return requireNotNull(
        wait(
            object : SearchCondition<UiObject2>() {
                override fun apply(device: Searchable): UiObject2? = try {
                    device.findObjects(selector).firstOrNull { it.isLongClickable }
                } catch (_: StaleObjectException) {
                    null
                }
            },
            TIMEOUT,
        ),
    ) {
        "The app tile was not shown: $title"
    }
}
