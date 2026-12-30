package dev.cleanroom.notifier

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews

/** Test helper widget (task 031 T12): a list that takes up and down swipes for itself. Its rows need Android 12. */
class ListWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (android.os.Build.VERSION.SDK_INT < 31) return
        val rows = RemoteViews.RemoteCollectionItems.Builder()
        for (i in 1..30) rows.addItem(i.toLong(), RemoteViews(context.packageName, android.R.layout.simple_list_item_1).apply { setTextViewText(android.R.id.text1, "Line $i") })
        val v = RemoteViews(context.packageName, R.layout.widget_list)
        v.setRemoteAdapter(R.id.list, rows.build())
        manager.updateAppWidget(ids, v)
    }
}
