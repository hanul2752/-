package kr.weathermood.app;

/* loaded from: classes.dex */
public final class TornadoShape {

    public static final class Point {
        public float light;
        public float x;
        public float y;
        public float z;
    }

    private TornadoShape() {
    }

    public static float height(int i, float f) {
        float f2;
        float f3;
        int i2 = i % 3;
        if (i2 == 0) {
            f2 = f * 30.0f;
            f3 = 96.0f;
        } else if (i2 == 1) {
            f2 = f * 35.0f;
            f3 = 150.0f;
        } else {
            f2 = f * 50.0f;
            f3 = 220.0f;
        }
        return f2 + f3;
    }

    public static float axis(float f, int i, float f2, float f3) {
        float f4 = i;
        return f3 * ((((float) Math.sin((0.43f * f) + f4)) * 0.035f * f2) + (((float) Math.sin((3.5f * f2) + (f * 0.31f) + f4)) * 0.065f * f2));
    }

    public static float radius(float f, float f2) {
        return f2 * ((((float) Math.pow(Math.max(0.0f, 1.0f - f), 1.45d)) * 0.245f) + 0.012f);
    }

    public static float omega(int i) {
        return ((i & 1) == 0 ? 1 : -1) * (((i % 4) * 0.13f) + 1.25f);
    }

    public static void surface(float f, int i, float f2, float f3, float f4, Point point) {
        float omega = f3 + (omega(i) * f) + (4.2f * f2);
        float radius = radius(f2, f4);
        double d = omega;
        float sin = ((float) Math.sin(d)) * radius;
        float f5 = 3.5f * f4;
        point.x = axis(f, i, f2, f4) + (radius * ((float) Math.cos(d)) * (f5 / (f5 - sin)));
        point.y = (f2 * f4) + (0.2f * sin);
        point.z = sin;
        point.light = (Math.max(0.0f, (((float) Math.cos(d)) * (-0.6f)) + (((float) Math.sin(d)) * 0.8f)) * 0.52f) + 0.48f;
    }
}
