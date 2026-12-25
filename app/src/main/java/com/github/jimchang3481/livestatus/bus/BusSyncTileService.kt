package com.github.jimchang3481.livestatus.bus

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Optional Quick Settings Tile allowing one-tap listener recovery and active Bus+ notification sync
 * directly from the notification shade without opening the app.
 */
class BusSyncTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        ListenerHealthManager.ensureListenerBoundOrSync(this)
        updateTileState()
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        val granted = ListenerHealthManager.isNotificationListenerGranted(this)
        val connected = LiveStatusNotificationListenerService.isListenerConnected
        tile.label = getString(R.string.qs_tile_label)
        tile.subtitle = when {
            !granted -> getString(R.string.qs_tile_no_permission)
            connected -> getString(R.string.qs_tile_connected)
            else -> getString(R.string.qs_tile_reconnecting)
        }
        tile.state = when {
            !granted -> Tile.STATE_UNAVAILABLE
            connected -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.updateTile()
    }
}
