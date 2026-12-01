package app.sada.debug.demo

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri
import app.sada.AppContainer
import app.sada.data.DeleteOutcome
import app.sada.data.Recording
import app.sada.data.Status
import java.time.ZoneId

// Debug-only: fake calls for screenshots, tracked by a prefs file so only they can be removed
class DemoSeeder(private val context: Context, private val container: AppContainer) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    suspend fun seed(lang: DemoLang, daysBack: Int = 0) {
        clear()
        val zone = ZoneId.systemDefault()
        val names = DemoPlan.names(lang)
        val dao = container.database.recordingDao()
        val listed = mutableSetOf<String>()
        val now = System.currentTimeMillis() - daysBack * DAY_MS
        for (call in DemoPlan.calls(now, zone)) {
            val fileName = call.fileName(zone)
            val created = container.store.create(fileName) ?: run {
                Log.e(TAG, "Could not create $fileName")
                continue
            }
            try {
                val bursts = DemoSchedule.generate(call.seed, call.durationMs, call.youShare)
                created.pfd.use { DemoEncoder.encode(it.fileDescriptor, call.durationMs, bursts, BIT_RATE) }
            } catch (e: Exception) {
                Log.e(TAG, "Encoding $fileName failed", e)
                container.store.delete(created.uri)
                continue
            }
            val uri = created.uri.toString()
            listed += uri
            // Persisted before the row exists, so a crash can't leave an untracked file
            prefs.edit { putStringSet(KEY_URIS, listed.toSet()) }
            val size = container.store.publish(created.uri) ?: 0
            val id = dao.insert(
                Recording(
                    mediaUri = uri,
                    fileName = fileName,
                    startedAt = call.startedAt,
                    durationMs = container.store.durationMs(created.uri).takeIf { it > 0 } ?: call.durationMs,
                    sizeBytes = size,
                    number = call.number,
                    contactName = names[call.nameIndex],
                    direction = call.direction,
                    status = Status.DONE,
                ),
            )
            container.speech.afterRecording(id)
            Log.i(TAG, "Seeded ${call.durationMs / 1000} s call as row $id")
        }
        Log.i(TAG, "Demo seed finished: ${listed.size} recordings")
    }

    suspend fun clear() {
        val listed = prefs.getStringSet(KEY_URIS, emptySet()).orEmpty()
        if (listed.isEmpty()) {
            Log.i(TAG, "Demo clear: nothing tracked")
            return
        }
        val dao = container.database.recordingDao()
        val rows = dao.all().associateBy { it.mediaUri }
        var removed = 0
        val remaining = mutableSetOf<String>()
        for (uri in listed) {
            val row = rows[uri]
            when {
                row == null -> {
                    // No row left; the file goes only if it still carries the marker name
                    if (ownsFile(uri)) {
                        container.store.delete(uri.toUri())
                        removed++
                    } else {
                        Log.w(TAG, "Skipped $uri: not a demo file")
                    }
                }
                DemoPlan.owns(listed, row.mediaUri, row.fileName, row.number) -> {
                    // Demo files are Sada's own; anything but an immediate delete keeps the row tracked for another try
                    if (container.repository.delete(row) == DeleteOutcome.Deleted) {
                        removed++
                    } else {
                        Log.w(TAG, "Row ${row.id} wasn't deleted")
                        remaining += uri
                    }
                }
                else -> {
                    Log.w(TAG, "Skipped row ${row.id}: ownership check failed")
                    remaining += uri
                }
            }
        }
        prefs.edit { putStringSet(KEY_URIS, remaining) }
        Log.i(TAG, "Demo clear: removed $removed, kept ${remaining.size}")
    }

    // Switches the contact names to another language without re-encoding the audio
    suspend fun relabel(lang: DemoLang) {
        val listed = prefs.getStringSet(KEY_URIS, emptySet()).orEmpty()
        val dao = container.database.recordingDao()
        var renamed = 0
        for (row in dao.all()) {
            if (!DemoPlan.owns(listed, row.mediaUri, row.fileName, row.number)) continue
            val name = DemoPlan.nameFor(row.number, lang) ?: continue
            dao.update(row.copy(contactName = name))
            renamed++
        }
        Log.i(TAG, "Demo relabel finished: $renamed recordings")
    }

    private fun ownsFile(uri: String): Boolean {
        val name = context.contentResolver.query(
            uri.toUri(), arrayOf(android.provider.MediaStore.MediaColumns.DISPLAY_NAME), null, null, null,
        )?.use { if (it.moveToFirst()) it.getString(0) else null }
        return name != null && DemoPlan.isDemoFileName(name)
    }

    private companion object {
        const val TAG = "SadaDemo"
        const val PREFS = "sada_demo"
        const val KEY_URIS = "uris"
        const val BIT_RATE = 64_000
        const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
