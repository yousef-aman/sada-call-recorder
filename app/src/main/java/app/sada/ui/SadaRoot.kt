package app.sada.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.telecom.TelecomManager
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sada.AppContainer
import app.sada.SadaApp
import app.sada.adb.PairingService
import app.sada.recorder.EngineStartPlan
import app.sada.recorder.EngineStartService
import app.sada.recorder.EngineStartTrigger
import app.sada.ui.list.RecordingsScreen
import app.sada.ui.lock.LockScreen
import app.sada.ui.monthly.MonthlyScreen
import app.sada.ui.settings.SettingsScreen
import app.sada.ui.setup.Requirements
import app.sada.ui.setup.SetupScreen
import app.sada.ui.setup.SetupViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.launch

private const val TAG = "SadaRoot"
// Settings' internal key that highlights the Wireless debugging row inside Developer options
private const val SETTINGS_HIGHLIGHT_KEY = ":settings:fragment_args_key"
private const val WIRELESS_DEBUGGING_ROW = "toggle_adb_wireless"
private const val USB_DEBUGGING_ROW = "enable_adb"
private const val SCREEN_FADE_MS = 220

private val logReconcileFailure = CoroutineExceptionHandler { _, e -> Log.e(TAG, "Reconcile failed", e) }
private val logEngineCheckFailure = CoroutineExceptionHandler { _, e -> Log.e(TAG, "Engine check failed", e) }

private enum class Screen { LIST, SETTINGS, SETUP, MONTHLY }

@Composable
fun SadaRoot(setupRequest: Int = 0, locked: Boolean = false, onUnlock: () -> Unit = {}) {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as SadaApp).container }
    var setupDone by remember { mutableStateOf(container.prefs.setupDone) }
    var screen by rememberSaveable { mutableStateOf(Screen.LIST) }
    // Setup opens from the list or from settings, and going back returns to where it was opened
    var setupReturn by rememberSaveable { mutableStateOf(Screen.LIST) }
    val leaveSetup = { screen = if (screen == Screen.SETUP) setupReturn else Screen.LIST }
    val openSetup = { from: Screen ->
        setupReturn = from
        screen = Screen.SETUP
    }

    LaunchedEffect(Unit) { reconcileUnlessInCall(context, container) }
    LaunchedEffect(setupDone) { if (setupDone) startEngineIfStopped(context.applicationContext, container) }
    LaunchedEffect(setupRequest) { if (setupRequest > 0 && screen != Screen.SETUP) openSetup(screen) }
    BackHandler(enabled = setupDone && screen != Screen.LIST) {
        if (screen == Screen.SETUP) leaveSetup() else screen = Screen.LIST
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        // The effects above keep running while locked, so the lock never delays the engine
        if (locked) {
            LockScreen(onUnlock)
            return@Surface
        }
        AnimatedContent(
            targetState = if (setupDone) screen else Screen.SETUP,
            transitionSpec = { fadeIn(tween(SCREEN_FADE_MS)) togetherWith fadeOut(tween(SCREEN_FADE_MS)) },
            label = "screen",
        ) { target ->
            when (target) {
                Screen.SETUP -> SetupRoute(
                    onDone = {
                        // Only a first setup suggests importing; reopening setup later doesn't
                        if (!container.prefs.setupDone) container.prefs.importCardPending = true
                        container.prefs.setupDone = true
                        setupDone = true
                        leaveSetup()
                    },
                )
                Screen.LIST -> RecordingsScreen(
                    onOpenSettings = { screen = Screen.SETTINGS },
                    onOpenSetup = { openSetup(Screen.LIST) },
                    onOpenMonthly = { screen = Screen.MONTHLY },
                )
                Screen.MONTHLY -> MonthlyScreen(onBack = { screen = Screen.LIST })
                Screen.SETTINGS -> SettingsScreen(
                    onBack = { screen = Screen.LIST },
                    onOpenSetup = { openSetup(Screen.SETTINGS) },
                )
            }
        }
    }
}

@Composable
private fun SetupRoute(onDone: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val viewModel: SetupViewModel = viewModel()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val starting by viewModel.starting.collectAsStateWithLifecycle()
    val lastResult by viewModel.lastResult.collectAsStateWithLifecycle()
    var permissionsBlocked by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        // A denial with no rationale shown means the system won't show the request again
        permissionsBlocked = activity != null && results.any { (permission, granted) ->
            !granted && !activity.shouldShowRequestPermissionRationale(permission)
        }
    }

    SetupScreen(
        status = status,
        starting = starting,
        lastResult = lastResult,
        onPermissions = {
            if (permissionsBlocked) {
                context.startSafely(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, context.packageUri()))
            } else {
                permissionLauncher.launch(Requirements.RUNTIME_PERMISSIONS)
            }
        },
        onBattery = { context.requestBatteryExemption() },
        onDeveloperOptions = {
            // After Developer options is enabled, USB debugging is inside it
            val intent = if (status.developerOptions) {
                Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).putExtra(SETTINGS_HIGHLIGHT_KEY, USB_DEBUGGING_ROW)
            } else {
                Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)
            }
            context.startSafely(intent)
        },
        onPairing = {
            PairingService.start(context)
            context.startSafely(
                Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                    .putExtra(SETTINGS_HIGHLIGHT_KEY, WIRELESS_DEBUGGING_ROW),
            )
        },
        onEngine = viewModel::startEngine,
        onDone = onDone,
    )
}

// The engine is asked over binder, so don't wait on the UI thread
private fun startEngineIfStopped(context: Context, container: AppContainer) {
    container.appScope.launch(logEngineCheckFailure) {
        if (container.engineStarter.isRunning()) return@launch
        val tried = container.appOpenStartTried
        val due = EngineStartPlan.shouldStartOnAppOpen(tried.get(), container.prefs.portNotFoundAt, System.currentTimeMillis())
        if (due && tried.compareAndSet(false, true)) EngineStartService.start(context, EngineStartTrigger.APP)
    }
}

private fun reconcileUnlessInCall(context: Context, container: AppContainer) {
    // Without this permission we can't tell whether a call is active, so skip reconciling
    if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return
    if (context.getSystemService(TelecomManager::class.java).isInCall) return
    container.appScope.launch(logReconcileFailure) { container.repository.reconcile() }
}

// A personal app outside the store, and starting recording from the background doesn't work without this exemption
@SuppressLint("BatteryLife")
private fun Context.requestBatteryExemption() {
    startSafely(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri()))
}

private fun Context.packageUri(): Uri = Uri.fromParts("package", packageName, null)

internal fun Context.startSafely(intent: Intent) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "No activity for ${intent.action}", e)
    }
}
