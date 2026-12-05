package com.simad.global_search.data.apps

import android.content.ComponentName
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class AppsCacheTest {
    @Test
    fun writesAndReadsEntriesUsingLegacyFormat() {
        withCache { directory, cache ->
            val entries = listOf(
                AppEntry(ComponentName("example.app", "example.app.Main"), "Example", mapOf("ru" to "Пример")),
                AppEntry(ComponentName("other.app", "other.app.Main"), "Other", emptyMap()),
            )
            cache.write(entries)
            assertEquals(entries, cache.read())
            val stored = JSONArray(File(directory, "apps-v1.json").readText())
            assertEquals("example.app/example.app.Main", stored.getJSONObject(0).getString("component"))
            assertEquals("Пример", stored.getJSONObject(0).getJSONObject("locales").getString("ru"))
        }
    }

    @Test
    fun readsLegacyEntriesAndSkipsInvalidComponents() {
        withCache { directory, cache ->
            File(directory, "apps-v1.json").writeText(
                """[{"component":"example.app/.Main","label":"Example","locales":{"en":"Example"}},{"component":"invalid","label":"Skipped","locales":{}}]""",
            )
            assertEquals(
                listOf(
                    AppEntry(ComponentName("example.app", "example.app.Main"), "Example", mapOf("en" to "Example")),
                ),
                cache.read(),
            )
        }
    }

    @Test
    fun deletesUnreadableCacheAndReturnsNull() {
        withCache { directory, cache ->
            val file = File(directory, "apps-v1.json")
            assertNull(cache.read())
            file.writeText("""[{"component":"example.app/.Main","label":"Example"}]""")
            assertNull(cache.read())
            assertFalse(file.exists())
        }
    }

    private fun withCache(block: (File, AppsCache) -> Unit) {
        val directory = File(
            InstrumentationRegistry.getInstrumentation().targetContext.cacheDir,
            "apps-cache-test-${UUID.randomUUID()}",
        )
        check(directory.mkdir())
        try {
            block(directory, AppsCache(directory))
        } finally {
            directory.deleteRecursively()
        }
    }
}
