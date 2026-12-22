package app.namou;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

final class Reminders {
    static final String TASK = "tasks", PRAYER = "prayers", ADHKAR = "adhkar", STUDY = "study";
    static final ZoneId ALGERIA = ZoneId.of("Africa/Algiers");
    static final String[] PRAYER_KEYS = {"Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"};
    static final String[] PRAYER_NAMES = {"الفجر", "الظهر", "العصر", "المغرب", "العشاء"};
    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("namou_native", Context.MODE_PRIVATE);
    }
    static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(TASK, "تذكيرات المهام", NotificationManager.IMPORTANCE_DEFAULT));
        nm.createNotificationChannel(new NotificationChannel(PRAYER, "مواقيت الصلاة", NotificationManager.IMPORTANCE_DEFAULT));
        nm.createNotificationChannel(new NotificationChannel(ADHKAR, "الأذكار", NotificationManager.IMPORTANCE_DEFAULT));
        nm.createNotificationChannel(new NotificationChannel(STUDY, "جلسات الدراسة", NotificationManager.IMPORTANCE_DEFAULT));
    }
    static PendingIntent alarmIntent(Context c, String id, String channel, String title, String body) {
        Intent intent = new Intent(c, ReminderReceiver.class)
            .setData(new Uri.Builder().scheme("namou").authority("alarm").appendPath(id).build())
            .putExtra("id", id).putExtra("channel", channel).putExtra("title", title).putExtra("body", body);
        return PendingIntent.getBroadcast(c, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    static void schedule(Context c, String id, long at, String channel, String title, String body) {
        if (at <= System.currentTimeMillis()) return;
        c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, at, alarmIntent(c, id, channel, title, body));
    }
    static void cancel(Context c, String id) {
        c.getSystemService(AlarmManager.class).cancel(alarmIntent(c, id, "", "", ""));
    }
    static synchronized void syncTasks(Context c, String date, String json) {
        if (!date.matches("\\d{4}-\\d{2}-\\d{2}") || json.length() > 1000000) return;
        try {
            new JSONArray(json);
            StudyStore.recordCompletedTasks(c, date, json);
            prefs(c).edit().putString("tasks:" + date, json).apply();
            rebuild(c);
        } catch (Exception e) { Log.w("Namou", "Invalid task list", e); }
    }
    static long at(LocalDate date, String time, ZoneId zone) {
        if (time == null || !time.matches("\\d{2}:\\d{2}")) return 0;
        try {
            return LocalDateTime.of(date, LocalTime.parse(time)).atZone(zone).toInstant().toEpochMilli();
        } catch (RuntimeException e) { return 0; }
    }
    static synchronized void rebuild(Context c) {
        SharedPreferences p = prefs(c);
        StudyStore.finishIfDue(c);
        try {
            JSONArray previous = new JSONArray(p.getString("alarmIds", "[]"));
            for (int i = 0; i < previous.length(); i++) cancel(c, previous.getString(i));
            JSONArray ids = new JSONArray();
            long now = System.currentTimeMillis();
            List<String> expired = new ArrayList<>();
            for (String key : p.getAll().keySet()) {
                if (!key.startsWith("tasks:")) continue;
                LocalDate date = LocalDate.parse(key.substring(6));
                if (date.isBefore(LocalDate.now().minusDays(1))) { expired.add(key); continue; }
                JSONArray tasks = new JSONArray(p.getString(key, "[]"));
                for (int i = 0; i < tasks.length(); i++) {
                    JSONObject task = tasks.optJSONObject(i);
                    if (task == null || !task.optBoolean("reminder") || task.optBoolean("done")) continue;
                    long time = at(date, task.optString("time"), ZoneId.systemDefault());
                    if (time <= now) continue;
                    String id = "task:" + date + ":" + task.optString("id");
                    schedule(c, id, time, TASK, "تذكير بمهمة", task.optString("text"));
                    ids.put(id);
                }
            }
            if (p.getBoolean("prayerEnabled", false)) {
                String city = PrayerPlace.key(c);
                java.time.ZoneId prayerZone = PrayerPlace.zone(c);
                LocalDate today = LocalDate.now(prayerZone);
                for (int d = 0; d < 8; d++) {
                    LocalDate date = today.plusDays(d);
                    String raw = p.getString("prayer:" + city + ":" + date, "{}");
                    JSONObject times = new JSONObject(raw);
                    for (int i = 0; i < PRAYER_KEYS.length; i++) {
                        long time = at(date, times.optString(PRAYER_KEYS[i]), prayerZone);
                        if (time <= now) continue;
                        String id = "prayer:" + date + ":" + i;
                        schedule(c, id, time, PRAYER, "حان وقت صلاة " + PRAYER_NAMES[i], "أذان " + PRAYER_NAMES[i]);
                        ids.put(id);
                    }
                    if (p.getBoolean("adhkarEnabled", false)) {
                        String[] keys = {"Fajr", "Maghrib"};
                        String[] names = {"أذكار الصباح", "أذكار المساء"};
                        for (int i = 0; i < 2; i++) {
                            long time = at(date, times.optString(keys[i]), prayerZone);
                            if (time == 0) continue;
                            time += (i == 0 ? 20 : 15) * 60000L;
                            if (time <= now) continue;
                            String id = "adhkar:" + date + ":" + i;
                            schedule(c, id, time, ADHKAR, names[i], "وقت لقراءة الأذكار");
                            ids.put(id);
                        }
                    }
                }
            }
            String daily = "daily-refresh";
            long midnight = LocalDate.now(PrayerPlace.zone(c)).plusDays(1).atStartOfDay(PrayerPlace.zone(c)).toInstant().toEpochMilli() + 300000;
            schedule(c, daily, midnight, "maintenance", "", "");
            ids.put(daily);
            String focus = "focus-end";
            long end = p.getLong("focusEnd", 0);
            if (end > now) { schedule(c, focus, end, "focus", "", ""); ids.put(focus); }
            long studyEnd = p.getLong("studyEnd", 0);
            if (studyEnd > now) {
                schedule(c, "study-end", studyEnd, STUDY, "اكتملت جلسة الدراسة", "خذ استراحة وسجّل تقدمك.");
                ids.put("study-end");
            }
            SharedPreferences.Editor editor = p.edit().putString("alarmIds", ids.toString());
            for (String key : expired) editor.remove(key);
            editor.apply();
        } catch (Exception e) { Log.w("Namou", "Could not rebuild reminders", e); }
    }
    static void notifyUser(Context c, String id, String channel, String title, String body) {
        if (TASK.equals(channel) && prefs(c).getLong("focusEnd", 0) > System.currentTimeMillis()) return;
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        channels(c);
        Intent open = new Intent(c, MainActivity.class).putExtra("channel", channel)
            .setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tap = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(c, channel)
            .setSmallIcon(R.drawable.namou_notice).setContentTitle(title)
            .setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body))
            .setContentIntent(tap).setAutoCancel(true).build();
        c.getSystemService(NotificationManager.class).notify(id.hashCode(), notification);
    }
    static void endFocus(Context c) {
        SharedPreferences p = prefs(c);
        if (p.getBoolean("dndOwned", false)) {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            try {
                if (nm.isNotificationPolicyAccessGranted() &&
                    nm.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
            } catch (RuntimeException e) { Log.w("Namou", "Could not end DND", e); }
        }
        p.edit().remove("focusEnd").remove("dndOwned").apply();
    }
    static void startFocus(Context c, int minutes, boolean systemDnd) {
        endFocus(c);
        boolean owned = false;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (systemDnd && nm.isNotificationPolicyAccessGranted() &&
            nm.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_ALL) {
            try { nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY); owned = true; }
            catch (RuntimeException e) { Log.w("Namou", "Could not start DND", e); }
        }
        prefs(c).edit().putLong("focusEnd", System.currentTimeMillis() + minutes * 60000L)
            .putBoolean("dndOwned", owned).apply();
        rebuild(c);
    }
}
