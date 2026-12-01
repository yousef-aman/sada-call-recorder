package app.sada.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.sada.SadaApp
import app.sada.recorder.BootReceiver
import app.sada.recorder.EngineStartService
import app.sada.recorder.EngineStartTrigger
import kotlinx.coroutines.launch

class EngineDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_START -> {
                val trigger = EngineStartTrigger.of(intent.getStringExtra(EXTRA_TRIGGER))
                Log.i(TAG, "start requested, trigger=$trigger")
                EngineStartService.start(context, trigger)
            }
            ACTION_BOOT -> {
                Log.i(TAG, "boot path requested")
                BootReceiver.onBoot(context)
            }
            ACTION_STATUS -> {
                val container = (context.applicationContext as SadaApp).container
                val pending = goAsync()
                container.appScope.launch {
                    try {
                        Log.i(TAG, "running=${container.engineStarter.isRunning()} paired=${container.adb.isPaired}")
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    private companion object {
        const val TAG = "SadaEngineDebug"
        const val ACTION_START = "app.sada.DEBUG_ENGINE_START"
        const val ACTION_BOOT = "app.sada.DEBUG_BOOT"
        const val ACTION_STATUS = "app.sada.DEBUG_ENGINE_STATUS"
        const val EXTRA_TRIGGER = "trigger"
    }
}
