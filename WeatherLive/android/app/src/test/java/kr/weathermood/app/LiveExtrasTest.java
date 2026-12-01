package kr.weathermood.app;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import java.time.Instant;
import java.time.ZonedDateTime;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** Calls the warning, radar and satellite services; skipped unless LIVE_KEY is set. */
public class LiveExtrasTest {
    @Test
    public void fetchesWarningsRadarSatellite() throws Exception {
        String key = System.getenv("LIVE_KEY");
        assumeTrue(key != null && !key.isEmpty());
        JSONObject w = ExtrasRepository.warnings(key, Instant.now());
        System.out.println("warnings: " + w.toString(1));
        JSONArray radar = ExtrasRepository.radar(key, Instant.now());
        System.out.println("radar " + radar.length() + ": " + radar.optJSONObject(0) + " .. " + radar.optJSONObject(radar.length() - 1));
        assertTrue(radar.length() >= 10);
        for (Instant at : new Instant[]{Instant.now(), ZonedDateTime.now(KmaLogic.KST).withHour(3).toInstant(), ZonedDateTime.now(KmaLogic.KST).withHour(12).toInstant()}) {
            if (at.isAfter(Instant.now())) {
                continue;
            }
            JSONObject sat = ExtrasRepository.satellite(key, at);
            JSONArray f = sat.getJSONArray("frames");
            System.out.println("sat " + sat.optString("kind") + " " + f.length() + ": " + f.optJSONObject(f.length() - 1));
            assertTrue(f.length() >= 5);
        }
    }
}
