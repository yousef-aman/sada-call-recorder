package app.sada.data

enum class StaleAction { FINISH, DROP_ROW, DISCARD, RETRY }

// What reconcile does with a RECORDING row left by an interrupted call. A failure to publish or open the file
// (null size) says nothing about whether it exists, so both the row and the file wait for the next pass
object StaleRecording {
    fun action(listed: Boolean, publishedSize: Long?): StaleAction = when {
        // MediaStore's own answer that the file isn't there; the row goes and no file is touched
        !listed -> StaleAction.DROP_ROW
        publishedSize == null -> StaleAction.RETRY
        publishedSize > 0 -> StaleAction.FINISH
        // Opened and holds no bytes, so there is no audio to lose
        else -> StaleAction.DISCARD
    }
}
