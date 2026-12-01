package app.sada.recorder

import android.os.IBinder
import android.os.RemoteException
import android.util.Log
import app.sada.data.Prefs
import app.sada.shell.DaemonProtocol
import app.sada.shell.IRecorderService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

object KnockPort {
    fun of(value: Int): Int? = value.takeIf { it in 1..65535 }
}

class EngineLink(private val prefs: Prefs) {
    private val service = MutableStateFlow<IRecorderService?>(null)

    val current: StateFlow<IRecorderService?> = service.asStateFlow()

    fun attach(binder: IBinder, port: Int) {
        // The engine re-sends on every knock, so death recipients don't pile up
        if (service.value?.asBinder() === binder) return
        val remote = IRecorderService.Stub.asInterface(binder)
        try {
            binder.linkToDeath({ service.compareAndSet(remote, null) }, 0)
        } catch (e: RemoteException) {
            Log.w(TAG, "Engine died before it was linked", e)
            return
        }
        KnockPort.of(port)?.let { prefs.knockPort = it }
        service.value = remote
        Log.i(TAG, "Engine binder received, knock port $port")
    }

    suspend fun get(timeoutMs: Long = DEFAULT_TIMEOUT_MS): IRecorderService? {
        val current = service.value
        if (current != null) {
            if (current.asBinder().isBinderAlive) return current
            service.compareAndSet(current, null)
        }
        val port = KnockPort.of(prefs.knockPort) ?: return null
        if (!knock(port)) return null
        val pushed = withTimeoutOrNull(timeoutMs) { service.filterNotNull().first() }
        // Whatever listens on the port isn't an engine that hands over a binder, so knocking again is pointless
        if (pushed == null) forgetPort()
        return pushed
    }

    fun forgetPort() {
        prefs.knockPort = 0
    }

    private suspend fun knock(port: Int): Boolean = withContext(Dispatchers.IO) {
        try {
            Socket().use { it.connect(InetSocketAddress(DaemonProtocol.knockAddress(), port), KNOCK_TIMEOUT_MS) }
            true
        } catch (e: IOException) {
            Log.i(TAG, "Engine knock on $port failed: $e")
            false
        }
    }

    private companion object {
        const val TAG = "SadaEngineLink"
        const val DEFAULT_TIMEOUT_MS = 2000L
        const val KNOCK_TIMEOUT_MS = 500
    }
}
