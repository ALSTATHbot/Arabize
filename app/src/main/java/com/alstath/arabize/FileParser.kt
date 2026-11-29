package com.alstath.arabize

import android.util.Xml
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader

enum class FileFormat { XML, JSON, PROPERTIES }

data class TextEntry(val key: String, val source: String)

object FileParser {

    private val QUOTE = Regex("(?<!\\\\)(['\"])")

    fun parse(fileName: String, content: String): Pair<FileFormat, List<TextEntry>> {
        val trimmed = content.trimStart()
        return when {
            fileName.endsWith(".json", ignoreCase = true) || trimmed.startsWith("{") ->
                FileFormat.JSON to parseJson(content)
            fileName.endsWith(".xml", ignoreCase = true) || trimmed.startsWith("<") ->
                FileFormat.XML to parseXml(content)
            else ->
                FileFormat.PROPERTIES to parseProperties(content)
        }
    }

    fun serialize(format: FileFormat, entries: List<TextEntry>): String = when (format) {
        FileFormat.XML -> buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
            append("<resources>\n")
            entries.forEach { append("    <string name=\"${it.key}\">${escapeXml(it.source)}</string>\n") }
            append("</resources>\n")
        }
        FileFormat.JSON -> JSONObject().apply {
            entries.forEach { put(it.key, it.source) }
        }.toString(2)
        FileFormat.PROPERTIES -> entries.joinToString("\n") {
            "${it.key}=${it.source.replace("\n", "\\n")}"
        }
    }

    private fun parseJson(content: String): List<TextEntry> {
        val json = JSONObject(content)
        return json.keys().asSequence().map { TextEntry(it, json.optString(it)) }.toList()
    }

    private fun parseXml(content: String): List<TextEntry> {
        val result = mutableListOf<TextEntry>()
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(content))

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "string") {
                val name = parser.getAttributeValue(null, "name")
                val translatable = parser.getAttributeValue(null, "translatable")
                if (name != null && translatable != "false") {
                    result += TextEntry(name, parser.nextText())
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseProperties(content: String): List<TextEntry> =
        content.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("!") }
            .mapNotNull { line ->
                val index = line.indexOfFirst { it == '=' || it == ':' }
                if (index <= 0) null
                else TextEntry(line.substring(0, index).trim(), line.substring(index + 1).trim())
            }
            .toList()

    private fun escapeXml(text: String): String {
        val escapedMarkup = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        return QUOTE.replace(escapedMarkup) { "\\" + it.value }
    }
}
