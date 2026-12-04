package kr.weathermood.app;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/**
 * Thin threads of smoke that tear off the edges of the cloud masses, like
 * cigarette smoke: each is carried by the same swirling (curl-noise) flow,
 * starts short and dense, stretches into a curling filament, folds over and
 * fades away. A thread is drawn along the path it has travelled.
 */
final class SmokeWisps {
    private static final int COUNT = 26;
    private static final int TRAIL = 22;

    private final float[][] x = new float[COUNT][TRAIL];
    private final float[][] y = new float[COUNT][TRAIL];
    private final float[] age = new float[COUNT];
    private final float[] life = new float[COUNT];
    private final float[] width = new float[COUNT];
    private final boolean[] alive = new boolean[COUNT];
    private int seedCount;
    private float lastT = Float.NaN;
    private final Path path = new Path();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    SmokeWisps() {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    private static float hash(int a, int b) {
        double v = Math.sin(a * 127.1 + b * 311.7) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    /**
     * Advances and draws. {@code ex, ey, ew}: edges of the masses (centre x,
     * underside y, width) to tear threads from, {@code ea} their opacity.
     */
    void draw(Canvas canvas, float t, float[] ex, float[] ey, float[] ew, float[] ea, int masses,
              float alpha, float flash) {
        float dt = Float.isNaN(lastT) ? 0f : Math.max(0f, Math.min(0.1f, t - lastT));
        lastT = t;
        for (int i = 0; i < COUNT; i++) {
            if (!alive[i]) {
                // A new thread leaves the rim of a mass.
                int m = (int) (hash(seedCount, 1) * masses);
                if (masses == 0 || ea[Math.min(m, masses - 1)] < 0.2f) {
                    seedCount++;
                    continue;
                }
                m = Math.min(m, masses - 1);
                float a = hash(seedCount, 2) * 6.2832f;
                float px = ex[m] + (float) Math.cos(a) * ew[m] * 0.45f;
                float py = ey[m] - ew[m] * 0.18f + (float) Math.sin(a) * ew[m] * 0.16f;
                for (int k = 0; k < TRAIL; k++) {
                    x[i][k] = px;
                    y[i][k] = py;
                }
                age[i] = 0f;
                life[i] = 6f + 8f * hash(seedCount, 3);
                width[i] = 1.2f + 2.6f * hash(seedCount, 4);
                alive[i] = true;
                seedCount++;
            }
            if (dt > 0f) {
                age[i] += dt;
                if (age[i] > life[i]) {
                    alive[i] = false;
                    continue;
                }
                // Move the head along the swirling flow; the tail follows the path it made.
                for (int k = TRAIL - 1; k > 0; k--) {
                    x[i][k] = x[i][k - 1];
                    y[i][k] = y[i][k - 1];
                }
                float hx = x[i][0];
                float hy = y[i][0];
                float e = 0.6f;
                float s = 0.018f;
                float dpdy = (Billow.flow(hx * s, (hy + e) * s, t) - Billow.flow(hx * s, (hy - e) * s, t)) / (2f * e * s);
                float dpdx = (Billow.flow((hx + e) * s, hy * s, t) - Billow.flow((hx - e) * s, hy * s, t)) / (2f * e * s);
                float speed = 0.55f;
                // Curl of the stream function, plus a slow drift away (upward, receding).
                x[i][0] = hx + (dpdy * speed + 2f) * dt * 6f;
                y[i][0] = hy + (-dpdx * speed - 3f) * dt * 6f;
            }
        }
        // Draw: dense when young, thinning and fading as it stretches out.
        for (int i = 0; i < COUNT; i++) {
            if (!alive[i]) {
                continue;
            }
            float u = age[i] / life[i];
            float fade = Math.min(1f, u * 6f) * (1f - u) * (1f - u);
            if (fade <= 0.01f) {
                continue;
            }
            path.reset();
            path.moveTo(x[i][0], y[i][0]);
            for (int k = 1; k < TRAIL; k++) {
                path.lineTo(x[i][k], y[i][k]);
            }
            int c = flash > 0.01f ? mix(0xFF2A3866, 0xFFD6D2FF, Math.min(1f, flash)) : 0xFF2A3866;
            paint.setColor(c);
            paint.setStrokeWidth(width[i] * (1.6f - u));
            paint.setAlpha(Math.max(0, Math.min(255, Math.round(alpha * fade * 0.55f * 255f))));
            canvas.drawPath(path, paint);
        }
    }

    private static int mix(int a, int b, float t) {
        int r = 0;
        for (int sh = 0; sh < 32; sh += 8) {
            int ca = (a >>> sh) & 255;
            int cb = (b >>> sh) & 255;
            r |= Math.round(ca + (cb - ca) * t) << sh;
        }
        return r;
    }
}
