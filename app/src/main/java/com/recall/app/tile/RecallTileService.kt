package com.recall.app.tile

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.recall.app.widget.QuickActionsWidget
import com.recall.app.widget.WidgetPopupActivity

/**
 * Android Quick Settings Tile for instantaneous note capture ("Quick Note").
 * Allows users to quickly jot down a note from anywhere on their device.
 * Honors device lock and App Lock security before revealing or editing data.
 */
class RecallTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        tile.label = "Quick Note"
        tile.state = Tile.STATE_INACTIVE
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()

        val intent = Intent(this, WidgetPopupActivity::class.java).apply {
            putExtra(QuickActionsWidget.EXTRA_DESTINATION, QuickActionsWidget.DEST_STICKY)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        if (isLocked) {
            unlockAndRun {
                launchActivity(intent)
            }
        } else {
            launchActivity(intent)
        }
    }

    private fun launchActivity(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }
}
