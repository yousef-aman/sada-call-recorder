package app.sada.ui.list

import app.sada.data.DeleteOutcome
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeleteEchoTest {
    @Test
    fun aDeletedRowStaysFadedUntilTheListDropsIt() = assertTrue(DeleteEcho.staysFaded(DeleteOutcome.Deleted))

    @Test
    fun aFailedDeleteBringsTheRowBack() = assertFalse(DeleteEcho.staysFaded(DeleteOutcome.Failed))

    @Test
    fun aDeleteThatNeedsThePermissionBringsTheRowBack() = assertFalse(DeleteEcho.staysFaded(DeleteOutcome.NeedsPermission))
}
