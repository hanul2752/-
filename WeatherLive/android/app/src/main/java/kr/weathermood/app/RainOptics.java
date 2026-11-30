package kr.weathermood.app;

/* loaded from: classes.dex */
final class RainOptics {
    RainOptics() {
    }

    static void shade(float[] fArr, int[] iArr, int[] iArr2, int i, int i2) {
        float f;
        int i3;
        int i4;
        int i5 = 0;
        int i6 = 0;
        while (i6 < i2) {
            int i7 = i5;
            while (i7 < i) {
                int i8 = i6 * i;
                int i9 = i8 + i7;
                float f2 = fArr[i9];
                if (f2 < 0.004f) {
                    iArr2[i9] = i5;
                    i3 = i6;
                } else {
                    float f3 = (fArr[Math.min(i - 1, i7 + 1) + i8] - fArr[i8 + Math.max(i5, i7 - 1)]) * 0.5f;
                    float f4 = (fArr[(Math.min(i2 - 1, i6 + 1) * i) + i7] - fArr[(Math.max(i5, i6 - 1) * i) + i7]) * 0.5f;
                    float min = Math.min(1.0f, (f2 - 0.004f) / 0.06f);
                    float f5 = min * min * (3.0f - (min * 2.0f));
                    float r9 = (-f3) * 24.0f;
                    float r15 = (-f4) * 24.0f;
                    float sqrt = (float) Math.sqrt((r9 * r9) + (r15 * r15) + 1.0f);
                    float f6 = 1.0f / sqrt;
                    float f7 = ((-f3) * 24.0f) / sqrt;
                    float f8 = ((-f4) * 24.0f) / sqrt;
                    float f9 = 1.0f - f6;
                    float f10 = f9 * f9;
                    float f11 = (0.4f * f10 * f10) + 0.02f;
                    float max = Math.max(0.0f, (((-0.4f) * f7) - (0.58f * f8)) + (f6 * 0.71f));
                    float f12 = max * max;
                    float f13 = f12 * f12;
                    float f14 = f13 * f13;
                    float f15 = f14 * f14 * f14 * 0.46f;
                    int i10 = i6;
                    float min2 = Math.min(1.0f, ((float) Math.sqrt((f3 * f3) + (f4 * f4))) * 7.0f);
                    float f16 = 1.0f - ((0.43f * min2) * min2);
                    float f17 = (165.0f * f2) + 75.0f;
                    if (iArr != null) {
                        float f18 = i7 + (f3 * f17);
                        i3 = i10;
                        int sample = sample(iArr, i, i2, f18, i3 + (f4 * f17));
                        float f19 = i;
                        float f20 = (0.5f * f19) - ((f7 * f19) * 0.72f);
                        float f21 = i2;
                        f = 0.0f;
                        i4 = mix(sample, sample(iArr, i, i2, f20, (0.48f * f21) - ((f21 * f8) * 0.65f)), Math.min(0.8f, Math.max(0.0f, (f2 - 0.12f) * 1.8f)));
                    } else {
                        f = 0.0f;
                        i3 = i10;
                        i4 = -6308404;
                    }
                    float max2 = f11 * ((Math.max(f, -f8) * 0.65f) + 0.35f);
                    float max3 = f15 + (Math.max(f, f8 - 0.18f) * min2 * 0.19f);
                    float f22 = 1.0f - max2;
                    float f23 = max3 * 255.0f;
                    iArr2[i9] = (channel(f5 * (iArr == null ? ((min2 * 90.0f) + 30.0f) + (max3 * 120.0f) : 255.0f)) << 24) | (channel((((((i4 >> 16) & 255) * f16) * f22) + (211.0f * max2)) + f23) << 16) | (channel((((((i4 >> 8) & 255) * f16) * f22) + (225.0f * max2)) + f23) << 8) | channel(((i4 & 255) * f16 * f22) + (max2 * 232.0f) + f23);
                }
                i7++;
                i6 = i3;
                i5 = 0;
            }
            i6++;
        }
    }

    private static int mix(int i, int i2, float f) {
        int i3 = 0;
        for (int i4 = 0; i4 <= 16; i4 += 8) {
            i3 |= channel((((i >> i4) & 255) * (1.0f - f)) + (((i2 >> i4) & 255) * f)) << i4;
        }
        return (-16777216) | i3;
    }

    private static int sample(int[] iArr, int i, int i2, float f, float f2) {
        float max = Math.max(0.0f, Math.min(i - 1.001f, f));
        float max2 = Math.max(0.0f, Math.min(i2 - 1.001f, f2));
        int i3 = (int) max;
        int i4 = (int) max2;
        float f3 = max - i3;
        float f4 = max2 - i4;
        int i5 = (i4 * i) + i3;
        int i6 = iArr[i5];
        int i7 = iArr[i5 + 1];
        int i8 = ((i4 + 1) * i) + i3;
        int i9 = iArr[i8];
        int i10 = iArr[i8 + 1];
        int i11 = 0;
        for (int i12 = 0; i12 <= 16; i12 += 8) {
            float f5 = 1.0f - f3;
            i11 |= channel((((((i6 >> i12) & 255) * f5) + (((i7 >> i12) & 255) * f3)) * (1.0f - f4)) + (((((i9 >> i12) & 255) * f5) + (((i10 >> i12) & 255) * f3)) * f4)) << i12;
        }
        return (-16777216) | i11;
    }

    private static int channel(float f) {
        return Math.max(0, Math.min(255, Math.round(f)));
    }
}
