package app.sada.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.util.Log
import java.io.FileNotFoundException

class RecordingStore(context: Context) {
    private val context = context.applicationContext
    private val resolver = this.context.contentResolver
    private val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    class Created(val uri: Uri, val pfd: ParcelFileDescriptor)

    fun create(fileName: String): Created? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_TYPE)
            put(MediaStore.MediaColumns.RELATIVE_PATH, RELATIVE_PATH)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val inserted = try {
            resolver.insert(collection, values)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Insert failed", e)
            null
        } catch (e: SecurityException) {
            Log.w(TAG, "Insert denied", e)
            null
        } ?: return null
        // Normalize the URI form with existingUris so string comparison works
        val uri = ContentUris.withAppendedId(collection, ContentUris.parseId(inserted))
        val pfd = try {
            resolver.openFileDescriptor(uri, "rw")
        } catch (e: FileNotFoundException) {
            Log.w(TAG, "Open failed", e)
            null
        }
        if (pfd == null) {
            delete(uri)
            return null
        }
        return Created(uri, pfd)
    }

    // The published size, or null when publishing or opening failed; a failure never means the file is gone
    fun publish(uri: Uri): Long? {
        val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        try {
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "Publish failed", e)
            return null
        }
        return try {
            resolver.openFileDescriptor(uri, "r")?.use { it.statSize.coerceAtLeast(0) }
        } catch (e: Exception) {
            Log.w(TAG, "Published file couldn't be opened", e)
            null
        }
    }

    fun delete(uri: Uri) {
        try {
            resolver.delete(uri, null, null)
        } catch (e: SecurityException) {
            Log.w(TAG, "Delete denied", e)
        }
    }

    // Only for files this app made; MediaStore refuses another app's file and the caller then asks the user
    fun deleteDirect(uri: Uri): Boolean = try {
        resolver.delete(uri, null, null)
        true
    } catch (e: SecurityException) {
        Log.w(TAG, "Direct delete refused", e)
        false
    }

    // The system shows its own confirmation and deletes the file only if the user agrees
    fun deleteRequest(uri: Uri): IntentSender? = try {
        MediaStore.createDeleteRequest(resolver, listOf(uri)).intentSender
    } catch (e: SecurityException) {
        Log.w(TAG, "Delete request denied", e)
        null
    } catch (e: IllegalArgumentException) {
        Log.w(TAG, "Delete request rejected", e)
        null
    }

    fun canReadAll(): Boolean = MediaAccess.granted(context)

    fun fileState(uri: Uri): FileState =
        try {
            resolver.query(uri, arrayOf(MediaStore.MediaColumns.OWNER_PACKAGE_NAME), null, null)?.use { cursor ->
                val visible = cursor.moveToFirst()
                MediaAccess.stateOf(visible, if (visible) cursor.getString(0) else null, context.packageName)
            } ?: FileState.UNKNOWN
        } catch (e: SecurityException) {
            Log.w(TAG, "File query denied", e)
            FileState.UNKNOWN
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "File query rejected", e)
            FileState.UNKNOWN
        }

    // Published files in the folder from any app; without READ_MEDIA_AUDIO only this app's own
    fun folderFiles(): List<FolderFile>? {
        val args = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns.RELATIVE_PATH} = ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf("$RELATIVE_PATH/"))
        }
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.OWNER_PACKAGE_NAME,
        )
        return try {
            resolver.query(collection, projection, args, null)?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(1) ?: continue
                        add(
                            FolderFile(
                                uri = ContentUris.withAppendedId(collection, cursor.getLong(0)).toString(),
                                name = name,
                                sizeBytes = if (cursor.isNull(2)) 0 else cursor.getLong(2),
                                ownedByApp = MediaAccess.stateOf(true, cursor.getString(3), context.packageName) == FileState.OWNED,
                            ),
                        )
                    }
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Folder query denied", e)
            null
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Folder query rejected", e)
            null
        }
    }

    fun existingUris(): Set<String>? {
        val args = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns.RELATIVE_PATH} = ?")
            // MediaStore stores the relative path with a trailing slash
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf("$RELATIVE_PATH/"))
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
        }
        return try {
            resolver.query(collection, arrayOf(MediaStore.MediaColumns._ID), args, null)?.use { cursor ->
                buildSet {
                    while (cursor.moveToNext()) add(ContentUris.withAppendedId(collection, cursor.getLong(0)).toString())
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Query denied", e)
            null
        }
    }

    fun durationMs(uri: Uri): Long = MediaMetadataRetriever().use { retriever ->
        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
        } catch (e: RuntimeException) {
            // An incomplete or deleted file throws a generic RuntimeException
            Log.w(TAG, "Duration read failed", e)
            0
        }
    }

    fun freeBytes(): Long {
        val dir = context.getSystemService(StorageManager::class.java)?.primaryStorageVolume?.directory ?: return 0
        return try {
            StatFs(dir.path).availableBytes
        } catch (e: IllegalArgumentException) {
            0
        }
    }

    companion object {
        const val RELATIVE_PATH = "Recordings/Sada"
        const val MIN_FREE_BYTES = 100L * 1024 * 1024
        private const val MIME_TYPE = "audio/mp4"
        private const val TAG = "SadaStore"
    }
}
