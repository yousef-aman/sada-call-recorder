package app.sada.shell

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.SystemClock
import android.util.Log
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

class AacEncoder(private val sink: SampleSink, bitRate: Int) : PcmSink {
    private val codec = MediaCodec.createEncoderByType(MIME)
    private val info = MediaCodec.BufferInfo()
    private var configured = false
    private var queued = false
    private var finished = false
    private var nextPtsUs = 0L
    private var lastOutPtsUs = -1L
    private var samples = 0
    private var warnedUnconfigured = false

    init {
        try {
            val format = MediaFormat.createAudioFormat(MIME, SAMPLE_RATE, CHANNELS)
            format.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            format.setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
        } catch (e: Exception) {
            codec.release()
            throw e
        }
    }

    @Synchronized
    override fun write(pcm: ShortArray, length: Int, ptsUs: Long) {
        // The pump may lag behind stop if its wait timed out, in which case the encoder is already released
        if (finished) return
        var offset = 0
        while (offset < length) {
            val index = dequeueInput()
            val buffer = codec.getInputBuffer(index) ?: throw IllegalStateException("No input buffer $index")
            buffer.clear()
            val count = min(length - offset, buffer.remaining() / 2 / CHANNELS * CHANNELS)
            check(count > 0) { "Input buffer too small: ${buffer.remaining()}" }
            buffer.order(ByteOrder.nativeOrder()).asShortBuffer().put(pcm, offset, count)
            val chunkPtsUs = ptsUs + offset / CHANNELS * 1_000_000L / SAMPLE_RATE
            codec.queueInputBuffer(index, 0, count * 2, chunkPtsUs, 0)
            queued = true
            offset += count
            nextPtsUs = ptsUs + offset / CHANNELS * 1_000_000L / SAMPLE_RATE
            drain(untilEnd = false)
        }
    }

    @Synchronized
    override fun finish(): Boolean {
        if (finished) return samples > 0
        finished = true
        try {
            if (queued) {
                codec.queueInputBuffer(dequeueInput(), 0, 0, nextPtsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                drain(untilEnd = true)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Encoder drain failed", e)
        }
        runCatching { codec.stop() }
        runCatching { codec.release() }
        return samples > 0
    }

    private fun dequeueInput(): Int {
        repeat(MAX_INPUT_WAITS) {
            val index = codec.dequeueInputBuffer(TIMEOUT_US)
            if (index >= 0) return index
            drain(untilEnd = false)
        }
        throw IllegalStateException("Encoder input stalled")
    }

    private fun drain(untilEnd: Boolean) {
        val deadline = SystemClock.elapsedRealtime() + DRAIN_TIMEOUT_MS
        while (true) {
            val index = codec.dequeueOutputBuffer(info, if (untilEnd) TIMEOUT_US else 0)
            when {
                index >= 0 -> {
                    val end = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    try {
                        output(index)
                    } finally {
                        codec.releaseOutputBuffer(index, false)
                    }
                    if (end) return
                }
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED ->
                    codec.outputFormat.getByteBuffer("csd-0")?.let { csd ->
                        configure(ByteArray(csd.remaining()).also { csd.get(it) })
                    }
                index == MediaCodec.INFO_TRY_AGAIN_LATER ->
                    if (!untilEnd || SystemClock.elapsedRealtime() > deadline) return
            }
        }
    }

    private fun output(index: Int) {
        if (info.size <= 0) return
        val buffer = codec.getOutputBuffer(index) ?: return
        buffer.position(info.offset).limit(info.offset + info.size)
        val payload = ByteArray(info.size).also { buffer.get(it) }
        if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
            configure(payload)
            return
        }
        if (!configured) {
            if (samples == 0 && !warnedUnconfigured) Log.w(TAG, "Encoder output before codec config, dropping")
            warnedUnconfigured = true
            return
        }
        // The muxer rejects a timestamp that doesn't advance
        val ptsUs = max(info.presentationTimeUs, lastOutPtsUs + 1)
        sink.write(payload, ptsUs)
        lastOutPtsUs = ptsUs
        samples++
    }

    private fun configure(csd0: ByteArray) {
        if (configured) return
        sink.configure(csd0)
        configured = true
    }

    private companion object {
        const val TAG = "SadaEngine"
        const val MIME = "audio/mp4a-latm"
        const val SAMPLE_RATE = 48000
        const val CHANNELS = 2
        const val TIMEOUT_US = 10_000L
        const val MAX_INPUT_WAITS = 100
        const val DRAIN_TIMEOUT_MS = 2000L
    }
}
