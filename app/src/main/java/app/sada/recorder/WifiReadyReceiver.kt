package app.sada.recorder

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log

class WifiReadyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.i(TAG, "Wi-Fi is available")
        EngineStartService.start(context, EngineStartTrigger.WIFI)
    }

    companion object {
        private const val TAG = "SadaWifiReady"

        // A PendingIntent request wakes Sada even if its process died, and the same PendingIntent replaces the previous registration
        fun register(context: Context) {
            val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
            context.getSystemService(ConnectivityManager::class.java).registerNetworkCallback(request, pendingIntent(context))
            Log.i(TAG, "Waiting for Wi-Fi")
        }

        fun unregister(context: Context) {
            context.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(pendingIntent(context))
        }

        private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, WifiReadyReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
