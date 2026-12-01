package app.sada.recorder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import app.sada.R
import app.sada.ui.MainActivity

enum class FailureReason {
    ENGINE_NOT_RUNNING, STORAGE_FULL, ENGINE, BACKGROUND_START;

    companion object {
        private const val MIN_REPORTED_CALL_MS = 2000L

        fun of(status: RecorderStatus): FailureReason = when (status) {
            RecorderStatus.ENGINE_NOT_RUNNING -> ENGINE_NOT_RUNNING
            else -> ENGINE
        }

        // A call closed immediately isn't a failure even if its file is empty
        fun ofStop(durationMs: Long, callMs: Long): FailureReason? =
            if (durationMs <= 0 && callMs >= MIN_REPORTED_CALL_MS) ENGINE else null

        // Ringing may go unanswered, so notify only on answer
        fun ofBlockedStart(event: PhoneEvent): FailureReason? =
            if (event == PhoneEvent.OFFHOOK) BACKGROUND_START else null
    }
}

class RecordingNotifications(context: Context) {
    private val context = context.applicationContext
    private val manager = this.context.getSystemService(NotificationManager::class.java)
    private val openApp = PendingIntent.getActivity(
        this.context,
        0,
        Intent(this.context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE,
    )
    private val openSetup = PendingIntent.getActivity(
        this.context,
        1,
        MainActivity.setupIntent(this.context),
        PendingIntent.FLAG_IMMUTABLE,
    )
    private val startEngine = PendingIntent.getForegroundService(
        this.context,
        0,
        EngineStartService.intent(this.context, EngineStartTrigger.NOTIFICATION),
        PendingIntent.FLAG_IMMUTABLE,
    )

    init {
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(
                    CHANNEL_RECORDING,
                    this.context.getString(R.string.channel_recording),
                    NotificationManager.IMPORTANCE_LOW,
                ),
                NotificationChannel(
                    CHANNEL_ERRORS,
                    this.context.getString(R.string.channel_errors),
                    NotificationManager.IMPORTANCE_HIGH,
                ),
                NotificationChannel(
                    CHANNEL_ENGINE,
                    this.context.getString(R.string.channel_engine),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            ),
        )
    }

    fun armed(): Notification = ongoing(R.string.notification_armed).build()

    fun recording(startedAt: Long): Notification = ongoing(R.string.notification_recording)
        .setWhen(startedAt)
        .setShowWhen(true)
        .setUsesChronometer(true)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .build()

    fun showFailure(reason: FailureReason) {
        val text = context.getString(textOf(reason))
        val notification = NotificationCompat.Builder(context, CHANNEL_ERRORS)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(context.getString(R.string.failure_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .apply { if (reason == FailureReason.ENGINE_NOT_RUNNING) addAction(startEngineAction()) }
            .build()
        manager.notify(FAILURE_ID, notification)
    }

    fun cancelFailure() = manager.cancel(FAILURE_ID)

    fun engineStarting(): Notification = NotificationCompat.Builder(context, CHANNEL_ENGINE)
        .setSmallIcon(R.drawable.ic_mic)
        .setContentTitle(context.getString(R.string.engine_starting))
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setContentIntent(openApp)
        .setOngoing(true)
        .setSilent(true)
        .setShowWhen(false)
        .build()

    fun awaitingAllow(): Notification = NotificationCompat.Builder(context, CHANNEL_ENGINE)
        .setSmallIcon(R.drawable.ic_mic)
        .setContentTitle(context.getString(R.string.engine_awaiting_allow))
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setContentIntent(openApp)
        .setOngoing(true)
        .setSilent(true)
        .setShowWhen(false)
        .build()

    fun showWaitingForWifi() {
        val notification = NotificationCompat.Builder(context, CHANNEL_ENGINE)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(context.getString(R.string.engine_waiting_wifi))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(openApp)
            .setSilent(true)
            .setShowWhen(false)
            .build()
        manager.notify(WAITING_ID, notification)
    }

    fun cancelWaitingForWifi() = manager.cancel(WAITING_ID)

    fun showEngineStopped(result: EngineStartResult) {
        val text = context.getString(EngineStartText.of(result))
        val notification = NotificationCompat.Builder(context, CHANNEL_ERRORS)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(context.getString(R.string.engine_stopped_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setContentIntent(openSetup)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .apply { if (EngineStartPlan.offersRetry(result)) addAction(startEngineAction()) }
            .build()
        manager.notify(ENGINE_STOPPED_ID, notification)
    }

    fun cancelEngineStopped() = manager.cancel(ENGINE_STOPPED_ID)

    private fun startEngineAction() =
        NotificationCompat.Action.Builder(0, context.getString(R.string.engine_start_action), startEngine).build()

    private fun ongoing(@StringRes title: Int) = NotificationCompat.Builder(context, CHANNEL_RECORDING)
        .setSmallIcon(R.drawable.ic_mic)
        .setContentTitle(context.getString(title))
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setContentIntent(openApp)
        .setOngoing(true)
        .setShowWhen(false)

    @StringRes
    private fun textOf(reason: FailureReason): Int = when (reason) {
        FailureReason.ENGINE_NOT_RUNNING -> R.string.failure_engine_not_running
        FailureReason.STORAGE_FULL -> R.string.failure_storage_full
        FailureReason.ENGINE -> R.string.failure_engine
        FailureReason.BACKGROUND_START -> R.string.failure_background_start
    }

    private companion object {
        const val CHANNEL_RECORDING = "recording"
        const val CHANNEL_ERRORS = "errors"
        const val CHANNEL_ENGINE = "engine"
        const val FAILURE_ID = 2
        const val WAITING_ID = 5
        const val ENGINE_STOPPED_ID = 6
    }
}
