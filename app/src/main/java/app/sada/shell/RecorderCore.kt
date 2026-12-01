package app.sada.shell

import android.os.ParcelFileDescriptor
import android.util.Log

class RecorderCore {
    private var session: RecordingSession? = null
    private var unreportedMs: Long? = null

    @Synchronized
    fun start(output: ParcelFileDescriptor, apkPath: String, audioSource: String, bitRate: Int): Int {
        if (session?.isActive == true) {
            runCatching { output.close() }
            return StartCodes.ALREADY_RECORDING
        }
        endSession()
        unreportedMs = null
        val candidate = RecordingSession(apkPath, output, audioSource, bitRate)
        val code = candidate.start()
        if (code == StartCodes.OK) {
            session = candidate
            Thread({ watch(candidate) }, "SadaWatchdog").apply {
                isDaemon = true
                start()
            }
        }
        return code
    }

    @Synchronized
    fun stop(): Long {
        val durationMs = endSession() ?: unreportedMs ?: NO_DURATION
        unreportedMs = null
        return durationMs
    }

    @Synchronized
    fun isRecording(): Boolean = session?.isActive == true

    @Synchronized
    fun shutdown() {
        endSession()
    }

    private fun endSession(): Long? {
        val current = session ?: return null
        session = null
        return current.stop()
    }

    private fun watch(target: RecordingSession) {
        val watchdog = Watchdog()
        try {
            while (true) {
                Thread.sleep(WATCHDOG_INTERVAL_MS)
                val callActive = readCallActive()
                synchronized(this) {
                    if (session !== target) return
                    // A session that ended by itself is closed here too, so its file is complete even if the app never asks
                    if (!target.isActive || watchdog.onRead(callActive)) {
                        unreportedMs = endSession()
                        return
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Watchdog failed", e)
        }
    }

    private fun readCallActive(): Boolean? = try {
        val process = ProcessBuilder("dumpsys", "telephony.registry").redirectErrorStream(true).start()
        try {
            CallStateDump.anyCallActive(process.inputStream.bufferedReader().use { it.readText() })
        } finally {
            process.destroy()
        }
    } catch (e: Exception) {
        Log.w(TAG, "Call state read failed", e)
        null
    }

    private companion object {
        const val TAG = "SadaRecorder"
        const val NO_DURATION = -1L
        const val WATCHDOG_INTERVAL_MS = 5000L
    }
}
