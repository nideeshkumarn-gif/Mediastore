package com.mediastore.app.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

/** Writes media into the shared gallery under Pictures/Mediastore and Movies/Mediastore. */
class MediaSaver(private val context: Context) {

    private val resolver get() = context.contentResolver

    suspend fun saveFromUri(source: Uri, name: String, isVideo: Boolean): Uri = withContext(Dispatchers.IO) {
        val input = resolver.openInputStream(source) ?: error("Couldn't open the file")
        input.use { write(it, name, isVideo) }
    }

    suspend fun saveFromStream(input: InputStream, name: String, isVideo: Boolean): Uri =
        withContext(Dispatchers.IO) { input.use { write(it, name, isVideo) } }

    private fun write(input: InputStream, name: String, isVideo: Boolean): Uri {
        val collection = if (isVideo) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeFor(name, isVideo))
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath(isVideo))
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val target = resolver.insert(collection, values) ?: error("Couldn't create the file")
        try {
            resolver.openOutputStream(target)?.use { out -> input.copyTo(out) } ?: error("Couldn't write the file")
            resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            return target
        } catch (e: Exception) {
            resolver.delete(target, null, null)
            throw e
        }
    }

    /** Everything this app has saved, newest first. */
    suspend fun listSaved(): List<MediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaItem>()
        fun queryCollection(collection: Uri, isVideo: Boolean) {
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DATE_ADDED,
            )
            resolver.query(
                collection, projection,
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?", arrayOf("%/$FOLDER/%"),
                "${MediaStore.MediaColumns.DATE_ADDED} DESC",
            )?.use { c ->
                while (c.moveToNext()) {
                    items += MediaItem(
                        uri = ContentUris.withAppendedId(collection, c.getLong(0)),
                        name = c.getString(1) ?: "",
                        isVideo = isVideo,
                        modified = c.getLong(2) * 1000,
                    )
                }
            }
        }
        queryCollection(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), false)
        queryCollection(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), true)
        items.sortedByDescending { it.modified }
    }

    suspend fun delete(item: MediaItem): Boolean = withContext(Dispatchers.IO) {
        runCatching { resolver.delete(item.uri, null, null) > 0 }.getOrDefault(false)
    }

    companion object {
        const val FOLDER = "Mediastore"

        fun relativePath(isVideo: Boolean) =
            (if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/$FOLDER/"

        private fun mimeFor(name: String, isVideo: Boolean): String = when {
            isVideo -> "video/mp4"
            name.endsWith(".png", true) -> "image/png"
            name.endsWith(".webp", true) -> "image/webp"
            else -> "image/jpeg"
        }
    }
}
