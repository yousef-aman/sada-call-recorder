package app.sada.debug.demo

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.FileDescriptor

// Stereo AAC-LC in an m4a container, rendered chunk by chunk so an hour-long call never sits in memory
object DemoEncoder {
    private const val CHUNK_FRAMES = 4096
    private const val TIMEOUT_US = 10_000L

    fun encode(fd: FileDescriptor, durationMs: Long, bursts: List<Burst>, bitRate: Int) {
        val rate = DemoSynth.RATE
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, CHUNK_FRAMES * 4)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val muxer = MediaMuxer(fd, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1
        var muxerStarted = false
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val synth = DemoSynth(bursts)
            val totalFrames = durationMs * rate / 1000
            val pcm = ShortArray(CHUNK_FRAMES * 2)
            val info = MediaCodec.BufferInfo()
            var frame = 0L
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                if (!inputDone) {
                    val index = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (index >= 0) {
                        val buffer = codec.getInputBuffer(index)!!
                        val frames = minOf(CHUNK_FRAMES.toLong(), totalFrames - frame).toInt()
                        if (frames <= 0) {
                            codec.queueInputBuffer(index, 0, 0, frame * 1_000_000 / rate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            synth.render(frame, frames, pcm)
                            buffer.clear()
                            buffer.order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm, 0, frames * 2)
                            codec.queueInputBuffer(index, 0, frames * 4, frame * 1_000_000 / rate, 0)
                            frame += frames
                        }
                    }
                }
                // Waiting here while input remains would stall every chunk by the timeout
                val out = codec.dequeueOutputBuffer(info, if (inputDone) TIMEOUT_US else 0L)
                when {
                    out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    out >= 0 -> {
                        val data = codec.getOutputBuffer(out)!!
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0 && muxerStarted) {
                            data.position(info.offset).limit(info.offset + info.size)
                            muxer.writeSampleData(track, data, info)
                        }
                        codec.releaseOutputBuffer(out, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
            if (muxerStarted) runCatching { muxer.stop() }
            muxer.release()
        }
    }
}
