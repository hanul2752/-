package kr.weathermood.app;

import java.lang.reflect.Array;
import java.util.Random;

/* loaded from: classes.dex */
final class LightningGeometry {
    private static final float[] ANGLES = {-6.0f, 40.0f, -40.0f, 75.0f, -75.0f, 14.0f, 56.0f, -56.0f};
    static final int BRANCHES = 8;
    static final int MAX_MAINS = 3;
    static final int POINTS = 129;
    float angleDegrees;
    int branchCount;
    float length;
    int mainCount;
    float strokeScale;
    final float[] x = new float[POINTS];
    final float[] y = new float[POINTS];
    final float[] width = new float[POINTS];
    final float[] noise = new float[POINTS];
    final float[][] mainX = {this.x, new float[POINTS], new float[POINTS]};
    final float[][] mainY = {this.y, new float[POINTS], new float[POINTS]};
    final float[][] mainWidth = {this.width, new float[POINTS], new float[POINTS]};
    final int[] mainStart = new int[MAX_MAINS];
    final int[] branchParent = new int[BRANCHES];
    final int[] branchAt = new int[BRANCHES];
    final float[][] bx = (float[][]) Array.newInstance((Class<?>) Float.TYPE, BRANCHES, 25);
    final float[][] by = (float[][]) Array.newInstance((Class<?>) Float.TYPE, BRANCHES, 25);
    final float[] starts = new float[BRANCHES];
    final float[] spans = new float[BRANCHES];
    final float[] weight = new float[BRANCHES];

    LightningGeometry() {
    }

    private static float clamp(float f, float f2, float f3) {
        return Math.max(f2, Math.min(f3, f));
    }

    static float taper(float f) {
        return (((float) Math.pow(Math.max(0.0f, 1.0f - f), 0.85d)) * 0.86f) + 0.14f;
    }

    void generate(int i, float f) {
        float nextFloat;
        float f2;
        float nextFloat2;
        float f3;
        int i2;
        int i3;
        float f4;
        Random random = new Random((i * 92821L) + 9173L);
        this.angleDegrees = ANGLES[Math.floorMod(i, ANGLES.length)] + ((random.nextFloat() - 0.5f) * 14.0f);
        float radians = (float) Math.toRadians(this.angleDegrees);
        double d = radians;
        float sin2 = (float) Math.sin(d);
        float cos = (float) Math.cos(d);
        float f5 = -sin2;
        char c = 13107;
        float f6 = 70.0f;
        if (sin2 > 0.35f) {
            nextFloat = random.nextFloat() * 70.0f;
            f2 = 30.0f;
        } else if (sin2 < -0.35f) {
            nextFloat = random.nextFloat() * 70.0f;
            f2 = 300.0f;
        } else {
            nextFloat = random.nextFloat() * 240.0f;
            f2 = 80.0f;
        }
        float f7 = nextFloat + f2;
        if (Math.abs(sin2) > 0.85f) {
            nextFloat2 = random.nextFloat() * 0.22f;
            f3 = 0.14f;
        } else {
            nextFloat2 = random.nextFloat() * 0.12f;
            f3 = 0.04f;
        }
        float f8 = (nextFloat2 + f3) * f;
        float f9 = Math.abs(sin2) < 1.0E-4f ? Float.POSITIVE_INFINITY : sin2 > 0.0f ? (388.0f - f7) / sin2 : (f7 - 12.0f) / f5;
        float max = ((f - 14.0f) - f8) / Math.max(0.01f, cos);
        float nextFloat3 = (random.nextFloat() * 0.6f) + 0.38f;
        this.length = Math.min(f9, max) * nextFloat3;
        this.strokeScale = (random.nextFloat() * 0.8f) + 0.65f;
        float[] fArr = this.noise;
        this.noise[128] = 0.0f;
        int i8 = 0;
        fArr[0] = 0.0f;
        int i9 = 128;
        while (true) {
            i2 = 1;
            if (i9 <= 1) {
                break;
            }
            float f10 = radians;
            float f11 = cos;
            float f12 = f5;
            char c2 = c;
            int i10 = i8;
            int i11 = i10;
            while (i11 < 128) {
                int i12 = (i9 / 2) + i11;
                float[] fArr2 = this.noise;
                float f13 = this.noise[i11];
                i11 += i9;
                fArr2[i12] = ((f13 + this.noise[i11]) / 2.0f) + ((random.nextFloat() - 0.5f) * i9 * 0.57f * nextFloat3);
            }
            i9 /= 2;
            c = c2;
            i8 = i10;
            radians = f10;
            f5 = f12;
            cos = f11;
            f6 = 70.0f;
        }
        this.mainStart[i8] = i8;
        int i13 = i8;
        while (true) {
            i3 = POINTS;
            if (i13 >= POINTS) {
                break;
            }
            float f14 = radians;
            float f15 = cos;
            float f16 = f5;
            float f17 = i13 / 128.0f;
            this.x[i13] = clamp((this.length * sin2 * f17) + f7 + (this.noise[i13] * f15), 8.0f, 392.0f);
            this.y[i13] = clamp((this.length * f15 * f17) + f8 + (this.noise[i13] * f16), 8.0f, f - 8.0f);
            this.width[i13] = this.strokeScale * 1.4f * taper(f17);
            i13++;
            radians = f14;
            f5 = f16;
            cos = f15;
            f6 = 70.0f;
            i2 = 1;
        }
        this.mainCount = random.nextInt(2) + 2;
        for (int i14 = 1; i14 < this.mainCount; i14++) {
            int nextInt = random.nextInt(33) + 16;
            this.mainStart[i14] = nextInt;
            int i16;
            if (i14 == 1) {
                i16 = random.nextBoolean() ? 1 : -1;
            } else {
                i16 = this.mainX[1][128] > this.x[128] ? -1 : 1;
            }
            double angle = (i16 * ((random.nextFloat() * 0.55f) + 0.35f)) + radians;
            float sin = (float) Math.sin(angle);
            float cos2 = (float) Math.cos(angle);
            float f18 = -sin;
            float nextFloat5 = this.length * (1.0f - (nextInt / 128.0f)) * ((random.nextFloat() * 0.35f) + 0.65f);
            float nextFloat6 = this.width[nextInt] * ((random.nextFloat() * 0.22f) + 0.78f);
            for (int i4 = 0; i4 <= nextInt; i4++) {
                this.mainX[i14][i4] = this.x[i4];
                this.mainY[i14][i4] = this.y[i4];
                this.mainWidth[i14][i4] = this.width[i4];
            }
            float[] fArr3 = new float[POINTS];
            for (int i5 = 128; i5 > 1; i5 /= 2) {
                for (int i17 = 0; i17 < 128; i17 += i5) {
                    fArr3[(i5 / 2) + i17] = ((fArr3[i17] + fArr3[i17 + i5]) / 2.0f) + ((random.nextFloat() - 0.5f) * i5 * 0.36f * nextFloat3);
                }
            }
            for (int i7 = nextInt; i7 < POINTS; i7++) {
                float f24 = (i7 - nextInt) / (float) (128 - nextInt);
                float f25 = fArr3[Math.round(f24 * 128.0f)];
                this.mainX[i14][i7] = clamp(this.x[nextInt] + (sin * nextFloat5 * f24) + (cos2 * f25), 8.0f, 392.0f);
                this.mainY[i14][i7] = clamp(this.y[nextInt] + (cos2 * nextFloat5 * f24) + (f25 * f18), 8.0f, f - 8.0f);
                this.mainWidth[i14][i7] = taper(f24) * nextFloat6;
            }
        }
        this.branchCount = random.nextInt(5) + 4;
        int i19 = 0;
        while (i19 < this.branchCount) {
            int nextInt2 = random.nextInt(this.mainCount);
            int nextInt3 = this.mainStart[nextInt2] + BRANCHES + random.nextInt(100 - this.mainStart[nextInt2]);
            this.branchParent[i19] = nextInt2;
            this.branchAt[i19] = nextInt3;
            float[] fArr4 = this.mainX[nextInt2];
            float[] fArr5 = this.mainY[nextInt2];
            float f26 = random.nextBoolean() ? 1 : -1;
            float min = Math.min(70.0f, this.length * ((random.nextFloat() * 0.11f) + 0.07f));
            this.starts[i19] = nextInt3 / 128.0f;
            this.spans[i19] = Math.min((random.nextFloat() * 0.13f) + 0.1f, 1.0f - this.starts[i19]);
            this.weight[i19] = (random.nextFloat() * 0.2f) + 0.3f;
            this.bx[i19][0] = fArr4[nextInt3];
            this.by[i19][0] = fArr5[nextInt3];
            int i20 = 1;
            float f27 = 0.0f;
            while (i20 < 25) {
                float f28 = i20 / 24.0f;
                float nextFloat7 = (f27 * 0.6f) + ((random.nextFloat() - 0.5f) * 5.0f * nextFloat3);
                float f29 = (f26 * min * f28) + nextFloat7;
                this.bx[i19][i20] = clamp(this.bx[i19][0] + (sin2 * min * 0.5f * f28) + (cos * f29), 5.0f, 395.0f);
                this.by[i19][i20] = clamp(this.by[i19][0] + (cos * min * 0.5f * f28) + (f29 * f5), 5.0f, f - 5.0f);
                i20++;
                f27 = nextFloat7;
                f4 = 1.0f;
            }
            i19++;
            f6 = 70.0f;
            i2 = 1;
        }
    }
}
