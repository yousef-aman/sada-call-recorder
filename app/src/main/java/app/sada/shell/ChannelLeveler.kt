package app.sada.shell

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

class ChannelLeveler(private val channels: Int = 2, sampleRate: Int = 48000) {
    private val blockFrames = sampleRate / 100
    private val blockSeconds = blockFrames.toDouble() / sampleRate
    private val gatePower = 10.0.pow(NOISE_GATE_DBFS / 10)
    private val ceiling = floor(Short.MAX_VALUE * 10.0.pow(LIMIT_DBFS / 20))
    private val levelAlpha = 1 - exp(-blockSeconds / LEVEL_SECONDS)
    private val attackDb = ATTACK_DB_PER_SECOND * blockSeconds
    private val releaseDb = RELEASE_DB_PER_SECOND * blockSeconds
    private val limiterRelease = 1 - exp(-1.0 / (LIMITER_RELEASE_SECONDS * sampleRate))

    private val blockSum = DoubleArray(channels)
    private val blockCount = IntArray(channels)
    private val levelDb = DoubleArray(channels)
    private val speechBlocks = LongArray(channels)
    private val gainDb = DoubleArray(channels)
    private val gain = DoubleArray(channels) { 1.0 }
    private val gainTarget = DoubleArray(channels) { 1.0 }
    private val gainStep = DoubleArray(channels)
    private val limiter = DoubleArray(channels) { 1.0 }
    private var channel = 0

    init {
        require(channels > 0) { "channels must be positive: $channels" }
        require(blockFrames > 0) { "sampleRate too low: $sampleRate" }
    }

    fun process(pcm: ShortArray, length: Int) {
        require(length in 0..pcm.size) { "length $length outside 0..${pcm.size}" }
        for (i in 0 until length) {
            val c = channel
            val x = pcm[i].toDouble()
            gain[c] += gainStep[c]
            val y = x * gain[c]
            val magnitude = abs(y)
            // Instant attack with no lookahead: no sample ever exceeds the limit
            if (magnitude * limiter[c] > ceiling) limiter[c] = ceiling / magnitude
            pcm[i] = (y * limiter[c]).roundToInt().toShort()
            limiter[c] += (1.0 - limiter[c]) * limiterRelease
            val normalized = x / FULL_SCALE
            blockSum[c] += normalized * normalized
            if (++blockCount[c] == blockFrames) endBlock(c)
            channel = if (c + 1 == channels) 0 else c + 1
        }
    }

    private fun endBlock(c: Int) {
        val power = blockSum[c] / blockFrames
        blockSum[c] = 0.0
        blockCount[c] = 0
        gain[c] = gainTarget[c]
        // Below the threshold the gain stays put, so noise isn't raised above the last speech block's gain
        if (power > gatePower) {
            // Cumulative average first, then exponential, in dB so one isolated loud block doesn't drag it
            val alpha = max(1.0 / ++speechBlocks[c], levelAlpha)
            levelDb[c] += alpha * (10 * log10(power) - levelDb[c])
            val wanted = (TARGET_DBFS - levelDb[c]).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
            gainDb[c] = if (wanted < gainDb[c]) max(wanted, gainDb[c] - attackDb) else min(wanted, gainDb[c] + releaseDb)
            gainTarget[c] = 10.0.pow(gainDb[c] / 20)
        }
        gainStep[c] = (gainTarget[c] - gain[c]) / blockFrames
    }

    companion object {
        const val TARGET_DBFS = -24.0
        const val NOISE_GATE_DBFS = -50.0
        const val MIN_GAIN_DB = -12.0
        const val MAX_GAIN_DB = 24.0
        const val LIMIT_DBFS = -1.0
        private const val FULL_SCALE = 32768.0
        private const val LEVEL_SECONDS = 2.0
        private const val ATTACK_DB_PER_SECOND = 120.0
        private const val RELEASE_DB_PER_SECOND = 24.0
        private const val LIMITER_RELEASE_SECONDS = 0.05
    }
}
