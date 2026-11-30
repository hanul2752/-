package kr.weathermood.app;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** Parses real responses saved by scripts outside the repo; skipped unless LIVE_DIR is set. */
public class LiveResponseTest {
    private static String read(String dir, String name) throws Exception {
        return new String(Files.readAllBytes(new File(dir, name + ".json").toPath()), StandardCharsets.UTF_8);
    }

    @Test
    public void parsesRealResponses() throws Exception {
        String dir = System.getenv("LIVE_DIR");
        assumeTrue(dir != null && new File(dir, "vilage.json").exists());
        JSONObject first = new JSONObject(read(dir, "vilage")).getJSONObject("response").getJSONObject("body")
                .getJSONObject("items").getJSONArray("item").getJSONObject(0);
        String bd = first.getString("baseDate");
        String bt = first.getString("baseTime");
        ZonedDateTime base = ZonedDateTime.of(Integer.parseInt(bd.substring(0, 4)), Integer.parseInt(bd.substring(4, 6)),
                Integer.parseInt(bd.substring(6, 8)), Integer.parseInt(bt.substring(0, 2)), 0, 0, 0, KmaLogic.KST);
        int[] grid = {67, 106};
        JSONArray items = KmaResponse.parse(read(dir, "vilage"), 200, "getVilageFcst", base, grid, base.plusMinutes(20).toInstant());
        JSONObject f = ForecastRepository.build(items, base, grid);
        System.out.println("hours " + f.getJSONArray("hours").length() + " first " + f.getJSONArray("hours").getJSONObject(0) + " days " + f.getJSONObject("days"));
        assertTrue(f.getJSONArray("hours").length() > 60);

        JSONObject land = WeeklyRepository.parse(read(dir, "land"), 200, "getMidLandFcst");
        JSONObject ta = WeeklyRepository.parse(read(dir, "ta"), 200, "getMidTa");
        String outlook = WeeklyRepository.parse(read(dir, "outlook"), 200, "getMidFcst").getString("wfSv");
        String tmFc = System.getenv("LIVE_TMFC");
        JSONObject mid = new JSONObject().put("tmFc", tmFc).put("land", land).put("ta", ta).put("outlook", outlook);
        LocalDate today = LocalDate.of(base.getYear(), base.getMonthValue(), base.getDayOfMonth());
        List<WeeklyDays.Day> days = WeeklyDays.build(f, mid, today);
        for (WeeklyDays.Day d : days) {
            System.out.println(d.date + " AM " + d.amText + "/" + d.amPop + "% PM " + d.pmText + "/" + d.pmPop + "% max " + d.max + " min " + d.min);
        }
        assertTrue("days " + days.size(), days.size() >= 10);
        if (new File(dir, "sido.json").exists()) {
            JSONArray sido = AirRepository.items(read(dir, "sido"), 200, "미세먼지");
            System.out.println("sido stations " + sido.length() + " first " + sido.getJSONObject(0).optString("stationName"));
            assertTrue(sido.length() > 5 && !sido.getJSONObject(0).optString("stationName").isEmpty());
            JSONObject uv = AirRepository.items(read(dir, "uv"), 200, "자외선").getJSONObject(0);
            assertTrue(uv.has("h0"));
        }
        for (WeeklyDays.Day d : days) {
            assertTrue(d.date + " has temps", !Double.isNaN(d.max) && !Double.isNaN(d.min));
        }
    }
}
