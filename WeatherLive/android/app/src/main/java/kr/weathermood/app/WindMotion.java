package kr.weathermood.app;

/* loaded from: classes.dex */
public final class WindMotion {

    public static final class Sample {
        public float angle;
        public int cell;
        public float fade;
        public float size;
        public float x;
        public float y;
    }

    private WindMotion() {
    }

    public static void sample(float f, float f2, int i, float[] fArr, Sample sample) {
        float wrap = wrap((((((fArr[2] * 35.0f) + 25.0f) * f) + (((float) Math.sin(0.43f * f)) * 23.0f)) + (((float) Math.sin(0.91f * f)) * 7.0f)) + (fArr[1] * 476.0f), 476.0f) - 38.0f;
        float f3 = fArr[4] * 6.283185f;
        sample.x = wrap;
        sample.y = (f2 * ((fArr[3] * 0.84f) + 0.08f)) + (((float) Math.sin((0.63f * f) + f3)) * 12.0f) + (((float) Math.sin((1.27f * f) + f3)) * 5.0f);
        sample.angle = (((float) Math.sin((0.47f * f) + f3)) * 24.0f) + 15.0f + (((float) Math.sin((f * 1.11f) + f3)) * 9.0f);
        sample.size = (fArr[5] * 15.0f) + 8.0f;
        sample.fade = Math.min(1.0f, Math.max(0.0f, (38.0f + wrap) / 45.0f)) * Math.min(1.0f, Math.max(0.0f, (438.0f - wrap) / 45.0f));
        sample.cell = i % 4;
    }

    private static float wrap(float f, float f2) {
        return ((f % f2) + f2) % f2;
    }
}
