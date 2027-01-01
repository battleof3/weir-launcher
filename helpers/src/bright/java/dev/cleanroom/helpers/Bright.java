package dev.cleanroom.helpers;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;

/** A second launcher, all magenta: any frame of it behind the launcher's settings is seen at once. */
public class Bright extends Activity {
    @Override protected void onCreate(Bundle b) { super.onCreate(b); View v = new View(this); v.setBackgroundColor(0xFFFF00FF); setContentView(v); }
}
