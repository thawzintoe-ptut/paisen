package com.ptut.expense.platform.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.ptut.expense.agent.AgentInbox
import com.ptut.expense.agent.ProposedAction
import kotlin.time.Clock

/**
 * The quick settings tile: swipe down, tap, say "coffee 60". It opens the app, since Android keeps the microphone from
 * one that is not on screen. The ask goes through [AgentInbox] and not the intent, so no other app can turn the mic on.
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
        val app = packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return
        AgentInbox.offer(ProposedAction.SayExpense(Clock.System.now()))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, OPEN_REQUEST, app, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            startActivityAndCollapse(app)
        }
    }

    private companion object {
        const val OPEN_REQUEST = 1441
    }
}
