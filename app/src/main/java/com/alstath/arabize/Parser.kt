package com.alstath.arabize

import android.util.Xml
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader

enum class Format { XML, JSON, PROPERTIES }

data class Entry(val key: String, val src: String)

object Parser {
    fun parse(name: String, text: String): Pair<Format, List<Entry>> {
        val t = text.trimStart()
        return when {
            name.endsWith(".json", true) || t.startsWith("{") -> Format.JSON to parseJson(text)
            name.endsWith(".xml", true) || t.startsWith("<") -> Format.XML to parseXml(text)
            else -> Format.PROPERTIES to parseProps(text)
        }
    }

    private fun parseJson(text: String): List<Entry> {
        val o = JSONObject(text)
        return o.keys().asSequence().map { Entry(it, o.optString(it)) }.toList()
    }

    private fun parseXml(text: String): List<Entry> {
        val out = mutableListOf<Entry>()
        val p = Xml.newPullParser()
        p.setInput(StringReader(text))
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && p.name == "string") {
                val k = p.getAttributeValue(null, "name")
                val skip = p.getAttributeValue(null, "translatable") == "false"
                if (k != null && !skip) out += Entry(k, p.nextText())
            }
            ev = p.next()
        }
        return out
    }

    private fun parseProps(text: String): List<Entry> = text.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("!") }
        .mapNotNull { line ->
            val i = line.indexOfFirst { it == '=' || it == ':' }
            if (i <= 0) null else Entry(line.substring(0, i).trim(), line.substring(i + 1).trim())
        }

    fun write(fmt: Format, entries: List<Entry>): String = when (fmt) {
        Format.XML -> buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n")
            entries.forEach { append("    <string name=\"${it.key}\">${escXml(it.src)}</string>\n") }
            append("</resources>\n")
        }
        Format.JSON -> JSONObject().apply { entries.forEach { put(it.key, it.src) } }.toString(2)
        Format.PROPERTIES -> entries.joinToString("\n") { "${it.key}=${it.src.replace("\n", "\\n")}" }
    }

    private val QUOTE = Regex("(?<!\\\\)(['\"])")

    private fun escXml(s: String): String = QUOTE.replace(
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    ) { "\\" + it.value }
}
