package app.namou;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;

public final class FloatingService extends Service {
    static final String STOP = "app.namou.STOP_FLOATING";
    private static final String CHANNEL = "floating";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager windows;
    private LinearLayout bubble;
    private WindowManager.LayoutParams layout;
    private boolean expanded;
    private int cheer;
    private static final String[] CHEERS = {
        "ابدأ بخطوة صغيرة، أنت قادر على التقدم!",
        "خذ نفسًا هادئًا وركز على مهمة واحدة.",
        "كل مهمة تنجزها تقربك من هدفك.",
        "الراحة القصيرة تساعدك على العودة بتركيز.",
        "أحسنت المحاولة، واصل بالوتيرة التي تناسبك."
    };
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (expanded && bubble != null) fill();
            handler.postDelayed(this, 30000);
        }
    };
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private ThemePalette palette() { return ThemePalette.of(Reminders.prefs(this).getBoolean("lightTheme", false)); }
    private GradientDrawable background(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    @Override public void onCreate() {
        super.onCreate(); windows = getSystemService(WindowManager.class);
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel(CHANNEL, "مساعد نمو العائم", NotificationManager.IMPORTANCE_LOW));
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            Reminders.prefs(this).edit().putBoolean("overlayAssistant", false).putBoolean("overlayTasks", false).apply();
            stopSelf(); return START_NOT_STICKY;
        }
        if (!Settings.canDrawOverlays(this) || !Reminders.prefs(this).getBoolean("overlayAssistant", false)) {
            stopSelf(); return START_NOT_STICKY;
        }
        PendingIntent stop = PendingIntent.getService(this, 10, new Intent(this, FloatingService.class).setAction(STOP),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        startForeground(41, new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.namou_icon)
            .setContentTitle("مساعد نمو العائم").setContentText("يمكنك إيقاف الفقاعة من هنا")
            .setOngoing(true).addAction(new Notification.Action.Builder(null, "إيقاف الفقاعة", stop).build()).build());
        if (bubble == null) addBubble();
        handler.removeCallbacks(refresh); handler.postDelayed(refresh, 30000);
        return START_NOT_STICKY;
    }
    private void addBubble() {
        bubble = new LinearLayout(this); bubble.setOrientation(LinearLayout.VERTICAL);
        bubble.setLayoutDirection(android.view.View.LAYOUT_DIRECTION_RTL);
        layout = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        layout.gravity = Gravity.TOP | Gravity.LEFT;
        layout.x = getResources().getDisplayMetrics().widthPixels - dp(72); layout.y = dp(140);
        bubble.setOnClickListener(v -> { expanded = !expanded; fill(); });
        bubble.setOnTouchListener(new android.view.View.OnTouchListener() {
            float x, y; int startX, startY; boolean moved;
            public boolean onTouch(android.view.View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    x=e.getRawX(); y=e.getRawY(); startX=layout.x; startY=layout.y; moved=false; return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    int dx=(int)(e.getRawX()-x), dy=(int)(e.getRawY()-y);
                    if (Math.abs(dx)+Math.abs(dy)>dp(8)) moved=true;
                    if (moved) {
                        layout.x=startX+dx; layout.y=startY+dy; clamp();
                    }
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_UP && !moved) v.performClick();
                return true;
            }
        });
        fill();
        try { windows.addView(bubble, layout); } catch (RuntimeException e) { bubble = null; stopSelf(); }
    }
    private void clamp() {
        if (bubble == null) return;
        layout.x = Math.max(0, Math.min(layout.x, getResources().getDisplayMetrics().widthPixels - bubble.getWidth()));
        layout.y = Math.max(0, Math.min(layout.y, getResources().getDisplayMetrics().heightPixels - bubble.getHeight()));
        try { windows.updateViewLayout(bubble, layout); } catch (RuntimeException ignored) {}
    }
    private TextView text(String value, int color, int size) {
        TextView t = new TextView(this); t.setText(value); t.setTextColor(color); t.setTextSize(size);
        t.setPadding(0,dp(4),0,dp(4)); return t;
    }
    private void fill() {
        if (bubble == null) return;
        ThemePalette c = palette();
        bubble.removeAllViews(); bubble.setBackground(background(c.surface, 24));
        bubble.setPadding(dp(6),dp(4),dp(6),dp(4));
        bubble.setContentDescription(expanded ? "طي شخصية نمو" : "فتح شخصية نمو");
        MascotView mascot = new MascotView(this); mascot.cheer(expanded);
        bubble.addView(mascot, new LinearLayout.LayoutParams(dp(56),dp(56)));
        if (expanded) {
            LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
            panel.setPadding(dp(8),0,dp(8),dp(6));
            bubble.addView(panel, new LinearLayout.LayoutParams(Math.min(dp(230),getResources().getDisplayMetrics().widthPixels-dp(40)),-2));
            panel.addView(text(CHEERS[cheer % CHEERS.length],c.accent,15));
            panel.addView(text(nextTask(),c.text,14));
            TextView encourage = text("تشجيع آخر",c.accent,14);
            encourage.setOnClickListener(v -> { cheer++; fill(); }); panel.addView(encourage);
            TextView tasks = text("فتح المهام",c.accent,14);
            tasks.setOnClickListener(v -> openApp("tasks")); panel.addView(tasks);
            TextView assistant = text("فتح المساعد",c.accent,14);
            assistant.setOnClickListener(v -> openApp("assistant")); panel.addView(assistant);
            TextView close = text("طي الفقاعة",c.muted,13);
            close.setOnClickListener(v -> { expanded=false; fill(); }); panel.addView(close);
        }
        bubble.post(this::clamp);
    }
    private String nextTask() {
        java.util.List<JSONObject> tasks = TaskInsights.pending(this);
        if (!tasks.isEmpty()) return "المهمة التالية · " + tasks.get(0).optString("text");
        return "لا توجد مهام متبقية اليوم.";
    }
    private void openApp(String channel) {
        expanded=false; fill();
        startActivity(new Intent(this, MainActivity.class).putExtra("channel",channel)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config); fill();
    }
    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (bubble != null) try { windows.removeView(bubble); } catch (RuntimeException ignored) {}
        stopForeground(STOP_FOREGROUND_REMOVE); super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
