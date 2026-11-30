package kr.weathermood.app;

/* loaded from: classes.dex */
public final class ParticleMotion {

    public static final class Sample {
        public float angle;
        public float born;
        public float depth;
        public float fade;
        public int generation;
        public boolean landed;
        public float perspective;
        public float scaleX;
        public float scaleY;
        public float size;
        public float x;
        public float y;
    }

    private ParticleMotion() {
    }

    private static float hash(int i) {
        int i2 = (i ^ (i >>> 16)) * 2146121005;
        int i3 = (i2 ^ (i2 >>> 15)) * (-2073254261);
        return ((i3 ^ (i3 >>> 16)) >>> 8) / 1.6777216E7f;
    }

    public static float maxLifetime(float f, int i) {
        float f2;
        float f3;
        if (i == 2) {
            f2 = (f + 28.0f) / 20.0f;
            f3 = 5.1f;
        } else {
            f2 = (f + 112.0f) / (i == 1 ? 58.0f : 55.0f);
            f3 = 0.9f;
        }
        return f2 + f3;
    }

    public static void sample(float f, float f2, int i, float[] fArr, int i2, boolean z, Sample sample) {
        float f3;
        float f4;
        float f5;
        float f6;
        float f7;
        float f8;
        float f9;
        float f10;
        boolean z2 = i2 == 2;
        boolean z3 = i2 == 1;
        sample.depth = z2 ? fArr[7] : 1.0f;
        sample.perspective = z2 ? GroundPerspective.scale(sample.depth) : 1.0f;
        float height = GroundPerspective.height(f2, sample.depth);
        if (z2) {
            f5 = ((fArr[26] * 20.0f) + 25.0f) * GroundPerspective.velocity(sample.depth);
        } else {
            if (z3) {
                f3 = fArr[26] * 22.0f;
                f4 = 58.0f;
            } else {
                f3 = fArr[26] * 20.0f;
                f4 = 55.0f;
            }
            f5 = f3 + f4;
        }
        float f11 = (z2 ? height + 28.0f : f2 + 112.0f) / f5;
        float f12 = (z2 ? 5.0f : 0.8f) + f11;
        float f13 = 0.0f;
        float f14 = f + (i == 0 ? 0.0f : fArr[25] * f12);
        int floor = (int) Math.floor(f14 / f12);
        float f15 = f14 - (floor * f12);
        float min = Math.min(1.0f, f15 / f11);
        float max = Math.max(0.0f, f15 - f11);
        sample.generation = floor;
        sample.born = f - f15;
        sample.landed = z2 && f15 >= f11;
        int i3 = 92821 * i;
        int i4 = (floor * 68917) + i3 + 701;
        float hash = hash(i4);
        float hash2 = hash(i4 + 11);
        float hash3 = hash(i4 + 31) * 6.283185f;
        float sin = (float) Math.sin(min * 3.141592653589793d);
        if (z2) {
            sample.x = ((((((hash(i3 + 701) * 330.0f) + 28.0f) - 200.0f) * GroundPerspective.spread(sample.depth)) + 200.0f) - ((1.0f - min) * 12.0f)) + (sample.perspective * 10.0f * ((float) Math.sin((0.7f * f15) + hash3)) * sin);
            sample.y = (((height + 28.0f) * ((0.9f * min) + ((0.1f * min) * min))) - 28.0f) + (((float) Math.sin((1.1f * f15) + hash3)) * 2.0f * sin);
            if (sample.landed) {
                f10 = 0.0f;
            } else {
                f10 = (hash3 * 57.29578f) + ((hash2 > 0.5f ? 1 : -1) * ((hash2 * 70.0f) + 35.0f) * min);
            }
            sample.angle = f10;
            sample.scaleX = 1.0f;
            sample.scaleY = sample.landed ? (GroundPerspective.projected(sample.depth) * 0.2f) + 0.32f : 1.0f;
            sample.size = ((fArr[28] * 8.0f) + 6.0f) * ((hash * 0.16f) + 0.88f) * sample.perspective;
            float max2 = Math.max(0.0f, Math.min(1.0f, (max - 1.8f) / 3.2f));
            sample.fade = Math.min(1.0f, f15 / 0.55f) * (1.0f - ((max2 * max2) * (3.0f - (max2 * 2.0f))));
            return;
        }
        sample.y = (((f2 + 112.0f) * ((0.96f * min) + ((0.04f * min) * min))) - 56.0f) + (((3.0f * hash2) + 5.0f) * ((float) Math.sin((1.1f * f15) + hash3)) * sin);
        sample.x = Math.min(464.0f, ((380.0f * hash) - 54.0f) + ((sample.y + 56.0f) / ((float) Math.tan(Math.toRadians((hash(i4 + 53) * 20.0f) + 50.0f)))));
        if (z3) {
            f6 = 480.0f * hash2;
            f7 = 180.0f;
        } else {
            f6 = 360.0f * hash2;
            f7 = 100.0f;
        }
        sample.angle = (57.29578f * hash3) + ((hash2 > 0.5f ? 1 : -1) * (f6 + f7) * min);
        sample.scaleX = (Math.abs((float) Math.cos((0.67f * f15) + hash3)) * 0.45f) + 0.55f;
        sample.scaleY = (Math.abs((float) Math.cos(((hash2 + 0.8f) * f15) + hash3)) * 0.84f) + 0.16f;
        if (z3) {
            f8 = fArr[28] * 18.0f;
            f9 = 32.0f;
        } else {
            f8 = fArr[28] * 12.0f;
            f9 = 18.0f;
        }
        sample.size = (f8 + f9) * ((hash * 0.16f) + 0.88f);
        if (f15 < f11 && sample.x <= 448.0f) {
            f13 = Math.min(1.0f, f15 / 0.55f) * Math.min(1.0f, Math.max(0.0f, (f11 - f15) / 0.55f));
        }
        sample.fade = f13;
    }
}
