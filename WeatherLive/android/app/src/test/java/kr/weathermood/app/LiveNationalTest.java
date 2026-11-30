package kr.weathermood.app;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import java.time.Instant;
import org.json.JSONObject;
import org.junit.Test;

/** Calls the KMA service for every map city; skipped unless LIVE_KEY is set. */
public class LiveNationalTest {
    @Test
    public void fetchesAllCities() throws Exception {
        String key = System.getenv("LIVE_KEY");
        assumeTrue(key != null && !key.isEmpty());
        int ok = 0;
        for (Object[] c : NationalRepository.CITIES) {
            JSONObject r = NationalRepository.city(key, (String) c[0], (Double) c[1], (Double) c[2], Instant.now());
            System.out.println(r.optString("name") + " temp=" + r.opt("temp") + " sky=" + r.opt("sky") + " pty=" + r.opt("pty") + " icon=" + NationalRepository.icon(r) + " " + r.optString("error"));
            if (r.has("temp") && r.has("sky")) {
                ok++;
            }
        }
        assertTrue("cities with data: " + ok, ok >= 18);
    }
}
