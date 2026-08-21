package com.smartfilemanager.storage

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.smartfilemanager.model.FileItem
import java.util.ArrayDeque

class SafStorageManager(private val context: Context) {
    private val resolver: ContentResolver get() = context.contentResolver

    fun persistTreePermission(uri: Uri, flags: Int) {
        resolver.takePersistableUriPermission(uri, flags and (android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
    }

    fun rootDocumentUri(treeUri: Uri): Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))

    fun listChildren(treeUri: Uri, parentUri: Uri = rootDocumentUri(treeUri)): List<FileItem> {
        val parentId = DocumentsContract.getDocumentId(parentUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        val result = mutableListOf<FileItem>()
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        resolver.query(childrenUri, projection, null, null, null)?.use { c ->
            val id = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val name = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mime = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val size = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
            val modified = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            while (c.moveToNext()) {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, c.getString(id))
                val mimeValue = c.getString(mime)
                result += FileItem(c.getString(name) ?: "Unnamed", docUri, mimeValue,
                    if (c.isNull(size)) 0 else c.getLong(size), if (c.isNull(modified)) 0 else c.getLong(modified),
                    mimeValue == DocumentsContract.Document.MIME_TYPE_DIR)
            }
        }
        return result.sortedWith(compareByDescending<FileItem> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    fun scanRecursive(treeUri: Uri, maxItems: Int = 50000): List<FileItem> {
        val result = mutableListOf<FileItem>()
        val queue = ArrayDeque<Uri>()
        queue.add(rootDocumentUri(treeUri))
        while (queue.isNotEmpty() && result.size < maxItems) {
            val parent = queue.removeFirst()
            val children = runCatching { listChildren(treeUri, parent) }.getOrDefault(emptyList())
            for (item in children) {
                if (result.size >= maxItems) break
                result += item
                if (item.isDirectory) queue.add(item.uri)
            }
        }
        return result
    }
}
