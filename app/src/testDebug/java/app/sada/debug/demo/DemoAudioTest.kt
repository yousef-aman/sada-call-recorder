package app.sada.debug.demo

import app.sada.speech.LevelBinner
import app.sada.speech.SpeechDetector
import app.sada.speech.TalkMood
import app.sada.speech.TalkShare
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DemoAudioTest {
    private val zone = ZoneId.of("Asia/Riyadh")
    private val now = ZonedDateTime.of(2026, 12, 1, 15, 30, 12, 0, zone).toInstant().toEpochMilli()
    private val calls = DemoPlan.calls(now, zone)

    private fun measured(bursts: List<Burst>, durationMs: Long): TalkShare? {
        val bins = (durationMs / SpeechDetector.BIN_MS).toInt()
        val you = BooleanArray(bins)
        val them = BooleanArray(bins)
        for (b in bursts) {
            val target = if (b.channel == 0) you else them
            for (i in (b.startMs / SpeechDetector.BIN_MS).toInt()..((b.startMs + b.lengthMs - 1) / SpeechDetector.BIN_MS).toInt()) {
                if (i < bins) target[i] = true
            }
        }
        val youMs = SpeechDetector.speechMs(SpeechDetector.segments(you))
        val themMs = SpeechDetector.speechMs(SpeechDetector.segments(them))
        return TalkShare.of(youMs, themMs)
    }

    @Test
    fun everyPlannedCallShowsItsIntendedMood() {
        for (call in calls) {
            val share = measured(DemoSchedule.generate(call.seed, call.durationMs, call.youShare), call.durationMs)
            val expected = when {
                call.youShare < 0.35 -> TalkMood.LISTENER
                call.youShare > 0.65 -> TalkMood.DOMINANT
                else -> TalkMood.BALANCED
            }
            assertEquals("${call.nameIndex} at ${call.youShare}: $share", expected, share?.mood)
        }
    }

    @Test
    fun plansCoverAllThreeMoods() {
        val moods = calls.map { c ->
            measured(DemoSchedule.generate(c.seed, c.durationMs, c.youShare), c.durationMs)!!.mood
        }.toSet()
        assertEquals(TalkMood.entries.toSet(), moods)
    }

    @Test
    fun scheduleStaysInsideTheCallAndIsSorted() {
        for (call in calls) {
            val bursts = DemoSchedule.generate(call.seed, call.durationMs, call.youShare)
            assertTrue(bursts.isNotEmpty())
            assertTrue(bursts.all { it.startMs >= 0 && it.startMs + it.lengthMs <= call.durationMs })
            assertEquals(bursts.sortedBy { it.startMs }, bursts)
            assertTrue(bursts.all { it.lengthMs in 100..450 })
        }
    }

    @Test
    fun bothSidesSpeakAndSometimesOverlap() {
        val bursts = DemoSchedule.generate(7, 180_000, 0.5)
        assertTrue(bursts.any { it.channel == 0 } && bursts.any { it.channel == 1 })
        val overlaps = bursts.filter { it.channel == 0 }.count { y ->
            bursts.any { it.channel == 1 && it.startMs < y.startMs + y.lengthMs && y.startMs < it.startMs + it.lengthMs }
        }
        assertTrue(overlaps > 0)
    }

    @Test
    fun sameSeedGivesSameSchedule() {
        assertEquals(DemoSchedule.generate(5, 60_000, 0.4), DemoSchedule.generate(5, 60_000, 0.4))
    }

    @Test
    fun renderingDoesNotDependOnChunkSize() {
        val bursts = DemoSchedule.generate(3, 20_000, 0.5)
        val synth = DemoSynth(bursts)
        val frames = 20 * DemoSynth.RATE
        val whole = ShortArray(frames * 2).also { synth.render(0, frames, it) }
        val parts = ShortArray(frames * 2)
        val chunk = ShortArray(1000 * 2)
        var done = 0
        while (done < frames) {
            val n = minOf(1000, frames - done)
            synth.render(done.toLong(), n, chunk)
            System.arraycopy(chunk, 0, parts, done * 2, n * 2)
            done += n
        }
        assertArrayEquals(whole, parts)
    }

    @Test
    fun renderedAudioIsQuietAndAnalysesToTheIntendedShare() {
        val call = calls.first { it.youShare > 0.65 }
        val bursts = DemoSchedule.generate(call.seed, call.durationMs, call.youShare)
        val synth = DemoSynth(bursts)
        val total = (call.durationMs * DemoSynth.RATE / 1000).toInt()
        val binner = LevelBinner(DemoSynth.RATE, 2)
        val chunk = ShortArray(4096 * 2)
        var peak = 0
        var done = 0
        while (done < total) {
            val n = minOf(4096, total - done)
            synth.render(done.toLong(), n, chunk)
            for (i in 0 until n * 2) peak = maxOf(peak, kotlin.math.abs(chunk[i].toInt()))
            binner.add(chunk, n * 2)
            done += n
        }
        assertTrue("peak $peak", peak < 20000)
        assertTrue("peak $peak", peak > 3000)
        val levels = binner.finish()
        val share = TalkShare.of(
            SpeechDetector.speechMs(SpeechDetector.detect(levels.left)),
            SpeechDetector.speechMs(SpeechDetector.detect(levels.right)),
        )
        assertEquals(TalkMood.DOMINANT, share?.mood)
    }
}
