package app.sada.shell

import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelLevelerTest {
    @Test
    fun eachChannelIsBroughtToTheTargetOnItsOwn() {
        val leveler = ChannelLeveler()
        val pcm = stereo(5 * RATE, sine(-45.0), sine(-20.0))

        processInChunks(leveler, pcm)

        val left = rmsDbfs(pcm, channel = 0, fromFrame = 4 * RATE, toFrame = 5 * RATE)
        val right = rmsDbfs(pcm, channel = 1, fromFrame = 4 * RATE, toFrame = 5 * RATE)
        val target = ChannelLeveler.TARGET_DBFS
        assertTrue("left RMS $left", left in target - 3..target + 3)
        assertTrue("right RMS $right", right in target - 3..target + 3)
    }

    @Test
    fun loudChannelIsTurnedDownButNotBelowMinGain() {
        val leveler = ChannelLeveler()
        val pcm = stereo(3 * RATE, sine(-6.0), sine(-14.0))

        processInChunks(leveler, pcm)

        // -6 dBFS needs -18 dB to reach the target, so it stops at the minimum gain: -6 + (-12) = -18
        assertEquals(-6.0 + ChannelLeveler.MIN_GAIN_DB, rmsDbfs(pcm, channel = 0, fromFrame = 2 * RATE, toFrame = 3 * RATE), 0.1)
        assertEquals(-24.0, rmsDbfs(pcm, channel = 1, fromFrame = 2 * RATE, toFrame = 3 * RATE), 0.1)
    }

    @Test
    fun sparseQuietSpeechAndDenseLoudSpeechEndUpClose() {
        // Real call shape: the user's voice is quiet with digital silence between two isolated loud blocks
        val blocks = 40 * 100
        val random = Random(11)
        val leftSpeech = BooleanArray(blocks) { it % 100 in 20 until 30 }
        val rightSpeech = BooleanArray(blocks) { it % 100 in 50 until 80 }
        val leftSpikes = setOf(545, 1791)
        val pcm = ShortArray(blocks * BLOCK * 2)
        for (block in 0 until blocks) {
            val left = when {
                block in leftSpikes -> -15.0
                leftSpeech[block] -> -38.0 + random.nextDouble() * 8 - 4
                else -> null
            }
            val right = if (rightSpeech[block]) -16.0 + random.nextDouble() * 8 - 4 else null
            for (frame in block * BLOCK until (block + 1) * BLOCK) {
                pcm[frame * 2] = noiseSample(random, left)
                pcm[frame * 2 + 1] = noiseSample(random, right)
            }
        }

        processInChunks(ChannelLeveler(), pcm)

        val left = blocksRmsDbfs(pcm, channel = 0, leftSpeech)
        val right = blocksRmsDbfs(pcm, channel = 1, rightSpeech)
        assertTrue("left $left vs right $right", abs(left - right) <= 6.0)
        for (channel in 0..1) {
            val peak = peakDbfs(pcm, channel, fromFrame = 0, toFrame = blocks * BLOCK)
            assertTrue("peak $peak", peak <= ChannelLeveler.LIMIT_DBFS)
        }
    }

    @Test
    fun noiseAfterSpeechIsNotRaisedAboveTheLastSpeechGain() {
        val leveler = ChannelLeveler()
        val speech = stereo(2 * RATE, sine(-40.0), sine(-40.0))
        val random = Random(7)
        val sigma = FULL_SCALE * 10.0.pow(-60.0 / 20)
        val noise = stereo(5 * RATE, { random.nextGaussian() * sigma }, { random.nextGaussian() * sigma })

        processInChunks(leveler, speech)
        processInChunks(leveler, noise)

        for (channel in 0..1) {
            val speechGain = rmsDbfs(speech, channel, fromFrame = 2 * RATE - RATE / 10, toFrame = 2 * RATE) + 40.0
            assertTrue("speech should raise the gain: $speechGain", speechGain > 0.0)
            for (second in 0 until 5) {
                val rms = rmsDbfs(noise, channel, fromFrame = second * RATE, toFrame = (second + 1) * RATE)
                assertTrue("noise rose above the last speech gain: $rms", rms <= -60.0 + speechGain + 0.5)
            }
        }
    }

    @Test
    fun loudWaveIsLimitedWithoutWrapping() {
        val leveler = ChannelLeveler()
        val input = stereo(RATE, sine(-3.0), sine(-3.0))
        val pcm = input.copyOf()

        processInChunks(leveler, pcm)

        assertSameSigns(input, pcm)
        for (channel in 0..1) {
            val peak = peakDbfs(pcm, channel, fromFrame = RATE / 20, toFrame = RATE)
            assertTrue("peak $peak", peak <= -1.0)
        }
    }

    @Test
    fun loudWaveAfterQuietSpeechIsLimitedWithoutWrapping() {
        val leveler = ChannelLeveler()
        val quiet = stereo(3 * RATE, sine(-45.0), sine(-45.0))
        val loud = stereo(RATE, sine(-3.0), sine(-3.0))
        val input = loud.copyOf()

        processInChunks(leveler, quiet)
        val quietOut = rmsDbfs(quiet, channel = 0, fromFrame = 3 * RATE - RATE / 2, toFrame = 3 * RATE)
        assertTrue("quiet speech should raise the gain: $quietOut", quietOut > -45.0 + 12.0)
        processInChunks(leveler, loud)

        assertSameSigns(input, loud)
        for (channel in 0..1) {
            val peak = peakDbfs(loud, channel, fromFrame = RATE / 20, toFrame = RATE)
            assertTrue("peak $peak", peak <= -1.0)
        }
    }

    @Test
    fun silenceStaysSilent() {
        val leveler = ChannelLeveler()
        val pcm = ShortArray(2 * RATE * 2)

        processInChunks(leveler, pcm)

        assertTrue(pcm.all { it == 0.toShort() })
    }

    @Test
    fun chunkSizeDoesNotChangeTheOutput() {
        val input = stereo(3 * RATE, sine(-45.0), sine(-30.0))
        val whole = input.copyOf()
        val pieces = input.copyOf()

        ChannelLeveler().process(whole, whole.size)
        processInChunks(ChannelLeveler(), pieces, chunk = 1001)

        assertArrayEquals(whole, pieces)
    }

    private fun processInChunks(leveler: ChannelLeveler, pcm: ShortArray, chunk: Int = 2048) {
        var offset = 0
        val buffer = ShortArray(chunk)
        while (offset < pcm.size) {
            val length = minOf(chunk, pcm.size - offset)
            pcm.copyInto(buffer, 0, offset, offset + length)
            leveler.process(buffer, length)
            buffer.copyInto(pcm, offset, 0, length)
            offset += length
        }
    }

    private fun assertSameSigns(input: ShortArray, output: ShortArray) {
        for (i in input.indices) {
            val out = output[i].toInt()
            assertTrue("sample $i wrapped: ${input[i]} -> $out", out == 0 || out.sign == input[i].toInt().sign)
        }
    }

    private fun sine(rmsDbfs: Double): (Int) -> Double {
        val amplitude = FULL_SCALE * 10.0.pow(rmsDbfs / 20) * sqrt(2.0)
        return { frame -> amplitude * sin(2 * PI * 440 * frame / RATE) }
    }

    private fun stereo(frames: Int, left: (Int) -> Double, right: (Int) -> Double) = ShortArray(frames * 2) {
        val value = if (it % 2 == 0) left(it / 2) else right(it / 2)
        value.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }

    private fun noiseSample(random: Random, rmsDbfs: Double?): Short {
        if (rmsDbfs == null) return 0
        val value = random.nextGaussian() * FULL_SCALE * 10.0.pow(rmsDbfs / 20)
        return value.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }

    private fun blocksRmsDbfs(pcm: ShortArray, channel: Int, selected: BooleanArray): Double {
        var sum = 0.0
        var count = 0
        for (block in selected.indices) {
            if (!selected[block]) continue
            for (frame in block * BLOCK until (block + 1) * BLOCK) {
                val value = pcm[frame * 2 + channel] / FULL_SCALE
                sum += value * value
            }
            count += BLOCK
        }
        return 10 * log10(sum / count)
    }

    private fun rmsDbfs(pcm: ShortArray, channel: Int, fromFrame: Int, toFrame: Int): Double {
        var sum = 0.0
        for (frame in fromFrame until toFrame) {
            val value = pcm[frame * 2 + channel] / FULL_SCALE
            sum += value * value
        }
        return 10 * log10(sum / (toFrame - fromFrame))
    }

    private fun peakDbfs(pcm: ShortArray, channel: Int, fromFrame: Int, toFrame: Int): Double {
        var peak = 0
        for (frame in fromFrame until toFrame) peak = maxOf(peak, abs(pcm[frame * 2 + channel].toInt()))
        return 20 * log10(peak / FULL_SCALE)
    }

    private companion object {
        const val RATE = 48000
        const val BLOCK = RATE / 100
        const val FULL_SCALE = 32768.0
    }
}
