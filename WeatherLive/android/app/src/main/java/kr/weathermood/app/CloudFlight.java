package kr.weathermood.app;

/* loaded from: classes.dex */
final class CloudFlight {
    static final float PASS_INTERVAL = 8.4f;

    CloudFlight() {
    }

    static final class Sample {
        float alpha;
        float height;
        boolean mirror;
        int texture;
        float width;
        float x;
        float y;

        Sample() {
        }
    }

    static void sample(float f, float f2, int i, int i2, Sample sample) {
        float hash;
        float f3 = f / PASS_INTERVAL;
        float f4 = (i + 0.72f) / i2;
        double d = f3 + f4;
        float ceil = (((float) Math.ceil(d)) - f3) - f4;
        int ceil2 = (int) Math.ceil(d);
        float f5 = 1.0f / ((2.2f * ceil) + 0.14f);
        boolean z = i == 0;
        if (z) {
            hash = (hash(ceil2, 1) - 0.5f) * 29.0f;
        } else {
            hash = ((i & 1) == 0 ? -1 : 1) * ((hash((i * 41) + ceil2, 2) * 118.0f) + 86.0f);
        }
        int i3 = (i * 41) + ceil2;
        float hash2 = (hash(i3, 3) - 0.46f) * (z ? 34.0f : 142.0f);
        sample.width = (z ? 181.0f : (hash(i3, 4) * 90.0f) + 86.0f) * f5;
        sample.height = sample.width * ((hash(i3, 5) * 0.15f) + 0.43f);
        sample.x = ((hash * f5) + 200.0f) - (sample.width * 0.5f);
        sample.y = ((0.4f * f2) + (hash2 * f5)) - (sample.height * 0.5f);
        float f6 = 1.0f - ceil;
        sample.alpha = smooth(ceil / 0.13f) * smooth(f6 / 0.13f) * ((f6 * 0.45f) + 0.45f);
        int i4 = ceil2 + i;
        sample.texture = Math.floorMod(i4, 4);
        sample.mirror = (i4 & 1) != 0;
    }

    static float passage(float f, int i) {
        float f2 = (f / PASS_INTERVAL) + (0.72f / i);
        float floor = f2 - ((float) Math.floor(f2));
        return smooth((floor - 0.91f) / 0.043f) * smooth((1.0f - floor) / 0.028f);
    }

    private static float smooth(float f) {
        float max = Math.max(0.0f, Math.min(1.0f, f));
        return max * max * (3.0f - (max * 2.0f));
    }

    private static float hash(int i, int i2) {
        double sin = Math.sin((i * 127.1d) + (i2 * 311.7d)) * 43758.5453d;
        return (float) (sin - Math.floor(sin));
    }
}
