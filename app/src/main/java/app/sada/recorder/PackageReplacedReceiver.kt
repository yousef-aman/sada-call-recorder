package app.sada.recorder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.sada.SadaApp

// An update changes the APK path, making the old engine foreign; without this the first call after an update is lost
class PackageReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!(context.applicationContext as SadaApp).container.prefs.setupDone) return
        Log.i(TAG, "Sada was updated; starting the new engine")
        EngineStartService.start(context, EngineStartTrigger.UPDATE)
    }

    private companion object {
        const val TAG = "SadaUpdate"
    }
}
