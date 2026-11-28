package com.alstath.arabize

import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.nl.translate.Translator as MlTranslator

object Translator {
    // Placeholders such as %s, %1$s, {0}, {name} must survive translation unchanged.
    private val PH = Regex("%(\\d+\\$)?[sdfi]|%%|\\{\\d+\\}|\\{[A-Za-z_]\\w*\\}")
    private val TAG = Regex("\\[#(\\d+)#\\]")

    fun translateAll(src: String, entries: List<Entry>, onProgress: (Int, Int) -> Unit): List<Entry> {
        val tr = Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(src)
                .setTargetLanguage(TranslateLanguage.ARABIC)
                .build()
        )
        try {
            Tasks.await(tr.downloadModelIfNeeded(DownloadConditions.Builder().build()))
            return entries.mapIndexed { i, e ->
                onProgress(i + 1, entries.size)
                Entry(e.key, translateOne(tr, e.src))
            }
        } finally {
            tr.close()
        }
    }

    private fun translateOne(tr: MlTranslator, text: String): String {
        if (text.isBlank() || text.none { it.isLetter() }) return text
        val phs = PH.findAll(text).map { it.value }.toList()
        var masked = text
        phs.forEachIndexed { i, p -> masked = masked.replaceFirst(p, "[#$i#]") }
        val out = Tasks.await(tr.translate(masked))
        // Safety: if the engine dropped a placeholder, keep the original string instead of breaking the game.
        if (TAG.findAll(out).count() != phs.size) return text
        return TAG.replace(out) { m -> phs[m.groupValues[1].toInt()] }
    }
}
