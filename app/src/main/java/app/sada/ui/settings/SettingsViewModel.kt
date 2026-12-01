package app.sada.ui.settings

import android.app.Application
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.sada.R
import app.sada.SadaApp
import app.sada.recorder.EngineStartResult
import app.sada.recorder.EngineStartService
import app.sada.recorder.EngineStartTrigger
import app.sada.ui.Notice
import app.sada.ui.importEarlierRecordings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

data class LicenseSection(@param:StringRes val title: Int, val text: String)

data class Storage(val count: Int, val totalBytes: Long)

data class EngineState(val running: Boolean? = null, val starting: Boolean = false, val lastResult: EngineStartResult? = null)

data class SettingsState(
    val autoRecord: Boolean,
    val appLock: Boolean = false,
    val engine: EngineState = EngineState(),
    val storage: Storage? = null,
    val freeBytes: Long? = null,
)

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as SadaApp).container
    private val starter = container.engineStarter
    private val autoRecord = MutableStateFlow(container.prefs.autoRecord)
    private val appLock = MutableStateFlow(container.prefs.appLock)
    private val engineRunning = MutableStateFlow<Boolean?>(null)
    private val engine = combine(engineRunning, starter.starting, starter.lastResult, ::EngineState)
    private val freeBytes = MutableStateFlow<Long?>(null)
    private val mutableLicenses = MutableStateFlow<List<LicenseSection>?>(null)
    private val mutableImporting = MutableStateFlow(false)
    private val noticeChannel = Channel<Notice>(Channel.BUFFERED)

    val licenses: StateFlow<List<LicenseSection>?> = mutableLicenses.asStateFlow()
    val importing: StateFlow<Boolean> = mutableImporting.asStateFlow()
    val notices: Flow<Notice> = noticeChannel.receiveAsFlow()

    val state: StateFlow<SettingsState> = combine(
        autoRecord,
        appLock,
        engine,
        container.repository.observe().map { items -> Storage(items.size, items.sumOf { it.sizeBytes }) },
        freeBytes,
    ) { auto, lock, engineState, storage, free -> SettingsState(auto, lock, engineState, storage, free) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SettingsState(autoRecord.value, appLock.value))

    init {
        viewModelScope.launch { starter.starting.collect { if (!it) checkEngine() } }
    }

    fun refresh() {
        autoRecord.value = container.prefs.autoRecord
        appLock.value = container.prefs.appLock
        viewModelScope.launch { checkEngine() }
        viewModelScope.launch(Dispatchers.IO) { freeBytes.value = container.repository.freeBytes() }
    }

    fun startEngine() {
        EngineStartService.start(getApplication(), EngineStartTrigger.APP)
    }

    private suspend fun checkEngine() {
        engineRunning.value = starter.isRunning()
    }

    fun setAutoRecord(enabled: Boolean) {
        container.prefs.autoRecord = enabled
        autoRecord.value = enabled
    }

    fun setAppLock(enabled: Boolean) {
        container.prefs.appLock = enabled
        appLock.value = enabled
    }

    fun importEarlier() {
        if (mutableImporting.value) return
        mutableImporting.value = true
        viewModelScope.launch {
            val notice = try {
                container.importEarlierRecordings()
            } finally {
                mutableImporting.value = false
            }
            noticeChannel.send(notice)
        }
    }

    fun importDenied() {
        noticeChannel.trySend(Notice.NeedsAccess)
    }

    fun loadLicenses() {
        if (mutableLicenses.value != null) return
        viewModelScope.launch(Dispatchers.IO) {
            mutableLicenses.value = LICENSES.map { (title, asset) -> LicenseSection(title, readLicense(asset)) }
        }
    }

    private fun readLicense(asset: String): String = try {
        LicenseText.reflow(getApplication<Application>().assets.open(asset).bufferedReader().use { it.readText() })
    } catch (e: IOException) {
        Log.w(TAG, "License asset $asset unreadable", e)
        ""
    }

    private companion object {
        const val TAG = "SadaSettings"
        const val STOP_TIMEOUT_MS = 5_000L
        val LICENSES = listOf(
            R.string.license_scrcpy to "licenses/scrcpy-LICENSE.txt",
            R.string.license_shizuku to "licenses/shizuku-LICENSE.txt",
            R.string.license_boringssl to "licenses/boringssl-LICENSE.txt",
            R.string.license_bouncycastle to "licenses/bouncycastle-LICENSE.txt",
            R.string.license_hiddenapibypass to "licenses/hiddenapibypass-LICENSE.txt",
            R.string.license_androidx to "licenses/androidx-LICENSE.txt",
            R.string.license_guava to "licenses/guava-LICENSE.txt",
        )
    }
}
