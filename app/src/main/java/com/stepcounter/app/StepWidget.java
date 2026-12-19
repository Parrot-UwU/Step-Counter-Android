package com.stepcounter.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.widget.RemoteViews;

import java.util.Locale;

public class StepWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (intent.getAction() != null && (intent.getAction().equals(AppWidgetManager.ACTION_APPWIDGET_UPDATE) || 
            intent.getAction().equals(Intent.ACTION_BOOT_COMPLETED))) {
            AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
            int[] appWidgetIds = appWidgetManager.getAppWidgetIds(new ComponentName(context, StepWidget.class));
            onUpdate(context, appWidgetManager, appWidgetIds);
        }
    }

    static void updateAppWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        StepRepository repository = new StepRepository(context);
        long steps = repository.getTodayCount();
        float stride = repository.getStrideLength();
        float distanceKm = (steps * stride) / 1000f;
        String accentColor = repository.getAccentColor();

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.step_widget);
        views.setTextViewText(R.id.widget_steps, String.valueOf(steps));
        views.setTextViewText(R.id.widget_distance, String.format(Locale.getDefault(), "%.2f km", distanceKm));
        
        // Dynamic background color doesn't work easily with standard XML drawables without multiple files
        // but we can set the color of the layout container if it has an ID. 
        // For simplicity, let's just make the text a bit more prominent or use the default.
        
        Intent intent = new Intent(context, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_steps, pendingIntent);

        appWidgetManager.updateAppWidget(appWidgetId, views);
    }
}
