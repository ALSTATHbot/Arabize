package com.alstath.arabize

import android.content.Context
import org.json.JSONArray
import java.io.File

data class VoskModel(val lang: String, val name: String, val url: String?, val sizeMb: Int, val sha256: String)

object VoskModels {
    private const val CATALOGUE = "vosk_models.json"

    fun load(ctx: Context): List<VoskModel> {
        val text = ctx.assets.open(CATALOGUE).bufferedReader().use { it.readText() }
        val arr = JSONArray(text)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            VoskModel(
                lang = o.getString("lang"),
                name = o.getString("name"),
                url = o.optString("url").ifBlank { null },
                sizeMb = o.optInt("sizeMb"),
                sha256 = o.optString("sha256")
            )
        }
    }

    fun find(ctx: Context, lang: String): VoskModel? = load(ctx).firstOrNull { it.lang == lang }

    fun dir(ctx: Context, lang: String): File = File(ctx.filesDir, "vosk/$lang")

    // A model is usable only when the files Vosk needs are present.
    fun isValid(dir: File): Boolean =
        File(dir, "am/final.mdl").isFile && File(dir, "conf/model.conf").isFile && File(dir, "graph").isDirectory

    fun isInstalled(ctx: Context, lang: String): Boolean = isValid(dir(ctx, lang))

    fun workName(lang: String): String = "vosk_model_$lang"
}
