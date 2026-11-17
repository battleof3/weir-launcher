package dev.cleanroom.notifier

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Configuration screen of the test widget: "Add widget" finishes with RESULT_OK, Back cancels. */
class WidgetConfigActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 96, 48, 48) }
        col.addView(TextView(this).apply { text = "Configure test widget $id"; textSize = 22f })
        col.addView(Button(this).apply {
            text = "Add widget"
            setOnClickListener {
                val m = AppWidgetManager.getInstance(this@WidgetConfigActivity)
                sendBroadcast(Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setClass(this@WidgetConfigActivity, TestWidgetConfigured::class.java)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(id)))
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                finish()
            }
        })
        setContentView(col)
    }
}
