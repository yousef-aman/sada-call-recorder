package app.sada.speech

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SpeechDecoder(context: Context) {
    private val appContext = context.applicationContext

    // Null when the file can't be read as audio with two channels; pause runs between chunks
    suspend fun decode(uri: Uri, pause: suspend () -> Unit): ChannelLevels? = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(appContext, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return@withContext null
            val format = extractor.getTrackFormat(track)
            if (format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) < 2) return@withContext null
            extractor.selectTrack(track)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            pump(extractor, decoder, pause)
        } catch (e: IOException) {
            Log.w(TAG, "Decode failed", e)
            null
        } catch (e: IllegalStateException) {
            // MediaCodec.CodecException is an IllegalStateException
            Log.w(TAG, "Decode failed", e)
            null
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Decode failed", e)
            null
        } catch (e: SecurityException) {
            Log.w(TAG, "Decode denied", e)
            null
        } finally {
            codec?.let {
                runCatching { it.stop() }
                it.release()
            }
            extractor.release()
        }
    }

    private suspend fun pump(extractor: MediaExtractor, codec: MediaCodec, pause: suspend () -> Unit): ChannelLevels? {
        val info = MediaCodec.BufferInfo()
        var binner: LevelBinner? = null
        var sampleRate = 0
        var floatOutput = false
        var shorts = ShortArray(0)
        var floats = FloatArray(0)
        var inputDone = false
        var idle = 0
        var buffers = 0
        while (true) {
            if (!inputDone) inputDone = feed(extractor, codec)
            val index = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            if (index < 0) {
                if (index == MediaCodec.INFO_TRY_AGAIN_LATER && ++idle > MAX_IDLE_POLLS) return null
                continue
            }
            idle = 0
            val levels = binner ?: codec.outputFormat.let { output ->
                floatOutput = output.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                    output.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                val channels = output.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                if (channels < 2) return null
                sampleRate = output.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                LevelBinner(sampleRate, channels).also { binner = it }
            }
            val buffer = codec.getOutputBuffer(index)
            if (buffer != null && info.size > 0) {
                buffer.position(info.offset).limit(info.offset + info.size)
                val data = buffer.slice().order(ByteOrder.nativeOrder())
                // Placed by timestamp: a recording can have gaps between packets, and the player keeps them
                val startFrame = (info.presentationTimeUs * sampleRate + US_PER_SECOND / 2) / US_PER_SECOND
                if (floatOutput) {
                    floats = read(data, floats).also { levels.addFloat(it, data.remaining() / Float.SIZE_BYTES, startFrame) }
                } else {
                    shorts = read(data, shorts).also { levels.add(it, data.remaining() / Short.SIZE_BYTES, startFrame) }
                }
            }
            codec.releaseOutputBuffer(index, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return levels.finish()
            if (++buffers % PAUSE_EVERY_BUFFERS == 0) pause()
        }
    }

    private fun feed(extractor: MediaExtractor, codec: MediaCodec): Boolean {
        val index = codec.dequeueInputBuffer(TIMEOUT_US)
        if (index < 0) return false
        val buffer = codec.getInputBuffer(index) ?: return false
        val size = extractor.readSampleData(buffer, 0)
        if (size < 0) {
            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            return true
        }
        codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
        extractor.advance()
        return false
    }

    private fun read(data: ByteBuffer, into: ShortArray): ShortArray {
        val count = data.remaining() / Short.SIZE_BYTES
        val target = if (into.size >= count) into else ShortArray(count)
        data.asShortBuffer().get(target, 0, count)
        return target
    }

    private fun read(data: ByteBuffer, into: FloatArray): FloatArray {
        val count = data.remaining() / Float.SIZE_BYTES
        val target = if (into.size >= count) into else FloatArray(count)
        data.asFloatBuffer().get(target, 0, count)
        return target
    }

    private companion object {
        const val TAG = "SadaSpeechDecoder"
        const val TIMEOUT_US = 10_000L
        const val US_PER_SECOND = 1_000_000L
        // 10 s or more with no output means the decoder is stuck
        const val MAX_IDLE_POLLS = 1000
        // An AAC buffer is about 21 ms, so this checks for a call roughly every 5 s of audio
        const val PAUSE_EVERY_BUFFERS = 240
    }
}
