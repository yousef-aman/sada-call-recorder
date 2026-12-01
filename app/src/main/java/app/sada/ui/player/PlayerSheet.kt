package app.sada.ui.player

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sada.R
import app.sada.data.Recording
import app.sada.speech.TalkShare
import app.sada.ui.Format
import app.sada.ui.currentLocale
import app.sada.ui.list.MarathonBadge
import app.sada.ui.list.MarathonCall
import app.sada.ui.list.recordingTitle
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

private val PlayButtonSize = 72.dp
private val ThumbHeight = 44.dp

// The slider's track runs between the centres of its thumb at both ends, which the lanes must match
internal val ThumbWidth = 4.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSheet(
    recording: Recording,
    state: PlayerState,
    speech: SpeechState,
    onToggle: () -> Unit,
    onSeek: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
    onSetMode: (ListenMode) -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onRemove: () -> Unit,
    onAllowAccess: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    // Read through a State so the lanes get the same lambda on every position tick
    val positionMs by rememberUpdatedState(state.positionMs)
    // Finish the dismiss animation before the sheet leaves composition
    val hideThen: (() -> Unit) -> Unit = { action ->
        scope.launch { sheetState.hide() }.invokeOnCompletion { action() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Header(recording)
            Spacer(Modifier.height(24.dp))
            when (state.error) {
                // Only the row goes and the file is never touched, so removal needs no confirmation
                PlayerError.MISSING -> ErrorCard(R.string.player_missing) {
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { hideThen(onRemove) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text(stringResource(R.string.player_remove))
                    }
                }
                PlayerError.NO_ACCESS -> ErrorCard(R.string.player_needs_access) {
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onAllowAccess, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.player_allow_access))
                    }
                    TextButton(
                        onClick = { hideThen(onRemove) },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer),
                    ) {
                        Text(stringResource(R.string.player_remove))
                    }
                }
                PlayerError.UNPLAYABLE -> {
                    ErrorCard(R.string.player_unplayable)
                    Spacer(Modifier.height(28.dp))
                    Actions(onShare = onShare, onDelete = { confirmDelete = true })
                }
                null -> {
                    val durationMs = if (state.durationMs > 0) state.durationMs else recording.durationMs
                    // The time bar and playback buttons don't mirror in RTL
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Progress(state = state, durationMs = durationMs, onSeek = onSeek)
                    }
                    Spacer(Modifier.height(8.dp))
                    SpeechLanes(
                        state = speech,
                        themLabel = recording.contactName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.talk_them),
                        positionMs = { positionMs },
                        durationMs = durationMs,
                        onSeek = onSeek,
                    )
                    val share = (speech as? SpeechState.Ready)?.profile?.let { TalkShare.of(it.youSpeechMs, it.themSpeechMs) }
                    if (share != null) {
                        Spacer(Modifier.height(16.dp))
                        TalkSummary(share)
                    }
                    Spacer(Modifier.height(16.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Controls(state = state, onToggle = onToggle, onCycleSpeed = onCycleSpeed)
                    }
                    Spacer(Modifier.height(16.dp))
                    ListenModes(mode = state.mode, enabled = state.durationMs > 0, onSelect = onSetMode)
                    Spacer(Modifier.height(24.dp))
                    Actions(onShare = onShare, onDelete = { confirmDelete = true })
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Default.Delete, contentDescription = null) },
            title = { Text(stringResource(R.string.player_delete_title)) },
            text = { Text(stringResource(R.string.player_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        hideThen(onDelete)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.player_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.player_cancel))
                }
            },
        )
    }
}

@Composable
private fun Header(recording: Recording) {
    val zone = remember { ZoneId.systemDefault() }
    val locale = currentLocale()
    val date = Instant.ofEpochMilli(recording.startedAt).atZone(zone).toLocalDate()
    Text(
        text = recordingTitle(recording),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.player_when, Format.day(date, locale), Format.time(recording.startedAt, zone, locale)),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    if (MarathonCall.isMarathon(recording.durationMs)) {
        Spacer(Modifier.height(8.dp))
        MarathonBadge()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Progress(state: PlayerState, durationMs: Long, onSeek: (Long) -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val ready = state.durationMs > 0
    val shownMs = dragging?.toLong() ?: state.positionMs
    Slider(
        value = shownMs.toFloat(),
        onValueChange = { dragging = it },
        onValueChangeFinished = {
            dragging?.let { onSeek(it.toLong()) }
            dragging = null
        },
        valueRange = 0f..durationMs.coerceAtLeast(1).toFloat(),
        enabled = ready,
        thumb = {
            Box(
                modifier = Modifier
                    .size(ThumbWidth, ThumbHeight)
                    .background(
                        if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                        CircleShape,
                    ),
            )
        },
        modifier = Modifier.fillMaxWidth(),
    )
    Row(modifier = Modifier.fillMaxWidth()) {
        TimeLabel(Format.duration(shownMs))
        Spacer(Modifier.weight(1f))
        TimeLabel(Format.duration(durationMs))
    }
}

@Composable
private fun TimeLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Controls(state: PlayerState, onToggle: () -> Unit, onCycleSpeed: () -> Unit) {
    val speedDescription = stringResource(R.string.player_speed_description)
    val speedText = stringResource(R.string.player_speed, Speeds.label(state.speed))
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        FilledIconButton(
            onClick = onToggle,
            enabled = state.durationMs > 0,
            shape = CircleShape,
            modifier = Modifier.size(PlayButtonSize),
        ) {
            if (state.playing) {
                Icon(
                    painter = painterResource(R.drawable.ic_pause),
                    contentDescription = stringResource(R.string.player_pause),
                    modifier = Modifier.size(36.dp),
                )
            } else {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.player_play),
                    modifier = Modifier.size(36.dp),
                )
            }
        }
        FilledTonalButton(
            onClick = onCycleSpeed,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .defaultMinSize(minWidth = 72.dp)
                .semantics {
                    contentDescription = speedDescription
                    stateDescription = speedText
                },
        ) {
            Text(text = speedText, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
        }
    }
}

@Composable
private fun ListenModes(mode: ListenMode, enabled: Boolean, onSelect: (ListenMode) -> Unit) {
    val description = stringResource(R.string.talk_listen_to)
    val modes = ListenMode.entries
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = description },
    ) {
        modes.forEachIndexed { index, entry ->
            SegmentedButton(
                selected = entry == mode,
                onClick = { onSelect(entry) },
                shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                enabled = enabled,
                label = {
                    Text(
                        text = stringResource(
                            when (entry) {
                                ListenMode.BOTH -> R.string.talk_both
                                ListenMode.YOU -> R.string.talk_you
                                ListenMode.THEM -> R.string.talk_them
                            },
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}

@Composable
private fun Actions(onShare: () -> Unit, onDelete: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.player_share))
        }
        OutlinedButton(
            onClick = onDelete,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.player_delete))
        }
    }
}

@Composable
private fun ErrorCard(@StringRes message: Int, action: (@Composable () -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = colors.errorContainer, contentColor = colors.onErrorContainer),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(32.dp))
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(message),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            action?.invoke()
        }
    }
}
