package app.sada.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.sada.SadaApp
import app.sada.data.Status
import kotlinx.coroutines.launch

// Deletes test recordings through the same path the Delete button uses, and reports counts without names or numbers
class RecordingDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DELETE && intent.action != STATS) return
        val fileName = intent.getStringExtra(EXTRA_FILE)
        val container = (context.applicationContext as SadaApp).container
        val pending = goAsync()
        container.appScope.launch {
            try {
                val rows = container.database.recordingDao().all()
                val recording = fileName?.let { name -> rows.firstOrNull { it.fileName == name } }
                when {
                    intent.action == STATS -> {
                        Log.i(
                            TAG,
                            "Rows ${rows.size}, done ${rows.count { it.status == Status.DONE }}, " +
                                "imported from another app ${rows.count { !it.ownedByApp }}, " +
                                "with speech stats ${rows.count { it.youSpeechMs != null && it.themSpeechMs != null }}",
                        )
                        recording?.let {
                            Log.i(TAG, "${it.fileName} (id ${it.id}): ${it.durationMs} ms, you ${it.youSpeechMs} ms, them ${it.themSpeechMs} ms")
                        }
                    }
                    fileName == null -> Unit
                    recording == null -> Log.w(TAG, "No recording named $fileName")
                    else -> {
                        val outcome = container.repository.delete(recording)
                        Log.i(TAG, "Delete ${recording.fileName} (id ${recording.id}): ${outcome::class.simpleName}")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Debug request failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "SadaRecordingDebug"
        const val DELETE = "app.sada.DEBUG_DELETE_RECORDING"
        const val STATS = "app.sada.DEBUG_RECORDING_STATS"
        const val EXTRA_FILE = "file"
    }
}
