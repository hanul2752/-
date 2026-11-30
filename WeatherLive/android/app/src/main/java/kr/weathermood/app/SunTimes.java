package kr.weathermood.app;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** Sunrise and sunset from the NOAA solar position approximation (about a minute of error). */
final class SunTimes {
    private SunTimes() {
    }

    /** Returns {sunrise, sunset} in the given zone, or null for polar day or night. */
    static ZonedDateTime[] of(LocalDate date, double lat, double lon, ZoneId zone) {
        ZonedDateTime noon = ZonedDateTime.of(date, LocalTime.NOON, zone);
        double offsetHours = noon.getOffset().getTotalSeconds() / 3600.0d;
        int day = date.getDayOfYear();
        double gamma = 2.0d * Math.PI / (date.isLeapYear() ? 366 : 365) * (day - 1);
        double eqTime = 229.18d * (0.000075d + 0.001868d * Math.cos(gamma) - 0.032077d * Math.sin(gamma)
                - 0.014615d * Math.cos(2 * gamma) - 0.040849d * Math.sin(2 * gamma));
        double decl = 0.006918d - 0.399912d * Math.cos(gamma) + 0.070257d * Math.sin(gamma)
                - 0.006758d * Math.cos(2 * gamma) + 0.000907d * Math.sin(2 * gamma)
                - 0.002697d * Math.cos(3 * gamma) + 0.00148d * Math.sin(3 * gamma);
        double latRad = Math.toRadians(lat);
        double cosHa = Math.cos(Math.toRadians(90.833d)) / (Math.cos(latRad) * Math.cos(decl)) - Math.tan(latRad) * Math.tan(decl);
        if (cosHa < -1 || cosHa > 1) {
            return null;
        }
        double ha = Math.toDegrees(Math.acos(cosHa));
        double rise = 720 - 4 * (lon + ha) - eqTime + offsetHours * 60;
        double set = 720 - 4 * (lon - ha) - eqTime + offsetHours * 60;
        return new ZonedDateTime[]{at(date, zone, rise), at(date, zone, set)};
    }

    private static ZonedDateTime at(LocalDate date, ZoneId zone, double minutes) {
        long seconds = Math.round(minutes * 60);
        return ZonedDateTime.of(date, LocalTime.MIDNIGHT, zone).plusSeconds(seconds);
    }
}
