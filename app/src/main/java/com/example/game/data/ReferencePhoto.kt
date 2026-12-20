package com.example.game.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.AtomicFile
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Only the small re-encoded preview is retained, outside Android backups. */
internal class ReferencePhoto(private val context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "player-reference.jpg"))

    suspend fun read(): Bitmap? = withContext(Dispatchers.IO) {
        if (!file.baseFile.exists()) null else file.openRead().use { BitmapFactory.decodeStream(it) }
    }

    suspend fun remove() = withContext(Dispatchers.IO) {
        file.delete()
        check(!file.baseFile.exists())
    }

    suspend fun replace(uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        require(uri.scheme == "content")
        fun open() = requireNotNull(context.contentResolver.openInputStream(uri))
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, options) }
        require(options.outWidth > 0 && options.outHeight > 0)
        val largest = maxOf(options.outWidth, options.outHeight)
        while (largest.toLong() > 960L * options.inSampleSize.coerceAtLeast(1)) {
            options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
        }
        options.inJustDecodeBounds = false
        val decoded = requireNotNull(open().use { BitmapFactory.decodeStream(it, null, options) })
        val orientation = runCatching {
            open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }
        }.getOrDefault(1)
        val transform = Matrix().apply {
            when (orientation) {
                2 -> setScale(-1f, 1f)
                3 -> setRotate(180f)
                4 -> setScale(1f, -1f)
                5 -> { setRotate(90f); postScale(-1f, 1f) }
                6 -> setRotate(90f)
                7 -> { setRotate(-90f); postScale(-1f, 1f) }
                8 -> setRotate(-90f)
            }
        }
        val bitmap = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, transform, true)
        val out = file.startWrite()
        try {
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out))
            file.finishWrite(out)
        } catch (failure: Exception) {
            file.failWrite(out)
            throw failure
        }
        bitmap
    }
}
