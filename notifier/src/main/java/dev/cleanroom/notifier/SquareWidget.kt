package dev.cleanroom.notifier

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import kotlin.math.roundToInt

/**
 * Test helper widget (task 024 H): a frame around the whole area, a centered square with a cross, and the size it was told (dp).
 * The layout system alone centers the drawing; no size is used to place it. Colors for scripts: frame #FF00FF, square #00C853,
 * cross #000000.
 */
open class SquareWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) show(context, manager, id, manager.getAppWidgetOptions(id))
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        show(context, manager, id, options)

    private fun show(c: Context, manager: AppWidgetManager, id: Int, o: Bundle) {
        var told = "min ${o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)}x${o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)}\n" +
            "max ${o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)}x${o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)}"
        if (Build.VERSION.SDK_INT >= 31) {
            @Suppress("DEPRECATION") val sizes: ArrayList<SizeF>? = o.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            told += "\nsizes " + (sizes?.joinToString(" ") { "${it.width.roundToInt()}x${it.height.roundToInt()}" } ?: "none")
        }
        Log.i("SquareWidget", "${javaClass.simpleName} id=$id ${told.replace('\n', ' ')}")
        val v = RemoteViews(c.packageName, R.layout.widget_square)
        v.setTextViewText(R.id.square_told, told)
        manager.updateAppWidget(id, v)
    }
}

class SquareResize : SquareWidget()
class SquareFixed : SquareWidget()
class SquareCells : SquareWidget()
