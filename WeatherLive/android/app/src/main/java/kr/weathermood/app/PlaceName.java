package kr.weathermood.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Address;
import android.location.Geocoder;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

/** Neighbourhood name (for example "가경동") for the saved weather location. */
final class PlaceName {
    private PlaceName() {
    }

    static String cached(SharedPreferences prefs) {
        return prefs.getString("placeName", "");
    }

    /** Looks the name up on a background thread when the location changed noticeably. */
    static void update(Context context) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = Settings.get(app);
        if (!prefs.contains("lat") || !Geocoder.isPresent()) {
            return;
        }
        double lat = prefs.getFloat("lat", 0.0f);
        double lon = prefs.getFloat("lon", 0.0f);
        if (!cached(prefs).isEmpty()
                && Math.abs(prefs.getFloat("placeLat", 0.0f) - lat) < 0.005d
                && Math.abs(prefs.getFloat("placeLon", 0.0f) - lon) < 0.005d) {
            return;
        }
        new Thread(() -> {
            try {
                List<Address> list = new Geocoder(app, Locale.KOREA).getFromLocation(lat, lon, 1);
                if (list == null || list.isEmpty()) {
                    return;
                }
                String name = pick(list.get(0));
                if (!name.isEmpty()) {
                    prefs.edit().putString("placeName", name).putFloat("placeLat", (float) lat).putFloat("placeLon", (float) lon).apply();
                }
            } catch (IOException | IllegalArgumentException e) {
                // Keep the previous name; the screen falls back to "현재 위치".
            }
        }, "place-name").start();
    }

    private static String pick(Address address) {
        String[] candidates = {address.getThoroughfare(), address.getSubLocality(), address.getLocality(), address.getAdminArea()};
        for (String c : candidates) {
            if (c != null && c.matches(".*(동|읍|면|리|가)$")) {
                return c;
            }
        }
        for (String c : candidates) {
            if (c != null && !c.trim().isEmpty()) {
                return c;
            }
        }
        return "";
    }
}
