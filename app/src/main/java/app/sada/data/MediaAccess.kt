package app.sada.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager

enum class FileState { OWNED, FOREIGN, ABSENT, UNKNOWN }

enum class DeleteStep { DIRECT, CONSENT, ROW_ONLY, PERMISSION, FAIL }

object MediaAccess {
    const val PERMISSION = Manifest.permission.READ_MEDIA_AUDIO

    fun granted(context: Context): Boolean = context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    fun needsPermission(ownedByApp: Boolean, granted: Boolean): Boolean = !ownedByApp && !granted

    // An owner MediaStore hides or has cleared counts as another app's, which only ever leads to asking the user
    fun stateOf(visible: Boolean, owner: String?, ownPackage: String): FileState = when {
        !visible -> FileState.ABSENT
        owner == ownPackage -> FileState.OWNED
        else -> FileState.FOREIGN
    }

    // Another app's file missing from the query may only be hidden, so its row stays unless the permission is
    // granted and this pass sees some imported file; right after a grant MediaStore may still answer without it
    fun rowsToDrop(done: List<Recording>, existing: Set<String>, granted: Boolean): List<Recording> {
        val (owned, imported) = done.partition { it.ownedByApp }
        val seesImported = granted && imported.any { it.mediaUri in existing }
        return owned.filter { it.mediaUri !in existing } +
            if (seesImported) imported.filter { it.mediaUri !in existing } else emptyList()
    }

    // Nothing listed while rows that should be visible exist looks like a MediaStore rebuild, not every file gone
    fun trustsSnapshot(existing: Set<String>, done: List<Recording>, granted: Boolean): Boolean =
        existing.isNotEmpty() || done.none { it.ownedByApp || granted }

    fun deleteStep(state: FileState, ownedByApp: Boolean, granted: Boolean): DeleteStep = when (state) {
        FileState.OWNED -> DeleteStep.DIRECT
        FileState.FOREIGN -> DeleteStep.CONSENT
        FileState.ABSENT -> if (needsPermission(ownedByApp, granted)) DeleteStep.PERMISSION else DeleteStep.ROW_ONLY
        FileState.UNKNOWN -> DeleteStep.FAIL
    }
}
