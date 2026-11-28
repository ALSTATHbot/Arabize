package com.alstath.arabize

import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.nl.translate.Translator as MlKitTranslator

object ArabicTranslator {

    // Placeholders such as %s, %1$d, {0} and {name} must survive translation unchanged.
    private val PLACEHOLDER = Regex("%(\\d+\\$)?[sdfi]|%%|\\{\\d+\\}|\\{[A-Za-z_]\\w*\\}")
    private val MASK = Regex("\\[#(\\d+)#\\]")

    fun translateAll(
        sourceLanguage: String,
        entries: List<TextEntry>,
        onProgress: (done: Int, total: Int) -> Unit
    ): List<TextEntry> {
        val translator = Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(sourceLanguage)
                .setTargetLanguage(TranslateLanguage.ARABIC)
                .build()
        )
        try {
            Tasks.await(translator.downloadModelIfNeeded(DownloadConditions.Builder().build()))
            return entries.mapIndexed { index, entry ->
                onProgress(index + 1, entries.size)
                TextEntry(entry.key, translateText(translator, entry.source))
            }
        } finally {
            translator.close()
        }
    }

    private fun translateText(translator: MlKitTranslator, text: String): String {
        if (text.isBlank() || text.none { it.isLetter() }) return text

        val placeholders = PLACEHOLDER.findAll(text).map { it.value }.toList()
        var masked = text
        placeholders.forEachIndexed { i, token ->
            masked = masked.replaceFirst(token, "[#$i#]")
        }

        val translated = Tasks.await(translator.translate(masked))

        // If the engine dropped or duplicated a placeholder, keep the original text to avoid breaking the game.
        if (MASK.findAll(translated).count() != placeholders.size) return text

        return MASK.replace(translated) { match ->
            placeholders[match.groupValues[1].toInt()]
        }
    }
}
