package app.sada.tile

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.sada.R
import app.sada.data.Prefs

class AutoRecordTileService : TileService() {
    override fun onStartListening() = render()

    // Turning recording off is a change only the phone's owner may make, so the lock screen asks first
    override fun onClick() {
        if (isLocked) unlockAndRun(::toggle) else toggle()
    }

    private fun toggle() {
        val prefs = Prefs(this)
        prefs.autoRecord = !prefs.autoRecord
        render()
    }

    private fun render() {
        val tile = qsTile ?: return
        val on = Prefs(this).autoRecord
        tile.label = getString(R.string.tile_label)
        tile.subtitle = getString(if (on) R.string.tile_on else R.string.tile_off)
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.icon = Icon.createWithResource(this, R.drawable.ic_waveform)
        tile.updateTile()
    }

    companion object {
        fun refresh(context: Context) {
            requestListeningState(context, ComponentName(context, AutoRecordTileService::class.java))
        }
    }
}
