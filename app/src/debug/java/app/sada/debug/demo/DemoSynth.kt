package app.sada.debug.demo

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// Stateless, so any chunk of the call renders the same no matter how it is cut
class DemoSynth(private val bursts: List<Burst>) {
    private val maxLengthMs = bursts.maxOfOrNull { it.lengthMs } ?: 0L
    private val ambientAmp = 10.0.pow(AMBIENT_DB / 20)

    // Interleaved L/R, frames long; startFrame is the call's frame index of the first sample
    fun render(startFrame: Long, frames: Int, out: ShortArray) {
        val left = DoubleArray(frames)
        val right = DoubleArray(frames)
        for (i in 0 until frames) {
            val n = startFrame + i
            left[i] = ambientAmp * noise(n, 11)
            right[i] = ambientAmp * noise(n, 12)
        }
        val fromMs = startFrame * 1000 / RATE
        val toMs = (startFrame + frames) * 1000 / RATE
        var first = lowerBound(fromMs - maxLengthMs - 1)
        while (first < bursts.size && bursts[first].startMs <= toMs) {
            val b = bursts[first]
            first++
            if (b.startMs + b.lengthMs < fromMs) continue
            addBurst(b, if (b.channel == 0) left else right, startFrame, frames)
        }
        for (i in 0 until frames) {
            out[2 * i] = toPcm(left[i])
            out[2 * i + 1] = toPcm(right[i])
        }
    }

    private fun lowerBound(ms: Long): Int {
        var lo = 0
        var hi = bursts.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (bursts[mid].startMs < ms) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private fun addBurst(b: Burst, channel: DoubleArray, startFrame: Long, frames: Int) {
        val burstStart = b.startMs * RATE / 1000
        val burstFrames = b.lengthMs * RATE / 1000
        val from = maxOf(burstStart, startFrame)
        val to = minOf(burstStart + burstFrames, startFrame + frames)
        val seconds = b.lengthMs / 1000.0
        val f0 = (if (b.channel == 0) 125.0 else 205.0) * (0.9 + 0.2 * ((b.startMs * 7 + b.voice) % 10) / 10.0)
        val table = TABLES[b.voice % VOICES]
        val amp = 10.0.pow(b.levelDb / 20)
        val noiseSeed = (b.startMs * 31 + b.channel).toInt()
        for (n in from until to) {
            val i = n - burstStart
            val t = i.toDouble() / RATE
            val window = sin(PI * i / burstFrames).pow(2)
            // A gentle pitch fall across the syllable
            val cycles = f0 * (t + 0.1 * (t * t / (2 * seconds) - t / 2))
            val phase = cycles - kotlin.math.floor(cycles)
            val pos = phase * TABLE_SIZE
            val idx = pos.toInt()
            val frac = pos - idx
            val voiced = table[idx] * (1 - frac) + table[(idx + 1) % TABLE_SIZE] * frac
            val breath = noise(n, noiseSeed)
            channel[(n - startFrame).toInt()] += amp * window * (voiced + 0.45 * breath) / VOICE_NORM
        }
    }

    private fun toPcm(x: Double): Short = (x * 32768).toInt().coerceIn(-32768, 32767).toShort()

    // Uniform noise with unit rms, smoothed over two samples to take the edge off
    private fun noise(n: Long, salt: Int): Double = (hash(n, salt) + hash(n + 1, salt)) / 2 * 2.449

    private fun hash(n: Long, salt: Int): Double {
        var x = n * -7046029254386353131L + salt * 0x1E3779B97F4A7C15L
        x = (x xor (x ushr 33)) * -49064778989728563L
        x = (x xor (x ushr 33)) * -4265267296055464877L
        x = x xor (x ushr 33)
        return ((x ushr 11).toDouble() / (1L shl 53)) * 2 - 1
    }

    companion object {
        const val RATE = 48000
        private const val AMBIENT_DB = -66.0
        private const val TABLE_SIZE = 512
        private val VOICES = DemoSchedule.VOICES
        private val FORMANTS = listOf(
            doubleArrayOf(700.0, 1200.0),
            doubleArrayOf(400.0, 2000.0),
            doubleArrayOf(300.0, 2300.0),
            doubleArrayOf(550.0, 1700.0),
            doubleArrayOf(350.0, 900.0),
        )
        private val TABLES = FORMANTS.map(::table)
        private val VOICE_NORM = sqrt(1 + 0.45 * 0.45)

        // One period of a harmonic series shaped by two formant peaks, scaled to unit rms
        private fun table(formants: DoubleArray): DoubleArray {
            val out = DoubleArray(TABLE_SIZE)
            val base = 150.0
            for (k in 1..24) {
                val f = base * k
                val weight = formants.sumOf { exp(-((f - it) / 260.0).pow(2)) } + 0.04
                val a = weight / k.toDouble().pow(0.6)
                for (i in 0 until TABLE_SIZE) out[i] += a * sin(2 * PI * k * i / TABLE_SIZE + k * 0.7)
            }
            val rms = sqrt(out.sumOf { it * it } / TABLE_SIZE)
            for (i in out.indices) out[i] /= rms
            return out
        }
    }
}
