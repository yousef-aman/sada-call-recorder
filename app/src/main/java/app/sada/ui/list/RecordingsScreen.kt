package app.sada.ui.list

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sada.R
import app.sada.data.Direction
import app.sada.data.MediaAccess
import app.sada.data.Recording
import app.sada.ui.Format
import app.sada.ui.currentLocale
import app.sada.speech.TalkShare
import app.sada.ui.player.PlayerSheet
import app.sada.ui.player.TalkChip
import app.sada.ui.CollectNotices
import app.sada.ui.rememberAudioAccessRequest
import app.sada.ui.startSafely
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.util.Locale

private const val SHARE_MIME = "audio/mp4"
private const val TAG = "SadaRecordingsScreen"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordingsScreen(
    onOpenSettings: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenMonthly: () -> Unit,
    viewModel: RecordingsViewModel = viewModel(),
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val list by viewModel.list.collectAsStateWithLifecycle()
    val warning by viewModel.warning.collectAsStateWithLifecycle()
    val searching by viewModel.searching.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val player by viewModel.player.collectAsStateWithLifecycle()
    val speech by viewModel.speech.collectAsStateWithLifecycle()
    val canReadAll by viewModel.canReadAll.collectAsStateWithLifecycle()
    val importCard by viewModel.importCard.collectAsStateWithLifecycle()
    val importing by viewModel.importing.collectAsStateWithLifecycle()
    val consent by viewModel.consentRequest.collectAsStateWithLifecycle()
    val monthlyDot by viewModel.monthlyDot.collectAsStateWithLifecycle()
    val activeSince by viewModel.activeSince.collectAsStateWithLifecycle()
    val deleting by viewModel.deleting.collectAsStateWithLifecycle()
    val milestone by viewModel.milestone.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val milestoneText = milestone?.let { pluralStringResource(R.plurals.list_milestone, it, String.format(Locale.US, "%,d", it)) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val importAccess = rememberAudioAccessRequest { granted -> if (granted) viewModel.importEarlier() else viewModel.importDenied() }
    val playerAccess = rememberAudioAccessRequest(viewModel::onPlayerAccess)
    // Saved with the activity, so the answer still finds its row if the process dies behind the system dialog
    var consentFor by rememberSaveable { mutableStateOf<Long?>(null) }
    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        consentFor?.let { viewModel.onDeleteConsent(it, result.resultCode == Activity.RESULT_OK) }
        consentFor = null
    }

    LaunchedEffect(consent) {
        val request = consent ?: return@LaunchedEffect
        consentFor = request.id
        consentLauncher.launch(IntentSenderRequest.Builder(request.sender).build())
        viewModel.consentShown()
    }
    CollectNotices(viewModel.notices, snackbar)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    // A recording is a private call, so its audio must not continue while the app is in the background; rotation only recreates the activity
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) viewModel.pausePlayback()
    }
    BackHandler(enabled = searching) { viewModel.closeSearch() }
    LaunchedEffect(milestone) {
        val shown = milestone ?: return@LaunchedEffect
        viewModel.milestoneShown(shown)
        // The snackbar outlives this effect, which restarts once the milestone is cleared
        snackbarScope.launch { snackbar.showSnackbar(milestoneText.orEmpty()) }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            RecordingsTopBar(
                searching = searching,
                query = query,
                onQueryChange = viewModel::setQuery,
                onOpenSearch = viewModel::openSearch,
                onCloseSearch = viewModel::closeSearch,
                onOpenSettings = onOpenSettings,
                onOpenMonthly = onOpenMonthly,
                monthlyDot = monthlyDot,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        val direction = LocalLayoutDirection.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = padding.calculateStartPadding(direction),
                    top = padding.calculateTopPadding(),
                    end = padding.calculateEndPadding(direction),
                )
                .consumeWindowInsets(padding)
                .imePadding(),
        ) {
            AnimatedVisibility(visible = warning != Warning.NONE) {
                WarningBanner(onFix = { if (warning == Warning.AUTO_RECORD) onOpenSettings() else onOpenSetup() })
            }
            AnimatedVisibility(visible = importCard) {
                ImportCard(importing = importing, onImport = importAccess, onDismiss = viewModel::dismissImportCard)
            }
            val bottom = padding.calculateBottomPadding()
            activeSince?.let { RecordingNowRow(sinceElapsed = it) }
            Box(modifier = Modifier.weight(1f)) {
                when {
                    !list.loaded -> Unit
                    !list.hasRecordings -> EmptyState(
                        icon = painterResource(R.drawable.ic_mic),
                        title = stringResource(R.string.list_empty_title),
                        body = stringResource(R.string.list_empty_body),
                        bottomPadding = bottom,
                    )
                    list.groups.isEmpty() -> EmptyState(
                        icon = rememberVectorPainter(Icons.Default.Search),
                        title = stringResource(R.string.list_no_results),
                        body = null,
                        bottomPadding = bottom,
                    )
                    else -> RecordingsList(
                        groups = list.groups,
                        canReadAll = canReadAll,
                        contentPadding = PaddingValues(bottom = bottom + 8.dp),
                        deleting = deleting,
                        onSelect = viewModel::select,
                    )
                }
            }
        }
    }

    selected?.let { recording ->
        PlayerSheet(
            recording = recording,
            state = player,
            speech = speech,
            onToggle = viewModel::togglePlayback,
            onSeek = viewModel::seekTo,
            onCycleSpeed = viewModel::cycleSpeed,
            onSetMode = viewModel::setListenMode,
            onShare = { context.shareRecording(recording) },
            onDelete = { viewModel.delete(recording) },
            onRemove = { viewModel.removeFromList(recording) },
            onAllowAccess = playerAccess,
            onDismiss = viewModel::closePlayer,
        )
    }
}

@Composable
fun recordingTitle(recording: Recording): String =
    recording.contactName?.takeIf { it.isNotBlank() }
        ?: recording.number?.takeIf { it.isNotBlank() }?.let(Format::ltr)
        ?: stringResource(R.string.list_unknown_number)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordingsTopBar(
    searching: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMonthly: () -> Unit,
    monthlyDot: Boolean,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    if (searching) {
        TopAppBar(
            navigationIcon = {
                IconButton(onClick = onCloseSearch) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.list_search_close),
                    )
                }
            },
            title = { SearchField(query = query, onQueryChange = onQueryChange) },
            actions = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.list_search_clear))
                    }
                }
            },
            scrollBehavior = scrollBehavior,
        )
    } else {
        TopAppBar(
            title = { Text(stringResource(R.string.app_name)) },
            actions = {
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Default.Search, contentDescription = stringResource(R.string.list_search))
                }
                IconButton(onClick = onOpenMonthly) {
                    BadgedBox(badge = { if (monthlyDot) Badge() }) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = stringResource(
                                if (monthlyDot) R.string.monthly_open_new else R.string.monthly_title,
                            ),
                        )
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.list_settings))
                }
            },
            scrollBehavior = scrollBehavior,
        )
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
        textStyle = MaterialTheme.typography.bodyLarge,
        placeholder = { Text(stringResource(R.string.list_search_hint), style = MaterialTheme.typography.bodyLarge) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
private fun WarningBanner(onFix: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.list_warning),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onFix,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.onErrorContainer),
            ) {
                Text(stringResource(R.string.list_warning_fix))
            }
        }
    }
}

@Composable
private fun ImportCard(importing: Boolean, onImport: () -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 4.dp)) {
            Text(
                text = stringResource(R.string.import_card_title),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(end = 8.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss, enabled = !importing) {
                    Text(stringResource(R.string.import_card_dismiss))
                }
                if (importing) {
                    CircularProgressIndicator(modifier = Modifier.padding(horizontal = 20.dp).size(24.dp), strokeWidth = 2.dp)
                } else {
                    TextButton(onClick = onImport) {
                        Text(stringResource(R.string.import_card_action))
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingsList(
    groups: List<DayGroup>,
    canReadAll: Boolean,
    contentPadding: PaddingValues,
    deleting: Set<Long>,
    onSelect: (Recording) -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = contentPadding) {
        groups.forEach { group ->
            stickyHeader(key = "day-${group.date}", contentType = "header") {
                DayHeader(group)
            }
            items(group.items, key = { it.id }, contentType = { "recording" }) { recording ->
                val dying = recording.id in deleting
                RecordingRow(
                    recording = recording,
                    zone = zone,
                    needsAccess = MediaAccess.needsPermission(recording.ownedByApp, canReadAll),
                    // A row on its way out would reopen the player on a file being deleted
                    enabled = !dying,
                    onClick = { onSelect(recording) },
                    modifier = Modifier.animateItem().deleteEcho(dying),
                )
            }
        }
    }
}

@Composable
private fun DayHeader(group: DayGroup) {
    val label = when (group.bucket) {
        DayBucket.TODAY -> stringResource(R.string.list_today)
        DayBucket.YESTERDAY -> stringResource(R.string.list_yesterday)
        DayBucket.OLDER -> Format.day(group.date, currentLocale())
    }
    Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
private fun RecordingRow(
    recording: Recording,
    zone: ZoneId,
    needsAccess: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ListItem(
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        leadingContent = { DirectionBadge(recording.direction) },
        headlineContent = {
            Text(recordingTitle(recording), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = {
            Column {
                Text(
                    stringResource(
                        R.string.list_row_details,
                        Format.time(recording.startedAt, zone, currentLocale()),
                        Format.duration(recording.durationMs),
                    ),
                )
                if (MarathonCall.isMarathon(recording.durationMs)) MarathonBadge(Modifier.padding(top = 4.dp))
            }
        },
        trailingContent = when {
            needsAccess -> {
                {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = stringResource(R.string.list_needs_access),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            else -> TalkShare.of(recording.youSpeechMs, recording.themSpeechMs)?.let { share -> { TalkChip(share) } }
        },
    )
}

@Composable
private fun DirectionBadge(direction: Direction) {
    val colors = MaterialTheme.colorScheme
    val (painter, description) = when (direction) {
        Direction.INCOMING -> painterResource(R.drawable.ic_call_received) to R.string.list_direction_incoming
        Direction.OUTGOING -> painterResource(R.drawable.ic_call_made) to R.string.list_direction_outgoing
        Direction.UNKNOWN -> rememberVectorPainter(Icons.Default.Call) to R.string.list_direction_unknown
    }
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(colors.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painter,
            contentDescription = stringResource(description),
            tint = colors.onSecondaryContainer,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun EmptyState(icon: Painter, title: String, body: String?, bottomPadding: Dp) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 32.dp, end = 32.dp, bottom = bottomPadding + 48.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(colors.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = colors.onSecondaryContainer, modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )
        if (body != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun Context.shareRecording(recording: Recording) {
    val uri = recording.mediaUri.toUri()
    val send = Intent(Intent.ACTION_SEND).apply {
        type = SHARE_MIME
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(recording.fileName, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        startSafely(Intent.createChooser(send, getString(R.string.player_share_title)))
    } catch (e: SecurityException) {
        // Granting another app a file this app can't read itself is refused
        Log.w(TAG, "Share refused", e)
    }
}
