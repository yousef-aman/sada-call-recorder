package app.sada.ui

import android.content.res.Resources
import android.util.Log
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import app.sada.AppContainer
import app.sada.R
import app.sada.data.ImportResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow

sealed interface Notice {
    data class Imported(val result: ImportResult) : Notice
    data object ImportFailed : Notice
    data object NeedsAccess : Notice
    data object DeleteFailed : Notice
}

fun Notice.text(resources: Resources): String = when (this) {
    is Notice.Imported -> {
        val imported = result.imported
        val done = if (imported == 0) {
            resources.getString(R.string.import_none)
        } else {
            resources.getQuantityString(R.plurals.import_done, imported, imported.toString())
        }
        val skipped = result.skipped
        if (skipped == 0) {
            done
        } else {
            resources.getString(R.string.import_result, done, resources.getQuantityString(R.plurals.import_skipped, skipped, skipped.toString()))
        }
    }
    Notice.ImportFailed -> resources.getString(R.string.import_failed)
    Notice.NeedsAccess -> resources.getString(R.string.access_needed)
    Notice.DeleteFailed -> resources.getString(R.string.delete_failed)
}

// The system stops asking after repeated refusals, so a refusal always offers the app's settings
@Composable
fun CollectNotices(notices: Flow<Notice>, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val resources = LocalResources.current
    LaunchedEffect(notices) {
        notices.collect { notice ->
            val needsAccess = notice == Notice.NeedsAccess
            val result = snackbar.showSnackbar(
                message = notice.text(resources),
                actionLabel = if (needsAccess) resources.getString(R.string.access_open_settings) else null,
                duration = if (needsAccess) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) context.openAppSettings()
        }
    }
}

private const val TAG = "SadaImport"

// Runs in the app scope, so leaving the screen doesn't stop an import halfway
suspend fun AppContainer.importEarlierRecordings(): Notice = try {
    val result = appScope.async { repository.importFolder() }.await()
    if (result == null) {
        Notice.ImportFailed
    } else {
        speech.forgetFailures()
        speech.backfill()
        Notice.Imported(result)
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Log.e(TAG, "Import failed", e)
    Notice.ImportFailed
}
