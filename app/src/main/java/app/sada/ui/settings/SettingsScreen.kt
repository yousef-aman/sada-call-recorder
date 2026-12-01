package app.sada.ui.settings

import android.app.LocaleManager
import android.content.Intent
import android.os.LocaleList
import android.os.SystemClock
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.core.net.toUri
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sada.BuildConfig
import app.sada.R
import app.sada.data.RecordingStore
import app.sada.recorder.EngineStartResult
import app.sada.recorder.EngineStartText
import app.sada.ui.AppLinks
import app.sada.ui.Format
import app.sada.ui.lock.AppAuth
import app.sada.ui.CollectNotices
import app.sada.ui.rememberAudioAccessRequest
import app.sada.ui.startSafely
import app.sada.ui.layoutTextDirection
import app.sada.ui.sizeUnits

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenSetup: () -> Unit,
    viewModel: SettingsViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val licenses by viewModel.licenses.collectAsStateWithLifecycle()
    val importing by viewModel.importing.collectAsStateWithLifecycle()
    var showLicenses by rememberSaveable { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val snackbar = remember { SnackbarHostState() }
    val importAccess = rememberAudioAccessRequest { granted -> if (granted) viewModel.importEarlier() else viewModel.importDenied() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    CollectNotices(viewModel.notices, snackbar)

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_back))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            SectionHeader(R.string.settings_section_recording)
            ListItem(
                modifier = Modifier.toggleable(
                    value = state.autoRecord,
                    role = Role.Switch,
                    onValueChange = viewModel::setAutoRecord,
                ),
                headlineContent = { Text(stringResource(R.string.settings_auto_record)) },
                supportingContent = { Text(stringResource(R.string.settings_auto_record_body)) },
                trailingContent = { Switch(checked = state.autoRecord, onCheckedChange = null) },
            )
            AppLockRow(enabled = state.appLock, onChange = viewModel::setAppLock)
            EngineRow(engine = state.engine, onStart = viewModel::startEngine, onClick = onOpenSetup)
            LanguageRow()

            SectionDivider()
            SectionHeader(R.string.settings_section_storage)
            ValueRow(R.string.settings_storage_count, state.storage?.count?.toString())
            val units = sizeUnits()
            ValueRow(R.string.settings_storage_size, state.storage?.let { Format.size(it.totalBytes, units) })
            ValueRow(
                label = R.string.settings_storage_free,
                value = state.freeBytes?.let { Format.size(it, units) },
                supporting = state.freeBytes?.let { stringResource(R.string.settings_storage_hours, StorageHours.format(it)) },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_storage_folder)) },
                supportingContent = { Text(Format.ltr(RecordingStore.RELATIVE_PATH)) },
            )
            ListItem(
                modifier = Modifier.clickable(enabled = !importing, onClick = importAccess),
                headlineContent = { Text(stringResource(R.string.import_title)) },
                supportingContent = { Text(stringResource(R.string.import_body)) },
                trailingContent = if (importing) {
                    { CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp) }
                } else {
                    null
                },
            )

            SectionDivider()
            SectionHeader(R.string.settings_section_about)
            EchoLogo(modifier = Modifier.align(Alignment.CenterHorizontally))
            VersionRow()
            ListItem(
                modifier = Modifier.clickable {
                    viewModel.loadLicenses()
                    showLicenses = true
                },
                headlineContent = { Text(stringResource(R.string.settings_licenses)) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
            )
            LinkRow(R.string.settings_credit, AppLinks.DEVELOPER_HOST, AppLinks.DEVELOPER_URL)
            LinkRow(R.string.settings_source, AppLinks.SOURCE_PATH, AppLinks.SOURCE_URL)
        }
    }

    if (showLicenses) {
        LicensesDialog(licenses = licenses, onDismiss = { showLicenses = false })
    }
}

@Composable
private fun VersionRow() {
    val context = LocalContext.current
    val resources = LocalResources.current
    var taps by remember { mutableStateOf(TapState()) }
    var toast by remember { mutableStateOf<Toast?>(null) }

    fun show(text: String) {
        toast?.cancel()
        toast = Toast.makeText(context, text, Toast.LENGTH_SHORT).also { it.show() }
    }

    ValueRow(
        label = R.string.settings_version,
        value = BuildConfig.VERSION_NAME,
        modifier = Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
        ) {
            val result = DeveloperTaps.tap(taps, SystemClock.elapsedRealtime())
            taps = result.state
            when (val event = result.event) {
                TapEvent.None -> Unit
                is TapEvent.StepsAway -> show(
                    resources.getQuantityString(
                        R.plurals.settings_developer_steps,
                        event.steps,
                        event.steps.toString(),
                    ),
                )
                TapEvent.AlreadyDeveloper -> show(resources.getString(R.string.settings_developer_done))
            }
        },
    )
}

@Composable
private fun LanguageRow() {
    val context = LocalContext.current
    val locales = remember(context) { context.getSystemService(LocaleManager::class.java) }
    val current = locales.applicationLocales
    val selected = AppLanguage.selected(if (current.isEmpty) null else current[0].language)
    var choosing by remember { mutableStateOf(false) }
    ListItem(
        modifier = Modifier.clickable { choosing = true },
        headlineContent = { Text(stringResource(R.string.settings_language)) },
        supportingContent = { Text(languageLabel(selected)) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
    )
    if (!choosing) return
    AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text(stringResource(R.string.settings_language)) },
        text = {
            Column(modifier = Modifier.selectableGroup()) {
                for (tag in AppLanguage.TAGS) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = tag == selected, role = Role.RadioButton) {
                                choosing = false
                                // The system restarts the screen in the new language and remembers it per app
                                if (tag != selected) {
                                    locales.applicationLocales =
                                        if (tag == AppLanguage.SYSTEM) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
                                }
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = tag == selected, onClick = null)
                        Text(languageLabel(tag), modifier = Modifier.padding(start = 16.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { choosing = false }) { Text(stringResource(R.string.settings_close)) } },
    )
}

@Composable
private fun languageLabel(tag: String): String =
    AppLanguage.nativeName(tag) ?: stringResource(R.string.settings_language_system)

@Composable
private fun AppLockRow(enabled: Boolean, onChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    // Re-read on every composition: the screen lock can be set while the app is open
    val secure = AppAuth.isDeviceSecure(context)
    ListItem(
        modifier = Modifier.toggleable(
            value = enabled,
            enabled = secure,
            role = Role.Switch,
            onValueChange = { on ->
                if (!on) onChange(false) else AppAuth.authenticate(context) { ok -> if (ok) onChange(true) }
            },
        ),
        headlineContent = { Text(stringResource(R.string.settings_lock)) },
        supportingContent = {
            Text(stringResource(if (secure) R.string.settings_lock_body else R.string.settings_lock_needs_screen_lock))
        },
        trailingContent = { Switch(checked = enabled && secure, onCheckedChange = null, enabled = secure) },
    )
}

@Composable
private fun LinkRow(@StringRes title: Int, display: String, url: String) {
    val context = LocalContext.current
    ListItem(
        modifier = Modifier.clickable { context.startSafely(Intent(Intent.ACTION_VIEW, url.toUri())) },
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(Format.ltr(display)) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
    )
}

@Composable
private fun SectionHeader(@StringRes title: Int) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(modifier = Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun ValueRow(@StringRes label: Int, value: String?, modifier: Modifier = Modifier, supporting: String? = null) {
    ListItem(
        modifier = modifier,
        headlineContent = { Text(stringResource(label)) },
        supportingContent = supporting?.let { text -> { Text(text) } },
        trailingContent = {
            Text(
                text = value.orEmpty(),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
}

@Composable
private fun EngineRow(engine: EngineState, onStart: () -> Unit, onClick: () -> Unit) {
    val running = engine.running == true
    val tint = if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    // The last attempt's result explains a stop, and means nothing while the engine runs
    val reason = engine.lastResult?.takeIf { !running && it != EngineStartResult.RUNNING }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(stringResource(R.string.settings_engine)) },
        supportingContent = {
            when (engine.running) {
                null -> Unit
                true -> Text(stringResource(R.string.settings_engine_running), color = tint)
                false -> Column {
                    Text(stringResource(R.string.settings_engine_stopped), color = tint)
                    if (reason != null) {
                        Text(
                            text = stringResource(EngineStartText.of(reason)),
                            style = MaterialTheme.typography.bodySmall.copy(textDirection = layoutTextDirection()),
                        )
                    }
                }
            }
        },
        trailingContent = {
            when {
                running -> Icon(Icons.Default.CheckCircle, contentDescription = null, tint = tint)
                engine.starting -> CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                engine.running == false -> FilledTonalButton(onClick = onStart) {
                    Text(stringResource(R.string.settings_engine_start))
                }
            }
        },
    )
}

@Composable
private fun LicensesDialog(licenses: List<LicenseSection>?, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_licenses)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.settings_licenses_intro), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(16.dp))
                if (licenses == null) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    }
                } else {
                    licenses.forEach { section ->
                        Text(
                            text = stringResource(section.title),
                            style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Ltr),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = section.text,
                            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_close)) }
        },
    )
}
