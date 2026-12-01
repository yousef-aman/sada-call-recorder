package app.sada.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import app.sada.tile.AutoRecordTileService

class Prefs(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var autoRecord: Boolean
        get() = prefs.getBoolean(KEY_AUTO_RECORD, true)
        set(value) {
            prefs.edit { putBoolean(KEY_AUTO_RECORD, value) }
            AutoRecordTileService.refresh(appContext)
        }

    var setupDone: Boolean
        get() = prefs.getBoolean(KEY_SETUP_DONE, false)
        set(value) = prefs.edit { putBoolean(KEY_SETUP_DONE, value) }

    var knockPort: Int
        get() = prefs.getInt(KEY_KNOCK_PORT, 0)
        set(value) = prefs.edit { putInt(KEY_KNOCK_PORT, value) }

    // Written to disk immediately, so a process death after opening Wireless debugging doesn't lose it
    var wirelessClaimed: Boolean
        get() = prefs.getBoolean(KEY_WIRELESS_CLAIMED, false)
        set(value) = prefs.edit(commit = true) { putBoolean(KEY_WIRELESS_CLAIMED, value) }

    var portNotFoundAt: Long
        get() = prefs.getLong(KEY_PORT_NOT_FOUND_AT, 0)
        set(value) = prefs.edit { putLong(KEY_PORT_NOT_FOUND_AT, value) }

    // A start deferred because a call is active, run at IDLE
    var engineStartPending: Boolean
        get() = prefs.getBoolean(KEY_ENGINE_START_PENDING, false)
        set(value) = prefs.edit(commit = true) { putBoolean(KEY_ENGINE_START_PENDING, value) }

    var appLock: Boolean
        get() = prefs.getBoolean(KEY_APP_LOCK, false)
        set(value) = prefs.edit(commit = true) { putBoolean(KEY_APP_LOCK, value) }

    // The last previous-month card the user opened, as yyyy-MM
    var monthlyOpened: String?
        get() = prefs.getString(KEY_MONTHLY_OPENED, null)
        set(value) = prefs.edit { putString(KEY_MONTHLY_OPENED, value) }
    var shownMilestones: Set<Int>
        get() = prefs.getStringSet(KEY_SHOWN_MILESTONES, emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.toSet()
        set(value) = prefs.edit { putStringSet(KEY_SHOWN_MILESTONES, value.map { it.toString() }.toSet()) }

    // Set once when setup first completes; cleared when the user imports, dismisses the card, or has recordings
    var importCardPending: Boolean
        get() = prefs.getBoolean(KEY_IMPORT_CARD_PENDING, false)
        set(value) = prefs.edit { putBoolean(KEY_IMPORT_CARD_PENDING, value) }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.registerOnSharedPreferenceChangeListener(listener)

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(listener)

    private companion object {
        const val FILE = "sada"
        const val KEY_AUTO_RECORD = "auto_record"
        const val KEY_APP_LOCK = "app_lock"
        const val KEY_SHOWN_MILESTONES = "shown_milestones"
        const val KEY_SETUP_DONE = "setup_done"
        const val KEY_KNOCK_PORT = "knock_port"
        const val KEY_WIRELESS_CLAIMED = "wireless_claimed"
        const val KEY_PORT_NOT_FOUND_AT = "port_not_found_at"
        const val KEY_MONTHLY_OPENED = "monthly_opened"
        const val KEY_ENGINE_START_PENDING = "engine_start_pending"
        const val KEY_IMPORT_CARD_PENDING = "import_card_pending"
    }
}
