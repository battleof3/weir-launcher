package dev.cleanroom.helpers;

import android.app.Activity;
import android.app.WallpaperManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.widget.Button;

/** Answers the system's request for a wallpaper: one button sets a plain orange one behind Home. */
public class Wallpapers extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Button v = new Button(this);
        v.setText("Set orange");
        v.setOnClickListener(x -> {
            Bitmap p = Bitmap.createBitmap(64, 128, Bitmap.Config.ARGB_8888);
            p.eraseColor(0xFFFF8800);
            try { WallpaperManager.getInstance(this).setBitmap(p, null, true, WallpaperManager.FLAG_SYSTEM); } catch (java.io.IOException e) { throw new RuntimeException(e); }
            finish();
        });
        setContentView(v);
    }
}
