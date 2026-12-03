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

    /**
     * Storm grade: the clip's brightness, with more contrast, mapped onto a deep
     * night navy. Dark cloud bases go almost black-blue, sunlit tops become a
     * cold steel blue, so the sky reads as a heavy storm rather than a tinted day.
     */
    private static float[] storm() {
        float c = 1.45f;
        float pivot = 70f;
        float[] k = {0.20f, 0.27f, 0.48f};
        float[] base = {3f, 8f, 30f};
        float[] m = new float[20];
        for (int row = 0; row < 3; row++) {
            float g = k[row] * c;
            m[row * 5] = g * 0.3f;
            m[row * 5 + 1] = g * 0.59f;
            m[row * 5 + 2] = g * 0.11f;
            m[row * 5 + 4] = base[row] - g * pivot + k[row] * pivot;
        }
        m[18] = 1f;
        return m;
    }

    /** Storm: the same sky clip, graded to a dark night navy; lightning is drawn on top. */
    private final ClipPlayer stormClip = new ClipPlayer("sky/%03d.webp", 144, 1, 8f, 0, 760, 839,
            (sheet, tile, out) -> out.set(0, 0, 760, 839));

    {
        stormClip.setGrade(storm());
    }

    /** Overcast: Pexels clip 31363708 (sky part only), 144 frames looping seamlessly, 4 per sheet. */
    private final ClipPlayer greyClip = new ClipPlayer("sky/%03d.webp", 144, 1, 8f, 0, 760, 839,
            (sheet, tile, out) -> out.set(0, 0, 760, 839));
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
            skyCrop(h);
            stormClip.draw(assets, canvas, t, dest, 0.35f, crop, f);
        } else {
            // Top 60% of the screen, fading into the photo over its lower half.
            float h = height * 0.6f;
            dest.set(0f, 0f, 400f, h);
            skyCrop(h);
            greyClip.draw(assets, canvas, t, dest, 0.3f, crop, f);
        }
    }

    /** Fills the width with the 760x839 frame, keeping its proportions (crops height or width). */
    private void skyCrop(float h) {
        int sw = 760;
        int sh = Math.round(760f * h / 400f);
        if (sh > 839) {
            sh = 839;
            sw = Math.round(839f * 400f / h);
        }
        crop.set((760 - sw) / 2, 0, (760 - sw) / 2 + sw, sh);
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
    private static final float SLOT = 2.3f;
    /** How long one strike lasts, flicker included. */
    private static final float LIFE = 1.1f;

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
            sky = Math.max(sky, b * (bolt.near ? 0.3f : bolt.hidden ? 0.2f : 0.09f));
            drawBolt(canvas, paint, bolt, b, Math.min(1f, age / 0.07f), height, t);
        }
        if (sky > 0.002f) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFAFC0FF);
            paint.setAlpha(clamp255(sky));
            canvas.drawRect(0f, 0f, 400f, height, paint);
        }
    }

    /** A quick rise, two or three return strokes, then a fade. */
    private static float envelope(float age, int id) {
        if (age < 0.05f) {
            return age / 0.05f;
        }
        float strokes = 2f + Math.round(hash(id, 42) * 2f);
        float decay = (float) Math.exp(-(age - 0.05f) * 3.2f);
        float flicker = 0.55f + 0.45f * (float) Math.abs(Math.cos((age - 0.05f) * Math.PI * strokes / LIFE));
        float tail = age > LIFE - 0.25f ? (LIFE - age) / 0.25f : 1f;
        return decay * flicker * tail;
    }

    private void drawBolt(Canvas canvas, Paint paint, Bolt bolt, float b, float grow, float height, float t) {
        // The cloud the bolt leaves from lights up from inside: a lavender glow
        // added onto the clouds keeps their texture visible through the light.
        float r = bolt.near ? 260f : bolt.hidden ? 200f : 130f;
        canvas.save();
        canvas.translate(bolt.topX, bolt.topY);
        canvas.scale(r, r * 0.6f);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(CLOUD_GLOW);
        paint.setColor(0xFFFFFFFF);
        paint.setXfermode(SCREEN);
        paint.setAlpha(clamp255(Math.min(1f, (bolt.near ? 1.0f : bolt.hidden ? 0.8f : 0.5f) * b)));
        canvas.drawCircle(0f, 0f, 1f, paint);
        paint.setXfermode(null);
        canvas.restore();
        // A sharp burst of light where the channel leaves the cloud.
        if (!bolt.hidden) {
            float core = bolt.near ? 70f : 30f;
            canvas.save();
            canvas.translate(bolt.topX, bolt.topY);
            canvas.scale(core, core);
            paint.setShader(BURST);
            paint.setAlpha(clamp255(Math.min(1f, 1.3f * b)));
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
            bolt.topX = 50f + 300f * r.nextFloat();
            bolt.topY = height * (0.2f + 0.12f * r.nextFloat());
            len = height * (0.3f + 0.25f * r.nextFloat());
        } else {
            bolt.topX = 30f + 340f * r.nextFloat();
            bolt.topY = height * (0.34f + 0.12f * r.nextFloat());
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
