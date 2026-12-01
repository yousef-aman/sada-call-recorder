package app.sada.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaAccessTest {
    private val own = "com.yousefaman.sada"

    private fun row(id: Long, owned: Boolean) = Recording(
        id = id,
        mediaUri = "content://media/external_primary/audio/media/$id",
        fileName = "Sada_$id.m4a",
        startedAt = id,
        status = Status.DONE,
        ownedByApp = owned,
    )

    @Test
    fun onlyAnotherAppsFileWithoutThePermissionNeedsIt() {
        assertFalse(MediaAccess.needsPermission(ownedByApp = true, granted = false))
        assertFalse(MediaAccess.needsPermission(ownedByApp = true, granted = true))
        assertFalse(MediaAccess.needsPermission(ownedByApp = false, granted = true))
        assertTrue(MediaAccess.needsPermission(ownedByApp = false, granted = false))
    }

    @Test
    fun visibleFileOwnedHereIsOwned() {
        assertEquals(FileState.OWNED, MediaAccess.stateOf(visible = true, owner = own, ownPackage = own))
    }

    @Test
    fun anotherOwnerIsForeign() {
        assertEquals(FileState.FOREIGN, MediaAccess.stateOf(visible = true, owner = "app.sada", ownPackage = own))
    }

    @Test
    fun anUnknownOwnerIsNeverTakenForThisApp() {
        // MediaStore hides the owner of a package this app can't see, and clears it after an uninstall
        assertEquals(FileState.FOREIGN, MediaAccess.stateOf(visible = true, owner = null, ownPackage = own))
    }

    @Test
    fun invisibleFileIsAbsent() {
        assertEquals(FileState.ABSENT, MediaAccess.stateOf(visible = false, owner = null, ownPackage = own))
        assertEquals(FileState.ABSENT, MediaAccess.stateOf(visible = false, owner = own, ownPackage = own))
    }

    @Test
    fun reconcileKeepsRowsWhoseFileIsThere() {
        val rows = listOf(row(1, owned = true), row(2, owned = false))
        val existing = rows.map { it.mediaUri }.toSet()

        assertTrue(MediaAccess.rowsToDrop(rows, existing, granted = false).isEmpty())
        assertTrue(MediaAccess.rowsToDrop(rows, existing, granted = true).isEmpty())
    }

    @Test
    fun reconcileDropsAMissingFileMadeHere() {
        val owned = row(1, owned = true)

        assertEquals(listOf(owned), MediaAccess.rowsToDrop(listOf(owned), emptySet(), granted = false))
        assertEquals(listOf(owned), MediaAccess.rowsToDrop(listOf(owned), emptySet(), granted = true))
    }

    @Test
    fun withoutThePermissionAnImportedRowIsKeptEvenIfItsFileIsNotListed() {
        val imported = row(2, owned = false)

        assertTrue(MediaAccess.rowsToDrop(listOf(imported), emptySet(), granted = false).isEmpty())
    }

    @Test
    fun withThePermissionAMissingImportedFileIsDropped() {
        val present = row(2, owned = false)
        val missing = row(3, owned = false)

        assertEquals(listOf(missing), MediaAccess.rowsToDrop(listOf(present, missing), setOf(present.mediaUri), granted = true))
    }

    @Test
    fun aPassThatSeesNoImportedFileAtAllKeepsThemAll() {
        // Right after a grant MediaStore may still answer as if the permission were missing
        val owned = row(1, owned = true)
        val imported = listOf(row(2, owned = false), row(3, owned = false))

        assertTrue(MediaAccess.rowsToDrop(imported, setOf(owned.mediaUri), granted = true).isEmpty())
        assertEquals(listOf(owned), MediaAccess.rowsToDrop(imported + owned, emptySet(), granted = true))
    }

    @Test
    fun anEmptyFolderWhileRowsMadeHereExistIsNotTrusted() {
        // A MediaStore rebuild can answer with nothing for a while; dropping every row on that would lose the list
        val rows = listOf(row(1, owned = true), row(2, owned = true))

        assertFalse(MediaAccess.trustsSnapshot(emptySet(), rows, granted = false))
        assertFalse(MediaAccess.trustsSnapshot(emptySet(), rows, granted = true))
    }

    @Test
    fun anEmptyFolderWhileVisibleImportedRowsExistIsNotTrusted() {
        assertFalse(MediaAccess.trustsSnapshot(emptySet(), listOf(row(2, owned = false)), granted = true))
    }

    @Test
    fun anEmptyFolderIsTrustedWhenNoRowCouldBeListed() {
        assertTrue(MediaAccess.trustsSnapshot(emptySet(), emptyList(), granted = true))
        // Without the permission another app's files never show up, so their absence says nothing
        assertTrue(MediaAccess.trustsSnapshot(emptySet(), listOf(row(2, owned = false)), granted = false))
    }

    @Test
    fun aFolderThatListsAnyFileIsTrusted() {
        val rows = listOf(row(1, owned = true), row(2, owned = true))

        assertTrue(MediaAccess.trustsSnapshot(setOf(rows[0].mediaUri), rows, granted = false))
        assertTrue(MediaAccess.trustsSnapshot(setOf("content://media/external_primary/audio/media/99"), rows, granted = true))
    }

    @Test
    fun ownFileIsDeletedDirectly() {
        assertEquals(DeleteStep.DIRECT, MediaAccess.deleteStep(FileState.OWNED, ownedByApp = true, granted = false))
        assertEquals(DeleteStep.DIRECT, MediaAccess.deleteStep(FileState.OWNED, ownedByApp = false, granted = true))
    }

    @Test
    fun anotherAppsFileNeedsTheUsersConsent() {
        assertEquals(DeleteStep.CONSENT, MediaAccess.deleteStep(FileState.FOREIGN, ownedByApp = false, granted = true))
        assertEquals(DeleteStep.CONSENT, MediaAccess.deleteStep(FileState.FOREIGN, ownedByApp = true, granted = true))
    }

    @Test
    fun aFileKnownToBeGoneOnlyLosesItsRow() {
        assertEquals(DeleteStep.ROW_ONLY, MediaAccess.deleteStep(FileState.ABSENT, ownedByApp = true, granted = false))
        assertEquals(DeleteStep.ROW_ONLY, MediaAccess.deleteStep(FileState.ABSENT, ownedByApp = false, granted = true))
    }

    @Test
    fun anImportedFileThatCannotBeSeenAsksForThePermission() {
        assertEquals(DeleteStep.PERMISSION, MediaAccess.deleteStep(FileState.ABSENT, ownedByApp = false, granted = false))
    }

    @Test
    fun anUnanswerableQueryDeletesNothing() {
        for (owned in listOf(true, false)) {
            for (granted in listOf(true, false)) {
                assertEquals(DeleteStep.FAIL, MediaAccess.deleteStep(FileState.UNKNOWN, owned, granted))
            }
        }
    }
}
