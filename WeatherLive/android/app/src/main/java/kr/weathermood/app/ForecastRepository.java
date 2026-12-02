package kr.weathermood.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Short-term forecast (기상청 단기예보, getVilageFcst): hourly values for about
 * three days. The result is stored as JSON in the app's files directory and
 * "forecastAt" in the shared preferences signals the UI.
 */
final class ForecastRepository {
    private static final int[] BASE_HOURS = {2, 5, 8, 11, 14, 17, 20, 23};
    private static final long REFRESH_MS = 30 * 60 * 1000L;
    private static final java.util.Set<String> busy = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private ForecastRepository() {
    }

    static File file(Context context) {
        return new File(context.getFilesDir(), "forecast.json");
    }

    /** Latest base time whose data should be published (10 minutes after the hour). */
    static ZonedDateTime base(Instant now) {
        ZonedDateTime t = now.atZone(KmaLogic.KST).minusMinutes(10);
        for (int i = BASE_HOURS.length - 1; i >= 0; i--) {
            if (t.getHour() >= BASE_HOURS[i]) {
                return t.withHour(BASE_HOURS[i]).withMinute(0).withSecond(0).withNano(0);
            }
        }
        return t.minusDays(1).withHour(23).withMinute(0).withSecond(0).withNano(0);
    }

    static File file(Context context, Places.Place place) {
        return new File(context.getFilesDir(), place.file("forecast"));
    }

    static JSONObject load(Context context, Places.Place place) {
        return place == null ? null : read(file(context, place));
    }

    static JSONObject load(Context context) {
        return read(file(context));
    }

    private static JSONObject read(File f) {
        try {
            return new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        } catch (IOException | JSONException e) {
            return null;
        }
    }

    static void refresh(Context context, boolean force) {
        Places.Place here = Places.here(context);
        if (here != null) {
            refresh(context, here, force);
        }
    }

    /** The current location uses the GPS grid; an added place also gets its current conditions ("now"). */
    static void refresh(Context context, Places.Place place, boolean force) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = Settings.get(app);
        if (!WeatherRepository.configured(prefs) || place.here() && (!prefs.contains("nx") || !prefs.contains("ny"))) {
            return;
        }
        int[] grid = place.here() ? new int[]{prefs.getInt("nx", 0), prefs.getInt("ny", 0)} : KmaLogic.grid(place.lat, place.lon);
        ZonedDateTime base = base(Instant.now());
        JSONObject current = load(app, place);
        if (!force && current != null
                && current.optString("base").equals(KmaLogic.date(base) + KmaLogic.time(base))
                && current.optInt("nx") == grid[0] && current.optInt("ny") == grid[1]
                && System.currentTimeMillis() - current.optLong("fetchedAt") < (place.here() ? REFRESH_MS : 10 * 60 * 1000L)) {
            return;
        }
        if (!busy.add(place.id)) {
            return;
        }
        new Thread(() -> {
            try {
                String key = prefs.getString("apiKey", "").trim();
                JSONArray items;
                ZonedDateTime used = base;
                try {
                    items = request(key, used, grid);
                } catch (IOException e) {
                    if (!(e instanceof KmaRequest.Failure) || !"03".equals(((KmaRequest.Failure) e).code)) {
                        throw e;
                    }
                    used = base(used.toInstant().minusSeconds(60));
                    items = request(key, used, grid);
                }
                JSONObject result = build(items, used, grid);
                if (!place.here()) {
                    result.put("now", NationalRepository.city(key, place.name, place.lat, place.lon, Instant.now()));
                }
                File out = file(app, place);
                File tmp = new File(out.getPath() + ".tmp");
                try (FileOutputStream stream = new FileOutputStream(tmp)) {
                    stream.write(result.toString().getBytes(StandardCharsets.UTF_8));
                }
                if (!tmp.renameTo(out)) {
                    throw new IOException("예보를 저장하지 못했습니다");
                }
                prefs.edit().putLong("forecastAt", System.currentTimeMillis()).remove(place.key("forecastError")).apply();
                if (place.here()) {
                    WidgetProvider.updateAll(app);
                    UmbrellaAlert.maybeNotify(app);
                }
            } catch (Exception e) {
                String message = e instanceof IOException ? e.getMessage() : "예보 응답 형식을 확인해 주세요";
                prefs.edit().putString(place.key("forecastError"), message).putLong("forecastErrorAt", System.currentTimeMillis()).apply();
            } finally {
                busy.remove(place.id);
            }
        }, "forecast").start();
    }

    private static JSONArray request(String key, ZonedDateTime base, int[] grid) throws Exception {
        String operation = "getVilageFcst";
        HttpURLConnection connection = (HttpURLConnection) new URL(KmaRequest.endpoint(key, "", operation, base, grid)).openConnection();
        try {
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(15000);
            connection.setInstanceFollowRedirects(false);
            int code = connection.getResponseCode();
            InputStream stream = code >= 400 ? connection.getErrorStream() : (code < 200 || code >= 300) ? null : connection.getInputStream();
            String body = "";
            if (stream != null) {
                try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        if (out.size() + read > 4 * 1048576) {
                            throw new IOException("예보 응답이 너무 큽니다");
                        }
                        out.write(buffer, 0, read);
                    }
                    body = out.toString("UTF-8");
                }
            }
            return KmaResponse.parse(body, code, operation, base, grid);
        } finally {
            connection.disconnect();
        }
    }

    /**
     * {"base": "yyyyMMddHHmm", "fetchedAt": ms, "nx", "ny",
     *  "hours": [{"t": "yyyyMMddHHmm", "TMP", "SKY", "PTY", "POP", "PCP", "SNO", "REH", "WSD"}],
     *  "days": {"yyyyMMdd": {"TMN", "TMX"}}}
     */
    static JSONObject build(JSONArray items, ZonedDateTime base, int[] grid) throws JSONException {
        TreeMap<String, JSONObject> hours = new TreeMap<>();
        TreeMap<String, JSONObject> days = new TreeMap<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.getJSONObject(i);
            String date = item.getString("fcstDate");
            String category = item.getString("category");
            String value = item.getString("fcstValue");
            if (category.equals("TMN") || category.equals("TMX")) {
                JSONObject day = days.get(date);
                if (day == null) {
                    day = new JSONObject();
                    days.put(date, day);
                }
                putNumber(day, category, value);
                continue;
            }
            String stamp = date + item.getString("fcstTime");
            JSONObject hour = hours.get(stamp);
            if (hour == null) {
                hour = new JSONObject().put("t", stamp);
                hours.put(stamp, hour);
            }
            if (category.equals("PCP") || category.equals("SNO")) {
                hour.put(category, value);
            } else {
                putNumber(hour, category, value);
            }
        }
        JSONArray hourList = new JSONArray();
        for (Map.Entry<String, JSONObject> e : hours.entrySet()) {
            hourList.put(e.getValue());
        }
        JSONObject dayMap = new JSONObject();
        for (Map.Entry<String, JSONObject> e : days.entrySet()) {
            dayMap.put(e.getKey(), e.getValue());
        }
        return new JSONObject()
                .put("base", KmaLogic.date(base) + KmaLogic.time(base))
                .put("fetchedAt", System.currentTimeMillis())
                .put("nx", grid[0])
                .put("ny", grid[1])
                .put("hours", hourList)
                .put("days", dayMap);
    }

    private static void putNumber(JSONObject target, String key, String value) throws JSONException {
        try {
            target.put(key, Double.parseDouble(value));
        } catch (NumberFormatException e) {
            // Skip values that are not numbers.
        }
    }

    /** Icon name used by EffectIcon for an hourly entry. */
    static String icon(JSONObject hour) {
        int pty = hour.optInt("PTY", 0);
        if (pty == 3 || pty == 7) {
            return "snow";
        }
        if (pty != 0) {
            return "rain";
        }
        int sky = hour.optInt("SKY", 1);
        return sky >= 3 ? "cloud" : "sun";
    }

    static String describe(JSONObject hour) {
        switch (hour.optInt("PTY", 0)) {
            case 1:
                return "비";
            case 2:
                return "비/눈";
            case 3:
                return "눈";
            case 4:
                return "소나기";
            default:
                break;
        }
        switch (hour.optInt("SKY", 1)) {
            case 3:
                return "구름 많음";
            case 4:
                return "흐림";
            default:
                return "맑음";
        }
    }
}
