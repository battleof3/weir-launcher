package dev.cleanroom.widgets;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

/** Opening the app publishes the generated preview. */
public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        GeneratedPreview.publish(this);
        TextView text = new TextView(this);
        text.setPadding(48, 200, 48, 48);
        text.setText("Six test widgets. Add them from the launcher.");
        setContentView(text);
    }
}
