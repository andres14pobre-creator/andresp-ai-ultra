package com.andresp.aiultra.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

data class FoundFile(val uri: Uri, val name: String, val size: Long)

class StorageRepository(private val context: Context) {

    private fun cacheRoots(): List<File> = listOfNotNull(context.cacheDir, context.codeCacheDir, context.externalCacheDir)

    suspend fun ownCacheSize(): Long = withContext(Dispatchers.IO) {
        cacheRoots().sumOf { root -> root.walkBottomUp().filter { it.isFile }.sumOf { it.length() } }
    }

    /** Borra solo los temporales de esta app. Devuelve los bytes liberados. */
    suspend fun clearOwnCache(): Long = withContext(Dispatchers.IO) {
        val before = ownCacheSize()
        cacheRoots().forEach { root -> root.listFiles()?.forEach { it.deleteRecursively() } }
        (before - ownCacheSize()).coerceAtLeast(0)
    }

    /** Recorre una carpeta que el usuario eligió con el selector de Android. */
    suspend fun largestFiles(tree: Uri, limit: Int = 40): List<FoundFile> = withContext(Dispatchers.IO) {
        val found = mutableListOf<FoundFile>()
        val pending = ArrayDeque(listOf(DocumentsContract.getTreeDocumentId(tree)))
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        while (pending.isNotEmpty()) {
            coroutineContext.ensureActive()
            val folder = pending.removeFirst()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, folder)
            context.contentResolver.query(children, columns, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    if (c.getString(3) == DocumentsContract.Document.MIME_TYPE_DIR) {
                        pending.addLast(id)
                    } else {
                        found += FoundFile(
                            uri = DocumentsContract.buildDocumentUriUsingTree(tree, id),
                            name = c.getString(1) ?: "(sin nombre)",
                            size = if (c.isNull(2)) 0L else c.getLong(2),
                        )
                    }
                }
            }
        }
        found.sortedByDescending { it.size }.take(limit)
    }

    suspend fun delete(file: FoundFile): Boolean = withContext(Dispatchers.IO) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, file.uri) }.getOrDefault(false)
    }
}
