package kr.weathermood.app;

/* loaded from: classes.dex */
final class CloudFormation {
    static final int COUNT = 3;
    private static final float[][] PATHS = {new float[]{0.189f, 0.185f, 0.25f, 0.25f, 0.36f, 0.5f, 0.16f}, new float[]{0.872f, 0.5f, 0.749f, 0.5f, 0.22f, 0.34f, 0.49f}, new float[]{0.121f, 0.889f, 0.325f, 0.748f, 0.22f, 0.4f, 0.79f}};
    static final float SPEED = 1.5f;

    CloudFormation() {
    }

    static final class Sample {
        float alpha;
        float scale;
        float x;
        float y;

        Sample() {
        }
    }

    static void sample(float f, int i, Sample sample) {
        float[] fArr = PATHS[i];
        float f2 = ((f * SPEED) / 8.4f) + fArr[6];
        float floor = f2 - ((float) Math.floor(f2));
        sample.x = fArr[0] + ((fArr[2] - fArr[0]) * floor);
        sample.y = fArr[1] + ((fArr[COUNT] - fArr[1]) * floor);
        sample.scale = fArr[4] + ((fArr[5] - fArr[4]) * floor);
        sample.alpha = smooth(floor / 0.1f) * smooth((1.0f - floor) / 0.14f);
    }

    private static float smooth(float f) {
        float max = Math.max(0.0f, Math.min(1.0f, f));
        return max * max * (3.0f - (max * 2.0f));
    }
}
