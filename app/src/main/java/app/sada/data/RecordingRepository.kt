package app.sada.data

import android.content.IntentSender
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.ZoneId

sealed interface DeleteOutcome {
    data object Deleted : DeleteOutcome
    class NeedsConsent(val request: IntentSender) : DeleteOutcome
    data object NeedsPermission : DeleteOutcome
    data object Failed : DeleteOutcome
}

class RecordingRepository(
    private val dao: RecordingDao,
    private val store: RecordingStore,
    private val callLog: CallLogReader,
    private val onFinished: (Long) -> Unit = {},
) {
    class Started(val id: Long, val pfd: ParcelFileDescriptor)

    @Volatile
    private var activeId: Long? = null

    // Stops reconcile from seeing a row inserted before it is marked active
    private val beginLock = Mutex()

    // Import and reconcile both compare the folder with the rows, so one waits for the other
    private val folderLock = Mutex()

    fun observe(): Flow<List<Recording>> = dao.observeDone()

    suspend fun begin(number: String?): Started? = withContext(Dispatchers.IO) {
        beginLock.withLock {
            val startedAt = System.currentTimeMillis()
            val fileName = RecordingFileName.forStart(startedAt, ZoneId.systemDefault())
            val created = store.create(fileName) ?: return@withLock null
            val id = try {
                dao.insert(
                    Recording(
                        mediaUri = created.uri.toString(),
                        fileName = fileName,
                        startedAt = startedAt,
                        number = number?.takeIf { it.isNotBlank() },
                    ),
                )
            } catch (e: Throwable) {
                created.pfd.close()
                store.delete(created.uri)
                throw e
            }
            activeId = id
            Started(id, created.pfd)
        }
    }

    suspend fun finish(id: Long, durationMs: Long, fallbackNumber: String?) {
        if (durationMs <= 0) {
            discard(id)
            return
        }
        withContext(Dispatchers.IO) {
            try {
                val row = dao.byId(id) ?: return@withContext
                // Publishing or opening failed, so the row stays RECORDING for reconcile to try again
                val size = store.publish(row.mediaUri.toUri()) ?: return@withContext
                val entry = findEntry(row.startedAt, FINISH_ATTEMPTS)
                dao.update(
                    enrich(row, entry, fallbackNumber?.takeIf { it.isNotBlank() } ?: row.number)
                        .copy(durationMs = durationMs, sizeBytes = size, status = Status.DONE),
                )
                onFinished(id)
            } finally {
                clearActive(id)
            }
        }
    }

    suspend fun discard(id: Long) {
        withContext(Dispatchers.IO) {
            try {
                dao.byId(id)?.let { removeOwn(it) }
            } finally {
                clearActive(id)
            }
        }
    }

    // The user's Delete: a file made here goes at once, another app's file only after the system asks the user
    suspend fun delete(recording: Recording): DeleteOutcome = withContext(Dispatchers.IO) {
        val uri = recording.mediaUri.toUri()
        val step = MediaAccess.deleteStep(store.fileState(uri), recording.ownedByApp, store.canReadAll())
        Log.i(TAG, "Delete ${recording.id}: $step")
        when (step) {
            DeleteStep.DIRECT -> when {
                !store.deleteDirect(uri) -> askConsent(uri)
                store.fileState(uri) == FileState.ABSENT -> removeRow(recording.id)
                else -> DeleteOutcome.Failed
            }
            DeleteStep.CONSENT -> askConsent(uri)
            DeleteStep.ROW_ONLY -> removeRow(recording.id)
            DeleteStep.PERMISSION -> DeleteOutcome.NeedsPermission
            DeleteStep.FAIL -> DeleteOutcome.Failed
        }
    }

    // "Remove from list": the row only, never the file, so a file that is only out of reach stays safe
    suspend fun removeFromList(id: Long) {
        withContext(Dispatchers.IO) {
            Log.i(TAG, "Remove $id from the list; the file is left alone")
            dao.deleteById(id)
        }
    }

    // After the user agreed in the system dialog; the row goes only once its file is really gone
    suspend fun finishConsentedDelete(id: Long): Boolean = withContext(Dispatchers.IO) {
        val row = dao.byId(id) ?: return@withContext true
        val step = MediaAccess.deleteStep(store.fileState(row.mediaUri.toUri()), row.ownedByApp, store.canReadAll())
        val gone = step == DeleteStep.ROW_ONLY
        Log.i(TAG, "Delete $id after consent: file ${if (gone) "gone, row removed" else "still there, row kept"}")
        if (gone) dao.deleteById(id)
        gone
    }

    suspend fun reconcile() {
        withContext(Dispatchers.IO) {
            folderLock.withLock {
                val stale = beginLock.withLock {
                    val active = activeId
                    dao.byStatus(Status.RECORDING).filter { it.id != active }
                }
                val done = dao.byStatus(Status.DONE)
                // Read before the query: a grant in between only makes this pass keep more rows
                val granted = store.canReadAll()
                // The snapshot is taken after reading the rows, so every read row's file was created before it
                val existing = store.existingUris()
                if (existing == null) {
                    Log.w(TAG, "MediaStore query failed; reconcile skipped")
                    return@withLock
                }
                if (!MediaAccess.trustsSnapshot(existing, done, granted)) {
                    Log.w(TAG, "MediaStore listed no files for ${done.size} rows; reconcile skipped")
                    return@withLock
                }
                for (row in stale) {
                    val uri = row.mediaUri.toUri()
                    val listed = row.mediaUri in existing
                    val size = if (listed) store.publish(uri) else null
                    when (StaleRecording.action(listed, size)) {
                        StaleAction.FINISH -> {
                            val entry = findEntry(row.startedAt, attempts = 1)
                            dao.update(
                                enrich(row, entry, row.number)
                                    .copy(durationMs = store.durationMs(uri), sizeBytes = size ?: 0, status = Status.DONE),
                            )
                        }
                        StaleAction.DROP_ROW -> dao.deleteById(row.id)
                        StaleAction.DISCARD -> removeOwn(row)
                        StaleAction.RETRY -> Log.i(TAG, "Interrupted recording ${row.id} couldn't be published; kept for the next pass")
                    }
                }
                val dropped = MediaAccess.rowsToDrop(done, existing, granted)
                dropped.forEach { dao.deleteById(it.id) }
                val hidden = done.count { it.mediaUri !in existing } - dropped.size
                if (hidden > 0) Log.i(TAG, "Kept $hidden imported rows; their files need READ_MEDIA_AUDIO to be seen")
            }
        }
    }

    // Adds rows for files in the folder that aren't in the database; files are only read, never changed
    suspend fun importFolder(): ImportResult? = withContext(Dispatchers.IO) {
        folderLock.withLock {
            val files = store.folderFiles() ?: return@withLock null
            val plan = ImportPlan.of(files, dao.all(), ZoneId.systemDefault())
            val entries = plan.items.firstOrNull()?.let { callLog.since(it.startedAt - CallLogMatcher.BEFORE_MS) }.orEmpty()
            var unreadable = 0
            val rows = plan.items.mapNotNull { item ->
                val durationMs = store.durationMs(item.file.uri.toUri())
                if (durationMs <= 0) {
                    unreadable++
                    return@mapNotNull null
                }
                val row = Recording(
                    mediaUri = item.file.uri,
                    fileName = item.file.name,
                    startedAt = item.startedAt,
                    durationMs = durationMs,
                    sizeBytes = item.file.sizeBytes,
                    status = Status.DONE,
                    ownedByApp = item.file.ownedByApp,
                )
                enrich(row, CallLogMatcher.match(item.startedAt, entries), null)
            }
            dao.insertAll(rows)
            Log.i(
                TAG,
                "Import: ${rows.size} added, ${plan.unrecognised} unrecognised names, $unreadable unreadable, " +
                    "${plan.known} already listed, ${files.size} files in the folder",
            )
            ImportResult(imported = rows.size, skipped = plan.unrecognised + unreadable)
        }
    }

    // Null when the folder can't be checked without READ_MEDIA_AUDIO
    suspend fun hasFilesToImport(): Boolean? = withContext(Dispatchers.IO) {
        if (!store.canReadAll()) return@withContext null
        val files = store.folderFiles() ?: return@withContext null
        ImportPlan.of(files, dao.all(), ZoneId.systemDefault()).items.isNotEmpty()
    }

    fun freeBytes(): Long = store.freeBytes()

    private suspend fun findEntry(startedAt: Long, attempts: Int): CallLogEntry? {
        repeat(attempts) { attempt ->
            if (attempt > 0) delay(RETRY_DELAY_MS)
            CallLogMatcher.match(startedAt, callLog.since(startedAt - CallLogMatcher.BEFORE_MS))?.let { return it }
        }
        return null
    }

    private fun enrich(row: Recording, entry: CallLogEntry?, fallbackNumber: String?): Recording {
        val withoutLookup = row.enrichedWith(entry, fallbackNumber, null)
        if (withoutLookup.contactName != null) return withoutLookup
        return row.enrichedWith(entry, fallbackNumber, withoutLookup.number?.let(callLog::lookupName))
    }

    private suspend fun removeRow(id: Long): DeleteOutcome {
        dao.deleteById(id)
        return DeleteOutcome.Deleted
    }

    private fun askConsent(uri: Uri): DeleteOutcome =
        store.deleteRequest(uri)?.let { DeleteOutcome.NeedsConsent(it) } ?: DeleteOutcome.Failed

    // Only for rows begin() created, whose file this app owns
    private suspend fun removeOwn(row: Recording) {
        store.delete(row.mediaUri.toUri())
        dao.deleteById(row.id)
    }

    private fun clearActive(id: Long) {
        if (activeId == id) activeId = null
    }

    private companion object {
        const val FINISH_ATTEMPTS = 5
        const val RETRY_DELAY_MS = 1000L
        const val TAG = "SadaRepository"
    }
}
