package app.namou;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;
import java.time.ZoneId;
import java.util.Locale;

final class PrayerPlace {
    static boolean automatic(Context c) {
        return !"city".equals(Reminders.prefs(c).getString("locationMode", "auto"))
            && !"name".equals(Reminders.prefs(c).getString("locationMode", "auto"));
    }
    static boolean hasFix(Context c) {
        SharedPreferences p = Reminders.prefs(c);
        return p.contains("geoLat") && p.contains("geoLon");
    }
    static String key(Context c) {
        SharedPreferences p = Reminders.prefs(c);
        if (automatic(c)) {
            if (!hasFix(c)) return "";
            return String.format(Locale.US, "geo:%.3f:%.3f", latitude(c), longitude(c));
        }
        if ("name".equals(p.getString("locationMode", ""))) {
            String name = p.getString("customCity", "");
            return name.isEmpty() ? "" : "name:" + name;
        }
        return String.valueOf(PrayerService.city(c));
    }
    static double latitude(Context c) {
        return Double.longBitsToDouble(Reminders.prefs(c).getLong("geoLat", 0));
    }
    static double longitude(Context c) {
        return Double.longBitsToDouble(Reminders.prefs(c).getLong("geoLon", 0));
    }
    static ZoneId zone(Context c) {
        if (!automatic(c) || !hasFix(c)) return Reminders.ALGERIA;
        double lat = latitude(c), lon = longitude(c);
        if (lat >= 18 && lat <= 38 && lon >= -9 && lon <= 13) return Reminders.ALGERIA;
        return ZoneId.systemDefault();
    }
    static boolean saveFix(Context c, Location fix) {
        if (hasFix(c)) {
            float[] distance = new float[1];
            Location.distanceBetween(latitude(c), longitude(c), fix.getLatitude(), fix.getLongitude(), distance);
            if (distance[0] < 1000) {
                Reminders.prefs(c).edit().putLong("geoUpdated", System.currentTimeMillis()).apply();
                return false;
            }
        }
        double lat = Math.round(fix.getLatitude() * 1000) / 1000.0;
        double lon = Math.round(fix.getLongitude() * 1000) / 1000.0;
        String before = key(c);
        Reminders.prefs(c).edit()
            .putLong("geoLat", Double.doubleToLongBits(lat))
            .putLong("geoLon", Double.doubleToLongBits(lon))
            .putLong("geoUpdated", System.currentTimeMillis()).apply();
        return !before.equals(key(c));
    }
    static String description(Context c) {
        SharedPreferences p = Reminders.prefs(c);
        if (automatic(c)) return hasFix(c)
            ? String.format(Locale.US, "الموقع التلقائي · %.2f, %.2f", latitude(c), longitude(c))
            : "لم يحدد الموقع بعد";
        if ("name".equals(p.getString("locationMode", ""))) return p.getString("customCity", "");
        return PrayerService.CITIES[PrayerService.city(c)];
    }
    private PrayerPlace() {}
}
