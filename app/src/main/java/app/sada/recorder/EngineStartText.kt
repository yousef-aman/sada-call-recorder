package app.sada.recorder

import androidx.annotation.StringRes
import app.sada.R

object EngineStartText {
    @StringRes
    fun of(result: EngineStartResult): Int = when (result) {
        EngineStartResult.RUNNING -> R.string.engine_result_running
        EngineStartResult.NO_WIFI -> R.string.engine_result_no_wifi
        EngineStartResult.DEV_OPTIONS_OFF -> R.string.engine_result_dev_options_off
        EngineStartResult.USB_DEBUGGING_OFF -> R.string.engine_result_usb_off
        EngineStartResult.NOT_PAIRED -> R.string.engine_result_not_paired
        EngineStartResult.WIRELESS_DEBUGGING_OFF -> R.string.engine_result_wireless_off
        EngineStartResult.PORT_NOT_FOUND -> R.string.engine_result_port_not_found
        EngineStartResult.FAILED -> R.string.engine_result_failed
        EngineStartResult.IN_CALL -> R.string.engine_result_in_call
    }

    // Developer options and pairing have their own setup steps, so their text isn't repeated in the engine step
    @StringRes
    fun forEngineStep(result: EngineStartResult?): Int = when (result) {
        null,
        EngineStartResult.RUNNING,
        EngineStartResult.DEV_OPTIONS_OFF,
        EngineStartResult.USB_DEBUGGING_OFF,
        EngineStartResult.NOT_PAIRED,
        ->
            R.string.setup_engine_body
        else -> of(result)
    }
}
