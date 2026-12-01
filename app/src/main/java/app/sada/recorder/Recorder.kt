package app.sada.recorder

import android.os.ParcelFileDescriptor
import app.sada.shell.StartCodes

enum class RecorderStatus {
    OK, ALREADY_RECORDING, SERVER_FAILED, NO_AUDIO, ENGINE_NOT_RUNNING;

    companion object {
        fun fromStartCode(code: Int): RecorderStatus = when (code) {
            StartCodes.OK -> OK
            StartCodes.ALREADY_RECORDING -> ALREADY_RECORDING
            StartCodes.SERVER_FAILED -> SERVER_FAILED
            StartCodes.NO_AUDIO -> NO_AUDIO
            else -> SERVER_FAILED
        }
    }
}

interface Recorder {
    suspend fun connect(): RecorderStatus
    suspend fun start(output: ParcelFileDescriptor): RecorderStatus
    suspend fun stop(): Long
    suspend fun isRecording(): Boolean
}

object RecorderConfig {
    const val AUDIO_SOURCE = "voice-call"
    const val BIT_RATE = 64000
}
