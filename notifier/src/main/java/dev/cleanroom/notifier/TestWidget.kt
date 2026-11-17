package dev.cleanroom.notifier

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Test helper widget (task 004 B4): shows a tap counter so a host can be seen to deliver updates and clicks. */
open class TestWidget : AppWidgetProvider() {
    open val label = "Plain widget"

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, views(context, id, count(context, id)))
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TAP) {
            val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
            if (id >= 0) {
                val n = count(context, id) + 1
                context.getSharedPreferences("widget", Context.MODE_PRIVATE).edit().putInt("c$id", n).apply()
                AppWidgetManager.getInstance(context).updateAppWidget(id, views(context, id, n))
            }
            return
        }
        super.onReceive(context, intent)
    }

    private fun count(c: Context, id: Int) = c.getSharedPreferences("widget", Context.MODE_PRIVATE).getInt("c$id", 0)

    private fun views(c: Context, id: Int, n: Int): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_test)
        v.setTextViewText(R.id.widget_title, label)
        v.setTextViewText(R.id.widget_count, "Taps: $n (tap me)")
        val i = Intent(c, TestWidget::class.java).setAction(ACTION_TAP).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        v.setOnClickPendingIntent(R.id.widget_count, PendingIntent.getBroadcast(c, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        return v
    }

    companion object { const val ACTION_TAP = "dev.cleanroom.notifier.WIDGET_TAP" }
}

/** The variant with a configuration activity. */
class TestWidgetConfigured : TestWidget() { override val label = "Configured widget" }
