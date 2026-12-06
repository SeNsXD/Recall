package com.recall.app.tile

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.recall.app.floating.CasperPreferences
import com.recall.app.floating.CasperService

/**
 * Android Quick Settings Tile to toggle Recall's Echo floating assistant
 * directly from the device quick settings panel.
 */
open class CasperTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        val isEnabled = CasperPreferences(this).isEnabled() && Settings.canDrawOverlays(this)
        tile.label = "Echo"
        tile.icon = android.graphics.drawable.Icon.createWithResource(this, com.recall.app.R.drawable.ic_echo_sparkle)
        tile.state = if (isEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (isEnabled) "Active" else "Off"
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val prefs = CasperPreferences(this)

        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            if (isLocked) {
                unlockAndRun {
                    launchSettings(intent)
                }
            } else {
                launchSettings(intent)
            }
            return
        }

        val toggleTile = {
            val currentlyActive = prefs.isEnabled()
            if (currentlyActive) {
                prefs.setEnabled(false)
                CasperService.stop(this)
            } else {
                prefs.setEnabled(true)
                CasperService.start(this)
            }
            updateTileState()
        }
        if (isLocked) {
            unlockAndRun { toggleTile() }
        } else {
            toggleTile()
        }
    }

    @Suppress("DEPRECATION")
    private fun launchSettings(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            startActivityAndCollapse(intent)
        }
    }
}

