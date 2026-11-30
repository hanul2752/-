package kr.weathermood.app;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Iterator;
import java.util.Map;

/* loaded from: classes.dex */
public final class KmaLogic {
    public static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private KmaLogic() {
    }

    public static int[] grid(double d, double d2) {
        double log = Math.log(Math.cos(0.5235987755982988d) / Math.cos(1.0471975511965976d)) / Math.log(Math.tan(1.308996938995747d) / Math.tan(1.0471975511965976d));
        double pow = ((Math.pow(Math.tan(1.0471975511965976d), log) * Math.cos(0.5235987755982988d)) / log) * 1274.2017540000002d;
        double pow2 = pow / Math.pow(Math.tan(1.117010721276371d), log);
        double pow3 = pow / Math.pow(Math.tan(((d * 0.017453292519943295d) / 2.0d) + 0.7853981633974483d), log);
        double d3 = (d2 - 126.0d) * 0.017453292519943295d;
        if (d3 > 3.141592653589793d) {
            d3 -= 6.283185307179586d;
        }
        if (d3 < -3.141592653589793d) {
            d3 += 6.283185307179586d;
        }
        double d4 = d3 * log;
        return new int[]{(int) Math.floor((Math.sin(d4) * pow3) + 43.0d + 0.5d), (int) Math.floor((pow2 - (pow3 * Math.cos(d4))) + 136.0d + 0.5d)};
    }

    public static ZonedDateTime base(Instant instant, boolean z) {
        return instant.atZone(KST).minusMinutes(z ? 45 : 15).withMinute(z ? 30 : 0).withSecond(0).withNano(0);
    }

    public static String date(ZonedDateTime zonedDateTime) {
        return zonedDateTime.format(DateTimeFormatter.ofPattern("yyyyMMdd"));
    }

    public static String time(ZonedDateTime zonedDateTime) {
        return zonedDateTime.format(DateTimeFormatter.ofPattern("HHmm"));
    }

    public static boolean validWeather(Map<String, Double> map, boolean z) {
        if (!map.containsKey("T1H") || !map.containsKey("PTY") || (!z && !map.containsKey("WSD"))) {
            return false;
        }
        Iterator<Double> it = map.values().iterator();
        while (it.hasNext()) {
            if (!Double.isFinite(it.next().doubleValue())) {
                return false;
            }
        }
        double doubleValue = map.get("T1H").doubleValue();
        double doubleValue2 = map.get("PTY").doubleValue();
        double doubleValue3 = map.getOrDefault("WSD", Double.valueOf(0.0d)).doubleValue();
        double doubleValue4 = map.getOrDefault("VEC", Double.valueOf(0.0d)).doubleValue();
        if (doubleValue < -80.0d || doubleValue > 60.0d || doubleValue2 < 0.0d || doubleValue2 > 7.0d || doubleValue2 % 1.0d != 0.0d || doubleValue3 < 0.0d || doubleValue3 > 150.0d || doubleValue4 < 0.0d || doubleValue4 > 360.0d) {
            return false;
        }
        if (z) {
            double doubleValue5 = map.getOrDefault("SKY", Double.valueOf(0.0d)).doubleValue();
            if (doubleValue5 != 1.0d && doubleValue5 != 3.0d && doubleValue5 != 4.0d) {
                return false;
            }
        }
        return map.getOrDefault("LGT", Double.valueOf(0.0d)).doubleValue() >= 0.0d;
    }

    public static int code(int i, int i2, int i3) {
        if (i3 > 0) {
            return 95;
        }
        if (i == 3 || i == 7) {
            return 73;
        }
        if (i == 2 || i == 6) {
            return 67;
        }
        if (i == 1 || i == 4 || i == 5) {
            return 61;
        }
        if (i2 >= 3) {
            return 3;
        }
        return 0;
    }
}
