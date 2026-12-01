package app.sada.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechDetectorTest {
    private val bin = SpeechDetector.BIN_MS

    private fun active(pattern: String) = BooleanArray(pattern.length) { pattern[it] == '#' }

    private fun seg(startBin: Int, endBin: Int) = Segment(startBin.toLong() * bin, endBin.toLong() * bin)

    @Test
    fun thresholdIsTheAbsoluteMinimumOverDigitalSilence() {
        val levels = FloatArray(100) { if (it < 30) -20f else SpeechDetector.SILENCE_DB }
        assertEquals(SpeechDetector.MIN_THRESHOLD_DB, SpeechDetector.thresholdDb(levels), 0.01f)
    }

    @Test
    fun thresholdRisesTenDecibelsAboveALoudNoiseFloor() {
        val levels = FloatArray(100) { if (it < 30) -15f else -38f }
        assertEquals(-28f, SpeechDetector.thresholdDb(levels), 0.01f)
    }

    @Test
    fun quietNoiseFloorKeepsTheAbsoluteMinimum() {
        val levels = FloatArray(100) { if (it < 30) -20f else -60f }
        assertEquals(SpeechDetector.MIN_THRESHOLD_DB, SpeechDetector.thresholdDb(levels), 0.01f)
    }

    @Test
    fun binsAboveThresholdAreActive() {
        val levels = floatArrayOf(-50f, -44.9f, -45f, -30f)
        val flags = SpeechDetector.activeBins(levels, -45f)
        assertEquals(listOf(false, true, false, true), flags.toList())
    }

    @Test
    fun runsBecomeSegments() {
        assertEquals(
            listOf(seg(2, 7), seg(20, 26)),
            SpeechDetector.segments(active("..#####.............######....")),
        )
    }

    @Test
    fun holdBridgesPausesUpToThreeHundredMs() {
        // 6 empty bins = 300 ms: bridged
        assertEquals(listOf(seg(0, 14)), SpeechDetector.segments(active("####......####")))
        // 7 empty bins = 350 ms: two segments
        assertEquals(listOf(seg(0, 4), seg(11, 15)), SpeechDetector.segments(active("####.......####")))
    }

    @Test
    fun holdDoesNotStretchTheEndOfSpeech() {
        assertEquals(listOf(seg(0, 5)), SpeechDetector.segments(active("#####..........")))
    }

    @Test
    fun segmentsShorterThanTwoHundredMsAreDropped() {
        // 3 bins = 150 ms dropped, 4 bins = 200 ms kept
        assertEquals(listOf(seg(20, 24)), SpeechDetector.segments(active("###.................####")))
    }

    @Test
    fun shortBurstsCloseTogetherCountAsOneSegment() {
        assertEquals(listOf(seg(0, 6)), SpeechDetector.segments(active("##..##.........")))
    }

    @Test
    fun speechTimeIsTheSumOfSegments() {
        assertEquals(900L, SpeechDetector.speechMs(listOf(Segment(0, 500), Segment(1000, 1400))))
        assertEquals(0L, SpeechDetector.speechMs(emptyList()))
    }

    @Test
    fun emptyInputHasNoSpeech() {
        assertEquals(emptyList<Segment>(), SpeechDetector.detect(FloatArray(0)))
    }

    // Simulated recordings: syllable bursts of shaped noise, run through the real binner

    private fun detectedMs(channel: SyntheticChannel): Long {
        val pcm = channel.interleavedWithSilence()
        val levels = LevelBinner(SyntheticChannel.RATE, channels = 2).apply { add(pcm, pcm.size) }.finish()
        return SpeechDetector.speechMs(SpeechDetector.detect(levels.left))
    }

    private fun assertNear(truthMs: Long, detectedMs: Long, tolerance: Double) {
        val error = kotlin.math.abs(detectedMs - truthMs).toDouble() / truthMs
        assertTrue("truth $truthMs ms, detected $detectedMs ms", error <= tolerance)
    }

    @Test
    fun cleanCallWithDigitalSilenceBetweenPhrases() {
        val channel = SyntheticChannel(seed = 1, speechDb = -24.0, noiseDb = null, seconds = 60, talkShare = 0.4)
        assertNear(channel.truthMs, detectedMs(channel), tolerance = 0.08)
    }

    @Test
    fun hissUnderTheAbsoluteThresholdIsIgnored() {
        val channel = SyntheticChannel(seed = 2, speechDb = -24.0, noiseDb = -52.0, seconds = 60, talkShare = 0.4)
        assertNear(channel.truthMs, detectedMs(channel), tolerance = 0.08)
    }

    @Test
    fun loudBackgroundRaisesTheThreshold() {
        val channel = SyntheticChannel(seed = 3, speechDb = -20.0, noiseDb = -38.0, seconds = 60, talkShare = 0.4)
        assertNear(channel.truthMs, detectedMs(channel), tolerance = 0.08)
    }

    @Test
    fun quietTalkerAfterLevelingIsStillFound() {
        val channel = SyntheticChannel(seed = 4, speechDb = -34.0, noiseDb = -60.0, seconds = 60, talkShare = 0.3)
        assertNear(channel.truthMs, detectedMs(channel), tolerance = 0.08)
    }

    @Test
    fun longMonologueDoesNotLiftTheNoiseFloorIntoSpeech() {
        val channel = SyntheticChannel(seed = 5, speechDb = -24.0, noiseDb = -55.0, seconds = 90, talkShare = 0.95)
        assertNear(channel.truthMs, detectedMs(channel), tolerance = 0.08)
    }

    @Test
    fun roomNoiseAloneIsNotSpeech() {
        val channel = SyntheticChannel(seed = 6, speechDb = -24.0, noiseDb = -57.0, seconds = 30, talkShare = 0.0)
        assertEquals(0L, detectedMs(channel))
    }

    @Test
    fun loudSteadyNoiseAloneIsNotSpeech() {
        val channel = SyntheticChannel(seed = 7, speechDb = -24.0, noiseDb = -40.0, seconds = 30, talkShare = 0.0)
        assertEquals(0L, detectedMs(channel))
    }

    @Test
    fun silentSideOfASimulatedCallHasNoSpeech() {
        val channel = SyntheticChannel(seed = 8, speechDb = -24.0, noiseDb = null, seconds = 15, talkShare = 0.0)
        assertEquals(0L, detectedMs(channel))
    }

    @Test
    fun isolatedClicksAreNotSpeech() {
        val channel = SyntheticChannel(seed = 9, speechDb = -24.0, noiseDb = null, seconds = 30, talkShare = 0.0, clicks = 12)
        assertEquals(0L, detectedMs(channel))
    }
}
