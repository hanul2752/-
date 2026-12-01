package kr.weathermood.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Mid-term forecast (기상청 중기예보 조회서비스): land forecast (sky and rain
 * chance), temperatures and the written outlook for days 3/4 to 10. Stored as
 * JSON in the files directory; "weeklyAt" in the preferences signals the UI.
 */
final class WeeklyRepository {
    private static final String BASE = "https://apis.data.go.kr/1360000/MidFcstInfoService/";
    private static final long REFRESH_MS = 3 * 60 * 60 * 1000L;
    private static final java.util.Set<String> busy = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private WeeklyRepository() {
    }

    static File file(Context context) {
        return new File(context.getFilesDir(), "weekly.json");
    }

    static File file(Context context, Places.Place place) {
        return new File(context.getFilesDir(), place.file("weekly"));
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

    /** Issue time: 06:00 and 18:00 KST. */
    static ZonedDateTime issue(Instant now) {
        ZonedDateTime t = now.atZone(KmaLogic.KST);
        int h = t.getHour() >= 18 ? 18 : t.getHour() >= 6 ? 6 : -1;
        if (h < 0) {
            return t.minusDays(1).withHour(18).withMinute(0).withSecond(0).withNano(0);
        }
        return t.withHour(h).withMinute(0).withSecond(0).withNano(0);
    }

    /** Nearest temperature forecast city: {regId, name}. */
    static String[] nearestCity(Context context, double lat, double lon) throws IOException {
        String best = null;
        String bestName = null;
        double bestKm = Double.MAX_VALUE;
        try (BufferedReader in = new BufferedReader(new InputStreamReader(context.getAssets().open("kma-mid-ta-regions.csv"), StandardCharsets.UTF_8))) {
            String line = in.readLine();
            while ((line = in.readLine()) != null) {
                String[] f = line.split(",");
                if (f.length < 4) {
                    continue;
                }
                double km = distanceKm(lat, lon, Double.parseDouble(f[2]), Double.parseDouble(f[3]));
                if (km < bestKm) {
                    bestKm = km;
                    best = f[0];
                    bestName = f[1];
                }
            }
        }
        if (best == null) {
            throw new IOException("주간예보 지역을 찾지 못했습니다");
        }
        return new String[]{best, bestName};
    }

    /** Land forecast region (광역) for a temperature city code. */
    static String landRegion(String taRegId) {
        String p = taRegId.substring(0, 4);
        if (p.startsWith("11A") || p.startsWith("11B")) {
            return "11B00000";
        }
        if (p.equals("11C1")) {
            return "11C10000";
        }
        if (p.equals("11C2")) {
            return "11C20000";
        }
        if (p.equals("11D1")) {
            return "11D10000";
        }
        if (p.equals("11D2")) {
            return "11D20000";
        }
        if (p.equals("11F1") || p.equals("21F1")) {
            return "11F10000";
        }
        if (p.equals("11F2") || p.equals("21F2")) {
            return "11F20000";
        }
        if (p.startsWith("11G")) {
            return "11G00000";
        }
        if (p.equals("11H2")) {
            return "11H20000";
        }
        return "11H10000"; // 11H1 and the 11E islands (울릉도·독도)
    }

    /** Station of the written outlook (getMidFcst) for a land region. */
    static String outlookStation(String landRegId) {
        switch (landRegId) {
            case "11B00000":
                return "109";
            case "11C10000":
                return "131";
            case "11C20000":
                return "133";
            case "11D10000":
            case "11D20000":
                return "105";
            case "11F10000":
                return "146";
            case "11F20000":
                return "156";
            case "11G00000":
                return "184";
            case "11H20000":
                return "159";
            default:
                return "143";
        }
    }

    static void refresh(Context context, boolean force) {
        Places.Place here = Places.here(context);
        if (here != null) {
            refresh(context, here, force);
        }
    }

    static void refresh(Context context, Places.Place place, boolean force) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = Settings.get(app);
        if (ApiKeys.key(prefs, ApiKeys.MID).isEmpty()) {
            return;
        }
        double lat = place.lat;
        double lon = place.lon;
        ZonedDateTime tmFc = issue(Instant.now());
        String stamp = KmaLogic.date(tmFc) + KmaLogic.time(tmFc);
        JSONObject current = load(app, place);
        if (!force && current != null && current.optString("tmFc").equals(stamp)
                && Math.abs(current.optDouble("lat") - lat) < 0.05 && Math.abs(current.optDouble("lon") - lon) < 0.05
                && System.currentTimeMillis() - current.optLong("fetchedAt") < REFRESH_MS) {
            return;
        }
        if (!busy.add(place.id)) {
            return;
        }
        new Thread(() -> {
            try {
                String key = ApiKeys.key(prefs, ApiKeys.MID);
                String[] city = nearestCity(app, lat, lon);
                String land = landRegion(city[0]);
                ZonedDateTime used = tmFc;
                JSONObject landItem;
                try {
                    landItem = item(key, "getMidLandFcst", "regId", land, used);
                } catch (KmaRequest.Failure e) {
                    if (!"03".equals(e.code)) {
                        throw e;
                    }
                    used = used.minusHours(12);
                    landItem = item(key, "getMidLandFcst", "regId", land, used);
                }
                JSONObject taItem = item(key, "getMidTa", "regId", city[0], used);
                String outlook = "";
                try {
                    outlook = item(key, "getMidFcst", "stnId", outlookStation(land), used).optString("wfSv", "");
                } catch (IOException e) {
                    // The outlook text is optional; keep the numbers.
                }
                JSONObject result = new JSONObject()
                        .put("tmFc", KmaLogic.date(used) + KmaLogic.time(used))
                        .put("fetchedAt", System.currentTimeMillis())
                        .put("lat", lat).put("lon", lon)
                        .put("city", city[1]).put("taRegId", city[0]).put("landRegId", land)
                        .put("land", landItem).put("ta", taItem).put("outlook", outlook);
                File out = file(app, place);
                File tmp = new File(out.getPath() + ".tmp");
                try (FileOutputStream stream = new FileOutputStream(tmp)) {
                    stream.write(result.toString().getBytes(StandardCharsets.UTF_8));
                }
                if (!tmp.renameTo(out)) {
                    throw new IOException("주간예보를 저장하지 못했습니다");
                }
                prefs.edit().putLong("weeklyAt", System.currentTimeMillis()).remove(place.key("weeklyError")).apply();
                if (place.here()) {
                    WidgetProvider.updateAll(app);
                }
            } catch (Exception e) {
                String message = e instanceof IOException ? e.getMessage() : "주간예보 응답 형식을 확인해 주세요";
                prefs.edit().putString(place.key("weeklyError"), message).putLong("weeklyErrorAt", System.currentTimeMillis()).apply();
            } finally {
                busy.remove(place.id);
            }
        }, "weekly").start();
    }

    static String url(String key, String operation, String param, String value, ZonedDateTime tmFc) throws IOException {
        return BASE + operation + "?serviceKey=" + URLEncoder.encode(KmaRequest.normalizeKey(key), "UTF-8")
                + "&pageNo=1&numOfRows=10&dataType=JSON&" + param + "=" + value
                + "&tmFc=" + KmaLogic.date(tmFc) + KmaLogic.time(tmFc);
    }

    private static JSONObject item(String key, String operation, String param, String value, ZonedDateTime tmFc) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url(key, operation, param, value, tmFc)).openConnection();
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
                        if (out.size() + read > 1048576) {
                            throw new IOException("주간예보 응답이 너무 큽니다");
                        }
                        out.write(buffer, 0, read);
                    }
                    body = out.toString("UTF-8");
                }
            }
            return parse(body, code, operation);
        } finally {
            connection.disconnect();
        }
    }

    static JSONObject parse(String body, int httpCode, String operation) throws IOException {
        String resultCode = KmaRequest.xmlCode(body);
        JSONObject response = null;
        if (body.trim().startsWith("{")) {
            try {
                response = new JSONObject(body).optJSONObject("response");
                if (response != null && response.optJSONObject("header") != null) {
                    resultCode = response.getJSONObject("header").optString("resultCode");
                }
            } catch (JSONException e) {
                response = null;
            }
        }
        if (httpCode != 200 || !"00".equals(resultCode) || response == null) {
            throw failure(resultCode, httpCode);
        }
        try {
            JSONArray items = response.getJSONObject("body").getJSONObject("items").getJSONArray("item");
            if (items.length() == 0) {
                throw failure("03", httpCode);
            }
            return items.getJSONObject(0);
        } catch (JSONException e) {
            throw new IOException("주간예보 응답 형식을 확인해 주세요");
        }
    }

    private static KmaRequest.Failure failure(String code, int httpCode) {
        KmaRequest.Failure f = KmaRequest.failure(code, httpCode, "getMidFcst");
        return new KmaRequest.Failure(f.code, f.getMessage().replaceFirst("^예보", "주간예보"));
    }

    static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dp = p2 - p1;
        double dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 6371.0 * 2 * Math.asin(Math.sqrt(a));
    }

    /** Icon for a mid-term sky text such as "구름많고 비". */
    static String icon(String wf) {
        if (wf == null) {
            return "cloud";
        }
        if (wf.contains("눈")) {
            return "snow";
        }
        if (wf.contains("비") || wf.contains("소나기")) {
            return "rain";
        }
        if (wf.contains("구름") || wf.contains("흐림") || wf.contains("흐리")) {
            return "cloud";
        }
        return "sun";
    }
}
