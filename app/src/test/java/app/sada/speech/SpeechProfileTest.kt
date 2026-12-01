package app.sada.speech

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

class SpeechProfileTest {
    private fun sample(): SpeechProfile {
        val left = FloatArray(200) { if (it in 20..59 || it in 120..149) -22f else SpeechDetector.SILENCE_DB }
        val right = FloatArray(200) { if (it in 70..109) -30f else -58f }
        return SpeechProfile.of(ChannelLevels(left, right))
    }

    private fun encode(profile: SpeechProfile): ByteArray =
        ByteArrayOutputStream().also { SpeechProfileCodec.write(profile, it) }.toByteArray()

    @Test
    fun profileHoldsSegmentsAndSpeechTimePerSide() {
        val profile = sample()
        assertEquals(listOf(Segment(1000, 3000), Segment(6000, 7500)), profile.you)
        assertEquals(listOf(Segment(3500, 5500)), profile.them)
        assertEquals(3500L, profile.youSpeechMs)
        assertEquals(2000L, profile.themSpeechMs)
        assertEquals(10_000L, profile.durationMs)
    }

    @Test
    fun levelsAreQuantizedForDrawing() {
        assertEquals(0, Levels.quantize(SpeechDetector.SILENCE_DB).toInt() and 0xFF)
        assertEquals(0, Levels.quantize(Levels.DRAW_FLOOR_DB).toInt() and 0xFF)
        assertEquals(255, Levels.quantize(0f).toInt() and 0xFF)
        assertEquals(255, Levels.quantize(3f).toInt() and 0xFF)
        assertEquals(0.5f, Levels.fraction(Levels.quantize(Levels.DRAW_FLOOR_DB / 2)), 0.01f)
    }

    @Test
    fun roundTripKeepsEverything() {
        val profile = sample()
        val decoded = SpeechProfileCodec.read(ByteArrayInputStream(encode(profile)))!!
        assertEquals(profile.binMs, decoded.binMs)
        assertEquals(profile.you, decoded.you)
        assertEquals(profile.them, decoded.them)
        assertArrayEquals(profile.youLevels, decoded.youLevels)
        assertArrayEquals(profile.themLevels, decoded.themLevels)
    }

    @Test
    fun fileIsCompact() {
        // A one-hour call: two bytes per 50 ms bin plus a small header
        val bins = 3600 * 1000 / SpeechDetector.BIN_MS
        val profile = SpeechProfile.of(ChannelLevels(FloatArray(bins) { -60f }, FloatArray(bins) { -60f }))
        val size = encode(profile).size
        assertEquals(true, size < bins * 2 + 64)
    }

    @Test
    fun wrongMagicIsRejected() {
        val bytes = encode(sample())
        bytes[0] = 'X'.code.toByte()
        assertNull(SpeechProfileCodec.read(ByteArrayInputStream(bytes)))
    }

    @Test
    fun otherVersionIsRejected() {
        val bytes = encode(sample())
        bytes[4] = (bytes[4] + 1).toByte()
        assertNull(SpeechProfileCodec.read(ByteArrayInputStream(bytes)))
    }

    @Test
    fun headerTellsWhetherAProfileIsCurrent() {
        val bytes = encode(sample())
        assertEquals(true, SpeechProfileCodec.isCurrent(ByteArrayInputStream(bytes)))
        bytes[4] = (bytes[4] - 1).toByte()
        assertEquals(false, SpeechProfileCodec.isCurrent(ByteArrayInputStream(bytes)))
        assertEquals(false, SpeechProfileCodec.isCurrent(ByteArrayInputStream(ByteArray(2))))
    }

    @Test
    fun truncatedFileIsRejected() {
        val bytes = encode(sample())
        assertNull(SpeechProfileCodec.read(ByteArrayInputStream(bytes.copyOf(bytes.size - 10))))
    }

    @Test
    fun segmentOutsideTheRecordingIsRejected() {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).apply {
            writeInt(SpeechProfileCodec.MAGIC)
            writeByte(SpeechProfileCodec.VERSION)
            writeShort(SpeechDetector.BIN_MS)
            writeInt(4)
            writeInt(1)
            writeInt(0)
            writeInt(5000)
            writeInt(0)
            write(ByteArray(8))
            flush()
        }
        assertNull(SpeechProfileCodec.read(ByteArrayInputStream(out.toByteArray())))
    }
}
