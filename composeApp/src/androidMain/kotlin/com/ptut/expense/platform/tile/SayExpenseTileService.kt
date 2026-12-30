package com.ptut.expense.platform.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * The quick settings tile: swipe down, tap, say "coffee 60". It opens what the widget opens, see [askToListen], since
 * Android keeps the microphone from an app that is not on screen.
 */
class SayExpenseTileService : TileService() {

    /** It opens something and is never on or off, so it always draws as off. */
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun(::openListening) else openListening()
    }

    // The Intent call is refused from Android 14 on, and the PendingIntent one does not exist before it.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun openListening() {
        val panel = askToListen() ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, OPEN_REQUEST, panel, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            startActivityAndCollapse(panel)
        }
    }

    private companion object {
        const val OPEN_REQUEST = 1441
    }
}
