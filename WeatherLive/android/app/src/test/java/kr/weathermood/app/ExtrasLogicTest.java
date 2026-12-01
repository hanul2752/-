package kr.weathermood.app;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.junit.Test;

public class ExtrasLogicTest {
    @Test
    public void radarFramesAreHttpsTenMinutesNewestLast() throws Exception {
        List<String> files = new ArrayList<>();
        for (int m = 0; m < 300; m += 5) {
            files.add(String.format("http://www.kma.go.kr/repositary/image/rdr/img/RDR_CMP_WRC_20261201%02d%02d.png", m / 60, m % 60));
        }
        JSONArray out = ExtrasRepository.pick(files, "", false, ExtrasRepository.RADAR_FRAMES);
        assertEquals(13, out.length());
        assertEquals("https://www.kma.go.kr/repositary/image/rdr/img/RDR_CMP_WRC_202612010450.png", out.getJSONObject(12).getString("url"));
        assertEquals("12/01 04:50", out.getJSONObject(12).getString("time"));
        assertEquals("12/01 02:50", out.getJSONObject(0).getString("time"));
    }

    @Test
    public void satelliteDropsSrvDuplicatesAndShowsKst() throws Exception {
        String b = "https://www.weather.go.kr/w/repositary/image/sat/gk2a/KO/gk2a_ami_le1b_ir105_ko020lc_";
        List<String> files = Arrays.asList(b + "202611301500.png", b + "202611301500.srv.png", b + "202611301502.png", b + "202611301510.srv.png");
        JSONArray out = ExtrasRepository.pick(files, ".srv.png", true, 7);
        assertEquals(1, out.length());
        assertEquals(b + "202611301500.png", out.getJSONObject(0).getString("url"));
        assertEquals("12/01 00:00", out.getJSONObject(0).getString("time"));
    }

    @Test
    public void cleansWarningText() {
        assertEquals("• 풍랑주의보 : 동해\n• 건조주의보 : 강원도", ExtrasRepository.clean("o 풍랑주의보 : 동해\r\no 건조주의보 : 강원도\r\n\r\n"));
        assertEquals("12/01 10:00 발표", ExtrasRepository.issued("202612011000"));
        assertEquals("", ExtrasRepository.issued("x"));
    }
}
