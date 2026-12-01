package kr.weathermood.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class TodayLogicTest {
    private static JSONObject h(String t, int pty, String pcp) throws Exception {
        return new JSONObject().put("t", t).put("PTY", pty).put("PCP", pcp);
    }

    @Test
    public void amounts() throws Exception {
        assertEquals("-", TodayLogic.amount(h("202612011300", 0, "강수없음")));
        assertEquals("1mm", TodayLogic.amount(h("202612011300", 1, "1.0mm")));
        assertEquals("~1mm", TodayLogic.amount(h("202612011300", 1, "1mm 미만")));
        assertEquals("30~50mm", TodayLogic.amount(h("202612011300", 1, "30.0~50.0mm")));
        assertEquals("50mm+", TodayLogic.amount(h("202612011300", 1, "50.0mm 이상")));
        assertEquals("1cm", TodayLogic.amount(h("202612011300", 3, "강수없음").put("SNO", "1.0cm")));
    }

    @Test
    public void dayTotalAndSummary() throws Exception {
        JSONArray hours = new JSONArray()
                .put(h("202612011200", 1, "2.0mm"))
                .put(h("202612011300", 1, "1mm 미만"))
                .put(h("202612011400", 1, "1.5mm"))
                .put(h("202612011500", 0, "강수없음"))
                .put(h("202612021000", 1, "5.0mm"));
        assertEquals("약 3.5mm", TodayLogic.dayTotal(hours, "20261201"));
        assertEquals("강수 없음", TodayLogic.dayTotal(hours, "20261203"));
        assertEquals("오후 3시쯤 비가 그쳐요", TodayLogic.summary(hours, "202612011200"));
        assertEquals("오전 10시쯤 비 소식이 있어요", TodayLogic.summary(hours, "202612011500"));
        JSONArray snow = new JSONArray().put(h("202612010000", 3, "1mm 미만")).put(h("202612010100", 0, "강수없음"));
        assertEquals("오전 1시쯤 눈이 그쳐요", TodayLogic.summary(snow, "202612010000"));
    }

    @Test
    public void widgetHoursStopAtTwoDays() throws Exception {
        JSONArray hours = new JSONArray();
        java.time.LocalDateTime t = java.time.LocalDateTime.of(2026, 12, 1, 0, 0);
        for (int i = 0; i < 72; i++) {
            hours.put(new JSONObject().put("t", t.plusHours(i).format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmm"))).put("TMP", 3));
        }
        java.util.List<JSONObject[]> rows = WidgetRows.hourRows(new JSONObject().put("hours", hours), "202612010500");
        assertEquals(7, rows.size());
        assertEquals(7, rows.get(0).length);
        assertEquals("202612030500", rows.get(6)[6].getString("t"));
    }

    @Test
    public void widgetOpacityNeverFullyClear() {
        assertEquals(20, WidgetRenderer.drawnOpacity(0));
        assertEquals(60, WidgetRenderer.drawnOpacity(50));
        assertEquals(100, WidgetRenderer.drawnOpacity(100));
    }

    @Test
    public void windChillOnlyWhenColdAndWindy() {
        assertTrue(Double.isNaN(TodayLogic.windChill(15, 5)));
        assertTrue(Double.isNaN(TodayLogic.windChill(5, 1)));
        assertEquals(-2.4, TodayLogic.windChill(2, 5), 0.1);
    }
}
