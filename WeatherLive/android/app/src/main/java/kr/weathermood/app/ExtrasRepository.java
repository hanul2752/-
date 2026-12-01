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
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Nationwide extras: weather warnings (기상특보), radar and satellite frame
 * lists. Each part keeps its own error so one missing approval does not hide
 * the others. "extrasAt" in the preferences signals the UI.
 */
final class ExtrasRepository {
    private static final String B = "https://apis.data.go.kr/1360000/";
    private static final long REFRESH_MS = 10 * 60 * 1000L;
    static final int RADAR_FRAMES = 13; // two hours at ten-minute steps
    static final int SAT_FRAMES = 7; // one hour: satellite images are about 1 MB each
    private static final AtomicBoolean busy = new AtomicBoolean();
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private ExtrasRepository() {
    }

    static File file(Context context) {
        return new File(context.getFilesDir(), "extras.json");
    }

    static JSONObject load(Context context) {
        try {
            return new JSONObject(new String(Files.readAllBytes(file(context).toPath()), StandardCharsets.UTF_8));
        } catch (IOException | JSONException e) {
            return null;
        }
    }

    static void refresh(Context context, boolean force) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = Settings.get(app);
        JSONObject current = load(app);
        boolean failed = current != null && (current.has("warningsError") || current.has("radarError")
                || current.has("satelliteError") || current.has("lightningError"));
        long age = current == null ? Long.MAX_VALUE : System.currentTimeMillis() - current.optLong("fetchedAt");
        // A part that failed is tried again after a minute instead of waiting the full interval.
        if (!force && current != null && age < (failed ? 60 * 1000L : REFRESH_MS)) {
            return;
        }
        if (ApiKeys.key(prefs, ApiKeys.SHORT).isEmpty() || !busy.compareAndSet(false, true)) {
            return;
        }
        new Thread(() -> {
            try {
                Instant now = Instant.now();
                JSONObject out = new JSONObject().put("fetchedAt", System.currentTimeMillis());
                try {
                    out.put("warnings", warnings(ApiKeys.key(prefs, ApiKeys.WARN), now));
                } catch (IOException | JSONException e) {
                    out.put("warningsError", message(e));
                }
                try {
                    out.put("radar", radar(ApiKeys.key(prefs, ApiKeys.RADAR), now));
                } catch (IOException | JSONException e) {
                    out.put("radarError", message(e));
                }
                try {
                    out.put("satellite", satellite(ApiKeys.key(prefs, ApiKeys.SAT), now));
                } catch (IOException | JSONException e) {
                    out.put("satelliteError", message(e));
                }
                try {
                    out.put("lightning", lightning(ApiKeys.key(prefs, ApiKeys.LGT), now));
                } catch (IOException | JSONException e) {
                    out.put("lightningError", message(e));
                }
                File f = file(app);
                File tmp = new File(f.getPath() + ".tmp");
                try (FileOutputStream stream = new FileOutputStream(tmp)) {
                    stream.write(out.toString().getBytes(StandardCharsets.UTF_8));
                }
                tmp.renameTo(f);
            } catch (IOException | JSONException e) {
                // Keep the previous data.
            } finally {
                prefs.edit().putLong("extrasAt", System.currentTimeMillis()).apply();
                busy.set(false);
            }
        }, "extras").start();
    }

    private static String message(Exception e) {
        return e instanceof IOException && e.getMessage() != null ? e.getMessage() : "응답 형식을 확인해 주세요";
    }

    /** {"status": current warnings text, "preliminary": text, "tmFc", "list": [titles of recent announcements]}. */
    static JSONObject warnings(String key, Instant now) throws IOException, JSONException {
        String status = get(B + "WthrWrnInfoService/getPwnStatus?serviceKey=" + enc(key) + "&pageNo=1&numOfRows=10&dataType=JSON");
        String list;
        try {
            ZonedDateTime k = now.atZone(KmaLogic.KST);
            list = get(B + "WthrWrnInfoService/getWthrWrnList?serviceKey=" + enc(key)
                    + "&pageNo=1&numOfRows=20&dataType=JSON&stnId=108&fromTmFc=" + k.minusDays(1).format(DAY) + "&toTmFc=" + k.format(DAY));
        } catch (IOException e) {
            // The announcement list is extra; the warnings in effect still show.
            list = null;
        }
        return parseWarnings(status, list);
    }

    /** Builds the warnings object from the two responses (get() has already checked the HTTP status). */
    static JSONObject parseWarnings(String statusBody, String listBody) throws IOException, JSONException {
        JSONObject status = AirRepository.items(statusBody, 200, "기상특보").getJSONObject(0);
        JSONObject out = new JSONObject()
                .put("status", clean(status.optString("t6")))
                .put("preliminary", clean(status.optString("t7")))
                .put("tmFc", status.optString("tmFc"));
        JSONArray titles = new JSONArray();
        if (listBody != null) {
            try {
                JSONArray list = AirRepository.items(listBody, 200, "기상특보");
                for (int i = 0; i < list.length() && titles.length() < 10; i++) {
                    titles.put(list.getJSONObject(i).optString("title").replaceFirst("^\\[특보\\]\\s*", "").replace(" (*)", ""));
                }
            } catch (KmaRequest.Failure e) {
                // No announcements in the period ("03") leaves the list empty.
                if (!"03".equals(e.code)) {
                    throw e;
                }
            }
        }
        return out.put("list", titles);
    }

    /** "202612011000" -> "12/01 10:00 발표". */
    static String issued(String tmFc) {
        return tmFc != null && tmFc.matches("\\d{12}") ? tmFc.substring(4, 6) + "/" + tmFc.substring(6, 8) + " " + tmFc.substring(8, 10) + ":" + tmFc.substring(10, 12) + " 발표" : "";
    }

    /** "o 없음\r\n" -> "없음"; joins the lines without carriage returns. */
    static String clean(String s) {
        return s == null ? "" : s.replace("\r", "").replaceAll("(?m)^o ", "• ").replaceAll("\n{2,}", "\n").trim();
    }

    /** Radar composite frames (KST file names), https, ten-minute steps, newest last. */
    static JSONArray radar(String key, Instant now) throws IOException, JSONException {
        ZonedDateTime k = now.atZone(KmaLogic.KST);
        List<String> files = frames(key, "RadarImgInfoService/getCmpImg?data=CMP_WRC&time=" + k.format(DAY), "rdr-img-file");
        if (files.size() < RADAR_FRAMES * 2) {
            List<String> before = framesOrEmpty(key, "RadarImgInfoService/getCmpImg?data=CMP_WRC&time=" + k.minusDays(1).format(DAY), "rdr-img-file");
            before.addAll(files);
            files = before;
        }
        return pick(files, "", false, RADAR_FRAMES);
    }

    /** Satellite frames (UTC file names): true colour by day, infrared at night. */
    static JSONObject satellite(String key, Instant now) throws IOException, JSONException {
        int hour = now.atZone(KmaLogic.KST).getHour();
        String data = hour >= 8 && hour < 17 ? "rgbt" : "ir105";
        ZonedDateTime u = now.atZone(ZoneOffset.UTC);
        String q = "SatlitImgInfoService/getInsightSatlit?sat=G2&area=ko&data=" + data + "&time=";
        List<String> files = framesOrEmpty(key, q + u.format(DAY), "satImgC-file");
        if (files.size() < SAT_FRAMES * 5) {
            List<String> before = frames(key, q + u.minusDays(1).format(DAY), "satImgC-file");
            before.addAll(files);
            files = before;
        }
        return new JSONObject().put("kind", data).put("frames", pick(files, ".srv.png", true, SAT_FRAMES));
    }

    /**
     * Ground strikes (lgtType 1) of the last hour: [{"lat","lon","t"}]. The
     * service is queried every five minutes back from now; the field names are
     * found by pattern (…lat…, …lon…, …time/tm…) so small naming differences do
     * not break it.
     */
    static JSONArray lightning(String key, Instant now) throws IOException, JSONException {
        ZonedDateTime end = now.atZone(KmaLogic.KST).withSecond(0).withNano(0);
        end = end.minusMinutes(end.getMinute() % 5);
        java.util.LinkedHashMap<String, JSONObject> seen = new java.util.LinkedHashMap<>();
        DateTimeFormatter f = DateTimeFormatter.ofPattern("yyyyMMddHHmm");
        for (int i = 0; i <= 12; i++) {
            ZonedDateTime at = end.minusMinutes(5L * i);
            JSONArray items;
            try {
                items = AirRepository.items(get(B + "LgtInfoService/getLgt?serviceKey=" + enc(key)
                        + "&pageNo=1&numOfRows=1000&dataType=JSON&lgtType=1&dateTime=" + at.format(f)), 200, "낙뢰");
            } catch (KmaRequest.Failure e) {
                if ("03".equals(e.code)) {
                    continue;
                }
                throw e;
            }
            for (int k = 0; k < items.length(); k++) {
                JSONObject strike = strike(items.getJSONObject(k), at.toInstant().toEpochMilli());
                seen.put(strike.getDouble("lat") + "," + strike.getDouble("lon") + "," + strike.getLong("t"), strike);
            }
        }
        JSONArray out = new JSONArray();
        long from = now.toEpochMilli() - 65 * 60 * 1000L;
        for (JSONObject s : seen.values()) {
            if (s.getLong("t") >= from) {
                out.put(s);
            }
        }
        return out;
    }

    /** One strike from an item, or an IOException naming the item's fields when no position is found. */
    static JSONObject strike(JSONObject item, long fallbackTime) throws IOException, JSONException {
        Double lat = null;
        Double lon = null;
        Long t = null;
        java.util.Iterator<String> keys = item.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            String l = k.toLowerCase(Locale.ROOT);
            String v = item.optString(k).trim();
            try {
                if (l.contains("lat")) {
                    lat = Double.parseDouble(v);
                } else if (l.contains("lon") || l.contains("lng")) {
                    lon = Double.parseDouble(v);
                } else if ((l.contains("time") || l.equals("tm")) && v.replaceAll("\\D", "").length() >= 12) {
                    String digits = v.replaceAll("\\D", "");
                    t = ZonedDateTime.of(Integer.parseInt(digits.substring(0, 4)), Integer.parseInt(digits.substring(4, 6)), Integer.parseInt(digits.substring(6, 8)),
                            Integer.parseInt(digits.substring(8, 10)), Integer.parseInt(digits.substring(10, 12)),
                            digits.length() >= 14 ? Integer.parseInt(digits.substring(12, 14)) : 0, 0, KmaLogic.KST).toInstant().toEpochMilli();
                }
            } catch (NumberFormatException | java.time.DateTimeException e) {
                // Ignore a field that is not what its name suggests.
            }
        }
        if (lat == null || lon == null) {
            List<String> names = new ArrayList<>();
            item.keys().forEachRemaining(names::add);
            throw new IOException("낙뢰 응답 형식이 예상과 달라요 (" + String.join(",", names) + ")");
        }
        return new JSONObject().put("lat", lat).put("lon", lon).put("t", t != null ? t : fallbackTime);
    }

    private static List<String> framesOrEmpty(String key, String query, String field) throws IOException, JSONException {
        try {
            return frames(key, query, field);
        } catch (KmaRequest.Failure e) {
            if ("03".equals(e.code)) {
                return new ArrayList<>();
            }
            throw e;
        }
    }

    private static List<String> frames(String key, String query, String field) throws IOException, JSONException {
        return files(get(B + query + "&pageNo=1&numOfRows=10&dataType=JSON&serviceKey=" + enc(key)), field);
    }

    /** Image addresses in a radar or satellite response; the field is an array or "[a, b]" text. */
    static List<String> files(String body, String field) throws IOException, JSONException {
        JSONObject item = AirRepository.items(body, 200, "영상").getJSONObject(0);
        Object v = item.opt(field);
        List<String> out = new ArrayList<>();
        if (v instanceof JSONArray) {
            JSONArray a = (JSONArray) v;
            for (int i = 0; i < a.length(); i++) {
                out.add(a.getString(i).trim());
            }
        } else if (v != null) {
            for (String s : v.toString().replace("[", "").replace("]", "").split(",")) {
                if (!s.trim().isEmpty()) {
                    out.add(s.trim());
                }
            }
        }
        return out;
    }

    /**
     * Newest {@code count} frames at ten-minute steps, sorted by time, https only.
     * Files ending in {@code skip} are duplicates of another format and dropped.
     */
    static JSONArray pick(List<String> files, String skip, boolean utc, int count) throws JSONException {
        TreeMap<String, String> byTime = new TreeMap<>();
        for (String f : files) {
            if (!skip.isEmpty() && f.endsWith(skip)) {
                continue;
            }
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("_(\\d{12})[._]").matcher(f);
            if (!m.find() || !m.group(1).endsWith("0")) {
                continue;
            }
            byTime.put(m.group(1), f.replaceFirst("^http://", "https://"));
        }
        List<String> times = new ArrayList<>(byTime.keySet());
        JSONArray out = new JSONArray();
        for (int i = Math.max(0, times.size() - count); i < times.size(); i++) {
            String t = times.get(i);
            ZonedDateTime when = ZonedDateTime.of(Integer.parseInt(t.substring(0, 4)), Integer.parseInt(t.substring(4, 6)), Integer.parseInt(t.substring(6, 8)),
                    Integer.parseInt(t.substring(8, 10)), Integer.parseInt(t.substring(10, 12)), 0, 0, utc ? ZoneOffset.UTC : KmaLogic.KST);
            out.put(new JSONObject().put("url", byTime.get(t)).put("time", when.withZoneSameInstant(KmaLogic.KST).format(DateTimeFormatter.ofPattern("MM/dd HH:mm", Locale.KOREA))));
        }
        return out;
    }

    private static String enc(String key) throws IOException {
        return URLEncoder.encode(KmaRequest.normalizeKey(key), "UTF-8");
    }

    /** Body with the HTTP status folded in: errors become Failures through AirRepository.items. */
    private static String get(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(12000);
            c.setReadTimeout(20000);
            c.setInstanceFollowRedirects(false);
            int code = c.getResponseCode();
            InputStream stream = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String body = "";
            if (stream != null) {
                try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) != -1 && out.size() < 2097152) {
                        out.write(buffer, 0, read);
                    }
                    body = out.toString("UTF-8");
                }
            }
            if (code != 200) {
                KmaRequest.Failure f = KmaRequest.failure(KmaRequest.xmlCode(body), code, "getMidFcst");
                throw new KmaRequest.Failure(f.code, f.getMessage().replaceFirst("^예보", "전국날씨"));
            }
            return body;
        } finally {
            c.disconnect();
        }
    }
}
