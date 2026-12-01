package app.sada.data

import java.time.ZoneId

data class FolderFile(val uri: String, val name: String, val sizeBytes: Long, val ownedByApp: Boolean)

data class ImportItem(val file: FolderFile, val startedAt: Long)

data class ImportResult(val imported: Int, val skipped: Int)

data class ImportPlan(val items: List<ImportItem>, val unrecognised: Int, val known: Int) {
    companion object {
        // A file already in the database by URI or by name is left alone, so importing again adds nothing.
        // A row's name only counts if its own file isn't listed: MediaStore may have saved that file as "(1)"
        fun of(files: List<FolderFile>, existing: List<Recording>, zone: ZoneId): ImportPlan {
            val uris = existing.mapTo(HashSet()) { it.mediaUri }
            val listed = files.mapTo(HashSet()) { it.uri }
            val names = existing.filter { it.mediaUri !in listed }.mapTo(HashSet()) { it.fileName }
            val items = mutableListOf<ImportItem>()
            var unrecognised = 0
            var known = 0
            for (file in files) {
                if (file.uri in uris || file.name in names) {
                    known++
                    continue
                }
                uris += file.uri
                names += file.name
                val startedAt = RecordingFileName.startOf(file.name, zone)
                if (startedAt == null) unrecognised++ else items += ImportItem(file, startedAt)
            }
            return ImportPlan(items.sortedBy { it.startedAt }, unrecognised, known)
        }
    }
}
