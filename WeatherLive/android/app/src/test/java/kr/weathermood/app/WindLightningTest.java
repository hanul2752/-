package kr.weathermood.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;

public class WindLightningTest {
    @Test
    public void northWindBlowsSouth() {
        double[] uv = WindMapView.uv(0, 5);
        assertEquals(0, uv[0], 1e-9);
        assertEquals(-5, uv[1], 1e-9);
        uv = WindMapView.uv(270, 4); // from the west: blows east
        assertEquals(4, uv[0], 1e-9);
        assertEquals(0, uv[1], 1e-9);
    }

    @Test
    public void interpolationMatchesStationsAndStaysBetween() {
        List<double[]> pts = Arrays.asList(new double[]{127, 37, 2, 0, 2}, new double[]{129, 35, 6, 0, 6});
        assertEquals(2, WindMapView.interpolate(pts, 127, 37)[0], 1e-9);
        double mid = WindMapView.interpolate(pts, 128, 36)[0];
        assertTrue(mid > 2 && mid < 6);
    }

    @Test
    public void parsesStrikeFieldsByPattern() throws Exception {
        JSONObject s = ExtrasRepository.strike(new JSONObject().put("wgs84Lat", "36.5").put("wgs84Lon", 127.25).put("dateTime", "20261201143512").put("lgtType", "1"), 0);
        assertEquals(36.5, s.getDouble("lat"), 1e-9);
        assertEquals(127.25, s.getDouble("lon"), 1e-9);
        assertEquals(java.time.ZonedDateTime.of(2026, 12, 1, 14, 35, 12, 0, KmaLogic.KST).toInstant().toEpochMilli(), s.getLong("t"));
        JSONObject u = ExtrasRepository.strike(new JSONObject().put("lat", 35).put("lon", 128).put("tm", "202612011400"), 7);
        assertEquals(java.time.ZonedDateTime.of(2026, 12, 1, 14, 0, 0, 0, KmaLogic.KST).toInstant().toEpochMilli(), u.getLong("t"));
        try {
            ExtrasRepository.strike(new JSONObject().put("x", 1).put("y", 2), 0);
            fail();
        } catch (IOException e) {
            assertTrue(e.getMessage().contains("x"));
        }
    }
}
