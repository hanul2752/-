package kr.weathermood.app;

/* loaded from: classes.dex */
final class CloudMotion {

    static final class Sample {
        int cell;
        float height;
        boolean mirror;
        float width;
        float x;
        float y;

        Sample() {
        }
    }

    CloudMotion() {
    }

    private static float hash(int i, int i2) {
        double sin = Math.sin((i * 127.1d) + (i2 * 311.7d)) * 43758.5453d;
        return (float) (sin - Math.floor(sin));
    }

    static void sample(float f, float f2, int i, int i2, boolean z, Sample sample) {
        float hash = hash(i, 10);
        float hash2 = hash(i, 13);
        float hash3 = hash(i, 18);
        int i3 = i % 3;
        sample.width = ((hash * 83.0f) + 74.0f) * (z ? 1.2f : 1.0f);
        sample.height = Math.min(sample.width * ((hash2 * 0.27f) + 0.3f), 0.105f * f2);
        float f3 = sample.width + 400.0f;
        float travel = (((0.35f + i) * f3) / i2) + ((((6.4f * hash3) + 1.5f) * (i % 4 == 1 ? -1 : 1)) * f);
        sample.x = (((travel % f3) + f3) % f3) - sample.width;
        sample.y = f2 * ((i3 * 0.037f) + 0.015f + (((float) Math.sin((f * ((hash3 * 0.02f) + 0.035f)) + (((float) i) * 2.1f))) * 0.008f));
        sample.cell = Math.floorMod(((int) Math.floor(travel / f3)) + i, 4);
        sample.mirror = (i & 1) == 0;
    }
}
