package app.sada.recorder

import android.annotation.SuppressLint
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.sada.SadaApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// Short foreground service: keeps the process alive until Wireless debugging is turned off, however the user leaves
class EngineStartService : Service() {
    private val container by lazy { (applicationContext as SadaApp).container }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var start: Job? = null
    private var watch: Job? = null
    private var rerunForCall = false
    private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        foreground(container.notifications.engineStarting())
        val trigger = EngineStartTrigger.of(intent?.getStringExtra(EXTRA_TRIGGER))
        if (start?.isActive == true) {
            Log.i(TAG, "A start is already running; $trigger joins it")
            // If the running start deferred itself because of the call, the call needs a start of its own
            if (trigger == EngineStartTrigger.CALL) rerunForCall = true
        } else {
            launchStart(trigger)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun launchStart(trigger: EngineStartTrigger) {
        watch?.cancel()
        watch = null
        start = scope.launch {
            val starter = container.engineStarter
            var used = trigger
            var outcome = starter.start(used)
            if (outcome.result == EngineStartResult.IN_CALL && rerunForCall) {
                used = EngineStartTrigger.CALL
                outcome = starter.start(used)
            }
            rerunForCall = false
            var retried = false
            while (true) {
                when (EngineStartPlan.afterDeferred(outcome.result, used, PhoneCall.active(this@EngineStartService), retried)) {
                    EngineStartPlan.Rerun.NOW -> used = EngineStartTrigger.AFTER_CALL
                    EngineStartPlan.Rerun.AFTER_DELAY -> {
                        retried = true
                        delay(AFTER_CALL_RETRY_MS)
                    }
                    EngineStartPlan.Rerun.NONE, EngineStartPlan.Rerun.PARK -> break
                }
                outcome = starter.start(used)
            }
            Log.i(TAG, "Engine start after $used: ${outcome.result}")
            if (!outcome.trustPromptPending || !watchTrustPrompt(used)) report(outcome.result, used)
            start = null
            stopWhenIdle()
        }
    }

    private fun report(result: EngineStartResult, trigger: EngineStartTrigger) {
        val notifications = container.notifications
        if (EngineStartPlan.defersToCallEnd(result)) container.prefs.engineStartPending = true
        if (EngineStartPlan.shouldWaitForWifi(result, trigger)) {
            WifiReadyReceiver.register(this)
            notifications.showWaitingForWifi()
        } else {
            WifiReadyReceiver.unregister(this)
            notifications.cancelWaitingForWifi()
        }
        if (result == EngineStartResult.RUNNING) {
            notifications.cancelEngineStopped()
            if (trigger == EngineStartTrigger.NOTIFICATION) notifications.cancelFailure()
        } else if (EngineStartPlan.shouldNotifyStopped(result, trigger)) {
            notifications.showEngineStopped(result)
        }
    }

    // If the user taps Allow later, the system turns on Wireless debugging, so the engine starts and is then turned off by the hold
    private fun watchTrustPrompt(trigger: EngineStartTrigger): Boolean {
        // Only a 0 to 1 transition after this moment counts as a change; if it stays on, our turn-off failed and the next start handles it
        val before = DeviceSettings.wirelessDebuggingOn(this)
        if (before) {
            Log.w(TAG, "Wireless debugging is still on after the missing port; not watching")
            return false
        }
        val notifications = container.notifications
        WifiReadyReceiver.unregister(this)
        notifications.cancelWaitingForWifi()
        foreground(notifications.awaitingAllow())
        Log.i(TAG, "Watching Wireless debugging for the trust prompt")
        watch = scope.launch {
            val allowed = withTimeoutOrNull(TRUST_WATCH_MS) {
                wirelessDebugging().first { EngineStartPlan.trustAllowed(before, it, container.prefs.wirelessClaimed) }
            } != null
            watch = null
            if (allowed) {
                Log.i(TAG, "Wireless debugging allowed on this network")
                launchStart(EngineStartTrigger.TRUST)
            } else {
                if (EngineStartPlan.notifiesAfterTrustWatch(trigger)) {
                    notifications.showEngineStopped(EngineStartResult.PORT_NOT_FOUND)
                }
                stopWhenIdle()
            }
        }
        return true
    }

    private fun wirelessDebugging(): Flow<Boolean> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(DeviceSettings.wirelessDebuggingOn(this@EngineStartService))
            }
        }
        contentResolver.registerContentObserver(Settings.Global.getUriFor(DeviceSettings.ADB_WIFI_ENABLED), false, observer)
        trySend(DeviceSettings.wirelessDebuggingOn(this@EngineStartService))
        awaitClose { contentResolver.unregisterContentObserver(observer) }
    }

    private fun stopWhenIdle() {
        if (start != null || watch != null) return
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(lastStartId)
    }

    private fun foreground(notification: Notification) {
        // ServiceCompat drops this type on Android 13, so the system never sees a type it doesn't know
        @SuppressLint("InlinedApi")
        val type = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        } catch (e: ForegroundServiceStartNotAllowedException) {
            Log.w(TAG, "Foreground start not allowed", e)
        }
    }

    companion object {
        private const val TAG = "SadaEngineStart"
        private const val EXTRA_TRIGGER = "trigger"
        private const val NOTIFICATION_ID = 4
        private const val TRUST_WATCH_MS = 3 * 60_000L
        private const val AFTER_CALL_RETRY_MS = 2_000L

        fun intent(context: Context, trigger: EngineStartTrigger): Intent =
            Intent(context, EngineStartService::class.java).putExtra(EXTRA_TRIGGER, trigger.name)

        fun start(context: Context, trigger: EngineStartTrigger): Boolean = try {
            ContextCompat.startForegroundService(context, intent(context, trigger))
            true
        } catch (e: ForegroundServiceStartNotAllowedException) {
            Log.w(TAG, "Engine start after $trigger not allowed from the background", e)
            false
        }
    }
}
