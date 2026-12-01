package app.sada.recorder

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Process
import android.os.RemoteException
import android.os.SystemClock
import android.provider.Settings
import android.telecom.TelecomManager
import android.util.Log
import app.sada.adb.AdbAuthException
import app.sada.adb.AdbConnector
import app.sada.adb.AdbKeyException
import app.sada.data.Prefs
import app.sada.shell.DaemonProtocol
import app.sada.shell.IRecorderService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class EngineStartResult {
    RUNNING, NO_WIFI, DEV_OPTIONS_OFF, USB_DEBUGGING_OFF, NOT_PAIRED, WIRELESS_DEBUGGING_OFF, PORT_NOT_FOUND, FAILED, IN_CALL,
}

enum class EngineStartTrigger {
    BOOT, WIFI, APP, NOTIFICATION, PAIRING, UPDATE, CALL, TRUST, AFTER_CALL;

    companion object {
        fun of(name: String?): EngineStartTrigger = entries.firstOrNull { it.name == name } ?: APP
    }
}

data class StartOutcome(val result: EngineStartResult, val trustPromptPending: Boolean = false)

data class StartFacts(
    val running: Boolean,
    val developerOptions: Boolean,
    val paired: Boolean,
    val wifi: Boolean,
    val inCall: Boolean,
    val engineRecording: Boolean,
    val adbEnabled: Boolean,
    val hasSecureSettings: Boolean,
    val claimed: Boolean,
    val wirelessOn: Boolean,
    val trigger: EngineStartTrigger,
)

// exit == null: the start runs through to the engine command, and turns Wireless debugging off in its own finally
data class StartDecision(val exit: EngineStartResult?, val cleanUp: Boolean, val turnOnUsb: Boolean)

object EngineStartPlan {
    enum class Usb { READY, TURN_ON, MISSING }

    enum class Rerun { NONE, NOW, AFTER_DELAY, PARK }

    private const val APP_OPEN_QUIET_MS = 5 * 60_000L
    private const val RECORDING_WAIT_MS = 15_000L
    private const val CALL_RECORDING_WAIT_MS = 3_000L

    fun decide(facts: StartFacts): StartDecision {
        val usb = usbDebugging(facts.adbEnabled, facts.hasSecureSettings)
        val exit = when {
            facts.running -> EngineStartResult.RUNNING
            else -> precondition(facts.developerOptions, facts.paired, facts.wifi)
                ?: EngineStartResult.IN_CALL.takeIf { shouldDefer(facts.inCall, facts.trigger) || facts.engineRecording }
                ?: EngineStartResult.USB_DEBUGGING_OFF.takeIf { usb == Usb.MISSING }
        }
        // Any early exit turns off the held Wireless debugging, which WRITE_SECURE_SETTINGS is enough for
        val cleanUp = exit != null && cleansUpClaim(facts.claimed, facts.hasSecureSettings, facts.wirelessOn)
        return StartDecision(exit, cleanUp, turnOnUsb = usb == Usb.TURN_ON && (exit == null || cleanUp))
    }

    fun shouldToggleWirelessDebugging(hasSecureSettings: Boolean, wirelessOn: Boolean): Boolean =
        hasSecureSettings && !wirelessOn

    fun precondition(developerOptions: Boolean, paired: Boolean, wifi: Boolean): EngineStartResult? = when {
        !developerOptions -> EngineStartResult.DEV_OPTIONS_OFF
        !paired -> EngineStartResult.NOT_PAIRED
        !wifi -> EngineStartResult.NO_WIFI
        else -> null
    }

    // The engine lives in adbd's cgroup, and without USB debugging adbd stops when Wireless debugging is turned off and init kills the engine
    fun usbDebugging(adbEnabled: Boolean, hasSecureSettings: Boolean): Usb = when {
        adbEnabled -> Usb.READY
        hasSecureSettings -> Usb.TURN_ON
        else -> Usb.MISSING
    }

    fun shouldTurnOffWirelessDebugging(turnedOnNow: Boolean, grantedNow: Boolean, claimedEarlier: Boolean): Boolean =
        turnedOnNow || grantedNow || claimedEarlier

    fun cleansUpClaim(claimed: Boolean, hasSecureSettings: Boolean, wirelessOn: Boolean): Boolean =
        claimed && hasSecureSettings && wirelessOn

    // The "Allow on this network?" dialog may linger, and if the user taps Allow later the system turns Wireless debugging on for us
    fun keepsClaim(result: EngineStartResult): Boolean = result == EngineStartResult.PORT_NOT_FOUND

    fun watchesTrustPrompt(result: EngineStartResult, turnedOnByUs: Boolean): Boolean =
        result == EngineStartResult.PORT_NOT_FOUND && turnedOnByUs

    fun notifiesAfterTrustWatch(trigger: EngineStartTrigger): Boolean =
        trigger != EngineStartTrigger.APP && trigger != EngineStartTrigger.CALL

    // The start command kills the running engine, which may be recording the current call
    fun shouldDefer(inCall: Boolean, trigger: EngineStartTrigger): Boolean = inCall && trigger != EngineStartTrigger.CALL

    fun defersToCallEnd(result: EngineStartResult): Boolean = result == EngineStartResult.IN_CALL

    // The call ended during the start so no IDLE will arrive: rerun at once. At IDLE isInCall may stay true for a moment: rerun once after a delay
    fun afterDeferred(result: EngineStartResult, trigger: EngineStartTrigger, inCall: Boolean, retried: Boolean): Rerun = when {
        result != EngineStartResult.IN_CALL -> Rerun.NONE
        trigger != EngineStartTrigger.AFTER_CALL -> if (inCall) Rerun.PARK else Rerun.NOW
        !retried -> Rerun.AFTER_DELAY
        else -> Rerun.PARK
    }

    // A call's own start gets the full 25 seconds, so it waits only moments on an engine stuck recording
    fun recordingWaitMs(trigger: EngineStartTrigger): Long =
        if (trigger == EngineStartTrigger.CALL) CALL_RECORDING_WAIT_MS else RECORDING_WAIT_MS

    fun trustAllowed(before: Boolean, now: Boolean, claimed: Boolean): Boolean = !before && now && claimed

    // The network request fires immediately if Wi-Fi is connected, so after an attempt Wi-Fi itself triggered, waiting for it would loop
    fun shouldWaitForWifi(result: EngineStartResult, trigger: EngineStartTrigger): Boolean = when (result) {
        EngineStartResult.NO_WIFI -> true
        EngineStartResult.PORT_NOT_FOUND -> trigger != EngineStartTrigger.WIFI
        else -> false
    }

    fun shouldNotifyStopped(result: EngineStartResult, trigger: EngineStartTrigger): Boolean =
        result != EngineStartResult.RUNNING &&
            result != EngineStartResult.IN_CALL &&
            trigger != EngineStartTrigger.APP &&
            trigger != EngineStartTrigger.CALL &&
            !shouldWaitForWifi(result, trigger)

    fun offersRetry(result: EngineStartResult): Boolean = when (result) {
        EngineStartResult.NO_WIFI, EngineStartResult.PORT_NOT_FOUND, EngineStartResult.FAILED -> true
        else -> false
    }

    // Rotation, theme changes and opening notifications recreate the activity, and must not repeat the network-allow dialog
    fun shouldStartOnAppOpen(triedThisProcess: Boolean, lastPortNotFoundAt: Long, now: Long): Boolean =
        !triedThisProcess && (now - lastPortNotFoundAt >= APP_OPEN_QUIET_MS || now < lastPortNotFoundAt)
}

object PhoneCall {
    fun active(context: Context): Boolean = try {
        context.getSystemService(TelecomManager::class.java).isInCall
    } catch (e: SecurityException) {
        false
    }
}

object DeviceSettings {
    const val ADB_WIFI_ENABLED = "adb_wifi_enabled"

    fun developerOptionsOn(context: Context): Boolean =
        Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1

    fun usbDebuggingOn(context: Context): Boolean =
        Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1

    fun wirelessDebuggingOn(context: Context): Boolean =
        Settings.Global.getInt(context.contentResolver, ADB_WIFI_ENABLED, 0) == 1
}

class EngineStarter(
    context: Context,
    private val adb: AdbConnector,
    private val link: EngineLink,
    private val prefs: Prefs,
    private val notifications: RecordingNotifications,
) {
    private val context = context.applicationContext
    private val mutableStarting = MutableStateFlow(false)
    private val mutableLastResult = MutableStateFlow<EngineStartResult?>(null)
    private val mutableCompleted = MutableStateFlow(0)

    val starting: StateFlow<Boolean> = mutableStarting.asStateFlow()
    val lastResult: StateFlow<EngineStartResult?> = mutableLastResult.asStateFlow()
    val completedStarts: StateFlow<Int> = mutableCompleted.asStateFlow()

    private val mutableInFlight = MutableStateFlow(0)

    // Includes starts queued on the lock, so a call doesn't request an extra start while another waits its turn
    val inFlight: StateFlow<Int> = mutableInFlight.asStateFlow()

    private class Ownership {
        var turnedOn = false
        var granted = false
    }

    suspend fun start(trigger: EngineStartTrigger = EngineStartTrigger.APP): StartOutcome {
        mutableInFlight.update { it + 1 }
        var counted = true
        try {
            return LOCK.withLock {
                mutableStarting.value = true
                try {
                    startLocked(trigger).also {
                        Log.i(TAG, "Engine start result: ${it.result}")
                        if (it.result == EngineStartResult.PORT_NOT_FOUND) prefs.portNotFoundAt = System.currentTimeMillis()
                        mutableLastResult.value = it.result
                    }
                } finally {
                    mutableStarting.value = false
                    // Decrement before announcing completion, so a waiter woken by the announcement doesn't see this start as running
                    mutableInFlight.update { it - 1 }
                    counted = false
                    mutableCompleted.value++
                }
            }
        } finally {
            if (counted) mutableInFlight.update { it - 1 }
        }
    }

    suspend fun isRunning(): Boolean = isRunning(LINK_TIMEOUT_MS)

    private suspend fun isRunning(timeoutMs: Long): Boolean {
        val service = link.get(timeoutMs) ?: return false
        return matches(service)
    }

    private suspend fun startLocked(trigger: EngineStartTrigger): StartOutcome {
        val hasSecure = hasSecureSettings()
        // The start command kills any running engine even if it is recording, so a slow-to-answer engine gets time before it is judged stopped
        val running = isRunning(BEFORE_START_TIMEOUT_MS)
        val facts = facts(running, engineRecording = false, hasSecure, trigger)
        var decision = EngineStartPlan.decide(facts)
        // Ask the running engine about recording only when nothing else blocks the start, since asking may wait seconds
        if (decision.exit == null && !awaitNoRecording(EngineStartPlan.recordingWaitMs(trigger))) {
            decision = EngineStartPlan.decide(facts(running, engineRecording = true, hasSecure, trigger))
        }
        if (decision.turnOnUsb && !turnOnUsbDebugging() && decision.exit == null) {
            decision = decision.copy(exit = EngineStartResult.USB_DEBUGGING_OFF, cleanUp = claimCleanupDue(hasSecure))
        }
        decision.exit?.let { exit ->
            if (decision.cleanUp) withContext(NonCancellable) { turnOffWirelessDebugging(keepClaim = false) }
            return StartOutcome(exit)
        }
        val claimedEarlier = prefs.wirelessClaimed
        val ownership = Ownership()
        var result = EngineStartResult.FAILED
        try {
            result = startDaemon(hasSecure, ownership)
        } finally {
            if (EngineStartPlan.shouldTurnOffWirelessDebugging(ownership.turnedOn, ownership.granted, claimedEarlier)) {
                withContext(NonCancellable) { turnOffWirelessDebugging(keepClaim = EngineStartPlan.keepsClaim(result)) }
            }
        }
        return StartOutcome(result, trustPromptPending = EngineStartPlan.watchesTrustPrompt(result, ownership.turnedOn))
    }

    private fun facts(running: Boolean, engineRecording: Boolean, hasSecure: Boolean, trigger: EngineStartTrigger) = StartFacts(
        running = running,
        developerOptions = DeviceSettings.developerOptionsOn(context),
        paired = adb.isPaired,
        wifi = wifiConnected(),
        inCall = PhoneCall.active(context),
        engineRecording = engineRecording,
        adbEnabled = DeviceSettings.usbDebuggingOn(context),
        hasSecureSettings = hasSecure,
        claimed = prefs.wirelessClaimed,
        wirelessOn = DeviceSettings.wirelessDebuggingOn(context),
        trigger = trigger,
    )

    private fun claimCleanupDue(hasSecure: Boolean): Boolean =
        EngineStartPlan.cleansUpClaim(prefs.wirelessClaimed, hasSecure, DeviceSettings.wirelessDebuggingOn(context))

    // The user agreed to this in the Developer options step
    private fun turnOnUsbDebugging(): Boolean {
        try {
            Settings.Global.putInt(context.contentResolver, Settings.Global.ADB_ENABLED, 1)
        } catch (e: SecurityException) {
            Log.e(TAG, "Cannot turn USB debugging on", e)
        }
        val on = DeviceSettings.usbDebuggingOn(context)
        Log.i(TAG, if (on) "USB debugging turned on so adbd outlives Wireless debugging" else "USB debugging did not turn on")
        return on
    }

    private suspend fun startDaemon(hasSecure: Boolean, ownership: Ownership): EngineStartResult {
        val wirelessOn = DeviceSettings.wirelessDebuggingOn(context)
        if (EngineStartPlan.shouldToggleWirelessDebugging(hasSecure, wirelessOn)) {
            // Saved before opening, so if the process dies before turning it off, the next start does
            prefs.wirelessClaimed = true
            Settings.Global.putInt(context.contentResolver, DeviceSettings.ADB_WIFI_ENABLED, 1)
            ownership.turnedOn = true
        } else if (!wirelessOn) {
            return EngineStartResult.WIRELESS_DEBUGGING_OFF
        }
        val port = adb.findConnectPort(PORT_TIMEOUT_MS) ?: return EngineStartResult.PORT_NOT_FOUND
        try {
            if (!hasSecure) {
                val grant = adb.shell(port, "pm grant ${context.packageName} ${Manifest.permission.WRITE_SECURE_SETTINGS}")
                // Output may come from a spoofed service, so the permission check itself decides
                ownership.granted = hasSecureSettings()
                if (!ownership.granted) {
                    Log.w(TAG, "pm grant did not take effect: rc=${grant.exitCode} ${grant.output}")
                    return EngineStartResult.FAILED
                }
            }
            val command = DaemonProtocol.startCommand(context.applicationInfo.sourceDir, Process.myUid())
            val launched = adb.shell(port, command)
            Log.i(TAG, "Engine command sent: rc=${launched.exitCode}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: AdbAuthException) {
            return rejected(e)
        } catch (e: AdbKeyException) {
            return rejected(e)
        } catch (e: Exception) {
            Log.w(TAG, "adb shell failed", e)
            return EngineStartResult.FAILED
        }
        return if (awaitEngine()) EngineStartResult.RUNNING else EngineStartResult.FAILED
    }

    // One rejection may be transient, and AdbConnector drops the pairing only after two in a row
    private fun rejected(e: Exception): EngineStartResult {
        if (adb.isPaired) {
            Log.w(TAG, "adbd rejected our key once; keeping the pairing", e)
            return EngineStartResult.FAILED
        }
        Log.w(TAG, "adbd no longer accepts our key", e)
        notifications.showEngineStopped(EngineStartResult.NOT_PAIRED)
        return EngineStartResult.NOT_PAIRED
    }

    // A binder arriving through the provider that accepts only shell proves the real engine started
    private suspend fun awaitEngine(): Boolean = withTimeoutOrNull(ENGINE_WAIT_MS) {
        link.current.first { it != null && matches(it) }
    } != null

    private suspend fun matches(service: IRecorderService): Boolean {
        val daemonApk = withContext(Dispatchers.IO) {
            try {
                service.ping()
            } catch (e: RemoteException) {
                null
            } catch (e: SecurityException) {
                null
            }
        }
        return EngineIdentity.matches(daemonApk, context.applicationInfo.sourceDir)
    }

    // An engine from a previous install may end the recording of a call that just finished; its guard stops it within seconds
    private suspend fun awaitNoRecording(waitMs: Long): Boolean {
        val deadline = SystemClock.elapsedRealtime() + waitMs
        while (true) {
            val service = link.current.value?.takeIf { it.asBinder().isBinderAlive } ?: return true
            val recording = withContext(Dispatchers.IO) {
                try {
                    service.isRecording
                } catch (e: RemoteException) {
                    false
                } catch (e: SecurityException) {
                    false
                }
            }
            if (!recording) return true
            if (SystemClock.elapsedRealtime() >= deadline) {
                Log.w(TAG, "An engine is still recording; not replacing it")
                return false
            }
            delay(RECORDING_POLL_MS)
        }
    }

    private suspend fun turnOffWirelessDebugging(keepClaim: Boolean) {
        repeat(OFF_ATTEMPTS) {
            try {
                Settings.Global.putInt(context.contentResolver, DeviceSettings.ADB_WIFI_ENABLED, 0)
            } catch (e: SecurityException) {
                Log.e(TAG, "Cannot turn Wireless debugging off", e)
                return
            }
            if (!DeviceSettings.wirelessDebuggingOn(context)) {
                if (!keepClaim) prefs.wirelessClaimed = false
                Log.i(TAG, "Wireless debugging turned off")
                return
            }
            delay(OFF_RETRY_MS)
        }
        Log.e(TAG, "Wireless debugging still on after $OFF_ATTEMPTS attempts")
    }

    private fun hasSecureSettings(): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    // adbd runs on any connected Wi-Fi even when mobile data is the default network, and that is what the network request sees too
    @Suppress("DEPRECATION")
    private fun wifiConnected(): Boolean {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        return connectivity.allNetworks.any {
            connectivity.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
    }

    private companion object {
        const val TAG = "SadaEngineStarter"
        const val LINK_TIMEOUT_MS = 2_000L
        const val BEFORE_START_TIMEOUT_MS = 5_000L
        const val PORT_TIMEOUT_MS = 15_000L
        const val ENGINE_WAIT_MS = 5_000L
        const val RECORDING_POLL_MS = 500L
        const val OFF_ATTEMPTS = 3
        const val OFF_RETRY_MS = 200L
        val LOCK = Mutex()
    }
}
