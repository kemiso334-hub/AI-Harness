package com.aikarrar.app.shialibrary

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object ShiaLibraryDownloader {
    fun downloadFile(context: Context, url: String, dest: File, onProgress: (Int) -> Unit): Boolean {
        return try {
            val existing = if (dest.exists()) dest.length() else 0L
            val conn = URL(url).openConnection() as HttpURLConnection
            if (existing > 0) conn.setRequestProperty("Range", "bytes=$existing-")
            conn.connect()
            val code = conn.responseCode
            val total = if (code == 206) existing + conn.contentLengthLong else conn.contentLengthLong
            val input = conn.inputStream
            val output = java.io.FileOutputStream(dest, existing > 0 && code == 206)
            val buf = ByteArray(65536)
            var downloaded = if (existing > 0 && code == 206) existing else 0L
            var n: Int
            while (input.read(buf).also { n = it } != -1) {
                output.write(buf, 0, n)
                downloaded += n
                val pct = if (total > 0) ((downloaded * 100) / total).toInt() else 0
                onProgress(pct)
            }
            output.flush(); output.close(); input.close()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun libraryDir(context: Context): File {
        val base = java.io.File("/storage/emulated/0/AndroidHarness/ShiaLibrary")
        val books = java.io.File(base, "Books")
        books.mkdirs()
        java.io.File(base, "Metadata").mkdirs()
        java.io.File(base, "Downloads").mkdirs()
        java.io.File(base, "Logs").mkdirs()
        return base
    }
}
