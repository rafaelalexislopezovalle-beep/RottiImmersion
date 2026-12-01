package de.danoeh.antennapod.ui.screen.drawer;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;
import de.danoeh.antennapod.R;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class RottiGoalWidget extends AppWidgetProvider {

    private static String duration(long ms) {
        long m = Math.max(0, ms) / 60000;
        return (m / 60) + " h " + (m % 60) + " min";
    }

    public static void refresh(Context c) {
        AppWidgetManager manager = AppWidgetManager.getInstance(c);
        int[] ids = manager.getAppWidgetIds(
                new ComponentName(c, RottiGoalWidget.class));

        SharedPreferences p = c.getSharedPreferences(
                "rotti_immersion", Context.MODE_PRIVATE);

        String today = new SimpleDateFormat(
                "yyyy-MM-dd", Locale.ROOT).format(new Date());

        long total = p.getLong(today + "_screen_on", 0)
                + p.getLong(today + "_screen_off", 0)
                + p.getLong(today + "_external", 0);

        long goal = Math.max(1, p.getInt("goal_minutes", 360)) * 60000L;
        int percent = (int) Math.min(100, total * 100.0 / goal);

        for (int id : ids) {
            RemoteViews views = new RemoteViews(
                    c.getPackageName(), R.layout.rotti_goal_widget);

            views.setTextViewText(R.id.rotti_widget_total,
                    duration(total) + " / " + duration(goal));

            views.setProgressBar(R.id.rotti_widget_progress,
                    100, percent, false);

            views.setTextViewText(R.id.rotti_widget_remaining,
                    total >= goal ? "Meta completada"
                    : percent + "%  |  Faltan " + duration(goal - total));

            Intent launch = c.getPackageManager()
                    .getLaunchIntentForPackage(c.getPackageName());

            if (launch != null) {
                PendingIntent pending = PendingIntent.getActivity(
                        c, 0, launch,
                        PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);

                views.setOnClickPendingIntent(
                        R.id.rotti_widget_root, pending);
            }

            manager.updateAppWidget(id, views);
        }
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager manager, int[] ids) {
        refresh(c);
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        super.onReceive(c, intent);
        if ("com.rotti.immersion.REFRESH_WIDGET".equals(intent.getAction())) {
            refresh(c);
        }
    }
}
