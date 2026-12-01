package app.sada.speech

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class LevelBinnerTest {
    private val rate = 48000
    private val binFrames = rate * SpeechDetector.BIN_MS / 1000

    private fun stereoSine(frames: Int, leftRmsDb: Double?, rightRmsDb: Double?): ShortArray {
        val pcm = ShortArray(frames * 2)
        fun amplitude(db: Double?) = db?.let { 32768 * sqrt(2.0) * 10.0.pow(it / 20) } ?: 0.0
        val left = amplitude(leftRmsDb)
        val right = amplitude(rightRmsDb)
        for (i in 0 until frames) {
            val phase = sin(2 * PI * 440 * i / rate)
            pcm[2 * i] = (left * phase).toInt().toShort()
            pcm[2 * i + 1] = (right * phase).toInt().toShort()
        }
        return pcm
    }

    @Test
    fun eachChannelGetsItsOwnRmsLevelPerBin() {
        val binner = LevelBinner(rate, channels = 2)
        val pcm = stereoSine(binFrames * 4, leftRmsDb = -20.0, rightRmsDb = -40.0)
        binner.add(pcm, pcm.size)
        val levels = binner.finish()
        assertEquals(4, levels.left.size)
        assertEquals(4, levels.right.size)
        levels.left.forEach { assertEquals(-20.0, it.toDouble(), 0.1) }
        levels.right.forEach { assertEquals(-40.0, it.toDouble(), 0.1) }
    }

    @Test
    fun digitalSilenceIsTheSilenceFloor() {
        val binner = LevelBinner(rate, channels = 2)
        val pcm = stereoSine(binFrames * 2, leftRmsDb = -30.0, rightRmsDb = null)
        binner.add(pcm, pcm.size)
        val levels = binner.finish()
        assertArrayEquals(floatArrayOf(SpeechDetector.SILENCE_DB, SpeechDetector.SILENCE_DB), levels.right, 0f)
    }

    @Test
    fun unevenChunksGiveTheSameBinsAsOneChunk() {
        val pcm = stereoSine(binFrames * 3 + 100, leftRmsDb = -25.0, rightRmsDb = -35.0)
        val whole = LevelBinner(rate, channels = 2).apply { add(pcm, pcm.size) }.finish()
        val chunked = LevelBinner(rate, channels = 2)
        var offset = 0
        // Odd sizes split frames between chunks
        for (size in listOf(7, 1001, 4093, 3)) {
            val piece = pcm.copyOfRange(offset, minOf(offset + size, pcm.size))
            chunked.add(piece, piece.size)
            offset += piece.size
        }
        val rest = pcm.copyOfRange(offset, pcm.size)
        chunked.add(rest, rest.size)
        val levels = chunked.finish()
        assertArrayEquals(whole.left, levels.left, 0.001f)
        assertArrayEquals(whole.right, levels.right, 0.001f)
    }

    @Test
    fun partialLastBinCountsOnlyItsOwnFrames() {
        val binner = LevelBinner(rate, channels = 2)
        val pcm = stereoSine(binFrames + binFrames / 2, leftRmsDb = -20.0, rightRmsDb = -20.0)
        binner.add(pcm, pcm.size)
        val levels = binner.finish()
        assertEquals(2, levels.left.size)
        assertEquals(-20.0, levels.left[1].toDouble(), 0.2)
    }

    @Test
    fun extraChannelsAreIgnored() {
        val frames = binFrames
        val pcm = ShortArray(frames * 3) { i -> if (i % 3 == 2) Short.MAX_VALUE else 0 }
        val levels = LevelBinner(rate, channels = 3).apply { add(pcm, pcm.size) }.finish()
        assertArrayEquals(floatArrayOf(SpeechDetector.SILENCE_DB), levels.left, 0f)
        assertArrayEquals(floatArrayOf(SpeechDetector.SILENCE_DB), levels.right, 0f)
    }

    @Test
    fun floatSamplesMatchShortSamples() {
        val pcm = stereoSine(binFrames * 2, leftRmsDb = -18.0, rightRmsDb = -33.0)
        val floats = FloatArray(pcm.size) { pcm[it] / 32768f }
        val fromShorts = LevelBinner(rate, channels = 2).apply { add(pcm, pcm.size) }.finish()
        val fromFloats = LevelBinner(rate, channels = 2).apply { addFloat(floats, floats.size) }.finish()
        assertArrayEquals(fromShorts.left, fromFloats.left, 0.001f)
        assertArrayEquals(fromShorts.right, fromFloats.right, 0.001f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun monoIsRejected() {
        LevelBinner(rate, channels = 1)
    }

    @Test
    fun timestampGapsBecomeSilentBins() {
        // Packets spaced out in time, as the engine writes when audio arrives slower than real time
        val binner = LevelBinner(rate, channels = 2)
        val tone = stereoSine(binFrames, leftRmsDb = -20.0, rightRmsDb = -30.0)
        binner.add(tone, tone.size, startFrame = 0)
        binner.add(tone, tone.size, startFrame = 3L * binFrames)
        val levels = binner.finish()
        assertEquals(4, levels.left.size)
        assertEquals(-20.0, levels.left[0].toDouble(), 0.1)
        assertEquals(SpeechDetector.SILENCE_DB, levels.left[1], 0f)
        assertEquals(SpeechDetector.SILENCE_DB, levels.left[2], 0f)
        assertEquals(-20.0, levels.left[3].toDouble(), 0.1)
        assertEquals(-30.0, levels.right[3].toDouble(), 0.1)
    }

    @Test
    fun aPacketShorterThanABinGivesThatBinItsOwnLevel() {
        val binner = LevelBinner(rate, channels = 2)
        val packet = stereoSine(1024, leftRmsDb = -24.0, rightRmsDb = null)
        binner.add(packet, packet.size, startFrame = 2L * binFrames + 100)
        val levels = binner.finish()
        assertEquals(3, levels.left.size)
        assertEquals(-24.0, levels.left[2].toDouble(), 0.3)
    }

    @Test
    fun timestampedChunksMatchContiguousOnes() {
        val pcm = stereoSine(binFrames * 3, leftRmsDb = -22.0, rightRmsDb = -28.0)
        val contiguous = LevelBinner(rate, channels = 2).apply { add(pcm, pcm.size) }.finish()
        val timed = LevelBinner(rate, channels = 2)
        val half = pcm.size / 2
        timed.add(pcm.copyOfRange(0, half), half, startFrame = 0)
        timed.add(pcm.copyOfRange(half, pcm.size), pcm.size - half, startFrame = half / 2L)
        val levels = timed.finish()
        assertArrayEquals(contiguous.left, levels.left, 0.001f)
        assertArrayEquals(contiguous.right, levels.right, 0.001f)
    }

    @Test
    fun absurdTimestampIsIgnored() {
        val binner = LevelBinner(rate, channels = 2)
        val tone = stereoSine(binFrames, leftRmsDb = -20.0, rightRmsDb = -20.0)
        binner.add(tone, tone.size, startFrame = 0)
        binner.add(tone, tone.size, startFrame = Long.MAX_VALUE / 2)
        binner.add(tone, tone.size, startFrame = -5L * binFrames)
        assertEquals(1, binner.finish().left.size)
    }
}
