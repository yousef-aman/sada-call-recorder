package app.sada.shell

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import java.io.FileDescriptor
import java.nio.ByteBuffer

interface SampleSink {
    fun configure(csd0: ByteArray)
    fun write(payload: ByteArray, ptsUs: Long)
}

class Mp4Sink(fd: FileDescriptor) : SampleSink {
    private val muxer = MediaMuxer(fd, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private val info = MediaCodec.BufferInfo()
    private var track = -1
    private var samples = 0

    @Synchronized
    override fun configure(csd0: ByteArray) {
        val format = MediaFormat.createAudioFormat("audio/mp4a-latm", 48000, 2)
        format.setByteBuffer("csd-0", ByteBuffer.wrap(csd0))
        track = muxer.addTrack(format)
        muxer.start()
    }

    @Synchronized
    override fun write(payload: ByteArray, ptsUs: Long) {
        info.set(0, payload.size, ptsUs, MediaCodec.BUFFER_FLAG_KEY_FRAME)
        muxer.writeSampleData(track, ByteBuffer.wrap(payload), info)
        samples++
    }

    @Synchronized
    fun finish(): Boolean {
        // release() calls stop() internally, so if that throws the muxer isn't released
        val stopped = track >= 0 && runCatching { muxer.stop() }
            .onFailure { if (samples > 0) Log.e(TAG, "Muxer stop failed", it) }
            .isSuccess
        runCatching { muxer.release() }
        return stopped && samples > 0
    }

    private companion object {
        const val TAG = "SadaEngine"
    }
}
