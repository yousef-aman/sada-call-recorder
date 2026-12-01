package app.sada.recorder

import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import android.os.SystemClock
import android.util.Log
import app.sada.shell.IRecorderService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class DaemonRecorder(context: Context, private val link: EngineLink) : Recorder {
    private val context = context.applicationContext

    override suspend fun connect(): RecorderStatus =
        if (verified() != null) RecorderStatus.OK else RecorderStatus.ENGINE_NOT_RUNNING

    override suspend fun start(output: ParcelFileDescriptor): RecorderStatus {
        val service = verified() ?: return RecorderStatus.ENGINE_NOT_RUNNING
        val apkPath = context.applicationInfo.sourceDir
        return withContext(Dispatchers.IO) {
            call(RecorderStatus.ENGINE_NOT_RUNNING) {
                RecorderStatus.fromStartCode(
                    service.start(output, apkPath, RecorderConfig.AUDIO_SOURCE, RecorderConfig.BIT_RATE),
                )
            }
        }
    }

    override suspend fun stop(): Long {
        val service = link.get() ?: return NO_DURATION
        return withContext(Dispatchers.IO) { call(NO_DURATION) { service.stop() } }
    }

    override suspend fun isRecording(): Boolean {
        val service = link.get() ?: return false
        return withContext(Dispatchers.IO) { call(false) { service.isRecording } }
    }

    private suspend fun verified(): IRecorderService? {
        val service = link.get() ?: return null
        val appApk = context.applicationInfo.sourceDir
        val daemonApk = try {
            withContext(Dispatchers.IO) { service.ping() }
        } catch (e: RemoteException) {
            Log.w(TAG, "Engine ping failed", e)
            return null
        } catch (e: SecurityException) {
            Log.w(TAG, "Engine belongs to another install", e)
            return null
        }
        if (EngineIdentity.matches(daemonApk, appApk)) return service
        retire(service, daemonApk, appApk)
        return null
    }

    private suspend fun retire(service: IRecorderService, daemonApk: String?, appApk: String) {
        Log.i(TAG, "Engine runs $daemonApk, app is $appApk; retiring it")
        val binder = service.asBinder()
        withContext(Dispatchers.IO) {
            call(Unit) { service.exit() }
            val deadline = SystemClock.elapsedRealtime() + EXIT_WAIT_MS
            while (binder.pingBinder() && SystemClock.elapsedRealtime() < deadline) delay(EXIT_POLL_MS)
        }
    }

    private inline fun <T> call(fallback: T, block: () -> T): T = try {
        block()
    } catch (e: RemoteException) {
        Log.w(TAG, "Engine call failed", e)
        fallback
    } catch (e: SecurityException) {
        Log.w(TAG, "Engine refused the call", e)
        fallback
    }

    private companion object {
        const val TAG = "SadaDaemonClient"
        const val NO_DURATION = -1L
        const val EXIT_WAIT_MS = 2000L
        const val EXIT_POLL_MS = 50L
    }
}
