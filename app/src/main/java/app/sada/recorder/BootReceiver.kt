package app.sada.recorder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.sada.SadaApp

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        onBoot(context)
    }

    companion object {
        private const val TAG = "SadaBoot"

        fun onBoot(context: Context) {
            val container = (context.applicationContext as SadaApp).container
            if (!container.prefs.setupDone) {
                Log.i(TAG, "Setup not finished; the engine waits for the app")
                return
            }
            // The tap port saved before boot may now be used by another app
            container.engineLink.forgetPort()
            EngineStartService.start(context, EngineStartTrigger.BOOT)
        }
    }
}
