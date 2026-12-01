// Ported from Shizuku 13.6.0 (RikkaApps, Apache-2.0) with modifications
package app.sada.adb

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import app.sada.R
import app.sada.SadaApp
import app.sada.recorder.EngineStartService
import app.sada.recorder.EngineStartTrigger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PairingService : Service() {

    companion object {

        const val notificationChannel = "adb_pairing"

        private const val tag = "PairingService"

        private const val notificationId = 3
        private const val replyRequestId = 1
        private const val stopRequestId = 2
        private const val retryRequestId = 3
        private const val startAction = "start"
        private const val stopAction = "stop"
        private const val replyAction = "reply"
        private const val remoteInputResultKey = "paring_code"
        private const val portKey = "paring_code"
        private const val pairingTimeoutMs = 3 * 60_000L

        fun start(context: Context) {
            context.startForegroundService(startIntent(context))
        }

        private fun startIntent(context: Context): Intent {
            return Intent(context, PairingService::class.java).setAction(startAction)
        }

        private fun stopIntent(context: Context): Intent {
            return Intent(context, PairingService::class.java).setAction(stopAction)
        }

        private fun replyIntent(context: Context, port: Int): Intent {
            return Intent(context, PairingService::class.java).setAction(replyAction).putExtra(portKey, port)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val connector get() = (application as SadaApp).container.adb

    private var adbMdns: AdbMdns? = null

    // Arrives on the NsdManager thread, while all state lives on the main thread
    private val observer: (Int) -> Unit = { port -> scope.launch { onPortChanged(port) } }

    private var started = false
    private var pairing = false
    private var finished = false
    private var timeoutJob: Job? = null

    override fun onCreate() {
        super.onCreate()

        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                notificationChannel,
                getString(R.string.pairing_channel),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                setSound(null, null)
                setShowBadge(false)
                setAllowBubbles(false)
            })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = when (intent?.action) {
            // adb shell am start-foreground-service sends an intent with no action
            startAction, null -> {
                onStart()
            }
            replyAction -> {
                val code = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(remoteInputResultKey) ?: ""
                val port = intent.getIntExtra(portKey, -1)
                if (port != -1) {
                    onInput(code.toString(), port)
                } else {
                    onStart()
                }
            }
            stopAction -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                null
            }
            else -> {
                return START_NOT_STICKY
            }
        }
        if (notification != null) {
            try {
                startForeground(notificationId, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MANIFEST)
            } catch (e: Throwable) {
                Log.e(tag, "startForeground failed", e)

                if (e is ForegroundServiceStartNotAllowedException) {
                    getSystemService(NotificationManager::class.java).notify(notificationId, notification)
                }
            }
        }
        return START_REDELIVER_INTENT
    }

    // shortService ends after about three minutes on Android 14+, and if not stopped the system counts it as an ANR
    override fun onTimeout(startId: Int) {
        onPairingTimeout()
    }

    private fun onPairingTimeout() {
        handleResult(false, getString(R.string.pairing_timeout_text))
    }

    // Android 13 has no service timeout, so it gets its own timeout on every version
    private fun ensureTimeout() {
        if (timeoutJob == null) {
            timeoutJob = scope.launch {
                delay(pairingTimeoutMs)
                onPairingTimeout()
            }
        }
    }

    private fun onPortChanged(port: Int) {
        Log.i(tag, "Pairing service port: $port")
        if (!started || pairing || finished) return
        // Since the service could be killed before user finishing input,
        // we need to put the port into Intent
        val notification = if (port > 0) createInputNotification(port, null) else searchingNotification

        getSystemService(NotificationManager::class.java).notify(notificationId, notification)
    }

    private fun startSearch() {
        if (started) return
        started = true
        adbMdns = AdbMdns(this, AdbMdns.TLS_PAIRING, observer).apply { start() }
    }

    private fun stopSearch() {
        if (!started) return
        started = false
        adbMdns?.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopSearch()
        scope.cancel()
    }

    private fun onStart(): Notification {
        startSearch()
        ensureTimeout()
        return searchingNotification
    }

    private fun onInput(code: String, port: Int): Notification {
        if (pairing) return workingNotification
        val digits = PairingCode.normalize(code)
        if (digits == null) {
            ensureTimeout()
            return createInputNotification(port, getString(R.string.pairing_code_invalid))
        }

        pairing = true
        timeoutJob?.cancel()
        scope.launch {
            handleResult(connector.pair(port, digits))
        }

        return workingNotification
    }

    private fun handleResult(success: Boolean, failureText: String? = null) {
        if (finished) return
        finished = true
        timeoutJob?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)

        val title: String
        val text: String?

        if (success) {
            Log.i(tag, "Pair succeed")

            // The user opened Wireless debugging to pair, and the next start turns it off because of this hold
            val container = (application as SadaApp).container
            container.prefs.wirelessClaimed = true
            EngineStartService.start(this, EngineStartTrigger.PAIRING)

            title = getString(R.string.pairing_succeeded_title)
            text = getString(R.string.pairing_succeeded_text)

            stopSearch()
        } else {
            title = getString(R.string.pairing_failed_title)
            text = failureText

            Log.w(tag, "Pair failed")
        }

        getSystemService(NotificationManager::class.java).notify(
            notificationId,
            Notification.Builder(this, notificationChannel)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle(title)
                .setContentText(text)
                .apply {
                    if (!success) {
                        addAction(retryNotificationAction)
                    }
                }
                .build()
        )
        stopSelf()
    }

    private val stopNotificationAction by lazy(LazyThreadSafetyMode.NONE) {
        val pendingIntent = PendingIntent.getService(
            this,
            stopRequestId,
            stopIntent(this),
            PendingIntent.FLAG_IMMUTABLE
        )

        Notification.Action.Builder(
            null,
            getString(R.string.pairing_stop_searching),
            pendingIntent
        )
            .build()
    }

    // The service is stopped when the retry button appears, so start a foreground service again
    private val retryNotificationAction by lazy(LazyThreadSafetyMode.NONE) {
        val pendingIntent = PendingIntent.getForegroundService(
            this,
            retryRequestId,
            startIntent(this),
            PendingIntent.FLAG_IMMUTABLE
        )

        Notification.Action.Builder(
            null,
            getString(R.string.pairing_retry),
            pendingIntent
        )
            .build()
    }

    private val replyNotificationAction by lazy(LazyThreadSafetyMode.NONE) {
        val remoteInput = RemoteInput.Builder(remoteInputResultKey).run {
            setLabel(getString(R.string.pairing_code))
            build()
        }

        val pendingIntent = PendingIntent.getForegroundService(
            this,
            replyRequestId,
            replyIntent(this, -1),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        Notification.Action.Builder(
            null,
            getString(R.string.pairing_enter_code),
            pendingIntent
        )
            .addRemoteInput(remoteInput)
            .build()
    }

    private fun replyNotificationAction(port: Int): Notification.Action {
        // Ensure pending intent is created
        val action = replyNotificationAction

        PendingIntent.getForegroundService(
            this,
            replyRequestId,
            replyIntent(this, port),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return action
    }

    private val searchingNotification by lazy(LazyThreadSafetyMode.NONE) {
        Notification.Builder(this, notificationChannel)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(getString(R.string.pairing_searching_title))
            .addAction(stopNotificationAction)
            .build()
    }

    private fun createInputNotification(port: Int, error: String?): Notification {
        return Notification.Builder(this, notificationChannel)
            .setContentTitle(getString(R.string.pairing_found_title))
            .setContentText(error)
            .setSmallIcon(R.drawable.ic_mic)
            .addAction(replyNotificationAction(port))
            .build()
    }

    private val workingNotification by lazy(LazyThreadSafetyMode.NONE) {
        Notification.Builder(this, notificationChannel)
            .setContentTitle(getString(R.string.pairing_working_title))
            .setSmallIcon(R.drawable.ic_mic)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
}
