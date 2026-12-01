package app.sada.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.sada.recorder.CallEvents
import app.sada.recorder.CallStateMachine

class DebugEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val event = CallStateMachine.eventOf(intent.getStringExtra(EXTRA_STATE)) ?: return
        CallEvents.dispatch(context, event, intent.getStringExtra(EXTRA_NUMBER))
    }

    private companion object {
        const val ACTION = "app.sada.DEBUG_PHONE_EVENT"
        const val EXTRA_STATE = "state"
        const val EXTRA_NUMBER = "number"
    }
}
