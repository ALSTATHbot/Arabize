package com.alstath.arabize

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class HistoryItem(
    val file: String,
    val format: String,
    val source: String,
    val target: String,
    val time: Long,
    val ok: Boolean,
    val note: String
)

object HistoryStore {
    private const val KEY = "history"
    private const val MAX_ITEMS = 200

    private fun raw(ctx: Context): JSONArray =
        JSONArray(Theme.prefs(ctx).getString(KEY, "[]") ?: "[]")

    fun all(ctx: Context): List<HistoryItem> {
        val arr = raw(ctx)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            HistoryItem(
                o.optString("file"), o.optString("format"), o.optString("source"),
                o.optString("target"), o.optLong("time"), o.optBoolean("ok"), o.optString("note")
            )
        }.reversed()
    }

    @Synchronized
    fun add(ctx: Context, item: HistoryItem) {
        val arr = raw(ctx)
        arr.put(
            JSONObject()
                .put("file", item.file)
                .put("format", item.format)
                .put("source", item.source)
                .put("target", item.target)
                .put("time", item.time)
                .put("ok", item.ok)
                .put("note", item.note)
        )
        while (arr.length() > MAX_ITEMS) arr.remove(0)
        Theme.prefs(ctx).edit().putString(KEY, arr.toString()).apply()
    }

    // Clears the log only. Original and translated files are never touched.
    fun clear(ctx: Context) {
        Theme.prefs(ctx).edit().remove(KEY).apply()
    }
}
