package app.namou;

import android.annotation.SuppressLint;
import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import java.util.function.Consumer;

final class PrayerLocator implements LocationListener {
    private final LocationManager manager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Consumer<Location> found;
    private final Runnable failed;
    private boolean active;
    private boolean precise;
    private Location best;
    private final Runnable timeout;
    PrayerLocator(Context context, Consumer<Location> found, Runnable failed) {
        manager = context.getSystemService(LocationManager.class);
        this.found = found; this.failed = failed;
        timeout = () -> {
            Location result = best;
            stop();
            if (result != null) found.accept(result); else failed.run();
        };
    }
    @SuppressLint("MissingPermission")
    void start(boolean precise) {
        if (active) return;
        this.precise = precise;
        best = null;
        boolean requested = false;
        String[] providers = precise
            ? new String[]{LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER}
            : new String[]{LocationManager.NETWORK_PROVIDER};
        for (String provider : providers) {
            try {
                if (!manager.isProviderEnabled(provider)) continue;
                manager.requestLocationUpdates(provider, 1000, 0, this, Looper.getMainLooper());
                requested = true;
            } catch (RuntimeException ignored) {}
        }
        if (!requested) { failed.run(); return; }
        active = true;
        handler.postDelayed(timeout, 30000);
    }
    void stop() {
        handler.removeCallbacks(timeout);
        if (active) {
            try { manager.removeUpdates(this); } catch (RuntimeException ignored) {}
        }
        active = false;
    }
    @Override public void onLocationChanged(Location location) {
        if (!active) return;
        long age = android.os.SystemClock.elapsedRealtimeNanos() - location.getElapsedRealtimeNanos();
        if (age > 120000000000L) return;
        if (best == null || (location.hasAccuracy() && (!best.hasAccuracy() || location.getAccuracy() < best.getAccuracy())))
            best = location;
        if (precise && (!location.hasAccuracy() || location.getAccuracy() > 1000)) return;
        stop(); found.accept(location);
    }
    @Override public void onProviderEnabled(String provider) {}
    @Override public void onProviderDisabled(String provider) {}
    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
}
