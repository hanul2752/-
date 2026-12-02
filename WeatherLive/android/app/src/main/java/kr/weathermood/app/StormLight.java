package kr.weathermood.app;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import java.util.Random;

/**
 * Cloudy and stormy light over the user's photo. Instead of pasting a sky
 * video on top (which covered faces in portraits), the photo itself is
 * dimmed and cooled, soft cloud shadows drift across it, and lightning is
 * drawn as thin branching bolts with a flash that lights the whole screen.
 * Scene units: 400 wide, {@code height} tall.
 */
final class StormLight {
    /** Soft dark blob; drawn scaled as a drifting cloud shadow. */
    private static final Shader SHADOW = new RadialGradient(0f, 0f, 1f,
            new int[]{0xFF101826, 0xA0101826, 0x00101826}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
    private static final Shader FLASH_GLOW = new RadialGradient(0f, 0f, 1f,
            new int[]{0xFFEFF3FF, 0x80C9D6FF, 0x00C9D6FF}, new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP);

    private static Shader tint;
    private static float tintHeight = -1f;
    private static boolean tintStorm;

    private final Path bolt = new Path();
    private final Path branches = new Path();
    private int boltId = -1;
    private float boltHeight = -1f;
    private float topX;
    /** Main channel points, for drawing it growing from the top. */
    private final float[] px = new float[65];
    private final float[] py = new float[65];

    /** Dims and cools the photo; storms are darker at the top. Shadows drift slowly. */
    static void overcast(Canvas canvas, Paint paint, float height, float t, float f, boolean storm) {
        if (tint == null || tintHeight != height || tintStorm != storm) {
            tint = storm
                    ? new LinearGradient(0f, 0f, 0f, height, new int[]{0xC00B1322, 0x8A121B2A, 0x70161E2A}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP)
                    : new LinearGradient(0f, 0f, 0f, height, new int[]{0x5A2A3442, 0x3A303842, 0x2A30363E}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
            tintHeight = height;
            tintStorm = storm;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha(clamp255(f));
        paint.setShader(tint);
        canvas.drawRect(0f, 0f, 400f, height, paint);
        // Cloud shadows: a few very large soft patches crossing the screen.
        int n = 5;
        for (int i = 0; i < n; i++) {
            float r = 170f + 120f * hash(i, 1);
            float speed = (storm ? 9f : 5f) + 5f * hash(i, 2);
            float span = 400f + 2f * r;
            float x = wrap(hash(i, 3) * span + t * speed, span) - r;
            float y = height * (0.08f + 0.84f * hash(i, 4));
            float a = (storm ? 0.22f : 0.16f) * (0.6f + 0.4f * hash(i, 5));
            canvas.save();
            canvas.translate(x, y);
            canvas.scale(r, r * (0.45f + 0.2f * hash(i, 6)));
            paint.setShader(SHADOW);
            paint.setAlpha(clamp255(a * f));
            canvas.drawCircle(0f, 0f, 1f, paint);
            canvas.restore();
        }
        paint.setShader(null);
    }

    /** Flash and bolt for the current strike, if any. */
    void lightning(Canvas canvas, Paint paint, float height, LightningTiming.Sample s, float f) {
        if (s.strike < 0 || f <= 0.001f) {
            return;
        }
        int id = s.burst * 3 + s.strike;
        // Real return strokes flicker a few times.
        float flicker = 0.78f + 0.22f * (float) Math.cos(s.age * 47f);
        float b = Math.min(1f, s.brightness * flicker) * f;
        // Every third strike stays inside the clouds: only the sky lights up.
        boolean visible = Math.floorMod(id * 7 + 3, 3) != 0;
        if (id != boltId || height != boltHeight) {
            build(id, height);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(0xFFDDE6FF);
        paint.setAlpha(clamp255((visible ? 0.42f : 0.30f) * b + 0.3f * s.cloudLight * f));
        canvas.drawRect(0f, 0f, 400f, height, paint);
        canvas.save();
        canvas.translate(topX, height * 0.04f);
        canvas.scale(320f, 300f);
        paint.setShader(FLASH_GLOW);
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha(clamp255(0.75f * b));
        canvas.drawCircle(0f, 0f, 1f, paint);
        canvas.restore();
        paint.setShader(null);
        if (!visible) {
            return;
        }
        // The channel grows down quickly, then holds while it fades.
        int shown = Math.max(1, Math.round(Math.min(1f, s.growth * 2.2f) * (px.length - 1)));
        bolt.reset();
        bolt.moveTo(px[0], py[0]);
        for (int i = 1; i <= shown; i++) {
            bolt.lineTo(px[i], py[i]);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        stroke(canvas, paint, bolt, 0xFF9DB2FF, 16f, 0.12f * b);
        stroke(canvas, paint, bolt, 0xFFAFC2FF, 7f, 0.22f * b);
        stroke(canvas, paint, bolt, 0xFFD6E0FF, 3.4f, 0.55f * b);
        stroke(canvas, paint, bolt, 0xFFFFFFFF, 1.7f, Math.min(1f, 1.6f * b));
        if (shown == px.length - 1) {
            stroke(canvas, paint, branches, 0xFFC4D2FF, 2.2f, 0.22f * b);
            stroke(canvas, paint, branches, 0xFFF4F7FF, 0.8f, 0.75f * b);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private static void stroke(Canvas canvas, Paint paint, Path path, int color, float width, float alpha) {
        paint.setColor(color);
        paint.setAlpha(clamp255(alpha));
        paint.setStrokeWidth(width);
        canvas.drawPath(path, paint);
    }

    /** A jagged cloud-to-ground channel with a few forks (midpoint displacement). */
    private void build(int id, float height) {
        boltId = id;
        boltHeight = height;
        Random r = new Random(id * 92821L + 17L);
        int n = px.length - 1;
        topX = 60f + 280f * r.nextFloat();
        float endX = topX + (r.nextFloat() - 0.5f) * 140f;
        float endY = height * (0.42f + 0.4f * r.nextFloat());
        px[0] = topX;
        py[0] = -6f;
        px[n] = endX;
        py[n] = endY;
        displace(px, py, 0, n, endY * 0.16f, r);
        branches.reset();
        int forks = 2 + r.nextInt(4);
        float[] bx = new float[17];
        float[] by = new float[17];
        for (int k = 0; k < forks; k++) {
            int at = 8 + r.nextInt(n / 2);
            float side = r.nextBoolean() ? 1f : -1f;
            double ang = Math.toRadians(side * (22 + 38 * r.nextFloat()));
            float len = 30f + 90f * r.nextFloat();
            bx[0] = px[at];
            by[0] = py[at];
            bx[16] = bx[0] + (float) Math.sin(ang) * len;
            by[16] = by[0] + (float) Math.cos(ang) * len;
            displace(bx, by, 0, 16, len * 0.22f, r);
            branches.moveTo(bx[0], by[0]);
            for (int i = 1; i <= 16; i++) {
                branches.lineTo(bx[i], by[i]);
            }
        }
    }

    private static void displace(float[] x, float[] y, int a, int b, float amount, Random r) {
        if (b - a < 2) {
            return;
        }
        int m = (a + b) / 2;
        x[m] = (x[a] + x[b]) / 2f + (r.nextFloat() - 0.5f) * 2f * amount;
        y[m] = (y[a] + y[b]) / 2f + (r.nextFloat() - 0.5f) * amount * 0.35f;
        displace(x, y, a, m, amount * 0.55f, r);
        displace(x, y, m, b, amount * 0.55f, r);
    }

    private static int clamp255(float a) {
        return Math.max(0, Math.min(255, Math.round(a * 255f)));
    }

    private static float hash(int i, int k) {
        double v = Math.sin(i * 127.1 + k * 311.7) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    private static float wrap(float v, float m) {
        return ((v % m) + m) % m;
    }
}
