package kr.weathermood.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.time.ZonedDateTime;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class AirLogicTest {
    @Test
    public void gradesFollowNationalStandard() {
        AirBarsView.Item pm10 = AirBarsView.ITEMS[0];
        AirBarsView.Item pm25 = AirBarsView.ITEMS[1];
        assertEquals(0, AirBarsView.grade(pm10, 30));
        assertEquals(1, AirBarsView.grade(pm10, 31));
        assertEquals(2, AirBarsView.grade(pm10, 81));
        assertEquals(3, AirBarsView.grade(pm10, 151));
        assertEquals(0, AirBarsView.grade(pm25, 15));
        assertEquals(1, AirBarsView.grade(pm25, 16));
        assertEquals(2, AirBarsView.grade(pm25, 36));
        assertEquals(3, AirBarsView.grade(pm25, 76));
        assertEquals(1, AirBarsView.grade(AirBarsView.ITEMS[2], 0.039));
        assertEquals(-1, AirBarsView.grade(pm10, AirBarsView.value(new JSONObject(), "pm10Value")));
    }

    @Test
    public void provinceCodes() {
        assertEquals("4300000000", AirRepository.sidoCode("충청북도"));
        assertEquals("1100000000", AirRepository.sidoCode("서울특별시"));
        assertEquals("2900000000", AirRepository.sidoCode("광주광역시"));
        assertEquals("4100000000", AirRepository.sidoCode("경기도"));
        assertEquals("5100000000", AirRepository.sidoCode("강원특별자치도"));
        assertEquals("5200000000", AirRepository.sidoCode("전북특별자치도"));
        assertEquals("", AirRepository.sidoCode(""));
    }

    @Test
    public void uvSlot() throws Exception {
        JSONObject uv = new JSONObject().put("h0", "2").put("h3", "5").put("h6", "7").put("h9", "");
        ZonedDateTime now = ZonedDateTime.of(2026, 11, 30, 13, 20, 0, 0, KmaLogic.KST);
        assertEquals(7, AirRepository.uvNow(uv, "2026113006", now.toInstant()));
        assertEquals(5, AirRepository.uvNow(uv, "2026113006", now.minusHours(3).toInstant()));
        assertEquals(7, AirRepository.uvNow(uv, "2026113006", now.plusHours(3).toInstant()));
        assertEquals("높음", AirRepository.uvGrade(7));
        assertEquals("위험", AirRepository.uvGrade(11));
    }

    @Test
    public void uvUrlUsesV5() throws Exception {
        String url = AirRepository.uvUrl("abcDEF123==", "4300000000", ZonedDateTime.of(2026, 11, 30, 6, 0, 0, 0, KmaLogic.KST));
        assertTrue(url, url.startsWith("https://apis.data.go.kr/1360000/LivingWthrIdxServiceV5/getUVIdxV5?"));
        assertTrue(url, url.contains("areaNo=4300000000") && url.contains("time=2026113006"));
    }

    @Test
    public void airKoreaItemsAsArray() throws Exception {
        JSONObject item = new JSONObject().put("stationName", "복대동").put("tm", 1.2);
        String body = new JSONObject().put("response", new JSONObject()
                .put("header", new JSONObject().put("resultCode", "00"))
                .put("body", new JSONObject().put("items", new JSONArray().put(item)).put("totalCount", 1))).toString();
        assertEquals("복대동", AirRepository.items(body, 200, "측정소").getJSONObject(0).getString("stationName"));
        String bad = "{\"OpenAPI_ServiceResponse\":{\"cmmMsgHeader\":{\"errMsg\":\"SERVICE_KEY_IS_NOT_REGISTERED_ERROR\",\"returnReasonCode\":\"30\"}}}";
        try {
            AirRepository.items(bad, 403, "미세먼지");
            org.junit.Assert.fail();
        } catch (KmaRequest.Failure e) {
            assertEquals("30", e.code);
            assertTrue(e.getMessage(), e.getMessage().startsWith("미세먼지 · "));
        }
    }

    @Test
    public void tmMatchesReferenceProjection() {
        // Reference values from PROJ: +proj=tmerc +lat_0=38 +lon_0=127 +k=1 +x_0=200000 +y_0=500000 +ellps=bessel +towgs84=-146.43,507.89,681.46
        double[] p = AirRepository.Tm.fromWgs84(36.627, 127.436);
        assertEquals(239187.2, p[0], 1.0);
        assertEquals(347408.5, p[1], 1.0);
        double[] s = AirRepository.Tm.fromWgs84(37.5663, 126.9779);
        assertEquals(198236.2, s[0], 1.0);
        assertEquals(451564.6, s[1], 1.0);
    }

    @Test
    public void airKoreaProvinceNames() {
        assertEquals("충북", AirRepository.sidoShort("충청북도"));
        assertEquals("경기", AirRepository.sidoShort("경기도"));
        assertEquals("전북", AirRepository.sidoShort("전북특별자치도"));
        assertEquals("세종", AirRepository.sidoShort("세종특별자치시"));
        assertEquals("", AirRepository.sidoShort(null));
    }
}
