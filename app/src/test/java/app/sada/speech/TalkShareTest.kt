package app.sada.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TalkShareTest {
    @Test
    fun percentIsYourShareOfAllSpeech() {
        assertEquals(62, TalkShare.of(youMs = 62_000, themMs = 38_000)!!.percent)
        assertEquals(33, TalkShare.of(youMs = 10_000, themMs = 20_000)!!.percent)
    }

    @Test
    fun missingStatsShowNothing() {
        assertNull(TalkShare.of(youMs = null, themMs = 10_000))
        assertNull(TalkShare.of(youMs = 10_000, themMs = null))
        assertNull(TalkShare.of(youMs = null, themMs = null))
    }

    @Test
    fun underFiveSecondsOfSpeechShowsNothing() {
        assertNull(TalkShare.of(youMs = 2_000, themMs = 2_999))
        assertEquals(40, TalkShare.of(youMs = 2_000, themMs = 3_000)!!.percent)
        assertNull(TalkShare.of(youMs = 0, themMs = 0))
    }

    @Test
    fun negativeStatsShowNothing() {
        assertNull(TalkShare.of(youMs = -1, themMs = 10_000))
    }

    @Test
    fun underThirtyFivePercentIsAGreatListener() {
        assertEquals(TalkMood.LISTENER, TalkShare.of(youMs = 34_000, themMs = 66_000)!!.mood)
        assertEquals(TalkMood.LISTENER, TalkShare.of(youMs = 0, themMs = 60_000)!!.mood)
    }

    @Test
    fun thirtyFiveToSixtyFiveIsBalanced() {
        assertEquals(TalkMood.BALANCED, TalkShare.of(youMs = 35_000, themMs = 65_000)!!.mood)
        assertEquals(TalkMood.BALANCED, TalkShare.of(youMs = 50_000, themMs = 50_000)!!.mood)
        assertEquals(TalkMood.BALANCED, TalkShare.of(youMs = 65_000, themMs = 35_000)!!.mood)
    }

    @Test
    fun overSixtyFivePercentBarelyLetThemSpeak() {
        assertEquals(TalkMood.DOMINANT, TalkShare.of(youMs = 66_000, themMs = 34_000)!!.mood)
        assertEquals(TalkMood.DOMINANT, TalkShare.of(youMs = 60_000, themMs = 0)!!.mood)
    }

    @Test
    fun moodFollowsTheShownPercent() {
        // 34.6% shows as 35%, so it reads as balanced, not as a listener
        val share = TalkShare.of(youMs = 3_460, themMs = 6_540)!!
        assertEquals(35, share.percent)
        assertEquals(TalkMood.BALANCED, share.mood)
    }

    @Test
    fun eachMoodHasItsEmoji() {
        assertEquals("👂", TalkMood.LISTENER.emoji)
        assertEquals("⚖️", TalkMood.BALANCED.emoji)
        assertEquals("😄", TalkMood.DOMINANT.emoji)
    }
}
