package app.sada

import android.app.Application
import app.sada.adb.AdbConnector
import app.sada.data.AppDatabase
import app.sada.data.CallLogReader
import app.sada.data.Prefs
import app.sada.data.RecordingRepository
import app.sada.data.RecordingStore
import app.sada.recorder.DaemonRecorder
import app.sada.recorder.EngineLink
import app.sada.recorder.EngineStarter
import app.sada.recorder.Recorder
import app.sada.recorder.RecordingNotifications
import app.sada.speech.SpeechAnalyzer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.util.concurrent.atomic.AtomicBoolean

class SadaApp : Application() {
    val container = AppContainer(this)
}

class AppContainer(app: Application) {
    val engineLink: EngineLink by lazy { EngineLink(prefs) }
    val recorder: Recorder by lazy { DaemonRecorder(app, engineLink) }
    val adb: AdbConnector by lazy { AdbConnector(app) }
    val engineStarter: EngineStarter by lazy { EngineStarter(app, adb, engineLink, prefs, notifications) }
    val prefs: Prefs by lazy { Prefs(app) }
    val database: AppDatabase by lazy { AppDatabase.build(app) }
    val store: RecordingStore by lazy { RecordingStore(app) }
    val callLog: CallLogReader by lazy { CallLogReader(app) }
    val repository: RecordingRepository by lazy {
        RecordingRepository(database.recordingDao(), store, callLog, onFinished = { speech.afterRecording(it) })
    }
    val speech: SpeechAnalyzer by lazy { SpeechAnalyzer(app, database.recordingDao(), appScope) }
    val notifications: RecordingNotifications by lazy { RecordingNotifications(app) }
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Start the engine once per process when the app opens
    val appOpenStartTried = AtomicBoolean(false)
}
