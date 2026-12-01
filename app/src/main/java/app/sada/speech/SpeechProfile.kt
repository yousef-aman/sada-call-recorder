package app.sada.speech

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.roundToInt

class SpeechProfile(
    val binMs: Int,
    val youLevels: ByteArray,
    val themLevels: ByteArray,
    val you: List<Segment>,
    val them: List<Segment>,
) {
    init {
        require(youLevels.size == themLevels.size) { "level lengths differ" }
    }

    val durationMs: Long get() = youLevels.size.toLong() * binMs
    val youSpeechMs: Long get() = SpeechDetector.speechMs(you)
    val themSpeechMs: Long get() = SpeechDetector.speechMs(them)

    companion object {
        fun of(levels: ChannelLevels, binMs: Int = SpeechDetector.BIN_MS) = SpeechProfile(
            binMs = binMs,
            youLevels = Levels.quantize(levels.left),
            themLevels = Levels.quantize(levels.right),
            you = SpeechDetector.detect(levels.left, binMs),
            them = SpeechDetector.detect(levels.right, binMs),
        )
    }
}

// One unsigned byte per bin, enough for drawing
object Levels {
    const val DRAW_FLOOR_DB = -60f

    fun quantize(db: Float): Byte =
        ((db - DRAW_FLOOR_DB) / -DRAW_FLOOR_DB * 255).roundToInt().coerceIn(0, 255).toByte()

    fun quantize(levels: FloatArray): ByteArray = ByteArray(levels.size) { quantize(levels[it]) }

    fun fraction(level: Byte): Float = (level.toInt() and 0xFF) / 255f
}

object SpeechProfileCodec {
    const val MAGIC = 0x53504631
    // 2: samples placed by timestamp, so files with gaps keep their real timeline
    const val VERSION = 2
    private const val MAX_BINS = 24 * 3600 * 1000 / SpeechDetector.BIN_MS

    fun write(profile: SpeechProfile, output: OutputStream) {
        val out = DataOutputStream(output)
        out.writeInt(MAGIC)
        out.writeByte(VERSION)
        out.writeShort(profile.binMs)
        out.writeInt(profile.youLevels.size)
        writeSegments(out, profile.you)
        writeSegments(out, profile.them)
        out.write(profile.youLevels)
        out.write(profile.themLevels)
        out.flush()
    }

    fun isCurrent(input: InputStream): Boolean = try {
        val data = DataInputStream(input)
        data.readInt() == MAGIC && data.readUnsignedByte() == VERSION
    } catch (e: IOException) {
        false
    }

    fun read(input: InputStream): SpeechProfile? = try {
        val data = DataInputStream(input)
        if (data.readInt() != MAGIC || data.readUnsignedByte() != VERSION) {
            null
        } else {
            val binMs = data.readUnsignedShort()
            val bins = data.readInt()
            if (binMs == 0 || bins !in 0..MAX_BINS) {
                null
            } else {
                val endMs = bins.toLong() * binMs
                val you = readSegments(data, endMs)
                val them = readSegments(data, endMs)
                if (you == null || them == null) {
                    null
                } else {
                    val youLevels = ByteArray(bins).also(data::readFully)
                    val themLevels = ByteArray(bins).also(data::readFully)
                    SpeechProfile(binMs, youLevels, themLevels, you, them)
                }
            }
        }
    } catch (e: IOException) {
        null
    }

    private fun writeSegments(out: DataOutputStream, segments: List<Segment>) {
        out.writeInt(segments.size)
        for (segment in segments) {
            out.writeInt(segment.startMs.toInt())
            out.writeInt(segment.endMs.toInt())
        }
    }

    private fun readSegments(data: DataInputStream, endMs: Long): List<Segment>? {
        val count = data.readInt()
        if (count < 0 || count > endMs) return null
        val segments = ArrayList<Segment>(count)
        repeat(count) {
            val start = data.readInt().toLong()
            val end = data.readInt().toLong()
            if (start < 0 || end <= start || end > endMs) return null
            segments += Segment(start, end)
        }
        return segments
    }
}
