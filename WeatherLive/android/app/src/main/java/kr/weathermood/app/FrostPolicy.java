package kr.weathermood.app;

/* loaded from: classes.dex */
public final class FrostPolicy {
    public static final long DURATION_MS = 10000;
    public static final long FADE_MS = 2000;
    public static final long GROWTH_MS = 3000;
    public static final long HOLD_MS = 5000;
    public static final long MAX_OBSERVATION_AGE_MS = 7200000;

    public static float growth(long j, long j2) {
        if (active(j, j2)) {
            return Math.min(1.0f, (j - j2) / 5100.0f);
        }
        return 0.0f;
    }

    private FrostPolicy() {
    }

    public static boolean cold(double d, long j, long j2) {
        return cold(d, j, j2, 0.0d);
    }

    public static boolean cold(double d, long j, long j2, double d2) {
        return Double.isFinite(d2) && Double.isFinite(d) && d <= d2 && j > 0 && j2 >= j && j2 - j <= MAX_OBSERVATION_AGE_MS;
    }

    public static boolean active(long j, long j2) {
        return j2 > 0 && j >= j2 && j - j2 < DURATION_MS;
    }

    public static long nextChange(long j, long j2) {
        if (active(j, j2)) {
            return DURATION_MS - (j - j2);
        }
        return Long.MAX_VALUE;
    }

    public static float opacity(long j, long j2) {
        if (!active(j, j2)) {
            return 0.0f;
        }
        float f = j - j2;
        float f2 = 1.0f;
        if (f < 3000.0f) {
            f2 = Math.min(1.0f, f / 700.0f);
        } else if (f >= 8000.0f) {
            f2 = (10000.0f - f) / 2000.0f;
        }
        return f2 * f2 * (3.0f - (f2 * 2.0f));
    }
}
