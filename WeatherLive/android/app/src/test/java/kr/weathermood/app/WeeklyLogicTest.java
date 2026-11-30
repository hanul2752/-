package kr.weathermood.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class WeeklyLogicTest {
    private static ZonedDateTime kst(int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, KmaLogic.KST);
    }

    @Test
    public void issueTimes() {
        assertEquals(kst(2026, 11, 30, 6, 0), WeeklyRepository.issue(kst(2026, 11, 30, 15, 48).toInstant()));
        assertEquals(kst(2026, 11, 30, 18, 0), WeeklyRepository.issue(kst(2026, 11, 30, 18, 0).toInstant()));
        assertEquals(kst(2026, 11, 29, 18, 0), WeeklyRepository.issue(kst(2026, 11, 30, 5, 59).toInstant()));
    }

    @Test
    public void regionsAndStations() {
        assertEquals("11C10000", WeeklyRepository.landRegion("11C10301"));
        assertEquals("11B00000", WeeklyRepository.landRegion("11A00101"));
        assertEquals("11H10000", WeeklyRepository.landRegion("11E00101"));
        assertEquals("11F20000", WeeklyRepository.landRegion("21F20801"));
        assertEquals("11F10000", WeeklyRepository.landRegion("21F10501"));
        assertEquals("131", WeeklyRepository.outlookStation("11C10000"));
        assertEquals("109", WeeklyRepository.outlookStation("11B00000"));
        assertEquals("105", WeeklyRepository.outlookStation("11D20000"));
    }

    @Test
    public void skyIcons() {
        assertEquals("rain", WeeklyRepository.icon("흐리고 한때 비"));
        assertEquals("snow", WeeklyRepository.icon("구름많고 비/눈"));
        assertEquals("cloud", WeeklyRepository.icon("구름많음"));
        assertEquals("sun", WeeklyRepository.icon("맑음"));
    }

    @Test
    public void urlForMidTerm() throws Exception {
        String url = WeeklyRepository.url("abcDEF123==", "getMidTa", "regId", "11C10301", kst(2026, 11, 30, 6, 0));
        assertTrue(url, url.startsWith("https://apis.data.go.kr/1360000/MidFcstInfoService/getMidTa?serviceKey="));
        assertTrue(url, url.contains("regId=11C10301") && url.contains("tmFc=202611300600") && url.contains("dataType=JSON"));
    }

    @Test
    public void parseOkAndUnregisteredKey() throws Exception {
        JSONObject item = new JSONObject().put("regId", "11C10301").put("taMin4", 3).put("taMax4", 12);
        String ok = new JSONObject().put("response", new JSONObject()
                .put("header", new JSONObject().put("resultCode", "00"))
                .put("body", new JSONObject().put("items", new JSONObject().put("item", new JSONArray().put(item))))).toString();
        assertEquals(12, WeeklyRepository.parse(ok, 200, "getMidTa").getInt("taMax4"));
        String bad = "{\"OpenAPI_ServiceResponse\":{\"cmmMsgHeader\":{\"errMsg\":\"SERVICE_KEY_IS_NOT_REGISTERED_ERROR\",\"returnReasonCode\":\"30\"}}}";
        try {
            WeeklyRepository.parse(bad, 403, "getMidTa");
            org.junit.Assert.fail();
        } catch (KmaRequest.Failure e) {
            assertEquals("30", e.code);
            assertTrue(e.getMessage(), e.getMessage().startsWith("주간예보 · "));
        }
    }

    @Test
    public void joinsShortAndMidTerm() throws Exception {
        LocalDate today = LocalDate.of(2026, 11, 30);
        JSONArray hours = new JSONArray();
        for (int d = 0; d < 3; d++) {
            for (int h = 0; h < 24; h++) {
                String t = today.plusDays(d).toString().replace("-", "") + String.format("%02d00", h);
                hours.put(new JSONObject().put("t", t).put("TMP", 5 + h % 10).put("SKY", h < 12 ? 1 : 4).put("PTY", 0).put("POP", h < 12 ? 10 : 40));
            }
        }
        JSONObject shortTerm = new JSONObject().put("hours", hours).put("days", new JSONObject()
                .put("20261201", new JSONObject().put("TMX", 15.0).put("TMN", 2.0)));
        JSONObject land = new JSONObject();
        JSONObject ta = new JSONObject();
        for (int n = 3; n <= 10; n++) {
            if (n <= 7) {
                land.put("wf" + n + "Am", "맑음").put("wf" + n + "Pm", "흐리고 비").put("rnSt" + n + "Am", 10).put("rnSt" + n + "Pm", 60);
            } else {
                land.put("wf" + n, "구름많음").put("rnSt" + n, 30);
            }
            ta.put("taMin" + n, n).put("taMax" + n, 10 + n);
        }
        JSONObject mid = new JSONObject().put("tmFc", "202611300600").put("land", land).put("ta", ta);
        List<WeeklyDays.Day> days = WeeklyDays.build(shortTerm, mid, today);
        assertEquals(11, days.size());
        WeeklyDays.Day d1 = days.get(1);
        assertEquals(15.0, d1.max, 0.01);
        assertEquals(2.0, d1.min, 0.01);
        assertEquals("맑음", d1.amText);
        assertEquals("흐림", d1.pmText);
        assertEquals(40, d1.pmPop);
        WeeklyDays.Day d4 = days.get(4);
        assertEquals(LocalDate.of(2026, 12, 4), d4.date);
        assertEquals("흐리고 비", d4.pmText);
        assertEquals("rain", d4.pmIcon);
        assertEquals(14.0, d4.max, 0.01);
        WeeklyDays.Day d9 = days.get(9);
        assertEquals("구름많음", d9.amText);
        assertEquals(30, d9.pmPop);
        assertEquals(LocalDate.of(2026, 12, 10), days.get(10).date);
    }
}
