package app.sada.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.sada.SadaApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

class AdbDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val command = intent.getStringExtra(EXTRA_COMMAND) ?: "id"
        val container = (context.applicationContext as SadaApp).container
        val pending = goAsync()
        container.appScope.launch {
            try {
                withTimeout(TIMEOUT_MS) {
                    Log.i(TAG, "paired=${container.adb.isPaired}")
                    val port = container.adb.findConnectPort()
                    Log.i(TAG, "connect port=$port")
                    if (port != null) {
                        val result = container.adb.shell(port, command)
                        Log.i(TAG, "rc=${result.exitCode} truncated=${result.truncated} output=${result.output}")
                    }
                }
            } catch (e: CancellationException) {
                Log.e(TAG, "timed out", e)
            } catch (e: Exception) {
                Log.e(TAG, "failed: ${e.javaClass.simpleName}", e)
            } finally {
                Log.i(TAG, "paired after=${container.adb.isPaired}")
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "SadaAdbDebug"
        const val ACTION = "app.sada.DEBUG_ADB_SHELL"
        const val EXTRA_COMMAND = "command"
        const val TIMEOUT_MS = 50_000L
    }
}
