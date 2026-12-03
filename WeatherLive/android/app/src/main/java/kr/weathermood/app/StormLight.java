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

    private static Shader tint;
    private static float tintHeight = -1f;
    private static boolean tintStorm;

    /** Dims and cools the photo; storms are darker (deep navy) at the top. Shadows drift slowly. */
    void overcast(Canvas canvas, Paint paint, float height, float t, float f, boolean storm) {
        if (tint == null || tintHeight != height || tintStorm != storm) {
            tint = storm
                    ? new LinearGradient(0f, 0f, 0f, height, new int[]{0x7A041038, 0x5C081A44, 0x50081436}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP)
                    : new LinearGradient(0f, 0f, 0f, height, new int[]{0x302A3442, 0x20303842, 0x1830363E}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
            tintHeight = height;
            tintStorm = storm;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha(clamp255(f));
        paint.setShader(tint);
        canvas.drawRect(0f, 0f, 400f, height, paint);
        // Cloud shadows: a few very large soft patches crossing the screen.
        for (int i = 0; i < 5; i++) {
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

    /** Storm: Pexels clip 3671663 (from 6.4 s: dark masses with gaps of sky), graded ahead of time; lightning drawn on top. */
    private final ClipPlayer stormClip = new ClipPlayer("storm/%03d.webp", 93, 1, 10f, 0, 1080, 1515,
            (sheet, tile, out) -> out.set(0, 0, 1080, 1515));

    {
    }

    /** Overcast: Pexels clip 31363708 (sky part only), 144 frames looping seamlessly, 4 per sheet. */
    private final ClipPlayer greyClip = new ClipPlayer("sky/%03d.webp", 285, 1, 16f, 0, 1080, 1192,
            (sheet, tile, out) -> out.set(0, 0, 1080, 1192));
    private final android.graphics.Rect crop = new android.graphics.Rect();
    private final android.graphics.RectF dest = new android.graphics.RectF();

    /**
     * Clouds at the top of the screen: the storm clip (with its own lightning)
     * or the overcast clip, fading softly into the photo. During a strike in
     * the storm clip the whole screen flashes.
     */
    void clip(android.content.res.AssetManager assets, Canvas canvas, Paint paint, float height, float t, float f, boolean storm) {
        if (storm) {
            float h = height * 0.62f;
            dest.set(0f, 0f, 400f, h);
            skyCrop(h, 1080, 1515);
            stormClip.draw(assets, canvas, t, dest, 0.35f, crop, solid(f));
        } else {
            // Top 60% of the screen, fading into the photo over its lower half.
            float h = height * 0.6f;
            dest.set(0f, 0f, 400f, h);
            skyCrop(h, 1080, 1192);
            greyClip.draw(assets, canvas, t, dest, 0.3f, crop, solid(f));
        }
    }

    /** Clouds stay nearly solid at usual transparency settings (0.575 -> 0.92) yet still fade in and out smoothly. */
    private static float solid(float f) {
        float k = 1f - Math.max(0f, Math.min(1f, f));
        return 1f - k * k * k;
    }

    /** Fills the width with a {@code fw} x {@code fh} frame, keeping its proportions (crops height or width). */
    private void skyCrop(float h, int fw, int fh) {
        int sw = fw;
        int sh = Math.round(fw * h / 400f);
        if (sh > fh) {
            sh = fh;
            sw = Math.round(fh * 400f / h);
        }
        crop.set((fw - sw) / 2, 0, (fw - sw) / 2 + sw, sh);
    }

    /** One lightning event: a bolt (or a flash hidden in the clouds) that flickers and fades. */
    private static final class Bolt {
        final Path main = new Path();
        final Path forks = new Path();
        final float[] px = new float[65];
        final float[] py = new float[65];
        int id = Integer.MIN_VALUE;
        float height = -1f;
        float topX;
        float topY;
        boolean near;
        boolean hidden;
    }

    /** Seconds between possible strikes on each of the two independent channels. */
    private static final float SLOT = 3.4f;
    /** How long one strike lasts, flicker included. */
    private static final float LIFE = 2.4f;

    private final Bolt[] bolts = {new Bolt(), new Bolt()};

    /**
     * Stormy-night lightning: distant small bolts low in the sky, near large
     * bolts from the top that light up the cloud they come from, flashes inside
     * the clouds, and now and then a flash over the whole sky. Two channels
     * run out of step, so strikes sometimes overlap.
     */
    void lightning(Canvas canvas, Paint paint, float height, float t, float f) {
        if (f <= 0.001f) {
            return;
        }
        float sky = 0f;
        for (int ch = 0; ch < 2; ch++) {
            float local = t + ch * SLOT * 0.47f;
            int slot = (int) Math.floor(local / SLOT);
            float age = local - slot * SLOT - hash(slot, 40 + ch) * (SLOT - LIFE);
            int id = slot * 2 + ch;
            if (age < 0f || age > LIFE || hash(id, 41) < 0.3f) {
                continue;
            }
            float b = envelope(age, id) * f;
            if (b <= 0.002f) {
                continue;
            }
            Bolt bolt = bolts[ch];
            if (bolt.id != id || bolt.height != height) {
                build(bolt, id, height);
            }
            sky = Math.max(sky, b * (bolt.near ? 0.38f : bolt.hidden ? 0.24f : 0.1f));
            drawBolt(canvas, paint, bolt, b, Math.min(1f, age / 0.07f), height, t);
        }
        if (sky > 0.02f && dest.width() > 0f) {
            stormClip.drawLit(canvas, dest, crop, 200f, dest.height() * 0.35f, 420f, dest.height() * 0.7f, sky * 0.6f);
        }
        sky *= 0.25f;
        if (sky > 0.002f) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF4F6FE0);
            paint.setAlpha(clamp255(sky));
            canvas.drawRect(0f, 0f, 400f, height, paint);
        }
    }

    /** A quick rise, two or three return strokes, then a fade. */
    /**
     * Like the reference footage: the strike brightens over about half a second,
     * stays lit for a second or two while it shimmers (a few soft return strokes),
     * then fades out slowly.
     */
    private static float envelope(float age, int id) {
        float rise = 0.45f;
        if (age < rise) {
            float x = age / rise;
            return x * x * (3f - 2f * x);
        }
        float strokes = 2f + Math.round(hash(id, 42) * 2f);
        float u = (age - rise) / (LIFE - rise);
        float decay = 1f - u * u * (3f - 2f * u);
        float shimmer = 0.78f + 0.22f * (float) Math.cos(u * Math.PI * 2f * strokes);
        return decay * shimmer;
    }

    private void drawBolt(Canvas canvas, Paint paint, Bolt bolt, float b, float grow, float height, float t) {
        // The light takes a mushroom shape, as in the reference footage:
        // a wide, flat, bright band under the cloud base (its top hidden by the
        // cloud, so the underside stands out), and below it a narrower column of
        // light around the channel that fades toward the ground.
        float bandX = bolt.near ? 235f : bolt.hidden ? 190f : 95f;
        float bandY = bolt.near ? 72f : bolt.hidden ? 52f : 32f;
        stormClip.drawGlowBehind(canvas, dest, crop, 0.35f, bolt.topX, bolt.topY + bandY * 0.35f, bandX, bandY,
                Math.min(1f, (bolt.near ? 1.8f : bolt.hidden ? 1.2f : 0.9f) * b));
        stormClip.drawLit(canvas, dest, crop, bolt.topX, bolt.topY - 8f, bandX * 0.85f, bandY * 0.9f, 0.45f * b);
        if (!bolt.hidden) {
            // Column of light: a tall soft glow laid along the channel, brightest
            // near the cloud base, fading toward the ground.
            int n = bolt.px.length - 1;
            float ex = bolt.px[n] - bolt.topX;
            float ey = bolt.py[n] - bolt.topY;
            float len = (float) Math.hypot(ex, ey);
            float ang = (float) Math.toDegrees(Math.atan2(-ex, ey));
            float k = bolt.near ? 1f : 0.6f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFFFFF);
            paint.setXfermode(SCREEN);
            paint.setShader(COLUMN);
            float[] at = {0.22f, 0.45f};
            float[] wide = {95f, 55f};
            float[] tall = {0.42f, 0.62f};
            float[] alpha = {0.95f, 0.6f};
            for (int q = 0; q < 2; q++) {
                canvas.save();
                canvas.translate(bolt.topX, bolt.topY);
                canvas.rotate(ang);
                canvas.translate(0f, len * at[q]);
                canvas.scale(wide[q] * k, len * tall[q]);
                paint.setAlpha(clamp255(alpha[q] * b * (bolt.near ? 1f : 0.7f)));
                canvas.drawCircle(0f, 0f, 1f, paint);
                canvas.restore();
            }
            paint.setXfermode(null);
            paint.setShader(null);
            // Bright knot where the channel leaves the cloud base.
            float core = bolt.near ? 30f : 13f;
            canvas.save();
            canvas.translate(bolt.topX, bolt.topY);
            canvas.scale(core * 2.2f, core * 0.9f);
            paint.setShader(BURST);
            paint.setAlpha(clamp255(Math.min(1f, 1.4f * b)));
            canvas.drawCircle(0f, 0f, 1f, paint);
            canvas.restore();
        }
        paint.setShader(null);
        if (bolt.hidden) {
            return;
        }
        Path path = bolt.main;
        if (grow < 1f) {
            int shown = Math.max(1, Math.round(grow * (bolt.px.length - 1)));
            path = scratch;
            path.reset();
            path.moveTo(bolt.px[0], bolt.py[0]);
            for (int i = 1; i <= shown; i++) {
                path.lineTo(bolt.px[i], bolt.py[i]);
            }
        }
        float w = bolt.near ? 1f : 0.55f;
        float a = bolt.near ? 1f : 0.7f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        stroke(canvas, paint, path, 0xFF8C86FF, 26f * w, 0.10f * a * b);
        stroke(canvas, paint, path, 0xFFA39CFF, 12f * w, 0.18f * a * b);
        stroke(canvas, paint, path, 0xFFC9C4FF, 5.5f * w, 0.45f * a * b);
        stroke(canvas, paint, path, 0xFFEEF0FF, 3f * w, 0.85f * a * b);
        stroke(canvas, paint, path, 0xFFFFFFFF, 1.6f * w, Math.min(1f, 1.8f * a * b));
        if (grow >= 1f) {
            stroke(canvas, paint, bolt.forks, 0xFFB9B4FF, 4f * w, 0.2f * a * b);
            stroke(canvas, paint, bolt.forks, 0xFFF2F2FF, 0.75f * w, 0.8f * a * b);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private final Path scratch = new Path();
    private static final Shader COLUMN = new RadialGradient(0f, 0f, 1f,
            new int[]{0xD0E6E2FF, 0x80BEB6F6, 0x30948CE6, 0x00948CE6}, new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP);
    private static final android.graphics.Xfermode SCREEN = new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SCREEN);
    private static final Shader BURST = new RadialGradient(0f, 0f, 1f,
            new int[]{0xFFFFFFFF, 0xF0F4F2FF, 0x80D8CCFF, 0x00D8CCFF}, new float[]{0f, 0.18f, 0.45f, 1f}, Shader.TileMode.CLAMP);
    private static final Shader CLOUD_GLOW = new RadialGradient(0f, 0f, 1f,
            new int[]{0xFFF1E9FF, 0xB0C9B8F0, 0x40806FC0, 0x00806FC0}, new float[]{0f, 0.25f, 0.6f, 1f}, Shader.TileMode.CLAMP);

    private static void stroke(Canvas canvas, Paint paint, Path path, int color, float width, float alpha) {
        paint.setColor(color);
        paint.setAlpha(clamp255(alpha));
        paint.setStrokeWidth(width);
        canvas.drawPath(path, paint);
    }

    /** A jagged channel (midpoint displacement) with forks that fork again. */
    private static void build(Bolt bolt, int id, float height) {
        bolt.id = id;
        bolt.height = height;
        Random r = new Random(id * 92821L + 17L);
        float kind = r.nextFloat();
        bolt.near = kind < 0.4f;
        bolt.hidden = !bolt.near && kind > 0.8f;
        int n = bolt.px.length - 1;
        float len;
        if (bolt.near) {
            // Near bolts leave the cloud deck at its base (where the clip fades out).
            bolt.topX = 50f + 300f * r.nextFloat();
            bolt.topY = height * (0.4f + 0.08f * r.nextFloat());
            len = height * (0.28f + 0.2f * r.nextFloat());
        } else {
            bolt.topX = 30f + 340f * r.nextFloat();
            bolt.topY = height * (0.44f + 0.1f * r.nextFloat());
            len = height * (0.08f + 0.12f * r.nextFloat());
        }
        bolt.px[0] = bolt.topX;
        bolt.py[0] = bolt.topY;
        bolt.px[n] = bolt.topX + (r.nextFloat() - 0.5f) * len * 0.35f;
        bolt.py[n] = bolt.topY + len;
        displace(bolt.px, bolt.py, 0, n, len * 0.12f, r);
        bolt.main.reset();
        bolt.main.moveTo(bolt.px[0], bolt.py[0]);
        for (int i = 1; i <= n; i++) {
            bolt.main.lineTo(bolt.px[i], bolt.py[i]);
        }
        bolt.forks.reset();
        int forks = (bolt.near ? 5 : 2) + r.nextInt(bolt.near ? 5 : 2);
        for (int k = 0; k < forks; k++) {
            int at = 4 + r.nextInt(n * 3 / 4);
            fork(bolt.forks, bolt.px[at], bolt.py[at], len * (0.12f + 0.22f * r.nextFloat()), r, 1);
        }
    }

    private static void fork(Path out, float x0, float y0, float len, Random r, int level) {
        float[] x = new float[17];
        float[] y = new float[17];
        double ang = Math.toRadians((r.nextBoolean() ? 1 : -1) * (20 + 45 * r.nextFloat()));
        x[0] = x0;
        y[0] = y0;
        x[16] = x0 + (float) Math.sin(ang) * len;
        y[16] = y0 + (float) Math.cos(ang) * len;
        displace(x, y, 0, 16, len * 0.2f, r);
        out.moveTo(x[0], y[0]);
        for (int i = 1; i <= 16; i++) {
            out.lineTo(x[i], y[i]);
        }
        if (level > 0) {
            int subs = r.nextInt(3);
            for (int k = 0; k < subs; k++) {
                int at = 3 + r.nextInt(10);
                fork(out, x[at], y[at], len * (0.3f + 0.3f * r.nextFloat()), r, level - 1);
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
