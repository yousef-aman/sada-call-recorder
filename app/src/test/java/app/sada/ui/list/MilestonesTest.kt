package app.sada.ui.list

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MilestonesTest {
    @Test
    fun belowTheFirstMilestoneShowsNothing() = assertNull(Milestones.toShow(9, emptySet()))

    @Test
    fun reachingTenShowsTen() = assertEquals(10, Milestones.toShow(10, emptySet()))

    @Test
    fun aShownMilestoneIsNotShownAgain() = assertNull(Milestones.toShow(10, setOf(10)))

    @Test
    fun nextMilestoneShowsAfterThePreviousOne() = assertEquals(50, Milestones.toShow(50, setOf(10)))

    @Test
    fun firstSeeingManyRecordingsShowsOnlyTheHighestReached() {
        assertEquals(100, Milestones.toShow(120, emptySet()))
    }

    @Test
    fun countAboveEveryMilestoneShowsTheLast() = assertEquals(1000, Milestones.toShow(5000, emptySet()))

    @Test
    fun deletingBelowAShownMilestoneAndRecordingAgainDoesNotRepeatIt() {
        assertNull(Milestones.toShow(10, setOf(10)))
        assertNull(Milestones.toShow(9, setOf(10)))
    }

    @Test
    fun acknowledgingMarksEveryMilestoneUpToThatOne() {
        assertEquals(setOf(10, 50, 100), Milestones.reachedUpTo(100))
        assertEquals(emptySet<Int>(), Milestones.reachedUpTo(9))
    }

    @Test
    fun afterAcknowledgingAHighMilestoneLowerOnesStayQuiet() {
        val shown = Milestones.reachedUpTo(100)
        assertNull(Milestones.toShow(120, shown))
        assertEquals(250, Milestones.toShow(250, shown))
    }
}
