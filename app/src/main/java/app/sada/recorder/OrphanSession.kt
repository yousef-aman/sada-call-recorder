package app.sada.recorder

object OrphanSession {
    fun shouldReclaim(status: RecorderStatus, ownRecording: Boolean): Boolean =
        status == RecorderStatus.ALREADY_RECORDING && !ownRecording
}
