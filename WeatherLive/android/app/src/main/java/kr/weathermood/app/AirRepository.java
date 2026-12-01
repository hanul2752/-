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
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Air quality from AirKorea (nearest station, hourly values) and the UV index
 * from the KMA living weather index (province level). Stored as JSON in the
 * files directory; "airAt" in the preferences signals the UI.
 */
final class AirRepository {
    private static final String AIR = "https://apis.data.go.kr/B552584/ArpltnInforInqireSvc/getMsrstnAcctoRltmMesureDnsty";
    private static final String STATIONS = "https://apis.data.go.kr/B552584/MsrstnInfoInqireSvc/getNearbyMsrstnList";
    private static final String SIDO = "https://apis.data.go.kr/B552584/ArpltnInforInqireSvc/getCtprvnRltmMesureDnsty";
    private static final String UV = "https://apis.data.go.kr/1360000/LivingWthrIdxServiceV5/getUVIdxV5";
    private static final long REFRESH_MS = 30 * 60 * 1000L;
    private static final java.util.Set<String> busy = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private AirRepository() {
    }

    static File file(Context context) {
        return new File(context.getFilesDir(), "air.json");
    }

    static File file(Context context, Places.Place place) {
        return new File(context.getFilesDir(), place.file("air"));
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

    static void refresh(Context context, Places.Place place, boolean force) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = Settings.get(app);
        if (ApiKeys.key(prefs, ApiKeys.AIR).isEmpty()) {
            return;
        }
        double lat = place.lat;
        double lon = place.lon;
        String admin = place.here() ? PlaceName.admin(prefs) : place.admin;
        JSONObject current = load(app, place);
        long age = current == null ? Long.MAX_VALUE : System.currentTimeMillis() - current.optLong("fetchedAt");
        boolean complete = current != null && current.optString("airError").isEmpty() && current.optString("uvError").isEmpty();
        if (!force && current != null
                && Math.abs(current.optDouble("lat") - lat) < 0.01 && Math.abs(current.optDouble("lon") - lon) < 0.01
                && age < (complete ? REFRESH_MS : 5 * 60 * 1000L)) {
            return;
        }
        if (!busy.add(place.id)) {
            return;
        }
        new Thread(() -> {
            JSONObject result = new JSONObject();
            try {
                result.put("lat", lat).put("lon", lon).put("fetchedAt", System.currentTimeMillis());
                String airError = "";
                try {
                    fetchAir(app, prefs, lat, lon, admin, force ? null : current, result);
                } catch (IOException | JSONException e) {
                    airError = e instanceof IOException ? e.getMessage() : "미세먼지 응답 형식을 확인해 주세요";
                }
                String uvError = "";
                try {
                    String area = sidoCode(admin);
                    if (area.isEmpty()) {
                        throw new IOException("자외선 · 시·도를 확인하지 못했습니다");
                    }
                    String key = ApiKeys.key(prefs, ApiKeys.UV);
                    ZonedDateTime issue = uvIssue(Instant.now());
                    JSONObject uv;
                    try {
                        uv = items(get(uvUrl(key, area, issue)), "자외선").getJSONObject(0);
                    } catch (KmaRequest.Failure e) {
                        if (!"03".equals(e.code)) {
                            throw e;
                        }
                        issue = issue.minusHours(12);
                        uv = items(get(uvUrl(key, area, issue)), "자외선").getJSONObject(0);
                    }
                    result.put("uv", uv).put("uvIssue", KmaLogic.date(issue) + issue.format(java.time.format.DateTimeFormatter.ofPattern("HH")));
                } catch (IOException | JSONException e) {
                    uvError = e instanceof IOException ? e.getMessage() : "자외선 응답 형식을 확인해 주세요";
                }
                result.put("airError", airError).put("uvError", uvError);
                File out = file(app, place);
                File tmp = new File(out.getPath() + ".tmp");
                try (FileOutputStream stream = new FileOutputStream(tmp)) {
                    stream.write(result.toString().getBytes(StandardCharsets.UTF_8));
                }
                if (!tmp.renameTo(out)) {
                    throw new IOException("미세먼지 자료를 저장하지 못했습니다");
                }
                prefs.edit().putLong("airAt", System.currentTimeMillis()).apply();
                if (place.here()) {
                    WidgetProvider.updateAll(app);
                }
            } catch (IOException | JSONException e) {
                prefs.edit().putLong("airAt", System.currentTimeMillis()).apply();
            } finally {
                busy.remove(place.id);
            }
        }, "air").start();
    }

    /** Nearest station via 측정소정보; without it, the nearest station of the province via 대기오염정보 only. */
    private static void fetchAir(Context app, SharedPreferences prefs, double lat, double lon, String admin, JSONObject current, JSONObject result)
            throws IOException, JSONException {
        String key = ApiKeys.key(prefs, ApiKeys.AIR);
        boolean samePlace = current != null && Math.abs(current.optDouble("lat") - lat) < 0.01 && Math.abs(current.optDouble("lon") - lon) < 0.01;
        String station = samePlace && current.optBoolean("nearby", false) ? current.optString("station", "") : "";
        String stationError = "";
        if (station.isEmpty()) {
            try {
                double[] tm = Tm.fromWgs84(lat, lon);
                JSONObject nearest = items(get(STATIONS + "?serviceKey=" + enc(key) + "&returnType=json&ver=1.1"
                        + String.format(Locale.ROOT, "&tmX=%.3f&tmY=%.3f", tm[0], tm[1])), "측정소").getJSONObject(0);
                station = nearest.getString("stationName");
                result.put("stationAddr", nearest.optString("addr", ""));
            } catch (IOException e) {
                stationError = e.getMessage();
            }
        } else {
            result.put("stationAddr", current.optString("stationAddr", ""));
        }
        if (!station.isEmpty()) {
            result.put("station", station).put("nearby", true);
            JSONObject air = items(get(AIR + "?serviceKey=" + enc(key) + "&returnType=json&numOfRows=1&pageNo=1&dataTerm=DAILY&ver=1.3&stationName="
                    + URLEncoder.encode(station, "UTF-8")), "미세먼지").getJSONObject(0);
            result.put("air", air);
            return;
        }
        // Fallback: every station of the province, then the closest one by geocoding its name.
        String sido = sidoShort(admin);
        if (sido.isEmpty()) {
            throw new IOException(stationError.isEmpty() ? "미세먼지 · 시·도를 확인하지 못했습니다" : stationError);
        }
        JSONArray list = items(get(SIDO + "?serviceKey=" + enc(key) + "&returnType=json&numOfRows=200&pageNo=1&ver=1.3&sidoName="
                + URLEncoder.encode(sido, "UTF-8")), "미세먼지");
        JSONObject places = stationPlaces(app);
        JSONObject best = null;
        double bestKm = Double.MAX_VALUE;
        boolean placesChanged = false;
        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.getJSONObject(i);
            String name = item.optString("stationName");
            if (name.isEmpty() || item.optString("pm10Value", "-").equals("-") && item.optString("pm25Value", "-").equals("-")) {
                continue;
            }
            String placeKey = sido + " " + name;
            if (!places.has(placeKey)) {
                places.put(placeKey, geocode(app, placeKey));
                placesChanged = true;
            }
            JSONArray ll = places.optJSONArray(placeKey);
            if (ll == null || ll.length() != 2) {
                continue;
            }
            double km = WeeklyRepository.distanceKm(lat, lon, ll.getDouble(0), ll.getDouble(1));
            if (km < bestKm) {
                bestKm = km;
                best = item;
            }
        }
        if (placesChanged) {
            Files.write(new File(app.getFilesDir(), "air-stations.json").toPath(), places.toString().getBytes(StandardCharsets.UTF_8));
        }
        if (best == null) {
            throw new IOException(stationError.isEmpty() ? "미세먼지 · 가까운 측정소를 찾지 못했습니다" : stationError);
        }
        result.put("station", best.getString("stationName")).put("nearby", false)
                .put("stationAddr", "").put("stationNote", "측정소정보 미사용 · " + sido + " 측정소 중 가장 가까운 곳")
                .put("air", best);
    }

    private static JSONObject stationPlaces(Context app) {
        try {
            return new JSONObject(new String(Files.readAllBytes(new File(app.getFilesDir(), "air-stations.json").toPath()), StandardCharsets.UTF_8));
        } catch (IOException | JSONException e) {
            return new JSONObject();
        }
    }

    /** [lat, lon] for a station name such as "충북 복대동", or JSONObject.NULL when not found. */
    private static Object geocode(Context app, String query) {
        if (!android.location.Geocoder.isPresent()) {
            return JSONObject.NULL;
        }
        try {
            java.util.List<android.location.Address> found = new android.location.Geocoder(app, Locale.KOREA).getFromLocationName(query, 1);
            if (found == null || found.isEmpty()) {
                return JSONObject.NULL;
            }
            return new JSONArray().put(found.get(0).getLatitude()).put(found.get(0).getLongitude());
        } catch (IOException | IllegalArgumentException | JSONException e) {
            return JSONObject.NULL;
        }
    }

    /** AirKorea province name ("충북") from the geocoder's admin area. */
    static String sidoShort(String admin) {
        if (admin == null) {
            return "";
        }
        String[][] map = {
            {"서울", "서울"}, {"부산", "부산"}, {"대구", "대구"}, {"인천", "인천"}, {"광주", "광주"}, {"대전", "대전"},
            {"울산", "울산"}, {"세종", "세종"}, {"경기", "경기"}, {"강원", "강원"}, {"충청북", "충북"}, {"충북", "충북"},
            {"충청남", "충남"}, {"충남", "충남"}, {"전북", "전북"}, {"전라북", "전북"}, {"전라남", "전남"}, {"전남", "전남"},
            {"경상북", "경북"}, {"경북", "경북"}, {"경상남", "경남"}, {"경남", "경남"}, {"제주", "제주"},
        };
        for (String[] m : map) {
            if (admin.contains(m[0])) {
                return m[1];
            }
        }
        return "";
    }

    static String uvUrl(String key, String area, ZonedDateTime issue) throws IOException {
        return UV + "?serviceKey=" + enc(key) + "&pageNo=1&numOfRows=10&dataType=JSON&areaNo=" + area
                + "&time=" + KmaLogic.date(issue) + issue.format(java.time.format.DateTimeFormatter.ofPattern("HH"));
    }

    /** UV index issue times: 06 and 18 KST. */
    static ZonedDateTime uvIssue(Instant now) {
        return WeeklyRepository.issue(now);
    }

    /** UV index for the current 3-hour slot of an issue (h0, h3, h6, ...), or -1. */
    static int uvNow(JSONObject uv, String issue, Instant now) {
        if (uv == null || issue.length() != 10) {
            return -1;
        }
        ZonedDateTime base = ZonedDateTime.of(Integer.parseInt(issue.substring(0, 4)), Integer.parseInt(issue.substring(4, 6)),
                Integer.parseInt(issue.substring(6, 8)), Integer.parseInt(issue.substring(8, 10)), 0, 0, 0, KmaLogic.KST);
        long hours = java.time.Duration.between(base.toInstant(), now).toHours();
        for (long h = Math.max(0, hours - hours % 3); h >= 0; h -= 3) {
            String v = uv.optString("h" + h, "");
            if (!v.isEmpty()) {
                try {
                    return (int) Math.round(Double.parseDouble(v));
                } catch (NumberFormatException e) {
                    return -1;
                }
            }
        }
        return -1;
    }

    static String uvGrade(int v) {
        if (v < 0) {
            return "";
        }
        return v <= 2 ? "낮음" : v <= 5 ? "보통" : v <= 7 ? "높음" : v <= 10 ? "매우높음" : "위험";
    }

    /** Province code (행정구역코드, 10 digits) from the geocoder's admin area name. */
    static String sidoCode(String admin) {
        if (admin == null) {
            return "";
        }
        String[][] map = {
            {"서울", "1100000000"}, {"부산", "2600000000"}, {"대구", "2700000000"}, {"인천", "2800000000"},
            {"광주", "2900000000"}, {"대전", "3000000000"}, {"울산", "3100000000"}, {"세종", "3611000000"},
            {"경기", "4100000000"}, {"강원", "5100000000"}, {"충청북", "4300000000"}, {"충북", "4300000000"},
            {"충청남", "4400000000"}, {"충남", "4400000000"}, {"전북", "5200000000"}, {"전라북", "5200000000"},
            {"전라남", "4600000000"}, {"전남", "4600000000"}, {"경상북", "4700000000"}, {"경북", "4700000000"},
            {"경상남", "4800000000"}, {"경남", "4800000000"}, {"제주", "5000000000"},
        };
        for (String[] m : map) {
            if (admin.contains(m[0])) {
                return m[1];
            }
        }
        return "";
    }

    private static String enc(String key) throws IOException {
        return URLEncoder.encode(KmaRequest.normalizeKey(key), "UTF-8");
    }

    private static String[] get(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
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
                            throw new IOException("응답이 너무 큽니다");
                        }
                        out.write(buffer, 0, read);
                    }
                    body = out.toString("UTF-8");
                }
            }
            return new String[]{String.valueOf(code), body};
        } finally {
            connection.disconnect();
        }
    }

    private static JSONArray items(String[] response, String label) throws IOException {
        return items(response[1], Integer.parseInt(response[0]), label);
    }

    /** Items of a data.go.kr JSON response, or a Failure with the service's error code. */
    static JSONArray items(String body, int httpCode, String label) throws IOException {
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
            KmaRequest.Failure f = KmaRequest.failure(resultCode, httpCode, "getMidFcst");
            throw new KmaRequest.Failure(f.code, f.getMessage().replaceFirst("^예보", label));
        }
        try {
            JSONObject bodyObj = response.getJSONObject("body");
            Object items = bodyObj.get("items");
            JSONArray list = items instanceof JSONArray ? (JSONArray) items : ((JSONObject) items).getJSONArray("item");
            if (list.length() == 0) {
                KmaRequest.Failure f = KmaRequest.failure("03", httpCode, "getMidFcst");
                throw new KmaRequest.Failure("03", f.getMessage().replaceFirst("^예보", label));
            }
            return list;
        } catch (JSONException | ClassCastException e) {
            throw new IOException(label + " 응답 형식을 확인해 주세요");
        }
    }

    /** WGS84 to the AirKorea TM coordinates (Bessel, central origin 38N 127E, false origin 200000/500000). */
    static final class Tm {
        private Tm() {
        }

        static double[] fromWgs84(double lat, double lon) {
            // WGS84 -> Bessel datum (3-parameter shift used for Korean Bessel coordinates).
            double a1 = 6378137.0;
            double f1 = 1 / 298.257223563;
            double a2 = 6377397.155;
            double f2 = 1 / 299.1528128;
            double[] xyz = toEcef(Math.toRadians(lat), Math.toRadians(lon), a1, f1);
            xyz[0] -= -146.43;
            xyz[1] -= 507.89;
            xyz[2] -= 681.46;
            double[] ll = fromEcef(xyz, a2, f2);
            return project(ll[0], ll[1], a2, f2, Math.toRadians(38.0), Math.toRadians(127.0), 200000.0, 500000.0);
        }

        private static double[] toEcef(double phi, double lam, double a, double f) {
            double e2 = f * (2 - f);
            double n = a / Math.sqrt(1 - e2 * Math.sin(phi) * Math.sin(phi));
            return new double[]{n * Math.cos(phi) * Math.cos(lam), n * Math.cos(phi) * Math.sin(lam), n * (1 - e2) * Math.sin(phi)};
        }

        private static double[] fromEcef(double[] p, double a, double f) {
            double e2 = f * (2 - f);
            double lam = Math.atan2(p[1], p[0]);
            double r = Math.hypot(p[0], p[1]);
            double phi = Math.atan2(p[2], r * (1 - e2));
            for (int i = 0; i < 6; i++) {
                double n = a / Math.sqrt(1 - e2 * Math.sin(phi) * Math.sin(phi));
                phi = Math.atan2(p[2] + e2 * n * Math.sin(phi), r);
            }
            return new double[]{phi, lam};
        }

        /** Transverse Mercator (Snyder), scale factor 1. Returns {x (east), y (north)}. */
        private static double[] project(double phi, double lam, double a, double f, double phi0, double lam0, double x0, double y0) {
            double e2 = f * (2 - f);
            double ep2 = e2 / (1 - e2);
            double n = a / Math.sqrt(1 - e2 * Math.sin(phi) * Math.sin(phi));
            double t = Math.tan(phi) * Math.tan(phi);
            double c = ep2 * Math.cos(phi) * Math.cos(phi);
            double aa = (lam - lam0) * Math.cos(phi);
            double m = meridian(phi, a, e2);
            double m0 = meridian(phi0, a, e2);
            double x = x0 + n * (aa + (1 - t + c) * Math.pow(aa, 3) / 6 + (5 - 18 * t + t * t + 72 * c - 58 * ep2) * Math.pow(aa, 5) / 120);
            double y = y0 + (m - m0 + n * Math.tan(phi) * (aa * aa / 2 + (5 - t + 9 * c + 4 * c * c) * Math.pow(aa, 4) / 24
                    + (61 - 58 * t + t * t + 600 * c - 330 * ep2) * Math.pow(aa, 6) / 720));
            return new double[]{x, y};
        }

        private static double meridian(double phi, double a, double e2) {
            double e4 = e2 * e2;
            double e6 = e4 * e2;
            return a * ((1 - e2 / 4 - 3 * e4 / 64 - 5 * e6 / 256) * phi
                    - (3 * e2 / 8 + 3 * e4 / 32 + 45 * e6 / 1024) * Math.sin(2 * phi)
                    + (15 * e4 / 256 + 45 * e6 / 1024) * Math.sin(4 * phi)
                    - (35 * e6 / 3072) * Math.sin(6 * phi));
        }
    }
}
