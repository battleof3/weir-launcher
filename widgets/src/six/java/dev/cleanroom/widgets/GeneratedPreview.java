package dev.cleanroom.widgets;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;
import android.widget.RemoteViews;

/** The widget with a generated preview (Android 15 and later); published when the app is opened, updated or gets a widget broadcast. */
public class GeneratedPreview extends AppWidgetProvider {
    @Override
    public void onReceive(Context context, Intent intent) {
        publish(context);
        super.onReceive(context, intent);
    }

    /** The platform limits how often this may be called (a few times an hour). */
    static void publish(Context context) {
        if (Build.VERSION.SDK_INT < 35) return;
        boolean ok = AppWidgetManager.getInstance(context).setWidgetPreview(
                new ComponentName(context, GeneratedPreview.class),
                AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                new RemoteViews(context.getPackageName(), R.layout.generated_preview));
        Log.i("SixWidgets", "generated preview published: " + ok);
    }
}
