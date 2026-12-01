package app.sada.speech

import java.util.Random
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// Phrases of syllables shaped like speech, with pauses that may hold room noise or digital silence
class SyntheticChannel(
    seed: Long,
    speechDb: Double,
    noiseDb: Double?,
    seconds: Int,
    talkShare: Double,
    clicks: Int = 0,
) {
    val samples = DoubleArray(RATE * seconds)
    var truthMs = 0L
        private set

    private val random = Random(seed)

    init {
        if (talkShare > 0) addPhrases(speechDb, talkShare)
        repeat(clicks) { addClick() }
        if (noiseDb != null) {
            val sigma = 10.0.pow(noiseDb / 20)
            for (i in samples.indices) samples[i] += random.nextGaussian() * sigma
        }
    }

    fun interleavedWithSilence(): ShortArray {
        val pcm = ShortArray(samples.size * 2)
        for (i in samples.indices) {
            pcm[2 * i] = (samples[i] * 32768).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return pcm
    }

    private fun addPhrases(speechDb: Double, talkShare: Double) {
        val meanPause = (PHRASE_MEAN_S * (1 - talkShare) / talkShare).coerceAtLeast(MIN_PAUSE_S)
        var t = uniform(MIN_PAUSE_S, 1.0)
        while (true) {
            val phraseEnd = t + uniform(1.0, 4.0)
            if (phraseEnd >= duration() - 0.2) break
            var s = t
            while (s < phraseEnd) {
                val length = uniform(0.12, 0.28)
                val level = speechDb + uniform(-4.0, 4.0)
                addSyllable(s, length, level)
                s += length + if (random.nextDouble() < 0.6) uniform(0.0, 0.06) else uniform(0.08, 0.2)
            }
            truthMs += ((s - t) * 1000).toLong()
            t = s + uniform(0.5, 1.5) * meanPause
        }
    }

    private fun addSyllable(startS: Double, lengthS: Double, rmsDb: Double) {
        val start = (startS * RATE).toInt()
        val length = (lengthS * RATE).toInt()
        // A Hann window of white noise has 3/8 of the noise's power
        val sigma = 10.0.pow(rmsDb / 20) / kotlin.math.sqrt(3.0 / 8)
        for (i in 0 until length) {
            val index = start + i
            if (index >= samples.size) return
            val window = sin(PI * i / length).pow(2)
            samples[index] += random.nextGaussian() * sigma * window
        }
    }

    private fun addClick() {
        val start = random.nextInt(samples.size - RATE)
        val sigma = 10.0.pow(CLICK_DB / 20)
        for (i in 0 until RATE * CLICK_MS / 1000) samples[start + i] += random.nextGaussian() * sigma
    }

    private fun duration() = samples.size.toDouble() / RATE

    private fun uniform(from: Double, to: Double) = from + random.nextDouble() * (to - from)

    companion object {
        const val RATE = 48000
        private const val PHRASE_MEAN_S = 2.5
        private const val MIN_PAUSE_S = 0.45
        private const val CLICK_DB = -18.0
        private const val CLICK_MS = 40
    }
}
