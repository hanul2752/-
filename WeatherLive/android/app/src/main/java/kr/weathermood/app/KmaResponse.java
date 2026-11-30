package kr.weathermood.app;

import java.io.IOException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.HashMap;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
public final class KmaResponse {
    private KmaResponse() {
    }

    public static JSONArray parse(String str, int i, String str2, ZonedDateTime zonedDateTime, int[] iArr) throws IOException {
        return parse(str, i, str2, zonedDateTime, iArr, Instant.now());
    }

    public static JSONArray parse(String str, int i, String str2, ZonedDateTime zonedDateTime, int[] iArr, Instant instant) throws IOException {
        JSONObject jSONObject;
        ZonedDateTime zonedDateTime2 = zonedDateTime;
        String str3 = "fcstTime";
        String xmlCode = KmaRequest.xmlCode(str);
        ZonedDateTime zonedDateTime3 = null;
        if (!str.trim().startsWith("{")) {
            jSONObject = null;
        } else {
            try {
                JSONObject jSONObject2 = new JSONObject(str);
                jSONObject = jSONObject2.optJSONObject("response");
                if (jSONObject != null) {
                    try {
                        if (jSONObject.optJSONObject("header") != null) {
                            xmlCode = jSONObject.getJSONObject("header").optString("resultCode");
                        }
                    } catch (JSONException e) {
                    }
                }
                if (jSONObject2.optJSONObject("error") != null) {
                    xmlCode = jSONObject2.getJSONObject("error").optString("code");
                }
            } catch (JSONException e2) {
                jSONObject = null;
            }
        }
        if (i != 200 || !"00".equals(xmlCode) || jSONObject == null) {
            throw KmaRequest.failure(xmlCode, i, str2);
        }
        try {
            JSONArray jSONArray = jSONObject.getJSONObject("body").getJSONObject("items").getJSONArray("item");
            if (jSONArray.length() == 0) {
                throw KmaRequest.failure("03", i, str2);
            }
            boolean equals = "getUltraSrtFcst".equals(str2);
            for (int i3 = 0; i3 < jSONArray.length(); i3++) {
                JSONObject jSONObject3 = jSONArray.getJSONObject(i3);
                for (int i4 = 0; i4 < 2; i4++) {
                    String str4 = i4 == 0 ? "nx" : "ny";
                    double optDouble = jSONObject3.optDouble(str4, Double.NaN);
                    if (Double.isFinite(optDouble) && optDouble == iArr[i4]) {
                        continue;
                    }
                    throw new IOException("날씨 응답 격자 " + str4 + " 불일치 · 요청 " + iArr[i4] + " / 응답 " + ((!Double.isFinite(optDouble) || optDouble < 1.0d || optDouble > 300.0d) ? "형식오류" : Double.toString(optDouble)));
                }
                ZonedDateTime stamp = stamp(jSONObject3.optString("baseDate"), jSONObject3.optString("baseTime"), "발표시각");
                if (zonedDateTime3 == null) {
                    zonedDateTime3 = stamp;
                } else if (!stamp.equals(zonedDateTime3)) {
                    throw new IOException("예보 응답에 서로 다른 발표시각이 섞여 있습니다");
                }
                if (equals) {
                    if (stamp.isBefore(zonedDateTime2.minusHours(1L)) || stamp.isAfter(zonedDateTime2.plusMinutes(30L)) || stamp.toInstant().isAfter(instant)) {
                        throw new IOException("예보 발표시각 범위 불일치 · 요청 " + KmaLogic.date(zonedDateTime) + " " + KmaLogic.time(zonedDateTime) + " / 응답 " + KmaLogic.date(stamp) + " " + KmaLogic.time(stamp));
                    }
                    ZonedDateTime stamp2 = stamp(jSONObject3.optString("fcstDate"), jSONObject3.optString(str3), "예보시각");
                    if (stamp2.isBefore(stamp) || stamp2.isAfter(stamp.plusHours(6L))) {
                        throw new IOException("예보시각이 발표 후 6시간 범위를 벗어났습니다");
                    }
                    jSONObject3.put("fcstDate", KmaLogic.date(stamp2));
                    jSONObject3.put(str3, KmaLogic.time(stamp2));
                } else if (!stamp.equals(zonedDateTime2)) {
                    throw new IOException("실황 발표시각 불일치 · 요청 " + KmaLogic.date(zonedDateTime) + " " + KmaLogic.time(zonedDateTime) + " / 응답 " + KmaLogic.date(stamp) + " " + KmaLogic.time(stamp));
                }
                jSONObject3.put("baseDate", KmaLogic.date(stamp));
                jSONObject3.put("baseTime", KmaLogic.time(stamp));
            }
            if ("getUltraSrtNcst".equals(str2)) {
                HashMap hashMap = new HashMap();
                for (int i6 = 0; i6 < jSONArray.length(); i6++) {
                    JSONObject jSONObject4 = jSONArray.getJSONObject(i6);
                    hashMap.put(jSONObject4.getString("category"), Double.valueOf(jSONObject4.getDouble("obsrValue")));
                }
                if (!KmaLogic.validWeather(hashMap, false)) {
                    throw new IOException("기상청 실황 값이 유효하지 않습니다");
                }
            }
            return jSONArray;
        } catch (JSONException e3) {
            throw new IOException("날씨 응답 형식을 확인해 주세요");
        }
    }

    private static ZonedDateTime stamp(String str, String str2, String str3) throws IOException {
        String trim = str.trim();
        String trim2 = str2.trim();
        if (!trim.matches("[0-9]{8}") || !trim2.matches("[0-9]{1,4}")) {
            throw new IOException(String.valueOf(str3) + " 날짜·시간 형식을 확인해 주세요");
        }
        try {
            return LocalDateTime.parse(String.valueOf(trim) + String.format(Locale.ROOT, "%04d", Integer.valueOf(Integer.parseInt(trim2))), DateTimeFormatter.ofPattern("uuuuMMddHHmm").withResolverStyle(ResolverStyle.STRICT)).atZone(KmaLogic.KST);
        } catch (NumberFormatException | DateTimeException e) {
            throw new IOException(String.valueOf(str3) + " 날짜·시간이 유효하지 않습니다");
        }
    }
}
