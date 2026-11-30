package kr.weathermood.app;

/* loaded from: classes.dex */
final class FrostLayout {
    static final int MAX = 8;
    int count;
    final float[] x = new float[23];
    final float[] y = new float[23];
    final float[] width = new float[23];
    final float[] depth = new float[23];
    final float[] angle = new float[23];
    final int[] tile = new int[23];
    final boolean[] edge = new boolean[23];

    void generate(long j, float f) {
        int[] iArr = {677663406, 282609481, 1176642113, 353950860, 1339197587, 852945499, 127266078, 1397905623, 793363595, 1233716827, 113789982, 621302156, 1326075722, 621533629, 780722971, 214509391, 1124706832, 1342762801, 130507100, 1401298346, 788991837, 818343747, 361145606};
        int[] iArr2 = {31147279, 29173296, 30244430, 26433901, 25497603, 25508189, 26816575, 27211899, 24164130, 22070118, 23115563, 22069401, 24169996, 25088421, 22732172, 24435319, 23122785, 22733739, 21406807, 20747468, 19704400, 19702398, 22453171};
        this.count = 23;
        float min = Math.min(1.0f, f / 620.0f);
        for (int i = 0; i < this.count; i++) {
            int i2 = iArr[i];
            this.x[i] = (i2 & 127) * 4.0f;
            this.y[i] = ((i2 >>> 7) & 127) * 0.01f * f;
            this.width[i] = ((i2 >>> 14) & 255) * 1.1111112f * min;
            this.angle[i] = ((i2 >>> 22) & 127) - 45;
            int i3 = iArr2[i];
            this.depth[i] = (i3 & 255) * 0.01f;
            this.tile[i] = ((i3 >>> MAX) * 4) + (i2 >>> 29);
        }
    }

    FrostLayout() {
    }
}
