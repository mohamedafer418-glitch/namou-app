package app.namou;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;

public final class FloatingService extends Service {
    static final String STOP = "app.namou.STOP_FLOATING";
    private static final String CHANNEL = "floating";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager windows;
    private LinearLayout assistant, tasks;
    private boolean expandedAssistant, expandedTasks;
    private boolean showSuggestion;
    private final Runnable refresh = new Runnable() {
        public void run() {
            if (tasks != null) fill(tasks, false);
            handler.postDelayed(this, 15000);
        }
    };
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private GradientDrawable background(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private ThemePalette palette() {
        return ThemePalette.of(Reminders.prefs(this).getBoolean("lightTheme", false));
    }
    @Override public void onCreate() {
        super.onCreate();
        windows = getSystemService(WindowManager.class);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "نوافذ نمو العائمة", NotificationManager.IMPORTANCE_LOW));
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            Reminders.prefs(this).edit().putBoolean("overlayAssistant", false).putBoolean("overlayTasks", false).apply();
            stopSelf(); return START_NOT_STICKY;
        }
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY; }
        Intent stop = new Intent(this, FloatingService.class).setAction(STOP);
        PendingIntent stopAction = PendingIntent.getService(this, 10, stop, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.namou_icon).setContentTitle("نمو يعمل في النوافذ العائمة")
            .setContentText("يمكنك إيقاف النوافذ من هنا").setOngoing(true)
            .addAction(new Notification.Action.Builder(null, "إيقاف النوافذ", stopAction).build()).build();
        startForeground(41, notification);
        SharedPreferences p = Reminders.prefs(this);
        if (p.getBoolean("overlayAssistant", false)) {
            if (assistant == null) assistant = add(true);
        } else { remove(assistant); assistant = null; }
        if (p.getBoolean("overlayTasks", false)) {
            if (tasks == null) tasks = add(false); else fill(tasks, false);
        } else { remove(tasks); tasks = null; }
        if (assistant == null && tasks == null) stopSelf();
        handler.removeCallbacks(refresh); handler.postDelayed(refresh, 15000);
        return START_NOT_STICKY;
    }
    private LinearLayout add(boolean isAssistant) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.x = dp(8); lp.y = dp(isAssistant ? 140 : 210);
        fill(box, isAssistant);
        box.setOnTouchListener(new View.OnTouchListener() {
            float x, y; int startX, startY; boolean moved;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    x = e.getRawX(); y = e.getRawY(); startX = lp.x; startY = lp.y; moved = false; return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    int dx = (int)(e.getRawX() - x), dy = (int)(e.getRawY() - y);
                    if (Math.abs(dx) + Math.abs(dy) > dp(8)) moved = true;
                    if (moved) {
                        lp.x = Math.max(0, Math.min(getResources().getDisplayMetrics().widthPixels - v.getWidth(), startX + dx));
                        lp.y = Math.max(0, Math.min(getResources().getDisplayMetrics().heightPixels - v.getHeight(), startY + dy));
                        try { windows.updateViewLayout(box, lp); } catch (RuntimeException ignored) {}
                    }
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_UP && !moved) {
                    if (isAssistant) expandedAssistant = !expandedAssistant; else expandedTasks = !expandedTasks;
                    fill(box, isAssistant); return true;
                }
                return true;
            }
        });
        try { windows.addView(box, lp); return box; }
        catch (RuntimeException e) { return null; }
    }
    private void fill(LinearLayout box, boolean isAssistant) {
        ThemePalette c = palette();
        box.removeAllViews();
        box.setBackground(background(c.surface, 18));
        box.setPadding(dp(10), dp(8), dp(10), dp(8));
        TextView title = new TextView(this);
        title.setTextColor(c.accent); title.setTextSize(15);
        title.setText(isAssistant ? "✦ مساعد نمو" : "☑ مهامي");
        box.addView(title);
        boolean expanded = isAssistant ? expandedAssistant : expandedTasks;
        if (!expanded) return;
        TextView detail = new TextView(this);
        detail.setTextColor(c.text); detail.setTextSize(14);
        detail.setMaxWidth(Math.min(dp(250), getResources().getDisplayMetrics().widthPixels - dp(48)));
        detail.setText(isAssistant
            ? (showSuggestion ? "ابدأ بأصغر خطوة في مهمتك التالية، ثم خصص لها 25 دقيقة من التركيز."
                : "خطط لمهمتك أو افتح المساعد الدراسي.")
            : nextTask());
        box.addView(detail);
        if (isAssistant) {
            TextView suggestion = new TextView(this);
            suggestion.setText(showSuggestion ? "إخفاء الاقتراح" : "اقتراح خطوة");
            suggestion.setTextColor(c.accent); suggestion.setPadding(0, dp(8), 0, 0);
            suggestion.setOnClickListener(v -> { showSuggestion = !showSuggestion; fill(box, true); });
            box.addView(suggestion);
        }
        TextView open = new TextView(this);
        open.setText(isAssistant ? "فتح المساعد" : "فتح قائمة المهام");
        open.setTextColor(c.accent); open.setPadding(0, dp(8), 0, 0);
        open.setOnClickListener(v -> {
            if (isAssistant) { expandedAssistant = false; showSuggestion = false; }
            else expandedTasks = false;
            fill(box, isAssistant);
            openApp(isAssistant ? "assistant" : "tasks");
        });
        box.addView(open);
        TextView close = new TextView(this);
        close.setText("طي النافذة"); close.setTextColor(c.muted);
        close.setOnClickListener(v -> {
            if (isAssistant) expandedAssistant = false; else expandedTasks = false;
            fill(box, isAssistant);
        });
        box.addView(close);
    }
    private String nextTask() {
        try {
            String raw = Reminders.prefs(this).getString("tasks:" + LocalDate.now(), "[]");
            JSONArray list = new JSONArray(raw);
            int count = 0; String first = "";
            for (int i = 0; i < list.length(); i++) {
                JSONObject task = list.optJSONObject(i);
                if (task != null && !task.optBoolean("done")) {
                    count++; if (first.isEmpty()) first = task.optString("text");
                }
            }
            return count == 0 ? "لا توجد مهام متبقية اليوم" : first + "\nمتبقية اليوم: " + count;
        } catch (Exception e) { return "افتح نمو لعرض المهام"; }
    }
    private void openApp(String channel) {
        startActivity(new Intent(this, MainActivity.class).putExtra("channel", channel)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }
    private void remove(LinearLayout view) {
        if (view != null) try { windows.removeView(view); } catch (RuntimeException ignored) {}
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        if (assistant != null) fill(assistant, true);
        if (tasks != null) fill(tasks, false);
        reposition(assistant); reposition(tasks);
    }
    private void reposition(LinearLayout box) {
        if (box == null || !(box.getLayoutParams() instanceof WindowManager.LayoutParams)) return;
        WindowManager.LayoutParams lp = (WindowManager.LayoutParams) box.getLayoutParams();
        lp.x = Math.max(0, Math.min(lp.x, getResources().getDisplayMetrics().widthPixels - box.getWidth()));
        lp.y = Math.max(0, Math.min(lp.y, getResources().getDisplayMetrics().heightPixels - box.getHeight()));
        try { windows.updateViewLayout(box, lp); } catch (RuntimeException ignored) {}
    }
    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null); remove(assistant); remove(tasks);
        stopForeground(STOP_FOREGROUND_REMOVE); super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
