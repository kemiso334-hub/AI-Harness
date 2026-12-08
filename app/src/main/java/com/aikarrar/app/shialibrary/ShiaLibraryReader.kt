package com.aikarrar.app.shialibrary

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File

object ShiaLibraryReader {
    fun open(context: Context, file: File): PdfRenderer? {
        return try {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            PdfRenderer(pfd)
        } catch (_: Exception) {
            null
        }
    }

    fun renderPage(renderer: PdfRenderer, pageIndex: Int, width: Int): Bitmap? {
        return try {
            val page = renderer.openPage(pageIndex)
            val scale = width.toFloat() / page.width
            val height = (page.height * scale).toInt()
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            page.close()
            bmp
        } catch (_: Exception) {
            null
        }
    }
}
