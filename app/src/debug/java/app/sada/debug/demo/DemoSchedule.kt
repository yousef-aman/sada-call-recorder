package app.sada.debug.demo

import java.util.Random

// channel 0 is You (left), channel 1 is Them (right)
data class Burst(val channel: Int, val startMs: Long, val lengthMs: Long, val levelDb: Double, val voice: Int)

object DemoSchedule {
    fun generate(seed: Long, durationMs: Long, youShare: Double): List<Burst> {
        val random = Random(seed)
        val bursts = ArrayList<Burst>()
        val spoken = LongArray(2)
        var t = 300L + random.nextInt(400)
        while (true) {
            val total = spoken[0] + spoken[1]
            val side = if (total == 0L) {
                if (random.nextDouble() < youShare) 0 else 1
            } else if (spoken[0].toDouble() / total < youShare) 0 else 1
            val phraseEnd = t + 900 + random.nextInt(2000)
            if (phraseEnd > durationMs - 200) break
            var s = t
            var last = t
            while (s < phraseEnd) {
                val length = minOf(120L + random.nextInt(160), phraseEnd - s)
                if (length < 100) break
                bursts += Burst(side, s, length, -24.0 + random.nextDouble() * 8 - 4, random.nextInt(VOICES))
                spoken[side] += length
                last = s + length
                s = last + if (random.nextDouble() < 0.6) random.nextInt(60).toLong() else 80L + random.nextInt(120)
            }
            // A short "mm-hm" from the other side in the middle of a longer phrase
            if (random.nextDouble() < 0.2 && last - t > 1500) {
                val other = 1 - side
                val length = 220L + random.nextInt(180)
                val at = t + ((last - t) * (0.3 + random.nextDouble() * 0.4)).toLong()
                bursts += Burst(other, at, length, -28.0 + random.nextDouble() * 6 - 3, random.nextInt(VOICES))
                spoken[other] += length
            }
            val pause = if (random.nextDouble() < 0.15) -(100L + random.nextInt(200)) else 300L + random.nextInt(800)
            t = last + pause
        }
        return bursts.sortedWith(compareBy({ it.startMs }, { it.channel }))
    }

    const val VOICES = 5
}
