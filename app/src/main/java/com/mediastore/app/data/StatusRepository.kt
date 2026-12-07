package com.mediastore.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class WhatsAppApp(val label: String, val packageName: String, val folder: String) {
    WHATSAPP("WhatsApp", "com.whatsapp", "WhatsApp"),
    BUSINESS("Business", "com.whatsapp.w4b", "WhatsApp Business"),
}

/**
 * Reads WhatsApp statuses through the Storage Access Framework. On Android 11+ apps cannot
 * read Android/media/com.whatsapp directly, so the user grants access to the .Statuses
 * folder once and we keep a persistable permission for it.
 */
class StatusRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("status", Context.MODE_PRIVATE)

    fun savedTree(app: WhatsAppApp): Uri? {
        val stored = prefs.getString("tree_${app.name}", null) ?: return null
        val uri = Uri.parse(stored)
        val stillGranted = context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission
        }
        return if (stillGranted) uri else null
    }

    fun rememberTree(app: WhatsAppApp, uri: Uri) {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        prefs.edit { putString("tree_${app.name}", uri.toString()) }
    }

    /** Uri the folder picker opens at, so the user only has to tap "Use this folder". */
    fun initialPickerUri(app: WhatsAppApp): Uri {
        val docId = "primary:Android/media/${app.packageName}/${app.folder}/Media/.Statuses"
        return DocumentsContract.buildDocumentUri(EXTERNAL_AUTHORITY, docId)
    }

    suspend fun loadStatuses(tree: Uri): List<MediaItem> = withContext(Dispatchers.IO) {
        var dirId = DocumentsContract.getTreeDocumentId(tree)
        // If the user picked a parent folder (e.g. Media), step into .Statuses automatically.
        if (!dirId.endsWith(".Statuses")) {
            findChildDir(tree, dirId, ".Statuses")?.let { dirId = it }
        }
        listChildren(tree, dirId)
            .filter { !it.name.startsWith(".") }
            .filter { it.isVideo || it.name.endsWith(".jpg", true) || it.name.endsWith(".jpeg", true) || it.name.endsWith(".png", true) || it.name.endsWith(".webp", true) }
            .sortedByDescending { it.modified }
    }

    private fun findChildDir(tree: Uri, parentId: String, name: String): String? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        context.contentResolver.query(childrenUri, PROJECTION, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == name && c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) {
                    return c.getString(0)
                }
            }
        }
        return null
    }

    private fun listChildren(tree: Uri, parentId: String): List<MediaItem> {
        val out = mutableListOf<MediaItem>()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        context.contentResolver.query(childrenUri, PROJECTION, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val name = c.getString(1) ?: continue
                val mime = c.getString(2) ?: ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                val isVideo = mime.startsWith("video/") || name.endsWith(".mp4", true)
                out += MediaItem(
                    uri = DocumentsContract.buildDocumentUriUsingTree(tree, id),
                    name = name,
                    isVideo = isVideo,
                    modified = c.getLong(3),
                )
            }
        }
        return out
    }

    companion object {
        private const val EXTERNAL_AUTHORITY = "com.android.externalstorage.documents"
        private val PROJECTION = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
    }
}
