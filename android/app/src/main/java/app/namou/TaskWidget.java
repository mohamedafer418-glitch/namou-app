package app.namou;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import org.json.JSONObject;
import java.time.LocalDate;

public final class TaskWidget extends AppWidgetProvider {
    private static final String[] QUOTES = {
        "كل خطوة صغيرة تساعدك على التقدم.",
        "ابدأ بمهمة واحدة، ثم خذ استراحة قصيرة.",
        "أنت تبني عاداتك يومًا بعد يوم.",
        "الاستمرار أهم من الكمال.",
        "امنح نفسك وقتًا للتعلم والراحة.",
        "إنجاز اليوم يبدأ بخطوة بسيطة.",
        "احتفل بما أنجزته اليوم."
    };
    static void updateAll(Context c) {
        AppWidgetManager manager = AppWidgetManager.getInstance(c);
        int[] ids = manager.getAppWidgetIds(new ComponentName(c, TaskWidget.class));
        for (int id : ids) update(c, manager, id);
    }
    private static void update(Context c, AppWidgetManager manager, int id) {
        boolean light = Reminders.prefs(c).getBoolean("lightTheme", false);
        ThemePalette palette = ThemePalette.of(light);
        RemoteViews views = new RemoteViews(c.getPackageName(), R.layout.task_widget);
        views.setInt(R.id.widget_root, "setBackgroundResource", light ? R.drawable.widget_light : R.drawable.widget_dark);
        views.setTextColor(R.id.widget_title, palette.accent);
        views.setTextColor(R.id.widget_quote, palette.muted);
        int[] rows = {R.id.widget_task1, R.id.widget_task2, R.id.widget_task3};
        for (int row : rows) { views.setTextColor(row, palette.text); views.setViewVisibility(row, View.GONE); }
        int count = 0;
        try {
            Bundle options = manager.getAppWidgetOptions(id);
            int height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110);
            int limit = height >= 180 ? 3 : height >= 135 ? 2 : 1;
            for (JSONObject task : TaskInsights.pending(c)) {
                if (count >= limit) break;
                views.setTextViewText(rows[count], "○  " + task.optString("text"));
                views.setViewVisibility(rows[count], View.VISIBLE); count++;
            }
        } catch (Exception ignored) {}
        if (count == 0) {
            views.setTextViewText(rows[0], "لا مهام متبقية · افتح نمو للإضافة");
            views.setViewVisibility(rows[0], View.VISIBLE);
        }
        int quote = (int)Math.floorMod(LocalDate.now().toEpochDay(), (long)QUOTES.length);
        views.setTextViewText(R.id.widget_quote, QUOTES[quote]);
        Intent open = new Intent(c, MainActivity.class).putExtra("channel", "tasks")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(c, 61, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        manager.updateAppWidget(id, views);
    }
    @Override public void onUpdate(Context c, AppWidgetManager manager, int[] ids) {
        for (int id : ids) update(c, manager, id);
    }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager manager, int id, Bundle options) {
        update(c, manager, id);
    }
}
