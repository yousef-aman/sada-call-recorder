package app.sada.ui.list

import android.app.Application
import android.content.IntentSender
import android.util.Log
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.sada.SadaApp
import app.sada.data.DeleteOutcome
import app.sada.data.MediaAccess
import app.sada.data.Recording
import app.sada.recorder.CallRecordingService
import app.sada.ui.Notice
import app.sada.ui.importEarlierRecordings
import app.sada.ui.monthly.MonthPicker
import app.sada.ui.player.ListenMode
import app.sada.ui.player.PlayerController
import app.sada.ui.player.PlayerError
import app.sada.ui.player.PlayerState
import app.sada.ui.player.SpeechState
import app.sada.ui.setup.Requirements
import app.sada.ui.setup.SetupStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

enum class Warning { NONE, SETUP, AUTO_RECORD }

class ConsentRequest(val id: Long, val sender: IntentSender)

data class ListState(
    val loaded: Boolean = false,
    val hasRecordings: Boolean = false,
    val groups: List<DayGroup> = emptyList(),
    val count: Int = 0,
)

class RecordingsViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as SadaApp).container
    private val controller = PlayerController(app)

    private val starter = container.engineStarter
    // Assume the engine is running until asked, so the warning bar doesn't flash on every open
    private val setup = MutableStateFlow(Requirements.read(app, engineRunning = true))
    private val autoRecord = MutableStateFlow(container.prefs.autoRecord)
    private val today = MutableStateFlow(LocalDate.now())
    private val monthlyOpened = MutableStateFlow(container.prefs.monthlyOpened)
    private val mutableQuery = MutableStateFlow("")
    private val mutableSearching = MutableStateFlow(false)
    private val mutableSelected = MutableStateFlow<Recording?>(null)
    private val mutableSpeech = MutableStateFlow<SpeechState>(SpeechState.Loading)
    private var speechJob: Job? = null
    private val mutableDeleting = MutableStateFlow<Set<Long>>(emptySet())
    private val mutableMilestone = MutableStateFlow<Int?>(null)
    private val audioAccess = MutableStateFlow(MediaAccess.granted(app))
    private val importPending = MutableStateFlow(container.prefs.importCardPending)
    private val folderHasFiles = MutableStateFlow<Boolean?>(null)
    private val mutableImporting = MutableStateFlow(false)
    private val mutableConsent = MutableStateFlow<ConsentRequest?>(null)
    private val noticeChannel = Channel<Notice>(Channel.BUFFERED)
    private var folderCheck: Job? = null

    val query: StateFlow<String> = mutableQuery.asStateFlow()
    val searching: StateFlow<Boolean> = mutableSearching.asStateFlow()
    val selected: StateFlow<Recording?> = mutableSelected.asStateFlow()
    val player: StateFlow<PlayerState> = controller.state
    val speech: StateFlow<SpeechState> = mutableSpeech.asStateFlow()
    val activeSince: StateFlow<Long?> = CallRecordingService.activeSince
    val deleting: StateFlow<Set<Long>> = mutableDeleting.asStateFlow()
    val milestone: StateFlow<Int?> = mutableMilestone.asStateFlow()
    val canReadAll: StateFlow<Boolean> = audioAccess.asStateFlow()
    val importing: StateFlow<Boolean> = mutableImporting.asStateFlow()
    val consentRequest: StateFlow<ConsentRequest?> = mutableConsent.asStateFlow()
    val notices: Flow<Notice> = noticeChannel.receiveAsFlow()

    val warning: StateFlow<Warning> = combine(setup, autoRecord, ::warningOf)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), warningOf(setup.value, autoRecord.value))

    val list: StateFlow<ListState> = combine(container.repository.observe(), mutableQuery, today) { items, query, day ->
        ListState(
            loaded = true,
            hasRecordings = items.isNotEmpty(),
            count = items.size,
            groups = DayGrouping.group(items.filter { SearchNormalizer.matches(it, query) }, day, ZoneId.systemDefault()),
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ListState())

    val importCard: StateFlow<Boolean> = combine(importPending, list, folderHasFiles) { pending, items, files ->
        // Once recordings show up the suggestion is spent, even if they're deleted later
        if (ImportSuggestion.consumed(pending, items)) dismissImportCard()
        ImportSuggestion.show(pending, items, files)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    val monthlyDot: StateFlow<Boolean> = combine(container.repository.observe(), today, monthlyOpened) { items, day, opened ->
        MonthPicker.showDot(day, MonthPicker.months(items, ZoneId.systemDefault()), opened)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    init {
        viewModelScope.launch { starter.starting.collect { if (!it) checkEngine() } }
        viewModelScope.launch {
            container.repository.observe().map { it.size }.distinctUntilChanged().collect { count ->
                Milestones.toShow(count, container.prefs.shownMilestones)?.let { mutableMilestone.value = it }
            }
        }
    }

    fun milestoneShown(milestone: Int) {
        container.prefs.shownMilestones = container.prefs.shownMilestones + Milestones.reachedUpTo(milestone)
        mutableMilestone.value = null
    }

    // The engine, permissions and key may change outside this screen, and the day may change while the app is open
    fun refresh() {
        setup.update { Requirements.read(getApplication(), it.engineRunning) }
        autoRecord.value = container.prefs.autoRecord
        today.value = LocalDate.now()
        monthlyOpened.value = container.prefs.monthlyOpened
        viewModelScope.launch { checkEngine() }
        val wasGranted = audioAccess.value
        audioAccess.value = MediaAccess.granted(getApplication())
        // Access granted from the app's settings page arrives here, not through the permission result
        if (audioAccess.value && !wasGranted) {
            container.speech.forgetFailures()
            if (player.value.error == PlayerError.NO_ACCESS) mutableSelected.value?.let(::select)
        }
        importPending.value = container.prefs.importCardPending
        if (importPending.value) checkFolder()
        container.speech.backfill()
    }

    private fun checkFolder() {
        folderCheck?.cancel()
        folderCheck = viewModelScope.launch {
            folderHasFiles.value = try {
                container.repository.hasFilesToImport()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Folder check failed", e)
                null
            }
        }
    }

    private suspend fun checkEngine() {
        val running = starter.isRunning()
        setup.update { Requirements.read(getApplication(), running) }
    }

    fun openSearch() {
        mutableSearching.value = true
    }

    fun closeSearch() {
        mutableSearching.value = false
        mutableQuery.value = ""
    }

    fun setQuery(text: String) {
        mutableQuery.value = text
    }

    fun select(recording: Recording) {
        mutableSelected.value = recording
        speechJob?.cancel()
        if (MediaAccess.needsPermission(recording.ownedByApp, MediaAccess.granted(getApplication()))) {
            controller.showNoAccess()
            mutableSpeech.value = SpeechState.Unavailable
            return
        }
        controller.load(recording.mediaUri.toUri())
        mutableSpeech.value = SpeechState.Loading
        speechJob = viewModelScope.launch {
            val profile = container.speech.profile(recording)
            mutableSpeech.value = if (profile != null) SpeechState.Ready(profile) else SpeechState.Unavailable
        }
    }

    fun closePlayer() {
        mutableSelected.value = null
        controller.release()
        speechJob?.cancel()
        speechJob = null
    }

    fun togglePlayback() = controller.toggle()

    fun pausePlayback() = controller.pause()

    fun seekTo(ms: Long) = controller.seekTo(ms)

    fun cycleSpeed() = controller.cycleSpeed()

    fun setListenMode(mode: ListenMode) = controller.setMode(mode)

    fun delete(recording: Recording) {
        closePlayer()
        // Only a file Sada owns goes without a system dialog, so only its row plays the delete echo first
        val echo = recording.ownedByApp
        viewModelScope.launch {
            // Finishes in the app scope, so a screen change doesn't leave a file deleted with its row still listed
            val outcome = try {
                container.appScope.async {
                    withDeleteEcho(recording.id, echo, DeleteEcho::staysFaded) { container.repository.delete(recording) }
                }.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Delete failed", e)
                DeleteOutcome.Failed
            }
            when (outcome) {
                DeleteOutcome.Deleted -> Unit
                is DeleteOutcome.NeedsConsent -> mutableConsent.value = ConsentRequest(recording.id, outcome.request)
                DeleteOutcome.NeedsPermission -> noticeChannel.send(Notice.NeedsAccess)
                DeleteOutcome.Failed -> noticeChannel.send(Notice.DeleteFailed)
            }
        }
    }

    fun consentShown() {
        mutableConsent.value = null
    }

    // The system dialog already deleted the file when the user agreed; only the row is left
    fun onDeleteConsent(id: Long, approved: Boolean) {
        if (!approved) return
        container.appScope.launch(logDeleteFailure) {
            if (!container.repository.finishConsentedDelete(id)) noticeChannel.send(Notice.DeleteFailed)
        }
    }

    fun removeFromList(recording: Recording) {
        closePlayer()
        container.appScope.launch(logDeleteFailure) {
            withDeleteEcho(recording.id, echo = true, staysFaded = { true }) { container.repository.removeFromList(recording.id) }
        }
    }

    private suspend fun <T> withDeleteEcho(id: Long, echo: Boolean, staysFaded: (T) -> Boolean, action: suspend () -> T): T {
        if (!echo) return action()
        mutableDeleting.update { it + id }
        var faded = false
        try {
            delay(DELETE_ANIMATION_MS.toLong())
            return action().also { faded = staysFaded(it) }
        } finally {
            if (!faded) mutableDeleting.update { it - id }
        }
    }

    fun onPlayerAccess(granted: Boolean) {
        if (!granted) {
            noticeChannel.trySend(Notice.NeedsAccess)
            return
        }
        accessGranted()
        mutableSelected.value?.let(::select)
    }

    fun importEarlier() {
        if (mutableImporting.value) return
        mutableImporting.value = true
        audioAccess.value = MediaAccess.granted(getApplication())
        viewModelScope.launch {
            val notice = try {
                container.importEarlierRecordings()
            } finally {
                mutableImporting.value = false
            }
            if (notice is Notice.Imported) dismissImportCard()
            noticeChannel.send(notice)
        }
    }

    fun importDenied() {
        noticeChannel.trySend(Notice.NeedsAccess)
    }

    fun dismissImportCard() {
        container.prefs.importCardPending = false
        importPending.value = false
    }

    private fun accessGranted() {
        audioAccess.value = MediaAccess.granted(getApplication())
        container.speech.forgetFailures()
        container.speech.backfill()
    }

    override fun onCleared() {
        controller.release()
    }

    private fun warningOf(status: SetupStatus, autoRecord: Boolean): Warning = when {
        !status.complete -> Warning.SETUP
        !autoRecord -> Warning.AUTO_RECORD
        else -> Warning.NONE
    }

    private companion object {
        const val TAG = "SadaRecordings"
        const val STOP_TIMEOUT_MS = 5_000L
        val logDeleteFailure = CoroutineExceptionHandler { _, e -> Log.e(TAG, "Delete failed", e) }
    }
}
