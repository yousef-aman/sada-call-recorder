package app.sada.shell

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmPumpTest {
    private val rawHeader = byteArrayOf(0x00, 0x72, 0x61, 0x77)

    @Test
    fun timestampsStartAtZeroAndLengthsCountSamples() {
        val sink = RecordingSink()
        val input = stream(
            rawHeader,
            pcm(110032755243L, ByteArray(4096)),
            pcm(110032776576L, ByteArray(4096)),
            pcm(110032797909L, ByteArray(2048)),
        )

        assertEquals(ScrcpyStream.Header.Raw, ScrcpyStream.readHeader(input))
        val result = PcmPump.pump(input, ChannelLeveler(), sink)

        assertEquals(listOf(0L, 21333L, 42666L), sink.timestamps)
        assertEquals(listOf(2048, 2048, 1024), sink.lengths)
        assertEquals(PumpResult(3, 42666), result)
    }

    @Test
    fun samplesAreReadAsLittleEndian() {
        val sink = RecordingSink()
        val payload = byteArrayOf(0x01, 0x00, 0xff.toByte(), 0xff.toByte(), 0x34, 0x12, 0xcc.toByte(), 0xed.toByte())

        PcmPump.pump(stream(pcm(110032755243L, payload)), ChannelLeveler(), sink)

        assertArrayEquals(shortArrayOf(1, -1, 0x1234, -0x1234), sink.samples.single())
    }

    @Test
    fun samplesPassThroughTheLeveler() {
        val sink = RecordingSink()
        val loud = ByteArray(4096) { if (it % 2 == 0) 0xff.toByte() else 0x7f }

        PcmPump.pump(stream(pcm(110032755243L, loud)), ChannelLeveler(), sink)

        assertTrue(sink.samples.single().all { it < Short.MAX_VALUE })
    }

    @Test
    fun packetThatIsNotWholeStereoFramesIsDropped() {
        val sink = RecordingSink()

        val result = PcmPump.pump(
            stream(
                pcm(110032755243L, ByteArray(4)),
                pcm(110032776576L, ByteArray(6)),
                pcm(110032797909L, ByteArray(4)),
            ),
            ChannelLeveler(),
            sink,
        )

        assertEquals(listOf(0L, 42666L), sink.timestamps)
        assertEquals(listOf(2, 2), sink.lengths)
        assertEquals(PumpResult(2, 42666), result)
    }

    @Test
    fun backwardTimestampIsBumpedPastPrevious() {
        val sink = RecordingSink()

        val result = PcmPump.pump(
            stream(
                pcm(110032755243L, ByteArray(4)),
                pcm(110032797909L, ByteArray(4)),
                pcm(110032776576L, ByteArray(4)),
                pcm(110032776576L, ByteArray(4)),
            ),
            ChannelLeveler(),
            sink,
        )

        assertEquals(listOf(0L, 42666L, 42667L, 42668L), sink.timestamps)
        assertEquals(PumpResult(4, 42668), result)
    }

    @Test
    fun streamCutMidPacketKeepsWhatWasWritten() {
        val sink = RecordingSink()
        val third = pcm(110032797909L, ByteArray(4096))

        val result = PcmPump.pump(
            stream(
                pcm(110032755243L, ByteArray(4096)),
                pcm(110032776576L, ByteArray(4096)),
                third.copyOf(third.size - 100),
            ),
            ChannelLeveler(),
            sink,
        )

        assertEquals(listOf(0L, 21333L), sink.timestamps)
        assertEquals(PumpResult(2, 21333), result)
    }

    @Test
    fun readFailureEndsThePump() {
        val sink = RecordingSink()
        val failing = object : InputStream() {
            override fun read(): Int = throw IOException("socket closed")
        }

        val result = PcmPump.pump(
            SequenceInputStream(stream(pcm(110032755243L, ByteArray(4)), pcm(110032776576L, ByteArray(4))), failing),
            ChannelLeveler(),
            sink,
        )

        assertEquals(PumpResult(2, 21333), result)
    }

    @Test
    fun sinkFailureEndsThePumpWithWhatWasWritten() {
        val sink = object : PcmSink {
            var writes = 0
            override fun write(pcm: ShortArray, length: Int, ptsUs: Long) {
                if (++writes == 3) throw IllegalStateException("codec error")
            }
            override fun finish(): Boolean = true
        }

        val result = PcmPump.pump(
            stream(
                pcm(110032755243L, ByteArray(4)),
                pcm(110032776576L, ByteArray(4)),
                pcm(110032797909L, ByteArray(4)),
                pcm(110032819242L, ByteArray(4)),
            ),
            ChannelLeveler(),
            sink,
        )

        assertEquals(PumpResult(2, 21333), result)
    }

    @Test
    fun emptyStreamGivesEmptyResult() {
        val sink = RecordingSink()

        val result = PcmPump.pump(stream(), ChannelLeveler(), sink)

        assertEquals(0, sink.lengths.size)
        assertEquals(PumpResult(0, 0), result)
    }

    private fun stream(vararg parts: ByteArray): InputStream {
        val out = ByteArrayOutputStream()
        parts.forEach { out.write(it) }
        return ByteArrayInputStream(out.toByteArray())
    }

    private fun pcm(ptsUs: Long, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).apply {
            writeLong(ptsUs)
            writeInt(payload.size)
            write(payload)
        }
        return out.toByteArray()
    }

    private class RecordingSink : PcmSink {
        val samples = mutableListOf<ShortArray>()
        val lengths = mutableListOf<Int>()
        val timestamps = mutableListOf<Long>()

        override fun write(pcm: ShortArray, length: Int, ptsUs: Long) {
            samples += pcm.copyOf(length)
            lengths += length
            timestamps += ptsUs
        }

        override fun finish(): Boolean = samples.isNotEmpty()
    }
}
