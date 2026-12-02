package kr.weathermood.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class UmbrellaAlertTest {
    private static JSONObject h(String t, int pty, int pop) throws Exception {
        return new JSONObject().put("t", t).put("PTY", pty).put("POP", pop);
    }

    @Test
    public void rainLaterToday() throws Exception {
        JSONArray hours = new JSONArray()
                .put(h("202612020700", 0, 10)).put(h("202612021400", 0, 30))
                .put(h("202612021500", 1, 70)).put(h("202612021600", 1, 60))
                .put(h("202612030900", 1, 90));
        assertEquals("오늘 오후 3시쯤 비 소식(70%) ☔ 우산 챙기세요", UmbrellaAlert.message(hours, "202612020700", 40));
    }

    @Test
    public void chanceAloneCountsAtThreshold() throws Exception {
        JSONArray hours = new JSONArray().put(h("202612020800", 0, 20)).put(h("202612021100", 0, 40));
        assertEquals("오늘 오전 11시쯤 비 소식(40%) ☔ 우산 챙기세요", UmbrellaAlert.message(hours, "202612020800", 40));
        assertNull(UmbrellaAlert.message(hours, "202612020800", 50));
    }

    @Test
    public void rainingNowAndSnow() throws Exception {
        assertEquals("지금 비가 와요(80%) ☔ 우산 챙기세요",
                UmbrellaAlert.message(new JSONArray().put(h("202612020600", 1, 80)), "202612020600", 40));
        assertEquals("지금 눈이 와요(60%) ☔ 우산 챙기세요",
                UmbrellaAlert.message(new JSONArray().put(h("202612020600", 3, 60)), "202612020600", 40));
    }

    @Test
    public void tomorrowAndPastHoursIgnored() throws Exception {
        JSONArray hours = new JSONArray().put(h("202612020500", 1, 90)).put(h("202612030900", 1, 90));
        assertNull(UmbrellaAlert.message(hours, "202612020800", 40));
    }
}
