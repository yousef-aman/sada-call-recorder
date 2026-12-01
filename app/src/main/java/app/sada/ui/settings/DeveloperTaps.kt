package app.sada.ui.settings

data class TapState(val count: Int = 0, val lastAt: Long = 0)

sealed interface TapEvent {
    data object None : TapEvent
    data class StepsAway(val steps: Int) : TapEvent
    data object AlreadyDeveloper : TapEvent
}

data class TapResult(val state: TapState, val event: TapEvent)

object DeveloperTaps {
    const val TARGET = 7
    const val RESET_AFTER_MS = 3_000L
    private const val FIRST_HINT_TAP = 4

    fun tap(state: TapState, now: Long): TapResult {
        val previous = if (state.count > 0 && now - state.lastAt >= RESET_AFTER_MS) 0 else state.count
        val count = previous + 1
        return when {
            count >= TARGET -> TapResult(TapState(), TapEvent.AlreadyDeveloper)
            count >= FIRST_HINT_TAP -> TapResult(TapState(count, now), TapEvent.StepsAway(TARGET - count))
            else -> TapResult(TapState(count, now), TapEvent.None)
        }
    }
}
