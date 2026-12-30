package com.ptut.expense.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.ptut.expense.R
import com.ptut.expense.platform.tile.SayExpenseActivity
import com.ptut.expense.platform.tile.inAppLanguage
import com.ptut.expense.platform.tile.inEachAppLanguage

/** The home screen's way to Quick add's mic. It shows no amount, as anyone can see a home screen. */
class SayExpenseWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        ids.forEach { draw(context, manager, it, manager.getAppWidgetOptions(it)) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        draw(context, manager, id, options)

    private fun draw(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        // Some launchers report no size until the first resize; the words fit the two cells it is placed at.
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val layout = if (width in 1 until FITS_WORDS_DP) R.layout.widget_say_expense_small else R.layout.widget_say_expense
        val open = PendingIntent.getActivity(
            context,
            OPEN_REQUEST,
            Intent(context, SayExpenseActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val label = context.inAppLanguage().getString(R.string.tile_say_expense)
        val views = RemoteViews(context.packageName, layout).apply {
            setOnClickPendingIntent(R.id.say_expense, open)
            setContentDescription(R.id.say_expense, label)
            if (layout == R.layout.widget_say_expense) setTextViewText(R.id.say_expense_words, label)
        }
        manager.updateAppWidget(id, views)
    }

    companion object {
        private const val FITS_WORDS_DP = 110
        private const val OPEN_REQUEST = 1442

        /** Its words follow the language chosen in the app, not the phone's. */
        fun followAppLanguage(context: Context) = inEachAppLanguage {
            val manager = AppWidgetManager.getInstance(context) ?: return@inEachAppLanguage
            val widget = SayExpenseWidget()
            widget.onUpdate(context, manager, manager.getAppWidgetIds(ComponentName(context, SayExpenseWidget::class.java)))
        }
    }
}
