package kr.weathermood.app;

/* loaded from: classes.dex */
public final class LiveWind {

    public static final class Point {
        public float x;
        public float y;
    }

    public static final class Timing {
        public float end;
        public float opacity;
        public float start;
    }

    private LiveWind() {
    }

    private static float smooth(float f) {
        float max = Math.max(0.0f, Math.min(1.0f, f));
        return max * max * (3.0f - (max * 2.0f));
    }

    public static void timing(float f, float f2, int i, Timing timing) {
        float f3 = i;
        float f4 = 0.11f * f3;
        float f5 = (f3 * 0.05f) + 0.85f;
        float f6 = f - f4;
        timing.end = smooth(f6 / f5);
        float f7 = f6 - f5;
        timing.start = smooth(f7 / 1.25f);
        timing.start = Math.min(timing.start, timing.end);
        timing.opacity = smooth(f6 / 0.15f) * (1.0f - smooth(((f7 - 1.25f) + 0.15f) / 0.15f));
    }

    public static void point(float f, int i, int i2, float f2, Point point) {
        int i3;
        int i4 = 0;
        int i5 = 1;
        boolean z = (i & 1) == 0;
        if (i2 == 0) {
            i3 = z ? 46 : 42;
        } else {
            i3 = i2 == 1 ? 29 : 23;
        }
        float f3 = 0.8f * f;
        float f4 = i;
        float f5 = i2;
        float sin = i3 * ((((float) Math.sin(f3 + f4 + f5)) * 0.1f) + 1.0f);
        float f6 = z ? i2 == 0 ? 94 : i2 == 1 ? 40 : 67 : i2 == 0 ? 63 : i2 == 1 ? 120 : 145;
        if (i2 != 0) {
            i4 = i2 == 1 ? 25 : 46;
        }
        float f7 = i4;
        if (i2 == 2 && z) {
            i5 = -1;
        }
        float f8 = i5;
        if (f2 <= 0.53f) {
            float r1 = f2 / 0.53f;
            point.x = ((f6 + 132.0f) * r1) - 132.0f;
            point.y = f7 + (((float) Math.sin((f2 / 0.53f) * 3.141592653589793d)) * ((((float) Math.sin((1.1f * f) + f5 + f4)) * 7.0f) + (((float) Math.sin((r1 * 5.0f) + (f * 0.7f) + f4)) * 9.0f)));
            return;
        }
        float f9 = (f2 - 0.53f) / 0.47000003f;
        if (i2 == 2 && !z) {
            point.x = f6 + (38.0f * f9);
            point.y = f7 + (((float) Math.sin((3.0f * f9) + f3)) * 8.0f * ((float) Math.sin(f9 * 3.141592653589793d)));
            return;
        }
        float sin2 = 1.5707964f - ((6.2831855f * f9) * ((((float) Math.sin(((0.65f * f) + f4) + f5)) * 0.085f) + 0.96f));
        float smooth = (1.0f - (smooth(f9) * 0.94f)) * sin;
        double d = sin2;
        point.x = f6 + (((float) Math.cos(d)) * smooth);
        point.y = f7 + (f8 * ((-sin) + (smooth * ((float) Math.sin(d)))));
        float smooth2 = smooth((f9 - 0.62f) / 0.38f);
        point.x += 1.4f * smooth2 * ((float) Math.sin((5.1f * f) + f4 + f5));
        point.y += smooth2 * 1.5f * ((float) Math.sin((4.3f * f) + (f4 * 0.7f) + f5));
    }
}
