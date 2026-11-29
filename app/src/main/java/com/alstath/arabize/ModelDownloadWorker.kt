package com.alstath.arabize

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

class ModelDownloadWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    companion object {
        const val KEY_LANG = "lang"
        const val KEY_PROGRESS = "progress"
        const val KEY_ERROR = "error"
    }

    override fun doWork(): Result {
        val lang = inputData.getString(KEY_LANG) ?: return Result.failure()
        val ctx = applicationContext
        val model = VoskModels.find(ctx, lang)
        val url = model?.url ?: return Result.failure(workDataOf(KEY_ERROR to "لا يوجد نموذج لهذه اللغة"))
        val zip = File(ctx.cacheDir, "vosk_$lang.zip")
        val tmp = File(ctx.filesDir, "vosk/.tmp_$lang")
        val target = VoskModels.dir(ctx, lang)
        return try {
            download(url, zip)
            if (model.sha256.isNotBlank() && sha256(zip) != model.sha256) {
                throw IOException("ملف النموذج غير مطابق للتوقيع (SHA-256)")
            }
            tmp.deleteRecursively()
            tmp.mkdirs()
            unzip(zip, tmp)
            val root = tmp.listFiles()?.singleOrNull { it.isDirectory } ?: tmp
            if (!VoskModels.isValid(root)) throw IOException("النموذج غير مكتمل بعد فك الضغط")
            target.deleteRecursively()
            target.parentFile?.mkdirs()
            if (!root.renameTo(target)) throw IOException("تعذر تفعيل النموذج")
            tmp.deleteRecursively()
            Result.success()
        } catch (e: Exception) {
            tmp.deleteRecursively()
            Result.failure(workDataOf(KEY_ERROR to (e.message ?: "خطأ غير معروف")))
        } finally {
            zip.delete()
        }
    }

    private fun download(url: String, out: File) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.instanceFollowRedirects = true
        try {
            if (conn.responseCode !in 200..299) throw IOException("فشل التنزيل (${conn.responseCode})")
            val total = conn.contentLengthLong
            var done = 0L
            var lastPct = -1
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (isStopped) throw IOException("أُلغي التنزيل")
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val pct = ((done * 100) / total).toInt()
                            if (pct != lastPct) {
                                lastPct = pct
                                setProgressAsync(workDataOf(KEY_PROGRESS to pct))
                            }
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun unzip(zip: File, dest: File) {
        val destPath = dest.canonicalPath + File.separator
        ZipInputStream(zip.inputStream().buffered()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val out = File(dest, entry.name)
                if (!out.canonicalPath.startsWith(destPath)) throw IOException("ملف غير آمن داخل الأرشيف")
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { zis.copyTo(it) }
                }
                zis.closeEntry()
            }
        }
    }
}
