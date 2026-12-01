package app.sada.ui.setup

enum class SetupStep { PERMISSIONS, BATTERY, DEVELOPER_OPTIONS, PAIRING, ENGINE }

data class SetupStatus(
    val permissionsGranted: Boolean,
    val batteryExempt: Boolean,
    val developerOptions: Boolean,
    val usbDebugging: Boolean,
    val paired: Boolean,
    val engineRunning: Boolean,
) {
    val currentStep: SetupStep?
        get() = SetupStep.entries.firstOrNull { !isDone(it) }

    val complete: Boolean
        get() = currentStep == null

    fun isDone(step: SetupStep): Boolean = when (step) {
        SetupStep.PERMISSIONS -> permissionsGranted
        SetupStep.BATTERY -> batteryExempt
        SetupStep.DEVELOPER_OPTIONS -> developerOptions && usbDebugging
        SetupStep.PAIRING -> paired
        SetupStep.ENGINE -> engineRunning
    }
}
