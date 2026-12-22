package app.namou;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.Set;

final class StudyStore {
    static SharedPreferences prefs(Context c) { return Reminders.prefs(c); }
    static synchronized boolean start(Context c, String subject, int minutes) {
        if (minutes < 5 || minutes > 90 || subject.trim().isEmpty()) return false;
        finishIfDue(c);
        SharedPreferences p = prefs(c);
        if (p.getLong("studyEnd", 0) > System.currentTimeMillis()) return false;
        p.edit().putLong("studyEnd", System.currentTimeMillis() + minutes * 60000L)
            .putInt("studyMinutes", minutes).putString("studySubject", subject.trim().substring(0, Math.min(40, subject.trim().length()))).apply();
        return true;
    }
    static synchronized boolean finishIfDue(Context c) {
        SharedPreferences p = prefs(c);
        long end = p.getLong("studyEnd", 0);
        if (end == 0 || end > System.currentTimeMillis()) return false;
        try {
            JSONArray history = history(c);
            int minutes = p.getInt("studyMinutes", 25);
            JSONObject item = new JSONObject();
            item.put("date", Instant.ofEpochMilli(end).atZone(ZoneId.systemDefault()).toLocalDate().toString());
            item.put("subject", p.getString("studySubject", "دراسة"));
            item.put("minutes", minutes);
            history.put(item);
            p.edit().putString("studyHistory", history.toString())
                .putInt("studyStars", p.getInt("studyStars", 0) + Math.max(1, minutes / 5))
                .remove("studyEnd").remove("studyMinutes").remove("studySubject").apply();
            return true;
        } catch (Exception e) { return false; }
    }
    static synchronized void cancel(Context c) {
        if (!finishIfDue(c)) prefs(c).edit().remove("studyEnd").remove("studyMinutes").remove("studySubject").apply();
    }
    static JSONArray history(Context c) {
        try { return new JSONArray(prefs(c).getString("studyHistory", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }
    static int minutes(Context c, LocalDate day) {
        JSONArray h = history(c);
        int sum = 0;
        for (int i = 0; i < h.length(); i++) {
            JSONObject item = h.optJSONObject(i);
            if (item != null && day.toString().equals(item.optString("date"))) sum += item.optInt("minutes");
        }
        return sum;
    }
    static int totalMinutes(Context c) {
        JSONArray h = history(c);
        int sum = 0;
        for (int i = 0; i < h.length(); i++) if (h.optJSONObject(i) != null) sum += h.optJSONObject(i).optInt("minutes");
        return sum;
    }
    static Set<String> days(Context c) {
        Set<String> days = new HashSet<>();
        JSONArray h = history(c);
        for (int i = 0; i < h.length(); i++) if (h.optJSONObject(i) != null) days.add(h.optJSONObject(i).optString("date"));
        return days;
    }
    static synchronized boolean buy(Context c, String badge, int cost) {
        SharedPreferences p = prefs(c);
        if (p.getBoolean("badge:" + badge, false) || p.getInt("studyStars", 0) < cost) return false;
        p.edit().putBoolean("badge:" + badge, true).putInt("studyStars", p.getInt("studyStars", 0) - cost)
            .putString("equippedBadge", badge).apply();
        return true;
    }
    static synchronized void recordCompletedTasks(Context c, String date, String json) {
        try {
            SharedPreferences p = prefs(c);
            Set<String> earned = new HashSet<>(p.getStringSet("studyTaskRewards", new HashSet<>()));
            JSONArray tasks = new JSONArray(json);
            int added = 0;
            for (int i = 0; i < tasks.length(); i++) {
                JSONObject task = tasks.optJSONObject(i);
                if (task == null || !"study".equals(task.optString("cat")) || !task.optBoolean("done")) continue;
                String id = date + ":" + task.optString("id");
                if (earned.add(id)) added++;
            }
            if (added > 0) p.edit().putStringSet("studyTaskRewards", earned)
                .putInt("studyStars", p.getInt("studyStars", 0) + added).apply();
        } catch (Exception ignored) {}
    }
}
