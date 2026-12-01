package app.sada.data

import org.junit.Assert.assertEquals
import org.junit.Test

class StaleRecordingTest {
    @Test
    fun aFileThatCouldNotBePublishedOrOpenedIsKeptForTheNextPass() {
        assertEquals(StaleAction.RETRY, StaleRecording.action(listed = true, publishedSize = null))
    }

    @Test
    fun aPublishedFileWithAudioBecomesARecording() {
        assertEquals(StaleAction.FINISH, StaleRecording.action(listed = true, publishedSize = 1))
        assertEquals(StaleAction.FINISH, StaleRecording.action(listed = true, publishedSize = 48_000))
    }

    @Test
    fun aFileMediaStoreDoesNotListOnlyLosesItsRow() {
        // Nothing is deleted on a "not listed" answer, so a file hidden from the query (in the trash, say) survives
        assertEquals(StaleAction.DROP_ROW, StaleRecording.action(listed = false, publishedSize = null))
        assertEquals(StaleAction.DROP_ROW, StaleRecording.action(listed = false, publishedSize = 0))
    }

    @Test
    fun anOpenedFileWithNoBytesIsDiscarded() {
        assertEquals(StaleAction.DISCARD, StaleRecording.action(listed = true, publishedSize = 0))
    }
}
