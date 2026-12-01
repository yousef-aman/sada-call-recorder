package app.sada.ui.list

import app.sada.data.DeleteOutcome

object DeleteEcho {
    // Room may list a deleted row for a few more frames; ids are never reused, so keeping it faded is safe
    fun staysFaded(outcome: DeleteOutcome): Boolean = outcome == DeleteOutcome.Deleted
}
