package app.namou;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.*;
import org.json.JSONObject;
import java.time.LocalDate;

public class MainActivity extends Activity {
    private LinearLayout root, nav;
    LinearLayout page;
    ScrollView scroll;
    StudyPage study;
    private boolean webReady;
    private boolean webLight;
    private String pendingDestination;
    private boolean[] pendingFloating;
    private WebView web;
    private int tab = 0, dhikrTab = 0;
    private final Handler handler = new Handler();
    private TextView focusClock;
    private final Runnable tick = new Runnable() {
        public void run() {
            if (tab == 3 && focusClock != null) {
                long end = prefs().getLong("focusEnd", 0);
                long seconds = Math.max(0, (end - System.currentTimeMillis() + 999) / 1000);
                focusClock.setText(seconds == 0 ? "لا جلسة تركيز نشطة" :
                    String.format(java.util.Locale.US, "%02d:%02d", seconds / 60, seconds % 60));
                if (end != 0 && seconds == 0) {
                    Reminders.endFocus(MainActivity.this);
                    Reminders.rebuild(MainActivity.this);
                    renderPage();
                }
            }
            if (tab == 4 && study != null) study.tick();
            handler.postDelayed(this, 1000);
        }
    };
    ThemePalette colors() { return ThemePalette.of(webLight); }
    private void applyChrome() {
        ThemePalette c = colors();
        getWindow().setStatusBarColor(c.surface);
        getWindow().setNavigationBarColor(c.surface);
        getWindow().getDecorView().setSystemUiVisibility(webLight
            ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
        if (root != null) root.setBackgroundColor(c.bg);
    }
    android.graphics.drawable.GradientDrawable shape(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    SharedPreferences prefs() { return Reminders.prefs(this); }
    int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        webLight = prefs().getBoolean("lightTheme", false);
        applyChrome();
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(colors().bg);
        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                int ime = insets.getInsets(WindowInsets.Type.ime()).bottom;
                view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime));
                return insets;
            });
        }
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.addJavascriptInterface(new TaskBridge(), "NamouAndroid");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if ("file".equals(uri.getScheme()) && uri.toString().startsWith("file:///android_asset/")) return false;
                if (request.isForMainFrame() && ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()))) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); } catch (RuntimeException ignored) {}
                }
                return true;
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        scroll = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        updatePagePadding();
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        nav = new LinearLayout(this);
        nav.setBackgroundColor(Color.WHITE);
        root.addView(nav, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        study = new StudyPage(this);
        Reminders.channels(this);
        Reminders.rebuild(this);
        PrayerRefreshJob.enqueue(this);
        String channel = getIntent().getStringExtra("channel");
        tab = Reminders.PRAYER.equals(channel) ? 1 : Reminders.ADHKAR.equals(channel) ? 2 : Reminders.STUDY.equals(channel) ? 4 : 0;
        web.loadUrl("file:///android_asset/index.html");
        handleWebDestination(channel);
        renderPage();
        handler.post(tick);
    }
    public class TaskBridge {
        @JavascriptInterface public void onReady() {
            runOnUiThread(() -> {
                webReady = true;
                if (pendingDestination != null) handleWebDestination(pendingDestination);
            });
        }
        @JavascriptInterface public void openFloatingSettings() {
            runOnUiThread(() -> floatingSettings());
        }
        @JavascriptInterface public void setLightTheme(boolean light) {
            runOnUiThread(() -> { if (webLight == light) return; webLight = light; prefs().edit().putBoolean("lightTheme", light).apply(); applyChrome(); if (root != null) renderPage(); });
        }
        @JavascriptInterface public void syncTasks(String date, String json) {
            Reminders.syncTasks(getApplicationContext(), date, json);
            runOnUiThread(() -> { if (tab == 4 && study != null) study.refresh(); });
        }
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String channel = intent.getStringExtra("channel");
        tab = Reminders.PRAYER.equals(channel) ? 1 : Reminders.ADHKAR.equals(channel) ? 2 : Reminders.STUDY.equals(channel) ? 4 : 0;
        handleWebDestination(channel);
        renderPage();
    }
    @Override protected void onResume() {
        super.onResume();
        if (StudyStore.finishIfDue(this)) Reminders.rebuild(this);
        if (root != null && tab != 0) renderPage();
    }
    @Override protected void onDestroy() {
        handler.removeCallbacks(tick);
        if (web != null) web.destroy();
        super.onDestroy();
    }
    @Override public void onBackPressed() {
        if (tab != 0) { tab = 0; renderPage(); }
        else if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }
    TextView label(String text, int size, int color) {
        TextView v = new TextView(this);
        v.setText(text); v.setTextSize(size); v.setTextColor(color);
        v.setGravity(Gravity.START); v.setPadding(0, dp(6), 0, dp(6));
        page.addView(v, new LinearLayout.LayoutParams(-1, -2));
        return v;
    }
    Button button(String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text); b.setAllCaps(false); b.setTextColor(colors().text); b.setBackground(shape(colors().surface2, 14)); b.setMinHeight(dp(48));
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(3), 0, dp(3));
        page.addView(b, lp);
        return b;
    }
    void toggle(String text, boolean checked, java.util.function.Consumer<Boolean> action) {
        Switch s = new Switch(this);
        s.setText(text); s.setTextSize(16); s.setTextColor(colors().text); s.setChecked(checked); s.setThumbTintList(android.content.res.ColorStateList.valueOf(colors().accent));
        s.setPadding(0, dp(8), 0, dp(8));
        page.addView(s, new LinearLayout.LayoutParams(-1, -2));
        s.setOnCheckedChangeListener((v, value) -> action.accept(value));
    }
    void renderPage() {
        if (root == null) return;
        web.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        scroll.setVisibility(tab == 0 ? View.GONE : View.VISIBLE);
        nav.removeAllViews();
        nav.setBackgroundColor(colors().surface);
        String[] names = {"نمو", "الدراسة", "الصلاة", "الأذكار", "التركيز"};
        String[] icons = {"⌂", "▤", "☾", "✦", "◷"};
        int[] tabs = {0, 4, 1, 2, 3};
        for (int i = 0; i < names.length; i++) {
            final int index = tabs[i];
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, dp(5), 0, dp(5));
            item.setSelected(index == tab);
            TextView icon = new TextView(this);
            icon.setText(icons[i]); icon.setTextSize(21); icon.setGravity(Gravity.CENTER);
            icon.setTextColor(index == tab ? colors().accent : colors().muted);
            TextView title = new TextView(this);
            title.setText(names[i]); title.setTextSize(12); title.setGravity(Gravity.CENTER);
            title.setTextColor(index == tab ? colors().accent : colors().muted);
            item.addView(icon); item.addView(title);
            item.setOnClickListener(w -> { tab = index; renderPage(); });
            nav.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
        }
        if (tab == 0) return;
        page.removeAllViews();
        scroll.scrollTo(0, 0);
        if (tab == 1) prayerPage();
        if (tab == 2) dhikrPage();
        if (tab == 3) focusPage();
        if (tab == 4 && study != null) study.render();
    }
    private void handleWebDestination(String channel) {
        if (!"assistant".equals(channel) && !"tasks".equals(channel)) return;
        tab = 0;
        String dest = "assistant".equals(channel) ? "ai" : "today";
        String script = "document.querySelector('.nav-btn[data-tab=\"" + dest + "\"]')?.click()";
        if (webReady) { pendingDestination = null; web.evaluateJavascript(script, null); }
        else pendingDestination = channel;
    }
    private void floatingSettings() {
        ThemePalette c = colors();
        android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        panel.setPadding(dp(20), dp(16), dp(20), dp(16));
        panel.setBackground(shape(c.surface, 22));
        TextView title = new TextView(this);
        title.setText("النوافذ العائمة"); title.setTextSize(22); title.setTextColor(c.accent);
        panel.addView(title);
        TextView note = new TextView(this);
        note.setText("اختر النوافذ التي تريد عرضها فوق التطبيقات.");
        note.setTextColor(c.muted); note.setPadding(0, dp(8), 0, dp(8)); panel.addView(note);
        CheckBox assistant = new CheckBox(this), tasks = new CheckBox(this);
        assistant.setText("مساعد نمو العائم"); tasks.setText("بطاقة المهام العائمة");
        assistant.setTextColor(c.text); tasks.setTextColor(c.text);
        assistant.setButtonTintList(android.content.res.ColorStateList.valueOf(c.accent));
        tasks.setButtonTintList(android.content.res.ColorStateList.valueOf(c.accent));
        assistant.setChecked(prefs().getBoolean("overlayAssistant", false));
        tasks.setChecked(prefs().getBoolean("overlayTasks", false));
        panel.addView(assistant); panel.addView(tasks);
        LinearLayout actions = new LinearLayout(this);
        Button save = new Button(this), cancel = new Button(this);
        save.setText("تطبيق"); cancel.setText("إلغاء");
        for (Button b : new Button[]{save, cancel}) {
            b.setAllCaps(false); b.setTextColor(c.text); b.setBackground(shape(c.surface2, 12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1);
            lp.setMargins(dp(3), dp(12), dp(3), 0); actions.addView(b, lp);
        }
        panel.addView(actions);
        cancel.setOnClickListener(v -> dialog.dismiss());
        save.setOnClickListener(v -> {
            boolean[] chosen = {assistant.isChecked(), tasks.isChecked()};
            dialog.dismiss();
            if ((chosen[0] || chosen[1]) && !Settings.canDrawOverlays(this)) {
                pendingFloating = chosen;
                try { startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())), 51); }
                catch (RuntimeException e) { Toast.makeText(this, "إذن النافذة غير متاح", Toast.LENGTH_LONG).show(); }
            } else applyFloating(chosen);
        });
        dialog.setContentView(panel);
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dialog.show();
        int width = Math.min(dp(420), getResources().getDisplayMetrics().widthPixels - dp(32));
        dialog.getWindow().setLayout(width, -2);
    }
    private void applyFloating(boolean[] chosen) {
        prefs().edit().putBoolean("overlayAssistant", chosen[0]).putBoolean("overlayTasks", chosen[1]).apply();
        Intent service = new Intent(this, FloatingService.class);
        if (chosen[0] || chosen[1]) {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(service); else startService(service);
        } else stopService(service);
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 51) {
            if (Settings.canDrawOverlays(this) && pendingFloating != null) applyFloating(pendingFloating);
            else Toast.makeText(this, "يلزم السماح بالظهور فوق التطبيقات", Toast.LENGTH_LONG).show();
            pendingFloating = null;
        }
    }
    boolean showingStudy() { return tab == 4; }
    void updatePagePadding() {
        if (page == null) return;
        int side = Math.max(16, (getResources().getConfiguration().screenWidthDp - 680) / 2);
        page.setPadding(dp(side), dp(16), dp(side), dp(20));
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        updatePagePadding();
        if (tab == 4) renderPage();
    }
    void addStudyTask(String text, String time, boolean reminder) {
        if (!webReady) { Toast.makeText(this, "انتظر تحميل نمو", Toast.LENGTH_SHORT).show(); return; }
        web.evaluateJavascript("window.namouAddStudyTask(" + JSONObject.quote(text) + "," +
            JSONObject.quote(time) + "," + reminder + ")", null);
    }
    void completeStudyTask(String id) {
        if (!webReady) return;
        web.evaluateJavascript("window.namouCompleteStudyTask(" + JSONObject.quote(id) + ")", null);
    }
    void prayerPage() {
        label("مواقيت الصلاة", 25, colors().accent);
        label("اختر مدينتك في الجزائر. تُرسل إحداثيات المدينة المختارة إلى AlAdhan لجلب المواقيت.", 14, colors().text);
        Spinner city = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, PrayerService.CITIES) {
            private View themed(View view) {
                TextView text = (TextView) view;
                text.setTextColor(colors().text); text.setBackgroundColor(colors().surface2);
                text.setPadding(dp(12), dp(10), dp(12), dp(10)); return text;
            }
            @Override public View getView(int position, View convert, android.view.ViewGroup parent) {
                return themed(super.getView(position, convert, parent));
            }
            @Override public View getDropDownView(int position, View convert, android.view.ViewGroup parent) {
                return themed(super.getDropDownView(position, convert, parent));
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        city.setPopupBackgroundDrawable(shape(colors().surface2, 12));
        city.setAdapter(adapter); city.setSelection(PrayerService.city(this));
        page.addView(city);
        city.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> p) {}
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos == PrayerService.city(MainActivity.this)) return;
                prefs().edit().putInt("cityIndex", pos).apply();
                Reminders.rebuild(MainActivity.this);
                if (prefs().getBoolean("prayerEnabled", false)) refreshPrayers();
                renderPage();
            }
        });
        toggle("تفعيل تذكيرات الصلاة", prefs().getBoolean("prayerEnabled", false), value -> {
            prefs().edit().putBoolean("prayerEnabled", value).apply();
            Reminders.rebuild(this);
            if (value) refreshPrayers();
            renderPage();
        });
        toggle("تذكير الأذكار صباحًا ومساءً", prefs().getBoolean("adhkarEnabled", false), value -> {
            prefs().edit().putBoolean("adhkarEnabled", value).apply();
            Reminders.rebuild(this);
            if (value && !prefs().getBoolean("prayerEnabled", false))
                Toast.makeText(this, "فعّل تذكيرات الصلاة أولًا", Toast.LENGTH_LONG).show();
        });
        button("تحديث المواقيت", () -> {
            if (!prefs().getBoolean("prayerEnabled", false)) {
                Toast.makeText(this, "فعّل تذكيرات الصلاة أولًا", Toast.LENGTH_SHORT).show(); return;
            }
            refreshPrayers();
        });
        JSONObject times = PrayerService.today(this);
        label("اليوم  " + LocalDate.now(Reminders.ALGERIA), 18, colors().accent);
        for (int i = 0; i < Reminders.PRAYER_KEYS.length; i++)
            label(Reminders.PRAYER_NAMES[i] + "     " + times.optString(Reminders.PRAYER_KEYS[i], "—"), 18, colors().text);
        label(prefs().getString("prayerStatus", "لم تُجلب المواقيت بعد"), 13, colors().text);
        label("التوقيت بتوقيت الجزائر وبطريقة حساب الجزائر. قارن المواقيت بإعلان المسجد المحلي.", 13, colors().text);
        notificationButton();
    }
    void refreshPrayers() {
        prefs().edit().putString("prayerStatus", "جارٍ تحديث المواقيت…").apply();
        PrayerService.refresh(this, () -> { if (tab == 1 && !isFinishing()) renderPage(); });
    }
    void notificationButton() {
        button("السماح بالإشعارات", () -> {
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 10);
            else Toast.makeText(this, "الإشعارات متاحة إذا كانت مفعلة في إعدادات التطبيق", Toast.LENGTH_LONG).show();
        });
        button("إرسال إشعار تجريبي", () -> {
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "اسمح بالإشعارات أولًا", Toast.LENGTH_SHORT).show(); return;
            }
            Reminders.notifyUser(this, "test", Reminders.PRAYER, "نمو", "هذا إشعار تجريبي");
        });
    }
    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == 10 && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            Reminders.rebuild(this);
            Toast.makeText(this, "تم السماح بالإشعارات", Toast.LENGTH_SHORT).show();
        }
    }
    void dhikrPage() {
        label("الأذكار", 25, colors().accent);
        button("أذكار الصباح", () -> { dhikrTab = 0; renderPage(); });
        button("أذكار المساء", () -> { dhikrTab = 1; renderPage(); });
        String morningEvening = dhikrTab == 0
            ? "اللهم بك أصبحنا وبك أمسينا وبك نحيا وبك نموت وإليك النشور"
            : "اللهم بك أمسينا وبك أصبحنا وبك نحيا وبك نموت وإليك المصير";
        String[] texts = {morningEvening, "سبحان الله وبحمده", "أستغفر الله وأتوب إليه",
            "لا إله إلا الله وحده لا شريك له، له الملك وله الحمد وهو على كل شيء قدير"};
        String key = "dhikr:" + LocalDate.now(Reminders.ALGERIA) + ":" + dhikrTab + ":";
        label(dhikrTab == 0 ? "ورد الصباح" : "ورد المساء", 18, colors().accent);
        for (int i = 0; i < texts.length; i++) {
            label(texts[i], 19, colors().text);
            String counterKey = key + i;
            Button count = new Button(this);
            count.setText("العدد: " + prefs().getInt(counterKey, 0));
            count.setTextColor(colors().text); count.setBackground(shape(colors().surface2, 14));
            count.setOnClickListener(v -> {
                int n = prefs().getInt(counterKey, 0) + 1;
                prefs().edit().putInt(counterKey, n).apply();
                count.setText("العدد: " + n);
            });
            page.addView(count);
        }
        button("تصفير عدّاد هذه الجلسة", () -> {
            SharedPreferences.Editor e = prefs().edit();
            for (int i = 0; i < texts.length; i++) e.remove(key + i);
            e.apply(); renderPage();
        });
        label("مختارات من أذكار الصباح والمساء والذكر العام. تُحفظ العدادات لكل يوم.", 13, colors().text);
    }
    void focusPage() {
        button("النوافذ العائمة", this::floatingSettings);
        label("وضع التركيز", 25, colors().accent);
        focusClock = label("لا جلسة تركيز نشطة", 24, colors().text);
        label("تُوقف تذكيرات المهام أثناء الجلسة. تبقى تذكيرات الصلاة والأذكار مفعلة.", 14, colors().text);
        NotificationManager nm = getSystemService(NotificationManager.class);
        boolean access = nm.isNotificationPolicyAccessGranted();
        toggle("عدم الإزعاج على الجهاز أثناء التركيز", prefs().getBoolean("systemDnd", false), value -> {
            prefs().edit().putBoolean("systemDnd", value).apply();
            if (value && !nm.isNotificationPolicyAccessGranted())
                Toast.makeText(this, "يلزم منح وصول عدم الإزعاج لتفعيل هذا الخيار", Toast.LENGTH_LONG).show();
        });
        if (!access) button("فتح إعداد وصول عدم الإزعاج", () -> {
            try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); }
            catch (RuntimeException e) { Toast.makeText(this, "الإعداد غير متاح", Toast.LENGTH_SHORT).show(); }
        });
        for (int minutes : new int[]{25, 50}) button("بدء " + minutes + " دقيقة", () -> {
            Reminders.startFocus(this, minutes, prefs().getBoolean("systemDnd", false));
            renderPage();
        });
        button("إنهاء التركيز", () -> { Reminders.endFocus(this); Reminders.rebuild(this); renderPage(); });
        notificationButton();
        long seconds = Math.max(0, (prefs().getLong("focusEnd", 0) - System.currentTimeMillis() + 999) / 1000);
        if (seconds > 0) focusClock.setText(String.format(java.util.Locale.US, "%02d:%02d", seconds / 60, seconds % 60));
    }
}
