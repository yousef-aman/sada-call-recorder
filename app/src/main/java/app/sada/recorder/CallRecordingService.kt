package app.sada.recorder

import android.annotation.SuppressLint
import android.app.ForegroundServiceStartNotAllowedException
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import app.sada.SadaApp
import app.sada.data.RecordingStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class CallRecordingService : Service() {
    private sealed interface Command {
        class Event(val event: PhoneEvent?, val number: String?, val startId: Int, val endsAtArrival: Int) : Command
        data object Poll : Command
    }

    private val container by lazy { (applicationContext as SadaApp).container }

    // All state is read and modified on the main thread only, so onStartCommand and the consumer don't race
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val commands = Channel<Command>(Channel.UNLIMITED)
    private val numbers = NumberTracker()
    private var phase = CallPhase.IDLE
    private var recordingId: Long? = null
    private var startedAt = 0L
    private var startedElapsed = 0L
    private var poller: Job? = null
    private var lastStartId = 0
    private var handledStartId = 0

    // Counts call-end events as they arrive even if not yet handled, so a late engine wait knows its call ended
    private val callEnds = MutableStateFlow(0)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        scope.launch { consume() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        val notification =
            if (recordingId != null) container.notifications.recording(startedAt) else container.notifications.armed()
        // ServiceCompat drops this type on Android 13, so the system never sees a type it doesn't know
        @SuppressLint("InlinedApi")
        val type = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        } catch (e: ForegroundServiceStartNotAllowedException) {
            Log.w(TAG, "Foreground start not allowed", e)
        }
        val event = intent?.getStringExtra(EXTRA_EVENT)?.let { name -> PhoneEvent.entries.firstOrNull { it.name == name } }
        if (event != null && LateEngine.endsWait(event)) callEnds.value++
        commands.trySend(Command.Event(event, intent?.getStringExtra(EXTRA_NUMBER), startId, callEnds.value))
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        mutableActiveSince.value = null
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun consume() {
        for (command in commands) {
            if (command is Command.Event) handledStartId = command.startId
            try {
                when (command) {
                    is Command.Event -> onEvent(command)
                    Command.Poll -> onPoll()
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e(TAG, "Command failed", e)
            }
            // With no active recording and outside ringing no work is left, unless a newer event is waiting
            if (recordingId == null && phase != CallPhase.RINGING && handledStartId == lastStartId) finish()
        }
    }

    private suspend fun onEvent(command: Command.Event) {
        numbers.offer(command.number)
        val event = command.event ?: return
        val (next, action) = CallStateMachine.next(phase, event)
        phase = next
        when (action) {
            CallAction.NONE -> Unit
            CallAction.ARM -> container.recorder.connect()
            CallAction.START -> startRecording(command.endsAtArrival)
            CallAction.STOP -> stopRecording()
        }
    }

    private suspend fun onPoll() {
        if (recordingId == null || container.recorder.isRecording()) return
        // The guard in the shell process stopped recording and no IDLE event arrived
        phase = CallPhase.IDLE
        stopRecording()
    }

    private suspend fun startRecording(endsAtArrival: Int) {
        val failure = try {
            beginRecording(endsAtArrival)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e(TAG, "Recording start failed", e)
            FailureReason.ENGINE
        }
        if (failure != null) container.notifications.showFailure(failure)
    }

    private suspend fun beginRecording(endsAtArrival: Int): FailureReason? {
        val repository = container.repository
        val freeBytes = withContext(Dispatchers.IO) { repository.freeBytes() }
        if (freeBytes < RecordingStore.MIN_FREE_BYTES) return FailureReason.STORAGE_FULL
        val started = repository.begin(numbers.current) ?: return FailureReason.ENGINE
        var status = RecorderStatus.SERVER_FAILED
        try {
            status = startEngine(started.pfd, endsAtArrival)
        } finally {
            started.pfd.close()
            if (status != RecorderStatus.OK) repository.discard(started.id)
        }
        if (status != RecorderStatus.OK) return FailureReason.of(status)
        recordingId = started.id
        startedAt = System.currentTimeMillis()
        startedElapsed = SystemClock.elapsedRealtime()
        mutableActiveSince.value = startedElapsed
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, container.notifications.recording(startedAt))
        poller = scope.launch {
            while (true) {
                delay(POLL_INTERVAL_MS)
                commands.send(Command.Poll)
            }
        }
        return null
    }

    private suspend fun startEngine(pfd: ParcelFileDescriptor, endsAtArrival: Int): RecorderStatus {
        val recorder = container.recorder
        var status = recorder.start(pfd)
        if (OrphanSession.shouldReclaim(status, ownRecording = recordingId != null)) {
            // A session left by a previous process that died during a call
            recorder.stop()
            status = recorder.start(pfd)
        }
        // A scrcpy server failure may be transient, and the engine writes nothing to the file before start succeeds
        if (status == RecorderStatus.SERVER_FAILED) {
            status = LateEngine.afterServerFailure(recorder.connect()) ?: recorder.start(pfd)
        }
        if (status == RecorderStatus.ENGINE_NOT_RUNNING && awaitLateEngine(endsAtArrival)) {
            Log.i(TAG, "Engine came up during the call; starting late")
            status = recorder.start(pfd)
        }
        return status
    }

    private suspend fun awaitLateEngine(endsAtArrival: Int): Boolean {
        val starter = container.engineStarter
        val deadline = SystemClock.elapsedRealtime() + LateEngine.WAIT_MS
        var started = false
        while (true) {
            if (callEnds.value > endsAtArrival) return lateStartAbandoned()
            val before = starter.completedStarts.value
            when (LateEngine.beforeWait(startInFlight = starter.inFlight.value > 0, alreadyStarted = started)) {
                LateEngine.Step.AWAIT -> Unit
                LateEngine.Step.START -> {
                    if (!EngineStartService.start(this, EngineStartTrigger.CALL)) return false
                    started = true
                }
                LateEngine.Step.GIVE_UP -> return false
            }
            val remaining = deadline - SystemClock.elapsedRealtime()
            if (remaining <= 0) return false
            // Wakes on the first of two things: a start finishing, or the call ending
            withTimeoutOrNull(remaining) {
                merge(starter.completedStarts.filter { it > before }, callEnds.filter { it > endsAtArrival }).first()
            } ?: return false
            val newerEvent = callEnds.value > endsAtArrival
            when (LateEngine.afterWait(starter.lastResult.value, newerEvent, alreadyStarted = started)) {
                LateEngine.Next.RETRY -> return true
                LateEngine.Next.AGAIN -> Unit
                LateEngine.Next.GIVE_UP -> return if (newerEvent) lateStartAbandoned() else false
            }
        }
    }

    private fun lateStartAbandoned(): Boolean {
        Log.i(TAG, "The call ended before the engine came up; not starting late")
        return false
    }

    private suspend fun stopRecording() {
        poller?.cancel()
        poller = null
        try {
            recordingId?.let { id ->
                val callMs = SystemClock.elapsedRealtime() - startedElapsed
                val durationMs = container.recorder.stop()
                // finish may wait seconds for the call log, and the recording has already ended
                mutableActiveSince.value = null
                // finish silently deletes an empty recording, and the user saw the timer running
                FailureReason.ofStop(durationMs, callMs)?.let(container.notifications::showFailure)
                container.repository.finish(id, durationMs, numbers.current)
            }
        } finally {
            recordingId = null
            mutableActiveSince.value = null
            if (StopNotice.showsArmed(phase, StopNotice.newerEventPending(handledStartId, lastStartId))) {
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, container.notifications.armed())
            }
        }
    }

    private fun finish() {
        numbers.reset()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        // By id, so it doesn't stop if the system accepted a newer start whose onStartCommand hasn't arrived yet
        stopSelf(lastStartId)
    }

    companion object {
        @Volatile
        var running: Boolean = false
            private set

        private val mutableActiveSince = MutableStateFlow<Long?>(null)

        // SystemClock.elapsedRealtime() at the start of the recording in progress, or null when none
        val activeSince: StateFlow<Long?> = mutableActiveSince.asStateFlow()

        fun intent(context: Context, event: PhoneEvent, number: String?): Intent =
            Intent(context, CallRecordingService::class.java)
                .putExtra(EXTRA_EVENT, event.name)
                .putExtra(EXTRA_NUMBER, number)

        private const val TAG = "SadaCallService"
        private const val EXTRA_EVENT = "event"
        private const val EXTRA_NUMBER = "number"
        private const val NOTIFICATION_ID = 1
        private const val POLL_INTERVAL_MS = 15000L
    }
}
