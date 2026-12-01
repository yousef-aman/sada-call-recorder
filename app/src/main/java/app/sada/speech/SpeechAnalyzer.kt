package app.sada.speech

import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import app.sada.data.Recording
import app.sada.data.RecordingDao
import app.sada.recorder.PhoneCall
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class SpeechAnalyzer(
    context: Context,
    private val dao: RecordingDao,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private val decoder = SpeechDecoder(appContext)
    private val dir = File(appContext.filesDir, DIR)
    private val inFlight = ConcurrentHashMap<Long, Deferred<SpeechProfile?>>()

    // Kept for this process only, so a file that fails once isn't decoded again on every list visit
    private val failed: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    private val backfilling = AtomicBoolean(false)

    suspend fun profile(recording: Recording): SpeechProfile? {
        val cached = withContext(Dispatchers.IO) { load(recording.id) }
        if (cached == null) return analyse(recording.id, recording.mediaUri).await()
        if (recording.youSpeechMs != cached.youSpeechMs || recording.themSpeechMs != cached.themSpeechMs) {
            scope.launch(logFailure) { saveStats(recording.id, cached) }
        }
        return cached
    }

    fun afterRecording(id: Long) {
        scope.launch(logFailure) {
            val row = dao.byId(id) ?: return@launch
            analyse(row.id, row.mediaUri).await()
        }
    }

    // Older recordings get their stats a few at a time while the list is open
    fun backfill() {
        if (!backfilling.compareAndSet(false, true)) return
        scope.launch(logFailure) {
            try {
                removeOrphans()
                val missing = dao.missingSpeech(MAX_PER_PASS + failed.size)
                // Stats from an older profile format are redone too
                val outdated = if (missing.size < MAX_PER_PASS) dao.withSpeech().filter { !isCurrent(it.id) } else emptyList()
                (missing + outdated)
                    .filter { it.id !in failed }
                    .take(MAX_PER_PASS)
                    .forEach { analyse(it.id, it.mediaUri).await() }
            } finally {
                backfilling.set(false)
            }
        }
    }

    // After READ_MEDIA_AUDIO is granted, imported files that failed without it are worth another try
    fun forgetFailures() {
        failed.clear()
    }

    private fun analyse(id: Long, mediaUri: String): Deferred<SpeechProfile?> {
        val deferred = inFlight.computeIfAbsent(id) {
            scope.async(start = CoroutineStart.LAZY) { compute(id, mediaUri) }
        }
        deferred.invokeOnCompletion { inFlight.remove(id, deferred) }
        deferred.start()
        return deferred
    }

    private suspend fun compute(id: Long, mediaUri: String): SpeechProfile? = try {
        load(id)?.also { saveStats(id, it) } ?: decodeAndStore(id, mediaUri)
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Log.e(TAG, "Analysis of $id failed", e)
        failed += id
        null
    }

    private suspend fun decodeAndStore(id: Long, mediaUri: String): SpeechProfile? {
        awaitNoCall()
        val levels = decoder.decode(mediaUri.toUri(), ::awaitNoCall)
        if (levels == null) {
            Log.w(TAG, "Recording $id couldn't be decoded")
            failed += id
            return null
        }
        val profile = SpeechProfile.of(levels)
        // The recording may have been deleted while it was being decoded
        if (dao.byId(id) == null) return null
        store(id, profile)
        saveStats(id, profile)
        Log.d(TAG, "Speech stats for $id: you ${profile.youSpeechMs} ms, them ${profile.themSpeechMs} ms, ${profile.durationMs} ms analysed")
        return profile
    }

    private suspend fun saveStats(id: Long, profile: SpeechProfile) {
        dao.setSpeech(id, profile.youSpeechMs, profile.themSpeechMs)
    }

    // Decoding competes with the recording engine for CPU, so it never runs during a call
    private suspend fun awaitNoCall() {
        var waited = false
        while (PhoneCall.active(appContext)) {
            if (!waited) Log.i(TAG, "In a call; speech analysis waits")
            waited = true
            delay(CALL_POLL_MS)
        }
    }

    private fun file(id: Long) = File(dir, "$id$EXTENSION")

    private fun isCurrent(id: Long): Boolean {
        val file = file(id)
        if (!file.isFile) return false
        return try {
            file.inputStream().use(SpeechProfileCodec::isCurrent)
        } catch (e: IOException) {
            false
        }
    }

    private fun load(id: Long): SpeechProfile? {
        val file = file(id)
        if (!file.isFile) return null
        return try {
            file.inputStream().buffered().use(SpeechProfileCodec::read)
        } catch (e: IOException) {
            Log.w(TAG, "Profile $id unreadable", e)
            null
        }
    }

    private fun store(id: Long, profile: SpeechProfile) {
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Can't create $dir")
        val partial = File(dir, "$id$PARTIAL")
        partial.outputStream().buffered().use { SpeechProfileCodec.write(profile, it) }
        if (!partial.renameTo(file(id))) {
            partial.delete()
            throw IOException("Can't save profile $id")
        }
    }

    private suspend fun removeOrphans() {
        val files = dir.listFiles() ?: return
        val ids = dao.ids().toSet()
        for (file in files) {
            val id = file.name.substringBefore('.').toLongOrNull()
            if (id == null || id !in ids) file.delete()
        }
    }

    private companion object {
        const val TAG = "SadaSpeech"
        const val DIR = "profiles"
        const val EXTENSION = ".bin"
        const val PARTIAL = ".part"
        const val MAX_PER_PASS = 10
        const val CALL_POLL_MS = 30_000L
        val logFailure = CoroutineExceptionHandler { _, e -> Log.e(TAG, "Speech analysis failed", e) }
    }
}
