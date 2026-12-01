package app.sada.recorder

import android.app.ForegroundServiceStartNotAllowedException
import android.app.ServiceStartNotAllowedException
import android.content.Context
import android.util.Log
import androidx.core.content.ContextCompat
import app.sada.AppContainer
import app.sada.SadaApp
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.launch

object CallEvents {
    private const val TAG = "SadaCallEvents"
    private val logReconcileFailure = CoroutineExceptionHandler { _, e -> Log.e(TAG, "Reconcile failed", e) }

    fun dispatch(context: Context, event: PhoneEvent, number: String?) {
        val container = (context.applicationContext as SadaApp).container
        val intent = CallRecordingService.intent(context, event, number)
        if (event != PhoneEvent.IDLE) {
            if (!container.prefs.autoRecord) return
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: ForegroundServiceStartNotAllowedException) {
                Log.w(TAG, "Background start blocked", e)
                FailureReason.ofBlockedStart(event)?.let(container.notifications::showFailure)
            }
        } else if (CallRecordingService.running) {
            try {
                context.startService(intent)
            } catch (e: ServiceStartNotAllowedException) {
                // The service ended after the check and the app moved to the background
                Log.w(TAG, "Idle delivery blocked", e)
                reconcile(container)
            }
        } else {
            reconcile(container)
        }
        if (event == PhoneEvent.IDLE && container.prefs.engineStartPending) {
            container.prefs.engineStartPending = false
            EngineStartService.start(context, EngineStartTrigger.AFTER_CALL)
        }
    }

    private fun reconcile(container: AppContainer) {
        container.appScope.launch(logReconcileFailure) { container.repository.reconcile() }
    }
}
