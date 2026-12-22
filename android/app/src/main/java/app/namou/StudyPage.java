package app.namou;

import android.app.TimePickerDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;

final class StudyPage {
    private int GREEN, INK, MUTED, WHITE, PALE, GOLD;
    private final MainActivity a;
    private LinearLayout box;
    private TextView clock;
    private int section;
    private String subject = "", taskDraft = "", taskTime = "";
    private boolean taskReminder;
    private final String[] badgeIds = {"leaf", "book", "sun", "moon", "flower", "spark", "rain", "tree", "star", "mountain", "gem", "dawn"};
    private final String[] badgeNames = {"🌱 الورقة", "📚 الكتب", "☀️ الشروق", "🌙 القمر", "🌸 الزهرة", "✨ اللمعان", "🌦️ المطر", "🌳 الشجرة", "⭐ النجمة", "⛰️ الجبل", "💎 البلورة", "🌅 الفجر"};
    private final int[] costs = {10, 20, 35, 45, 55, 65, 75, 90, 110, 130, 160, 200};

    StudyPage(MainActivity activity) { a = activity; }
    private int dp(int n) { return a.dp(n); }
    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private TextView label(LinearLayout parent, String text, int size, int color) {
        TextView v = new TextView(a);
        v.setText(text); v.setTextSize(size); v.setTextColor(color);
        v.setGravity(Gravity.START); v.setPadding(0, dp(4), 0, dp(4));
        parent.addView(v, new LinearLayout.LayoutParams(-1, -2));
        return v;
    }
    private LinearLayout vertical() {
        LinearLayout v = new LinearLayout(a); v.setOrientation(LinearLayout.VERTICAL); return v;
    }
    private LinearLayout card(String title) {
        LinearLayout card = vertical();
        card.setBackground(shape(WHITE, 18)); card.setPadding(dp(14), dp(12), dp(14), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(12);
        a.page.addView(card, lp);
        if (!title.isEmpty()) label(card, title, 19, GREEN);
        return card;
    }
    private Button button(LinearLayout parent, String text, Runnable action) {
        Button b = new Button(a);
        b.setText(text); b.setAllCaps(false); b.setTextSize(14);
        b.setTextColor(INK); b.setBackground(shape(PALE, 12)); b.setMinHeight(dp(46)); b.setOnClickListener(v -> action.run());
        parent.addView(b, new LinearLayout.LayoutParams(-1, -2)); return b;
    }
    private LinearLayout row(LinearLayout parent) {
        LinearLayout r = new LinearLayout(a); r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL); parent.addView(r, new LinearLayout.LayoutParams(-1, -2)); return r;
    }
    private void chip(LinearLayout row, String text, boolean active, Runnable action) {
        TextView v = new TextView(a);
        v.setText(text); v.setTextSize(14); v.setGravity(Gravity.CENTER); v.setTextColor(active ? a.colors().bg : INK);
        v.setBackground(shape(active ? GREEN : PALE, 12)); v.setPadding(dp(3), dp(9), dp(3), dp(9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1); lp.setMargins(dp(2), 0, dp(2), 0);
        row.addView(v, lp); v.setOnClickListener(w -> action.run());
    }
    private EditText input(LinearLayout parent, String hint, String value, int max, java.util.function.Consumer<String> update) {
        EditText e = new EditText(a);
        e.setTextColor(INK); e.setHintTextColor(MUTED); e.setSingleLine(true); e.setTextSize(16); e.setHint(hint); e.setText(value);
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(max)});
        parent.addView(e, new LinearLayout.LayoutParams(-1, -2));
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { update.accept(s.toString()); }
            public void afterTextChanged(Editable s) {}
        });
        return e;
    }
    private void progress(LinearLayout parent, int current, int goal) {
        ProgressBar bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(Math.max(1, goal)); bar.setProgress(Math.min(current, goal));
        bar.setProgressTintList(ColorStateList.valueOf(GREEN));
        parent.addView(bar, new LinearLayout.LayoutParams(-1, dp(14)));
    }
    private void toast(String text) { Toast.makeText(a, text, Toast.LENGTH_SHORT).show(); }
    void refresh() {
        if (!a.showingStudy()) return;
        int y = a.scroll.getScrollY();
        a.renderPage();
        a.scroll.post(() -> a.scroll.scrollTo(0, y));
    }
    void tick() {
        if (StudyStore.finishIfDue(a)) {
            Reminders.rebuild(a);
            Reminders.notifyUser(a, "study-end", Reminders.STUDY, "اكتملت جلسة الدراسة", "أضيفت نجومك إلى رصيدك.");
            refresh();
        } else if (clock != null) {
            long end = StudyStore.prefs(a).getLong("studyEnd", 0);
            long seconds = Math.max(0, (end - System.currentTimeMillis() + 999) / 1000);
            clock.setText(String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60));
        }
    }
    void render() {
        ThemePalette c = a.colors();
        GREEN = c.accent; INK = c.text; MUTED = c.muted;
        WHITE = c.surface; PALE = c.surface2; GOLD = c.gold;
        StudyStore.finishIfDue(a);
        clock = null;
        LocalDate today = LocalDate.now();
        int goal = StudyStore.prefs(a).getInt("studyGoal", 60);
        int minutes = StudyStore.minutes(a, today);
        String equipped = StudyStore.prefs(a).getString("equippedBadge", "");
        String badge = "🌱";
        for (int i = 0; i < badgeIds.length; i++) if (badgeIds[i].equals(equipped)) badge = badgeNames[i];
        label(a.page, badge + "  مساحة الدراسة", 24, GREEN);
        LinearLayout summary = card("هدف اليوم");
        label(summary, minutes + " / " + goal + " دقيقة  ·  ⭐ " + StudyStore.prefs(a).getInt("studyStars", 0), 16, INK);
        progress(summary, minutes, goal);
        LinearLayout tabs = row(a.page);
        chip(tabs, "الخطة", section == 0, () -> { section = 0; refresh(); });
        chip(tabs, "التقدم", section == 1, () -> { section = 1; refresh(); });
        chip(tabs, "الجوائز", section == 2, () -> { section = 2; refresh(); });
        label(a.page, "", 4, MUTED);
        if (section == 0) { sessions(); tasks(today); }
        if (section == 1) statistics(today, goal);
        if (section == 2) rewards();
    }
    private void sessions() {
        LinearLayout c = card("جلسة تركيز دراسي");
        long end = StudyStore.prefs(a).getLong("studyEnd", 0);
        if (end > System.currentTimeMillis()) {
            label(c, StudyStore.prefs(a).getString("studySubject", "دراسة"), 16, INK);
            clock = label(c, "", 30, GREEN); tick();
            button(c, "إنهاء مبكرًا", () -> {
                StudyStore.cancel(a); Reminders.rebuild(a); refresh();
            });
        } else {
            input(c, "المادة أو الموضوع", subject, 40, s -> subject = s);
            LinearLayout r = row(c);
            for (int duration : new int[]{25, 45, 50}) chip(r, duration + " د", false, () -> {
                if (subject.trim().isEmpty()) { toast("اكتب المادة أولًا"); return; }
                if (StudyStore.start(a, subject, duration)) { Reminders.rebuild(a); refresh(); }
            });
            label(c, "تُضاف نجوم بعد إكمال الجلسة.", 13, MUTED);
        }
    }
    private void tasks(LocalDate today) {
        LinearLayout c = card("مهام الدراسة اليوم");
        JSONArray tasks;
        try { tasks = new JSONArray(StudyStore.prefs(a).getString("tasks:" + today, "[]")); }
        catch (Exception e) { tasks = new JSONArray(); }
        int count = 0;
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject t = tasks.optJSONObject(i);
            if (t == null || !"study".equals(t.optString("cat"))) continue;
            count++;
            String id = t.optString("id");
            boolean done = t.optBoolean("done");
            String time = t.optString("time", "");
            label(c, (done ? "✓  " : "○  ") + t.optString("text") + (time.isEmpty() ? "" : "  ·  " + time), 16, done ? MUTED : INK);
            if (!done) button(c, "إتمام المهمة", () -> a.completeStudyTask(id));
        }
        if (count == 0) label(c, "أضف أول مهمة دراسية لليوم.", 14, MUTED);
        input(c, "مثال: مراجعة الفصل الأول", taskDraft, 120, s -> taskDraft = s);
        button(c, taskTime.isEmpty() ? "اختيار وقت اختياري" : "الوقت  " + taskTime, () -> {
            java.time.LocalTime now = java.time.LocalTime.now();
            new TimePickerDialog(a, (v, h, m) -> {
                taskTime = String.format(Locale.US, "%02d:%02d", h, m); refresh();
            }, now.getHour(), now.getMinute(), true).show();
        });
        if (!taskTime.isEmpty()) button(c, "إزالة الوقت", () -> { taskTime = ""; taskReminder = false; refresh(); });
        CheckBox reminder = new CheckBox(a); reminder.setText("تذكير عند الوقت المحدد");
        reminder.setChecked(taskReminder); reminder.setEnabled(!taskTime.isEmpty());
        reminder.setOnCheckedChangeListener((v, checked) -> taskReminder = checked);
        c.addView(reminder);
        button(c, "إضافة مهمة دراسية", () -> {
            if (taskDraft.trim().isEmpty()) { toast("اكتب المهمة أولًا"); return; }
            a.addStudyTask(taskDraft.trim(), taskTime, taskReminder);
            taskDraft = ""; taskTime = ""; taskReminder = false;
            toast("جارٍ إضافة المهمة");
        });
        LinearLayout tips = card("طريقة مراجعة قصيرة");
        label(tips, "١  اقرأ الفكرة الأساسية.\n٢  أغلق الكتاب وحاول شرحها.\n٣  راجع ما نسيت وحدد موعدًا للعودة.", 15, INK);
    }
    private void statistics(LocalDate today, int goal) {
        LinearLayout c = card("آخر سبعة أيام");
        for (int d = 6; d >= 0; d--) {
            LocalDate date = today.minusDays(d);
            int minutes = StudyStore.minutes(a, date);
            label(c, date.format(DateTimeFormatter.ofPattern("EEE d/M", new Locale("ar"))) + "  ·  " + minutes + " د", 14, INK);
            progress(c, minutes, goal);
        }
        Set<String> days = StudyStore.days(a);
        int streak = 0;
        LocalDate d = days.contains(today.toString()) ? today : today.minusDays(1);
        while (days.contains(d.toString())) { streak++; d = d.minusDays(1); }
        LinearLayout totals = card("إحصاءات الدراسة");
        label(totals, "إجمالي الدقائق  " + StudyStore.totalMinutes(a), 17, INK);
        label(totals, "أيام متتالية  " + streak, 17, INK);
        EditText e = new EditText(a);
        e.setSingleLine(true); e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        e.setHint("هدف الدقائق اليومي"); e.setText(String.valueOf(goal)); totals.addView(e);
        button(totals, "حفظ الهدف", () -> {
            try {
                int n = Integer.parseInt(e.getText().toString());
                if (n < 5 || n > 480) throw new NumberFormatException();
                StudyStore.prefs(a).edit().putInt("studyGoal", n).apply(); refresh();
            } catch (NumberFormatException ex) { toast("اختر بين 5 و480 دقيقة"); }
        });
        LinearLayout achievements = card("إنجازاتك");
        int total = StudyStore.totalMinutes(a);
        label(achievements, (total >= 25 ? "✓ " : "○ ") + "أول 25 دقيقة", 16, INK);
        label(achievements, (total >= 100 ? "✓ " : "○ ") + "100 دقيقة دراسة", 16, INK);
        label(achievements, (streak >= 3 ? "✓ " : "○ ") + "سلسلة 3 أيام", 16, INK);
    }
    private void rewards() {
        LinearLayout c = card("متجر الجوائز");
        label(c, "اكسب نجمة لكل مهمة دراسية مكتملة، ونجمة لكل 5 دقائق من جلسة مكتملة.", 15, MUTED);
        int columns = a.getResources().getConfiguration().screenWidthDp >= 600 ? 3 : 2;
        LinearLayout line = null;
        for (int i = 0; i < badgeIds.length; i++) {
            if (i % columns == 0) line = row(c);
            String id = badgeIds[i]; int cost = costs[i];
            LinearLayout tile = vertical();
            tile.setBackground(shape(PALE, 14));
            tile.setPadding(dp(8), dp(8), dp(8), dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(dp(3), dp(5), dp(3), dp(5));
            line.addView(tile, lp);
            label(tile, badgeNames[i], 16, INK);
            label(tile, "⭐ " + cost, 14, GOLD);
            boolean owned = StudyStore.prefs(a).getBoolean("badge:" + id, false);
            boolean equipped = id.equals(StudyStore.prefs(a).getString("equippedBadge", ""));
            Button buy = button(tile, equipped ? "مختارة" : owned ? "اختيار" : "شراء", () -> {
                if (owned) StudyStore.prefs(a).edit().putString("equippedBadge", id).apply();
                else if (!StudyStore.buy(a, id, cost)) { toast("رصيد النجوم غير كافٍ"); return; }
                refresh();
            });
            buy.setEnabled(!equipped);
            if (i == badgeIds.length - 1) {
                for (int j = i % columns + 1; j < columns; j++) {
                    View spacer = new View(a);
                    LinearLayout.LayoutParams empty = new LinearLayout.LayoutParams(0, 1, 1);
                    empty.setMargins(dp(3), 0, dp(3), 0);
                    line.addView(spacer, empty);
                }
            }
        }
    }
}
