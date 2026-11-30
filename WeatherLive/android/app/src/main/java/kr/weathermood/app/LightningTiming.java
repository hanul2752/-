package kr.weathermood.app;

/* loaded from: classes.dex */
public final class LightningTiming {
    public static final float GROW_SECONDS = 0.26f;
    public static final float INTERVAL_SECONDS = 7.8f;

    public static final class Sample {
        public float age;
        public float brightness;
        public int burst;
        public float cloudLight;
        public int count;
        public float growth;
        public int strike;
    }

    private LightningTiming() {
    }

    public static void sample(float f, Sample sample) {
        float max = Math.max(0.0f, f);
        sample.burst = (int) Math.floor(max / 7.8f);
        sample.count = (sample.burst % 2) + 2;
        sample.strike = -1;
        sample.cloudLight = 0.0f;
        sample.age = 0.0f;
        sample.growth = 0.0f;
        sample.brightness = 0.0f;
        float f2 = max - (sample.burst * 7.8f);
        for (int i = 0; i < sample.count; i++) {
            float f3 = f2 - ((i * 1.05f) + 0.38f);
            if (f3 >= 0.0f && f3 < 0.86f) {
                sample.strike = i;
                sample.age = f3;
                sample.growth = Math.min(1.0f, f3 / 0.46666667f);
                if (f3 < 0.46666667f) {
                    sample.brightness = (sample.growth * 0.4f) + 0.46666667f;
                } else {
                    float f4 = 1.0f - ((f3 - 0.46666667f) / 0.6f);
                    sample.brightness = f4 * f4;
                }
                sample.cloudLight = f3 < 0.46666667f ? sample.growth * 0.06f : 0.7f * ((float) Math.exp((f3 - 0.46666667f) * (-9.0f)));
                return;
            }
        }
    }
}
