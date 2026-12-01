package app.sada.speech

import kotlin.math.log10
import kotlin.math.max

class ChannelLevels(val left: FloatArray, val right: FloatArray) {
    init {
        require(left.size == right.size) { "channel lengths differ: ${left.size} vs ${right.size}" }
    }
}

// RMS level in dBFS of each fixed-length bin, for the first two channels of interleaved PCM
class LevelBinner(sampleRate: Int, private val channels: Int, binMs: Int = SpeechDetector.BIN_MS) {
    private val binFrames = sampleRate * binMs / 1000
    private val maxBins = MAX_MS / binMs
    private var sumLeft = DoubleArray(INITIAL_BINS)
    private var sumRight = DoubleArray(INITIAL_BINS)
    private var frames = IntArray(INITIAL_BINS)
    private var bins = 0
    private var position = 0L
    private var channel = 0

    init {
        require(channels >= 2) { "need two channels, got $channels" }
        require(binFrames > 0) { "bin too short: $sampleRate Hz, $binMs ms" }
    }

    fun add(pcm: ShortArray, length: Int) {
        for (i in 0 until length) sample(pcm[i] / FULL_SCALE)
    }

    // A file can skip ahead in time between packets, and the skipped span is silence on the timeline
    fun add(pcm: ShortArray, length: Int, startFrame: Long) {
        moveTo(startFrame)
        add(pcm, length)
    }

    fun addFloat(pcm: FloatArray, length: Int) {
        for (i in 0 until length) sample(pcm[i].toDouble())
    }

    fun addFloat(pcm: FloatArray, length: Int, startFrame: Long) {
        moveTo(startFrame)
        addFloat(pcm, length)
    }

    fun finish(): ChannelLevels {
        val left = FloatArray(bins) { levelDb(sumLeft[it], frames[it]) }
        val right = FloatArray(bins) { levelDb(sumRight[it], frames[it]) }
        return ChannelLevels(left, right)
    }

    private fun moveTo(frame: Long) {
        // Only between whole frames, so channels never swap
        if (channel == 0) position = frame
    }

    private fun sample(x: Double) {
        val bin = position / binFrames
        val inRange = position >= 0 && bin < maxBins
        if (inRange) {
            val index = bin.toInt()
            ensureBin(index)
            when (channel) {
                0 -> sumLeft[index] += x * x
                1 -> sumRight[index] += x * x
            }
        }
        if (++channel == channels) {
            channel = 0
            if (inRange) frames[bin.toInt()]++
            position++
        }
    }

    private fun ensureBin(index: Int) {
        if (index >= frames.size) {
            val size = max(index + 1, frames.size * 2).coerceAtMost(maxBins)
            sumLeft = sumLeft.copyOf(size)
            sumRight = sumRight.copyOf(size)
            frames = frames.copyOf(size)
        }
        if (index >= bins) bins = index + 1
    }

    private fun levelDb(sum: Double, count: Int): Float {
        if (count == 0 || sum <= 0) return SpeechDetector.SILENCE_DB
        return max(SpeechDetector.SILENCE_DB, (10 * log10(sum / count)).toFloat())
    }

    private companion object {
        const val FULL_SCALE = 32768.0
        const val INITIAL_BINS = 1024
        const val MAX_MS = 24 * 3600 * 1000
    }
}
