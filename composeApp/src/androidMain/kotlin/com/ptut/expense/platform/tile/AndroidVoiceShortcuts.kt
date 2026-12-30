package com.ptut.expense.platform.tile

import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import com.ptut.expense.settings.VoiceShortcuts

class AndroidVoiceShortcuts(private val app: Context) : VoiceShortcuts {

    private val widgets: AppWidgetManager? get() = AppWidgetManager.getInstance(app)

    override val offersWidget: Boolean get() = widgets?.isRequestPinAppWidgetSupported == true && widget() != null

    override val offersTile: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && tile() != null

    override fun addWidget() {
        widgets?.requestPinAppWidget(widget() ?: return, null, null)
    }

    override fun addTile(onAlreadyThere: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val declared = tile() ?: return
        app.getSystemService(StatusBarManager::class.java)?.requestAddTileService(
            ComponentName(app, declared.name),
            app.inAppLanguage().getString(declared.labelRes),
            Icon.createWithResource(app, declared.icon),
            app.mainExecutor,
        ) { result -> if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) onAlreadyThere() }
    }

    /** Null where the manifest turns the tile off, as in a release build for now. */
    private fun tile(): ServiceInfo? =
        try {
            app.packageManager.getServiceInfo(ComponentName(app, SayExpenseTileService::class.java), 0)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

    /** The app has one widget, and its class lives in the module above this one. */
    private fun widget(): ComponentName? = widgets?.getInstalledProvidersForPackage(app.packageName, null)?.firstOrNull()?.provider
}
