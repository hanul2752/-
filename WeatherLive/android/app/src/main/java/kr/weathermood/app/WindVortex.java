package kr.weathermood.app;

/* loaded from: classes.dex */
public final class WindVortex {

    public static final class Point {
        public float x;
        public float y;
    }

    private WindVortex() {
    }

    public static float radius(int i, float f) {
        float f2;
        float f3;
        float max = Math.max(0.0f, Math.min(1.0f, f));
        int i2 = i % 3;
        if (i2 == 0) {
            f2 = max * 11.0f;
            f3 = 23.0f;
        } else if (i2 == 1) {
            f2 = max * 15.0f;
            f3 = 39.0f;
        } else {
            f2 = max * 16.0f;
            f3 = 62.0f;
        }
        return f2 + f3;
    }

    public static void point(float f, int i, int i2, float f2, float f3, Point point) {
        float sin = (((i & 1) == 0 ? 1 : -1) * f * (((i % 4) * 0.1f) + 1.7f)) + (((((float) Math.sin((0.7f * f) + ((float) i))) * 0.2f) + 1.1f) * 6.2831855f * f2) + i;
        float f4 = f3 / 42.0f;
        float sin2 = ((f2 * 39.0f) + 3.0f) * f4 * ((((float) Math.sin((f * 1.1f) + ((float) i))) * 0.18f) + 1.0f);
        double d = sin;
        point.x = ((float) Math.cos(d)) * sin2 * 1.22f;
        point.y = (sin2 * ((float) Math.sin(d)) * 0.73f) + (i2 * 3 * f4);
    }
}
