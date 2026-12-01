package kr.weathermood.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The places shown on the forecast screen: the current location (from GPS,
 * id "") first, then up to {@link #MAX} places the user added. The selected
 * one is "placeIndex" in the preferences.
 */
final class Places {
    static final int MAX = 4;

    static final class Place {
        /** "" for the current location. */
        final String id;
        final String name;
        final String admin;
        final double lat;
        final double lon;

        Place(String id, String name, String admin, double lat, double lon) {
            this.id = id;
            this.name = name;
            this.admin = admin;
            this.lat = lat;
            this.lon = lon;
        }

        boolean here() {
            return id.isEmpty();
        }

        /** "forecast" -> "forecast.json" for the current location, "forecast-<id>.json" otherwise. */
        String file(String base) {
            return here() ? base + ".json" : base + "-" + id + ".json";
        }

        /** Preference key for this place's own values (errors). */
        String key(String base) {
            return here() ? base : base + "_" + id;
        }

        JSONObject toJson() throws JSONException {
            return new JSONObject().put("id", id).put("name", name).put("admin", admin).put("lat", lat).put("lon", lon);
        }
    }

    private Places() {
    }

    /** The current location, or null before the first location fix. */
    static Place here(Context context) {
        SharedPreferences prefs = Settings.get(context);
        if (!prefs.contains("lat")) {
            return null;
        }
        return new Place("", PlaceName.cached(prefs), PlaceName.admin(prefs), prefs.getFloat("lat", 0f), prefs.getFloat("lon", 0f));
    }

    static List<Place> saved(SharedPreferences prefs) {
        List<Place> out = new ArrayList<>();
        try {
            JSONArray list = new JSONArray(prefs.getString("places", "[]"));
            for (int i = 0; i < list.length() && out.size() < MAX; i++) {
                JSONObject o = list.getJSONObject(i);
                out.add(new Place(o.getString("id"), o.optString("name"), o.optString("admin"), o.getDouble("lat"), o.getDouble("lon")));
            }
        } catch (JSONException e) {
            // A damaged list counts as empty.
        }
        return out;
    }

    /** Current location (when known) followed by the saved places. */
    static List<Place> all(Context context) {
        List<Place> out = new ArrayList<>();
        Place here = here(context);
        if (here != null) {
            out.add(here);
        }
        out.addAll(saved(Settings.get(context)));
        return out;
    }

    static int activeIndex(Context context) {
        int n = all(context).size();
        return n == 0 ? 0 : Math.max(0, Math.min(n - 1, Settings.get(context).getInt("placeIndex", 0)));
    }

    /** The selected place, or null when there is none yet. */
    static Place active(Context context) {
        List<Place> list = all(context);
        return list.isEmpty() ? null : list.get(activeIndex(context));
    }

    static void select(Context context, int index) {
        Settings.get(context).edit().putInt("placeIndex", index).apply();
    }

    /** Adds a place and selects it; false when the list is full. */
    static boolean add(Context context, String name, String admin, double lat, double lon) {
        SharedPreferences prefs = Settings.get(context);
        List<Place> list = saved(prefs);
        if (list.size() >= MAX) {
            return false;
        }
        String id = String.format(Locale.ROOT, "p%d", System.currentTimeMillis());
        list.add(new Place(id, name, admin, lat, lon));
        store(prefs, list, all(context).size());
        return true;
    }

    static void remove(Context context, String id) {
        SharedPreferences prefs = Settings.get(context);
        List<Place> list = saved(prefs);
        list.removeIf(p -> p.id.equals(id));
        store(prefs, list, 0);
        for (String base : new String[]{"forecast", "weekly", "air"}) {
            new java.io.File(context.getFilesDir(), base + "-" + id + ".json").delete();
        }
    }

    /** Moves an added place up (-1) or down (+1); the selected place stays selected. */
    static void move(Context context, String id, int delta) {
        SharedPreferences prefs = Settings.get(context);
        Place active = active(context);
        List<Place> list = saved(prefs);
        int i = -1;
        for (int k = 0; k < list.size(); k++) {
            if (list.get(k).id.equals(id)) {
                i = k;
            }
        }
        int j = i + delta;
        if (i < 0 || j < 0 || j >= list.size()) {
            return;
        }
        Place t = list.get(i);
        list.set(i, list.get(j));
        list.set(j, t);
        int offset = here(context) != null ? 1 : 0;
        int select = 0;
        for (int k = 0; active != null && k < list.size(); k++) {
            if (list.get(k).id.equals(active.id)) {
                select = k + offset;
            }
        }
        store(prefs, list, active != null && active.here() ? 0 : select);
    }

    private static void store(SharedPreferences prefs, List<Place> list, int select) {
        JSONArray out = new JSONArray();
        try {
            for (Place p : list) {
                out.put(p.toJson());
            }
        } catch (JSONException e) {
            return;
        }
        prefs.edit().putString("places", out.toString()).putInt("placeIndex", select).apply();
    }
}
