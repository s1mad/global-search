package com.simad.global_search.data.apps

import android.content.ComponentName
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal class AppsCache(directory: File) {
    private val cache = File(directory, "apps-v1.json")
    private val temporary = File(directory, "apps-v1.tmp")

    fun read(): List<AppEntry>? {
        try {
            if (!cache.exists()) return null
            val array = JSONArray(cache.readText())
            return (0 until array.length()).mapNotNull { index ->
                val item = array.getJSONObject(index)
                val component = ComponentName.unflattenFromString(item.getString("component"))
                    ?: return@mapNotNull null
                val locales = item.getJSONObject("locales")
                AppEntry(
                    component = component,
                    label = item.getString("label"),
                    localeLabels = locales.keys().asSequence().associateWith { locales.getString(it) },
                )
            }
        } catch (_: Exception) {
            cache.delete()
            return null
        }
    }

    fun write(entries: List<AppEntry>) {
        val json = JSONArray()
        entries.forEach { app ->
            json.put(
                JSONObject().apply {
                    put("component", app.component.flattenToString())
                    put("label", app.label)
                    put("locales", JSONObject(app.localeLabels))
                },
            )
        }
        temporary.writeText(json.toString())
        if (!temporary.renameTo(cache)) temporary.delete()
    }
}
