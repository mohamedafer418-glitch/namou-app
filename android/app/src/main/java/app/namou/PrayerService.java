package app.namou;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.time.LocalDate;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class PrayerService {
    static final String[] CITIES = {"الجزائر", "وهران", "مستغانم", "قسنطينة", "عنابة", "سطيف", "بجاية", "تلمسان", "بسكرة", "أدرار", "ورقلة", "غرداية"};
    static final double[][] COORDS = {
        {36.75, 3.06}, {35.70, -0.64}, {35.93, 0.09}, {36.37, 6.61},
        {36.90, 7.77}, {36.19, 5.41}, {36.75, 5.06}, {34.88, -1.32},
        {34.85, 5.73}, {27.87, -0.29}, {31.95, 5.33}, {32.49, 3.67}
    };
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    static int city(Context c) {
        int i = Reminders.prefs(c).getInt("cityIndex", 0);
        return i >= 0 && i < CITIES.length ? i : 0;
    }
    static JSONObject today(Context c) {
        String key = PrayerPlace.key(c);
        if (key.isEmpty()) return new JSONObject();
        try {
            return new JSONObject(Reminders.prefs(c).getString(
                "prayer:" + key + ":" + LocalDate.now(PrayerPlace.zone(c)), "{}"));
        } catch (Exception e) { return new JSONObject(); }
    }
    static void refresh(Context context, Runnable done) {
        Context c = context.getApplicationContext();
        String key = PrayerPlace.key(c);
        java.time.ZoneId zone = PrayerPlace.zone(c);
        IO.execute(() -> {
            SharedPreferences p = Reminders.prefs(c);
            try {
                if (!key.isEmpty()) {
                    LocalDate now = LocalDate.now(zone);
                    fetch(c, key, zone, now);
                    fetch(c, key, zone, now.plusMonths(1));
                    if (key.equals(PrayerPlace.key(c)))
                        p.edit().putString("prayerStatus", "تم تحديث المواقيت").apply();
                }
            } catch (Exception e) {
                if (key.equals(PrayerPlace.key(c)))
                    p.edit().putString("prayerStatus", "تعذّر التحديث. تحقق من الاتصال وأعد المحاولة.").apply();
            } finally {
                Reminders.rebuild(c);
                if (done != null) new Handler(Looper.getMainLooper()).post(done);
            }
        });
    }
    private static void fetch(Context c, String key, java.time.ZoneId zone, LocalDate month) throws Exception {
        String endpoint = "calendar/" + month.getYear() + "/" + month.getMonthValue();
        String query;
        if (key.startsWith("name:")) {
            endpoint = "calendarByCity/" + month.getYear() + "/" + month.getMonthValue();
            query = "city=" + java.net.URLEncoder.encode(key.substring(5), "UTF-8") + "&country=Algeria";
        } else {
            double lat, lon;
            if (key.startsWith("geo:")) {
                String[] parts = key.split(":");
                lat = Double.parseDouble(parts[1]); lon = Double.parseDouble(parts[2]);
            } else {
                int index = Integer.parseInt(key);
                lat = COORDS[index][0]; lon = COORDS[index][1];
            }
            query = "latitude=" + lat + "&longitude=" + lon;
        }
        String address = "https://api.aladhan.com/v1/" + endpoint + "?" + query
            + "&method=19&timezonestring=" + java.net.URLEncoder.encode(zone.getId(), "UTF-8");
        HttpURLConnection conn = (HttpURLConnection) new URL(address).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        try {
            if (conn.getResponseCode() != 200) throw new IllegalStateException("Prayer service unavailable");
            StringBuilder body = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                String line;
                while ((line = reader.readLine()) != null) body.append(line);
            }
            JSONArray days = new JSONObject(body.toString()).getJSONArray("data");
            SharedPreferences.Editor edit = Reminders.prefs(c).edit();
            for (int i = 0; i < days.length(); i++) {
                JSONObject day = days.getJSONObject(i);
                String gregorian = day.getJSONObject("date").getJSONObject("gregorian").getString("date");
                LocalDate date = LocalDate.parse(gregorian, java.time.format.DateTimeFormatter.ofPattern("dd-MM-uuuu"));
                JSONObject source = day.getJSONObject("timings");
                JSONObject times = new JSONObject();
                for (String prayer : Reminders.PRAYER_KEYS) {
                    String time = source.getString(prayer).substring(0, 5);
                    if (Reminders.at(date, time, zone) == 0) throw new IllegalStateException("Invalid time");
                    times.put(prayer, time);
                }
                edit.putString("prayer:" + key + ":" + date, times.toString());
            }
            edit.apply();
        } finally { conn.disconnect(); }
    }
}
