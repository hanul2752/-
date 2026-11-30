package kr.weathermood.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class ForecastLogicTest {
    private static ZonedDateTime kst(int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, KmaLogic.KST);
    }

    @Test
    public void baseTimeFollowsPublishSchedule() {
        assertEquals(kst(2026, 11, 30, 14, 0), ForecastRepository.base(kst(2026, 11, 30, 15, 48).toInstant()));
        assertEquals(kst(2026, 11, 30, 14, 0), ForecastRepository.base(kst(2026, 11, 30, 14, 10).toInstant()));
        assertEquals(kst(2026, 11, 30, 11, 0), ForecastRepository.base(kst(2026, 11, 30, 14, 9).toInstant()));
        assertEquals(kst(2026, 11, 29, 23, 0), ForecastRepository.base(kst(2026, 11, 30, 2, 5).toInstant()));
        assertEquals(kst(2026, 11, 30, 2, 0), ForecastRepository.base(kst(2026, 11, 30, 2, 10).toInstant()));
    }

    private static void near(String what, LocalTime expected, ZonedDateTime actual) {
        long diff = Math.abs(Duration.between(expected, actual.toLocalTime()).toMinutes());
        assertTrue(what + " expected about " + expected + " got " + actual.toLocalTime(), diff <= 3);
    }

    @Test
    public void sunTimesSeoulSolstice() {
        ZonedDateTime[] s = SunTimes.of(LocalDate.of(2026, 6, 21), 37.5665, 126.978, KmaLogic.KST);
        near("sunrise", LocalTime.of(5, 11), s[0]);
        near("sunset", LocalTime.of(19, 57), s[1]);
    }

    @Test
    public void windDirectionNames() {
        assertEquals("북", HourlyChartView.direction(0));
        assertEquals("북", HourlyChartView.direction(350));
        assertEquals("북동", HourlyChartView.direction(45));
        assertEquals("남서", HourlyChartView.direction(225));
        assertEquals("서", HourlyChartView.direction(270));
    }

    @Test
    public void parsesShortTermForecast() throws Exception {
        ZonedDateTime base = kst(2026, 11, 30, 14, 0);
        int[] grid = {67, 106};
        JSONArray items = new JSONArray();
        String[][] rows = {
            {"20261130", "1500", "TMP", "16"}, {"20261130", "1500", "SKY", "4"}, {"20261130", "1500", "PTY", "0"},
            {"20261130", "1500", "POP", "30"}, {"20261130", "1500", "PCP", "강수없음"}, {"20261130", "1500", "REH", "80"},
            {"20261130", "1500", "WSD", "2.3"}, {"20261130", "1500", "VEC", "225"},
            {"20261130", "1600", "TMP", "15"}, {"20261130", "1600", "PTY", "1"}, {"20261130", "1600", "PCP", "1mm 미만"},
            {"20261201", "0600", "TMN", "8.0"}, {"20261201", "1500", "TMX", "14.0"},
        };
        for (String[] r : rows) {
            items.put(new JSONObject().put("baseDate", "20261130").put("baseTime", "1400").put("category", r[2])
                    .put("fcstDate", r[0]).put("fcstTime", r[1]).put("fcstValue", r[3]).put("nx", 67).put("ny", 106));
        }
        String body = new JSONObject().put("response", new JSONObject()
                .put("header", new JSONObject().put("resultCode", "00").put("resultMsg", "NORMAL_SERVICE"))
                .put("body", new JSONObject().put("items", new JSONObject().put("item", items)))).toString();
        JSONArray parsed = KmaResponse.parse(body, 200, "getVilageFcst", base, grid, kst(2026, 11, 30, 15, 0).toInstant());
        JSONObject f = ForecastRepository.build(parsed, base, grid);
        assertEquals("202611301400", f.getString("base"));
        JSONArray hours = f.getJSONArray("hours");
        assertEquals(2, hours.length());
        JSONObject h0 = hours.getJSONObject(0);
        assertEquals("202611301500", h0.getString("t"));
        assertEquals(16.0, h0.getDouble("TMP"), 0.001);
        assertEquals("흐림", ForecastRepository.describe(h0));
        assertEquals("cloud", ForecastRepository.icon(h0));
        JSONObject h1 = hours.getJSONObject(1);
        assertEquals("rain", ForecastRepository.icon(h1));
        assertEquals("1mm 미만", h1.getString("PCP"));
        assertEquals(14.0, f.getJSONObject("days").getJSONObject("20261201").getDouble("TMX"), 0.001);
    }

    @Test(expected = java.io.IOException.class)
    public void rejectsWrongGrid() throws Exception {
        ZonedDateTime base = kst(2026, 11, 30, 14, 0);
        JSONArray items = new JSONArray().put(new JSONObject().put("baseDate", "20261130").put("baseTime", "1400")
                .put("category", "TMP").put("fcstDate", "20261130").put("fcstTime", "1500").put("fcstValue", "16").put("nx", 60).put("ny", 127));
        String body = new JSONObject().put("response", new JSONObject()
                .put("header", new JSONObject().put("resultCode", "00"))
                .put("body", new JSONObject().put("items", new JSONObject().put("item", items)))).toString();
        KmaResponse.parse(body, 200, "getVilageFcst", base, new int[]{67, 106}, kst(2026, 11, 30, 15, 0).toInstant());
    }

    @Test
    public void endpointAllowsShortTermForecast() throws Exception {
        String url = KmaRequest.endpoint("abcDEF123==", "", "getVilageFcst", kst(2026, 11, 30, 14, 0), new int[]{67, 106});
        assertTrue(url, url.startsWith("https://apis.data.go.kr/1360000/VilageFcstInfoService_2.0/getVilageFcst?"));
        assertTrue(url, url.contains("numOfRows=1500") && url.contains("base_date=20261130") && url.contains("base_time=1400") && url.contains("nx=67&ny=106"));
    }

    @Test
    public void reportsUnregisteredKeyFromGatewayJson() {
        String body = "{\n  \"OpenAPI_ServiceResponse\": {\n    \"cmmMsgHeader\": {\n      \"errMsg\": \"SERVICE_KEY_IS_NOT_REGISTERED_ERROR\",\n      \"returnAuthMsg\": \"등록되지 않은 서비스키\",\n      \"returnReasonCode\": \"30\"\n    }\n  }\n}";
        try {
            KmaResponse.parse(body, 403, "getUltraSrtNcst", kst(2026, 11, 30, 14, 0), new int[]{67, 106}, kst(2026, 11, 30, 14, 20).toInstant());
            org.junit.Assert.fail("expected failure");
        } catch (KmaRequest.Failure e) {
            assertEquals("30", e.code);
            assertTrue(e.getMessage(), e.getMessage().contains("일반 인증키와 해당 서비스 활용신청 상태를 확인해 주세요") && e.getMessage().contains("코드 30"));
        } catch (java.io.IOException e) {
            org.junit.Assert.fail("wrong exception " + e);
        }
    }
}
