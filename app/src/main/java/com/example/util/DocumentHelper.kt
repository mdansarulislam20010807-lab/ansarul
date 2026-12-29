package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.AttachmentType
import com.example.data.model.DocumentAttachmentInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object DocumentHelper {

    suspend fun inspectUri(
        context: Context,
        uri: Uri,
        type: AttachmentType,
    ): DocumentAttachmentInfo = withContext(Dispatchers.IO) {
        var name = if (type == AttachmentType.PDF) "document.pdf" else "image.jpg"
        var size = 0L

        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        } catch (_: Exception) {
        }

        val pageCount = if (type == AttachmentType.PDF) countPdfPages(context, uri) else 0
        DocumentAttachmentInfo(
            uriString = uri.toString(),
            displayName = name,
            type = type,
            sizeBytes = size,
            pageCount = pageCount,
        )
    }

    suspend fun saveCameraBitmapToCache(context: Context, bitmap: Bitmap): DocumentAttachmentInfo =
        withContext(Dispatchers.IO) {
            val file = File(context.cacheDir, "nova_capture_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            DocumentAttachmentInfo(
                uriString = Uri.fromFile(file).toString(),
                displayName = file.name,
                type = AttachmentType.IMAGE,
                sizeBytes = file.length(),
                pageCount = 0,
            )
        }

    suspend fun renderPreviewBitmap(
        context: Context,
        info: DocumentAttachmentInfo,
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(info.uriString)
            if (info.type == AttachmentType.PDF) {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (renderer.pageCount > 0) {
                            renderer.openPage(0).use { page ->
                                val scale = (900f / page.width.coerceAtLeast(1)).coerceIn(0.5f, 2f)
                                val bmp = Bitmap.createBitmap(
                                    (page.width * scale).toInt().coerceAtLeast(1),
                                    (page.height * scale).toInt().coerceAtLeast(1),
                                    Bitmap.Config.ARGB_8888,
                                )
                                val canvas = Canvas(bmp)
                                canvas.drawColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bmp
                            }
                        } else null
                    }
                }
            } else {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun countPdfPages(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { it.pageCount }
            } ?: 0
        } catch (_: Exception) {
            0
        }
    }
}
