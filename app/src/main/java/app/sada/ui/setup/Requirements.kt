package app.sada.ui.setup

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import app.sada.SadaApp
import app.sada.recorder.DeviceSettings

object Requirements {
    val RUNTIME_PERMISSIONS: Array<String> = arrayOf(
        Manifest.permission.READ_PHONE_STATE,
        Manifest.permission.READ_CALL_LOG,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.POST_NOTIFICATIONS,
    )

    // Engine state needs a binder call, so the caller passes it in after asking
    fun read(context: Context, engineRunning: Boolean): SetupStatus = SetupStatus(
        permissionsGranted = RUNTIME_PERMISSIONS.all {
            context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
        },
        batteryExempt = context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName),
        developerOptions = DeviceSettings.developerOptionsOn(context),
        usbDebugging = DeviceSettings.usbDebuggingOn(context),
        paired = (context.applicationContext as SadaApp).container.adb.isPaired,
        engineRunning = engineRunning,
    )
}
