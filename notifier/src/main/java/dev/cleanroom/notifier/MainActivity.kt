package dev.cleanroom.notifier

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 64, 32, 32) }
        status = TextView(this).apply { textSize = 20f; text = "Notifier" }
        col.addView(status)
        fun btn(label: String, extras: Bundle) {
            col.addView(Button(this).apply {
                text = label; isAllCaps = false
                setOnClickListener { Notifier.handle(applicationContext, extras) }
            })
        }
        fun cmd(vararg kv: Pair<String, Any>) = Bundle().apply {
            for ((k, v) in kv) when (v) { is Int -> putInt(k, v); is Boolean -> putBoolean(k, v); is String -> putString(k, v) }
        }
        btn("Post plain (id 1)", cmd("cmd" to "post", "id" to 1))
        btn("Post high (id 2)", cmd("cmd" to "post", "id" to 2, "channel" to "high"))
        btn("Post conversation (id 3)", cmd("cmd" to "post", "id" to 3, "kind" to "conversation"))
        btn("Post media (id 4)", cmd("cmd" to "post", "id" to 4, "kind" to "media"))
        btn("Post progress (id 5)", cmd("cmd" to "post", "id" to 5, "kind" to "progress"))
        btn("Post no-intent autocancel (id 6)", cmd("cmd" to "post", "id" to 6, "nointent" to true))
        btn("Post autocancel (id 7)", cmd("cmd" to "post", "id" to 7, "autocancel" to true))
        btn("Post ongoing (id 8)", cmd("cmd" to "post", "id" to 8, "ongoing" to true))
        for (s in listOf("group3", "group3slow", "auto5", "burst20", "background4", "mixed", "ongoing_only", "actions", "reply", "call", "progress", "progress_indet"))
            btn("Scenario $s", cmd("cmd" to "scenario", "name" to s))
        btn("Create channels", cmd("cmd" to "channels"))
        btn("Cancel id 1", cmd("cmd" to "cancel", "id" to 1))
        btn("Cancel all", cmd("cmd" to "cancelall"))
        setContentView(ScrollView(this).apply { addView(col) })

        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        Notifier.ensureChannels(this)
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent) {
        if (i.hasExtra(Notifier.EXTRA_OPENED)) status.text = "opened notification ${i.getIntExtra(Notifier.EXTRA_OPENED, -1)}"
        if (i.hasExtra("cmd")) i.extras?.let { Notifier.handle(applicationContext, it) }
    }
}
