package app.sada.debug.demo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.sada.SadaApp
import kotlinx.coroutines.launch

// Seeding takes a minute or two (the hour-long call dominates), so keep Sada open meanwhile
class DemoDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != SEED && action != CLEAR && action != RELABEL) return
        val lang = DemoLang.parse(intent.getStringExtra(EXTRA_LANG) ?: "en")
        if (action != CLEAR && lang == null) {
            Log.w(TAG, "lang must be en or ar")
            return
        }
        val container = (context.applicationContext as SadaApp).container
        val seeder = DemoSeeder(context.applicationContext, container)
        container.appScope.launch {
            try {
                when (action) {
                    // days_back moves the whole demo into the past, below any real recordings on the phone
                    SEED -> seeder.seed(lang!!, intent.getIntExtra(EXTRA_DAYS_BACK, 0).coerceIn(0, MAX_DAYS_BACK))
                    RELABEL -> seeder.relabel(lang!!)
                    else -> seeder.clear()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Demo request failed", e)
            }
        }
    }

    private companion object {
        const val TAG = "SadaDemo"
        const val SEED = "app.sada.DEBUG_SEED_DEMO"
        const val CLEAR = "app.sada.DEBUG_CLEAR_DEMO"
        const val RELABEL = "app.sada.DEBUG_RELABEL_DEMO"
        const val EXTRA_LANG = "lang"
        const val EXTRA_DAYS_BACK = "days_back"
        const val MAX_DAYS_BACK = 365
    }
}
