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
        try {
            String key = "prayer:" + city(c) + ":" + LocalDate.now(Reminders.ALGERIA);
            return new JSONObject(Reminders.prefs(c).getString(key, "{}"));
        } catch (Exception e) { return new JSONObject(); }
    }
    static void refresh(Context context, Runnable done) {
        Context c = context.getApplicationContext();
        IO.execute(() -> {
            SharedPreferences p = Reminders.prefs(c);
            int city = city(c);
            try {
                if (p.getBoolean("prayerEnabled", false)) {
                    LocalDate now = LocalDate.now(Reminders.ALGERIA);
                    fetch(c, city, now);
                    fetch(c, city, now.plusMonths(1));
                    p.edit().putString("prayerStatus", "تم تحديث المواقيت").apply();
                }
            } catch (Exception e) {
                p.edit().putString("prayerStatus", "تعذّر التحديث. تحقق من الاتصال وأعد المحاولة.").apply();
            } finally {
                Reminders.rebuild(c);
                if (done != null) new Handler(Looper.getMainLooper()).post(done);
            }
        });
    }
    private static void fetch(Context c, int city, LocalDate month) throws Exception {
        double[] coord = COORDS[city];
        String address = "https://api.aladhan.com/v1/calendar/" + month.getYear() + "/" + month.getMonthValue()
            + "?latitude=" + coord[0] + "&longitude=" + coord[1] + "&method=19&timezonestring=Africa%2FAlgiers";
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
                for (String key : Reminders.PRAYER_KEYS) {
                    String time = source.getString(key).substring(0, 5);
                    if (Reminders.at(date, time, Reminders.ALGERIA) == 0) throw new IllegalStateException("Invalid time");
                    times.put(key, time);
                }
                edit.putString("prayer:" + city + ":" + date, times.toString());
            }
            edit.apply();
        } finally { conn.disconnect(); }
    }
}
