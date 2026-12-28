package com.andresp.aiultra.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class ImageRepository(private val context: Context, private val dao: CreationDao) {
    val creations = dao.all()
    private val dir: File get() = File(context.filesDir, "images").apply { mkdirs() }

    fun file(item: Creation): File = File(dir, item.fileName)

    suspend fun store(bytes: ByteArray, prompt: String, style: String, size: String) {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val name = "andres_ultra_$now.png"
            File(dir, name).writeBytes(bytes)
            dao.insert(Creation(prompt = prompt, style = style, size = size, fileName = name, createdAt = now))
        }
    }

    suspend fun load(item: Creation, maxSide: Int): Bitmap? = withContext(Dispatchers.IO) {
        val path = file(item).path
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    suspend fun saveToGallery(item: Creation): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cr = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, item.fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ANDRESP AI ULTRA")
            }
            val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: throw IOException("Sin destino")
            val out = cr.openOutputStream(uri) ?: throw IOException("Sin salida")
            out.use { o -> file(item).inputStream().use { it.copyTo(o) } }
            Unit
        }
    }

    fun shareIntent(item: Creation): Intent {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file(item))
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Compartir imagen")
    }

    suspend fun delete(item: Creation) {
        withContext(Dispatchers.IO) { file(item).delete() }
        dao.delete(item)
    }
}
