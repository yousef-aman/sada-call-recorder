package app.sada.ui

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.sada.SadaApp
import app.sada.ui.lock.AppAuth
import app.sada.ui.lock.LockPolicy
import app.sada.ui.theme.SadaTheme

class MainActivity : ComponentActivity() {
    private var setupRequest by mutableIntStateOf(0)
    private var locked by mutableStateOf(false)
    private var stoppedAtMs: Long? = null
    private var authSignal: CancellationSignal? = null
    private val prefs by lazy { (application as SadaApp).container.prefs }
    private val lockListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> runOnUiThread { applySecureFlag() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) consume(intent)
        val coldStart = savedInstanceState == null || !launchedInProcess
        launchedInProcess = true
        locked = LockPolicy.shouldLockOnCreate(
            enabled = lockActive(),
            coldStart = coldStart,
            savedLocked = savedInstanceState?.getBoolean(STATE_LOCKED) == true,
            savedStoppedAtMs = savedInstanceState?.takeIf { it.containsKey(STATE_STOPPED_AT) }?.getLong(STATE_STOPPED_AT),
            nowMs = SystemClock.elapsedRealtime(),
        )
        applySecureFlag()
        setContent {
            SadaTheme {
                SadaRoot(setupRequest, locked, onUnlock = ::unlock)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        prefs.registerListener(lockListener)
        applySecureFlag()
        val now = SystemClock.elapsedRealtime()
        if (LockPolicy.shouldLock(lockActive(), false, stoppedAtMs, now)) locked = true
        stoppedAtMs = null
    }

    override fun onResume() {
        super.onResume()
        if (locked && !lockActive()) locked = false
        if (locked && authSignal == null) unlock()
    }

    override fun onStop() {
        super.onStop()
        stoppedAtMs = SystemClock.elapsedRealtime()
        authSignal?.cancel()
        authSignal = null
        prefs.unregisterListener(lockListener)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_LOCKED, locked)
        // Called after onStop, so a recreation in the background still knows when the app left the screen
        stoppedAtMs?.let { outState.putLong(STATE_STOPPED_AT, it) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consume(intent)
    }

    // A lock that can't be answered would trap the owner, so it only counts while a screen lock exists
    private fun lockActive(): Boolean = prefs.appLock && AppAuth.isDeviceSecure(this)

    private fun applySecureFlag() {
        if (lockActive()) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    private fun unlock() {
        if (authSignal != null) return
        authSignal = AppAuth.authenticate(this) { ok ->
            authSignal = null
            if (ok) locked = false
        }
    }

    private fun consume(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_SETUP, false) == true) setupRequest++
    }

    companion object {
        private const val EXTRA_OPEN_SETUP = "open_setup"
        private const val STATE_LOCKED = "locked"
        private const val STATE_STOPPED_AT = "stopped_at"
        private var launchedInProcess = false

        fun setupIntent(context: Context): Intent = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_OPEN_SETUP, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
