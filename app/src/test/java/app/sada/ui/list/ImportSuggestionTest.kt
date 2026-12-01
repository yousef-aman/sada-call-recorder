package app.sada.ui.list

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportSuggestionTest {
    private val empty = ListState(loaded = true, hasRecordings = false)
    private val withRecordings = ListState(loaded = true, hasRecordings = true)
    private val loading = ListState()

    @Test
    fun withoutThePermissionTheCardShowsRightAfterSetupWhenTheListIsEmpty() {
        assertTrue(ImportSuggestion.show(pending = true, list = empty, folderHasFiles = null))
    }

    @Test
    fun withThePermissionTheCardShowsOnlyIfTheFolderHasNewFiles() {
        assertTrue(ImportSuggestion.show(pending = true, list = empty, folderHasFiles = true))
        assertFalse(ImportSuggestion.show(pending = true, list = empty, folderHasFiles = false))
    }

    @Test
    fun aDismissedCardStaysHidden() {
        assertFalse(ImportSuggestion.show(pending = false, list = empty, folderHasFiles = null))
        assertFalse(ImportSuggestion.show(pending = false, list = empty, folderHasFiles = true))
    }

    @Test
    fun theCardWaitsForTheListToLoad() {
        assertFalse(ImportSuggestion.show(pending = true, list = loading, folderHasFiles = true))
    }

    @Test
    fun theCardNeverShowsOverRecordings() {
        assertFalse(ImportSuggestion.show(pending = true, list = withRecordings, folderHasFiles = true))
    }

    @Test
    fun recordingsInTheListUseUpTheSuggestion() {
        assertTrue(ImportSuggestion.consumed(pending = true, list = withRecordings))
        assertFalse(ImportSuggestion.consumed(pending = true, list = empty))
        assertFalse(ImportSuggestion.consumed(pending = true, list = loading))
        assertFalse(ImportSuggestion.consumed(pending = false, list = withRecordings))
    }
}
