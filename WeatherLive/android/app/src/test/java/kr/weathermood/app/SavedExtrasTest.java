package kr.weathermood.app;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** Parses saved real responses; skipped unless LIVE4_DIR is set. */
public class SavedExtrasTest {
    private static String read(String dir, String name) throws Exception {
        return new String(Files.readAllBytes(Paths.get(dir, name)), StandardCharsets.UTF_8);
    }

    @Test
    public void parsesSavedResponses() throws Exception {
        String dir = System.getenv("LIVE4_DIR");
        assumeTrue(dir != null);
        List<String> radar = ExtrasRepository.files(read(dir, "radarPrev.json"), "rdr-img-file");
        radar.addAll(ExtrasRepository.files(read(dir, "radar.json"), "rdr-img-file"));
        JSONArray r = ExtrasRepository.pick(radar, "", false, ExtrasRepository.RADAR_FRAMES);
        System.out.println("radar " + radar.size() + " -> " + r.toString(1));
        assertTrue(r.length() == 13 && r.getJSONObject(12).getString("url").startsWith("https://"));
        for (String f : new String[]{"satellite.json", "satIr.json"}) {
            List<String> sat = ExtrasRepository.files(read(dir, f), "satImgC-file");
            JSONArray s = ExtrasRepository.pick(sat, ".srv.png", true, ExtrasRepository.SAT_FRAMES);
            System.out.println(f + " " + sat.size() + " -> " + s.toString(1));
            assertTrue(s.length() == 7 && !s.toString().contains(".srv."));
        }
        JSONObject w = ExtrasRepository.parseWarnings(read(dir, "pwnStatus.json"), read(dir, "wrnList.json"));
        System.out.println("warnings " + w.toString(1));
        assertTrue(w.getString("status").contains("풍랑주의보") && w.getJSONArray("list").length() > 0
                && w.getJSONArray("list").getString(0).startsWith("제12-8호"));
        System.out.println(ExtrasRepository.clean(new org.json.JSONObject(read(dir, "pwnStatus.json")).getJSONObject("response").getJSONObject("body").getJSONObject("items").getJSONArray("item").getJSONObject(0).getString("t6")));
    }
}
