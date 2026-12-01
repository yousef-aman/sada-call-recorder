package app.sada.ui.list

object ImportSuggestion {
    // Without the permission the folder can't be checked (null), so an empty list right after setup is enough
    fun show(pending: Boolean, list: ListState, folderHasFiles: Boolean?): Boolean =
        pending && list.loaded && !list.hasRecordings && folderHasFiles != false

    fun consumed(pending: Boolean, list: ListState): Boolean = pending && list.loaded && list.hasRecordings
}
