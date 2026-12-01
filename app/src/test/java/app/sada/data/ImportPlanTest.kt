package app.sada.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class ImportPlanTest {
    private val zone = ZoneId.of("Asia/Riyadh")

    private fun file(id: Int, name: String, owned: Boolean = false) =
        FolderFile("content://media/external_primary/audio/media/$id", name, 1_000L * id, owned)

    private fun row(file: FolderFile, startedAt: Long) = Recording(
        id = file.uri.substringAfterLast('/').toLong(),
        mediaUri = file.uri,
        fileName = file.name,
        startedAt = startedAt,
        status = Status.DONE,
    )

    @Test
    fun newFileIsPlannedWithItsStartFromTheName() {
        val sada = file(42, "Sada_2026-11-29_17-37-05.m4a")

        val plan = ImportPlan.of(listOf(sada), emptyList(), zone)

        assertEquals(listOf(ImportItem(sada, 1_795_963_025_000L)), plan.items)
        assertEquals(0, plan.unrecognised)
        assertEquals(0, plan.known)
    }

    @Test
    fun fileAlreadyInTheDatabaseByUriIsNotPlanned() {
        val sada = file(42, "Sada_2026-11-29_17-37-05.m4a")
        val existing = row(sada, 1L).copy(fileName = "Sada_2026-11-29_17-37-04.m4a")

        val plan = ImportPlan.of(listOf(sada), listOf(existing), zone)

        assertTrue(plan.items.isEmpty())
        assertEquals(1, plan.known)
    }

    @Test
    fun fileAlreadyInTheDatabaseByNameIsNotPlanned() {
        val sada = file(42, "Sada_2026-11-29_17-37-05.m4a")
        val existing = row(sada, 1L).copy(mediaUri = "content://media/external_primary/audio/media/7")

        val plan = ImportPlan.of(listOf(sada), listOf(existing), zone)

        assertTrue(plan.items.isEmpty())
        assertEquals(1, plan.known)
    }

    @Test
    fun importingTwiceAddsNothingTheSecondTime() {
        val files = listOf(
            file(1, "Sada_2026-11-28_09-00-00.m4a"),
            file(2, "Sada_2026-11-29_17-37-05.m4a", owned = true),
            file(3, "notes.m4a"),
        )
        val first = ImportPlan.of(files, emptyList(), zone)
        val inserted = first.items.map { row(it.file, it.startedAt) }

        val second = ImportPlan.of(files, inserted, zone)

        assertEquals(2, first.items.size)
        assertTrue(second.items.isEmpty())
        assertEquals(2, second.known)
        assertEquals(1, second.unrecognised)
    }

    @Test
    fun aListedRowDoesNotHideAnotherFileWithTheNameItAskedFor() {
        // MediaStore saved this row's file as "(1)" because the name was taken; the row still holds the name asked for
        val renamed = file(5, "Sada_2026-11-29_17-37-05 (1).m4a", owned = true)
        val other = file(6, "Sada_2026-11-29_17-37-05.m4a")
        val recorded = row(renamed, 1_795_963_025_000L).copy(fileName = other.name)

        val plan = ImportPlan.of(listOf(renamed, other), listOf(recorded), zone)

        assertEquals(listOf(other), plan.items.map { it.file })
        assertEquals(1, plan.known)
    }

    @Test
    fun recordingsMadeHereAreNotImportedAgain() {
        val own = file(5, "Sada_2026-12-01_08-15-00.m4a", owned = true)
        val recorded = row(own, 1_796_102_100_000L)

        assertTrue(ImportPlan.of(listOf(own), listOf(recorded), zone).items.isEmpty())
    }

    @Test
    fun namesSadaDidNotWriteAreCountedNotPlanned() {
        val files = listOf(
            file(1, "voice note.m4a"),
            file(2, "Sada_2026-02-30_10-00-00.m4a"),
            file(3, "Sada_2026-11-29_17-37-05.m4a"),
        )

        val plan = ImportPlan.of(files, emptyList(), zone)

        assertEquals(listOf(files[2]), plan.items.map { it.file })
        assertEquals(2, plan.unrecognised)
    }

    @Test
    fun aFileListedTwiceInOneScanIsPlannedOnce() {
        val sada = file(42, "Sada_2026-11-29_17-37-05.m4a")
        val sameName = file(43, "Sada_2026-11-29_17-37-05.m4a")

        val plan = ImportPlan.of(listOf(sada, sada, sameName), emptyList(), zone)

        assertEquals(listOf(sada), plan.items.map { it.file })
        assertEquals(2, plan.known)
    }

    @Test
    fun itemsComeOldestFirst() {
        val newer = file(1, "Sada_2026-11-29_17-37-05.m4a")
        val older = file(2, "Sada_2026-11-28_09-00-00.m4a")

        val plan = ImportPlan.of(listOf(newer, older), emptyList(), zone)

        assertEquals(listOf(older, newer), plan.items.map { it.file })
    }

    @Test
    fun ownershipIsCarriedToTheItem() {
        val own = file(1, "Sada_2026-11-29_17-37-05.m4a", owned = true)

        assertTrue(ImportPlan.of(listOf(own), emptyList(), zone).items.single().file.ownedByApp)
    }
}
