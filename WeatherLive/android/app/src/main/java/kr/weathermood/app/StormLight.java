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
                    ? new LinearGradient(0f, 0f, 0f, height, new int[]{0xC40C1016, 0xAC10151C, 0x4410141A, 0x2410141A}, new float[]{0f, 0.4f, 0.55f, 1f}, Shader.TileMode.CLAMP)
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

    private final ClipPlayer greyClip = new ClipPlayer("sky/%03d.webp", 285, 1, 16f, 0, 1080, 1192,
            (sheet, tile, out) -> out.set(0, 0, 1080, 1192));
    /** The same overcast footage cut wide and sharper, for wide (unfolded) screens. */
    private final ClipPlayer greyWide = new ClipPlayer("skyw/%03d.webp", 144, 1, 8f, 0, 2560, 1360,
            (sheet, tile, out) -> out.set(0, 0, 2560, 1360));
    private final android.graphics.Rect crop = new android.graphics.Rect();
    private final android.graphics.RectF dest = new android.graphics.RectF();

    /**
     * Clouds at the top of the screen: the storm clip (with its own lightning)
     * or the overcast clip, fading softly into the photo. During a strike in
     * the storm clip the whole screen flashes.
     */
    void clip(android.content.res.AssetManager assets, Canvas canvas, Paint paint, float height, float t, float f, boolean storm) {
        this.assets = assets;
        if (storm) {
            // The storm deck ends near the middle of the screen; its base is where lightning leaves it.
            float h = height * 0.4f;
            dest.set(0f, 0f, 400f, h);
            skyCrop(h, 1540, 2160);
            // The cloud layers are drawn with the lightning (see lightning()).
        } else {
            // Top 60% of the screen, fading into the photo over its lower half.
            float h = height * 0.6f;
            dest.set(0f, 0f, 400f, h);
            if (h < 330f) {
                skyCrop(h, 2560, 1360);
                greyWide.draw(assets, canvas, t, dest, 0.3f, crop, solid(f));
            } else {
                skyCrop(h, 1080, 1192);
                greyClip.draw(assets, canvas, t, dest, 0.3f, crop, solid(f));
            }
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
        /** 0: behind every cloud layer ... LAYERS: in front of all of them. */
        int depth;
        /** Size by distance: far strikes are small. */
        float scale = 1f;
        float thick = 1f;
        float b;
        float grow;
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
        int active = 0;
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
            bolt.b = b;
            bolt.grow = Math.min(1f, age / 0.07f);
            act[active++] = bolt;
            sky = Math.max(sky, b * 0.3f * bolt.scale);
        }
        // Cloud layers from far to near. A strike sits between two of them: the
        // layers behind it catch its light from the front (they brighten and
        // show their texture); the layers in front hide it, so their lumpy
        // undersides stand out dark against the flash.
        for (int layer = 0; layer < LAYERS; layer++) {
            for (int k = 0; k < active; k++) {
                if (act[k].depth == layer) {
                    drawBolt(canvas, paint, act[k], act[k].b, act[k].grow, height, t);
                }
            }
            drawLayer(canvas, height, t, f, layer);
            for (int k = 0; k < active; k++) {
                Bolt bolt = act[k];
                float r = (bolt.hidden ? 200f : 230f) * bolt.scale * Math.min(1f, height / 800f);
                drawLayerLit(canvas, height, t, layer, bolt.topX, bolt.topY, r, bolt.b, bolt.depth > layer);
            }
        }
        for (int k = 0; k < active; k++) {
            Bolt bolt = act[k];
            if (bolt.depth == LAYERS) {
                drawBolt(canvas, paint, bolt, bolt.b, bolt.grow, height, t);
            }
        }
        flash = Math.min(1f, sky * 2.2f);
        sky *= 0.12f;
        if (sky > 0.002f) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF4F6FE0);
            paint.setAlpha(clamp255(sky));
            canvas.drawRect(0f, 0f, 400f, height, paint);
        }
    }

    private final Bolt[] act = new Bolt[2];
    private float flash;

    /** 0..1: how bright the lightning is right now (lights the rain). */
    float flash() {
        return flash;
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

    /**
     * One strike, as in the reference footage: the flash bursts round behind the
     * clouds, together with the channel and a column of light under it; then the
     * clouds of the current frame are laid in front, hiding that light where they
     * are thick. Their outline stands out sharp and dark against the flash, and
     * thin edges glow where light gets through. Finally the light falls softly
     * on the surrounding clouds so their shapes show.
     */
    private void drawBolt(Canvas canvas, Paint paint, Bolt bolt, float b, float grow, float height, float t) {
        // Sized to the screen: on a short (unfolded, near-square) screen the flash stays smaller.
        float burst = (bolt.hidden ? 145f : 150f) * bolt.scale * Math.min(1f, height / 800f);
        // The layer must hold the whole channel, slanting ones and their forks included.
        float l = bolt.topX - burst * 1.3f;
        float top = bolt.topY - burst;
        float r = bolt.topX + burst * 1.3f;
        float bottom = bolt.topY + burst;
        for (int i = 0; i < bolt.px.length; i++) {
            l = Math.min(l, bolt.px[i] - 140f);
            r = Math.max(r, bolt.px[i] + 140f);
            bottom = Math.max(bottom, bolt.py[i] + 140f);
        }
        l = Math.max(-20f, l);
        r = Math.min(420f, r);
        bottom = Math.min(height + 20f, bottom);
        int save = canvas.saveLayer(l, top, r, bottom, screenPaint);
        // 1. The flash behind the clouds: round, white at the centre.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setShader(FLASH);
        float fa = Math.min(1f, (bolt.near ? 1.9f : bolt.hidden ? 1.3f : 1.0f) * b);
        canvas.save();
        canvas.translate(bolt.topX, bolt.topY - burst * 0.1f);
        canvas.scale(burst * 1.3f, burst);
        paint.setAlpha(clamp255(fa));
        canvas.drawCircle(0f, 0f, 1f, paint);
        canvas.restore();
        // The air and rain right under the cloud base light up wide and white.
        canvas.save();
        canvas.translate(bolt.topX, bolt.topY + burst * 0.28f);
        canvas.scale(burst * 1.05f, burst * 0.38f);
        paint.setAlpha(clamp255(0.6f * fa));
        canvas.drawCircle(0f, 0f, 1f, paint);
        canvas.restore();
        // A smaller, white-hot core so the centre burns out like the footage.
        canvas.save();
        canvas.translate(bolt.topX, bolt.topY);
        canvas.scale(burst * 0.55f, burst * 0.42f);
        paint.setAlpha(clamp255(fa));
        canvas.drawCircle(0f, 0f, 1f, paint);
        canvas.restore();
        paint.setShader(null);
        cutFlash(canvas, bolt.depth, height, t);
        if (!bolt.hidden) {
            // 2. A soft column of light along the channel.
            int n = bolt.px.length - 1;
            float ex = bolt.px[n] - bolt.topX;
            float ey = bolt.py[n] - bolt.topY;
            float len = (float) Math.hypot(ex, ey);
            float ang = (float) Math.toDegrees(Math.atan2(-ex, ey));
            float k = bolt.near ? 1f : 0.6f;
            paint.setShader(COLUMN);
            float[] at = {0.22f, 0.45f};
            float[] wide = {95f, 55f};
            float[] tall = {0.42f, 0.62f};
            float[] alpha = {0.85f, 0.55f};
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
            paint.setShader(null);
            // 3. The channel itself.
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
            float w = bolt.scale * bolt.thick;
            float a = 0.6f + 0.4f * Math.min(1f, bolt.scale);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeCap(Paint.Cap.ROUND);
            int shownPts = grow < 1f ? Math.max(1, Math.round(grow * (bolt.px.length - 1))) : bolt.px.length - 1;
            paint.setStyle(Paint.Style.FILL);
            ribbon(canvas, paint, bolt, shownPts, 0xFF8C86FF, 26f * w, 0.10f * a * b);
            ribbon(canvas, paint, bolt, shownPts, 0xFFA39CFF, 12f * w, 0.18f * a * b);
            ribbon(canvas, paint, bolt, shownPts, 0xFFC9C4FF, 5.5f * w, 0.45f * a * b);
            ribbon(canvas, paint, bolt, shownPts, 0xFFEEF0FF, 3f * w, 0.85f * a * b);
            ribbon(canvas, paint, bolt, shownPts, 0xFFFFFFFF, 1.8f * w, Math.min(1f, 1.8f * a * b));
            paint.setStyle(Paint.Style.STROKE);
            if (grow >= 1f) {
                stroke(canvas, paint, bolt.forks, 0xFFB9B4FF, 4f * w, 0.2f * a * b);
                stroke(canvas, paint, bolt.forks, 0xFFF2F2FF, 0.75f * w, 0.8f * a * b);
            }
            paint.setStyle(Paint.Style.FILL);
        }
        canvas.restoreToCount(save);
    }

    private final Paint screenPaint = new Paint();
    private final float[] litX = new float[2];
    private final float[] litY = new float[2];
    private final float[] litR = new float[2];
    private final float[] litB = new float[2];
    private int lit;

    /** Width in scene units of one copy of the cloud-base picture (1600 x 950, mirrored so it tiles). */
    private static final float BASE_W = 720f;
    private static final float BASE_H = BASE_W * 950f / 1600f;
    /** Where the underside sits, as a fraction of the screen height. */
    private static final float BASE_EDGE = 0.45f;
    private android.content.res.AssetManager assets;
    private android.graphics.Bitmap base;
    private boolean baseTried;
    private final Paint basePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint baseLitPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint baseMask = new Paint();
    private final android.graphics.Matrix baseMatrix = new android.graphics.Matrix();
    private final android.graphics.RectF baseDst = new android.graphics.RectF();
    private static final Shader BASE_LIT_MASK = new RadialGradient(0f, 0f, 1f,
            new int[]{0xFFFFFFFF, 0xB0FFFFFF, 0x40FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP);

    {
        // Lit from behind: the cloud's own light and dark, turned into lavender-white light.
        float[] m = new float[20];
        float[] gain = {4.2f, 3.9f, 3.8f};
        float[] lift = {30f, 26f, 48f};
        for (int row = 0; row < 3; row++) {
            m[row * 5] = 0.3f * gain[row];
            m[row * 5 + 1] = 0.59f * gain[row];
            m[row * 5 + 2] = 0.11f * gain[row];
            m[row * 5 + 4] = lift[row];
        }
        m[18] = 1f;
        baseLitPaint.setColorFilter(new android.graphics.ColorMatrixColorFilter(m));
        baseMask.setShader(BASE_LIT_MASK);
        baseMask.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN));
    }

    private android.graphics.Bitmap clump;
    private boolean clumpTried;

    /** The same cloud with soft left and right ends, for layers drawn as separate clumps. */
    private android.graphics.Bitmap clump() {
        if (clump == null && !clumpTried && assets != null) {
            clumpTried = true;
            try (java.io.InputStream in = assets.open("storm-clump.webp")) {
                clump = android.graphics.BitmapFactory.decodeStream(in);
            } catch (java.io.IOException e) {
                clump = null;
            }
        }
        return clump != null ? clump : base();
    }

    private android.graphics.Bitmap layerBitmap(int layer) {
        return L_GAP[layer] > 0f ? clump() : base();
    }

    private android.graphics.Bitmap base() {
        if (base == null && !baseTried && assets != null) {
            baseTried = true;
            try (java.io.InputStream in = assets.open("storm-base.webp")) {
                base = android.graphics.BitmapFactory.decodeStream(in);
            } catch (java.io.IOException e) {
                base = null;
            }
        }
        return base;
    }

    static final int LAYERS = 3;
    /** Underside height (fraction of screen), size, drift speed, gap between copies, x shift, mirrored. */
    // Undersides stay in the top 40% of the screen (back, middle, front layer).
    private static final float[] L_EDGE = {0.27f, 0.34f, 0.4f, 0.4f, 0.4f};
    private static final float[] L_SCALE = {0.42f, 0.5f, 0.58f, 0.68f, 0.78f};
    private static final float[] L_SPEED = {0.9f, 1.4f, 2.0f, 2.8f, 3.6f};
    private static final float[] L_GAP = {90f, 140f, 120f, 210f, 280f};
    private static final float[] L_SHIFT = {170f, 40f, 300f, 120f, 230f};
    private static final float[] L_ALPHA = {0.82f, 0.88f, 0.93f, 0.97f, 1f};
    private static final boolean[] L_FLIP = {true, false, true, false, true};
    private final Paint farPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint frontLitPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

    {
        // Far clouds: a little lighter and bluer (more air in between).
        // Stronger contrast (dark parts darker, lit parts brighter) and a sharper
        // edge: alpha' = 1.5a - 0.2 narrows the soft rim of each cloud.
        float c = 1.7f;
        float pivot = 60f;
        basePaint.setColorFilter(new android.graphics.ColorMatrixColorFilter(new float[]{
                c, 0f, 0f, 0f, pivot * (1f - c),
                0f, c, 0f, 0f, pivot * (1f - c),
                0f, 0f, c, 0f, pivot * (1f - c) + 6f,
                0f, 0f, 0f, 1.5f, -51f}));
        // Far clouds: a little lighter and bluer (more air in between), same contrast.
        farPaint.setColorFilter(new android.graphics.ColorMatrixColorFilter(new float[]{
                c * 0.9f, 0f, 0f, 0f, pivot * (1f - c) + 18f,
                0f, c * 0.9f, 0f, 0f, pivot * (1f - c) + 24f,
                0f, 0f, c * 0.95f, 0f, pivot * (1f - c) + 40f,
                0f, 0f, 0f, 1.5f, -51f}));
        // Lit from the front: the cloud's texture turns bright and silvery.
        float[] m = new float[20];
        float[] gain = {5.2f, 5f, 4.6f};
        float[] lift = {44f, 42f, 66f};
        for (int row = 0; row < 3; row++) {
            m[row * 5] = 0.3f * gain[row];
            m[row * 5 + 1] = 0.59f * gain[row];
            m[row * 5 + 2] = 0.11f * gain[row];
            m[row * 5 + 4] = lift[row];
        }
        m[18] = 1f;
        frontLitPaint.setColorFilter(new android.graphics.ColorMatrixColorFilter(m));
    }

    static float layerEdge(int layer, float height) {
        return height * L_EDGE[Math.max(0, Math.min(LAYERS - 1, layer))];
    }

    private void tileLayer(Canvas canvas, android.graphics.Bitmap b, Paint p, float height, float t, int layer) {
        float w = BASE_W * L_SCALE[layer];
        float h = BASE_H * L_SCALE[layer];
        float top = height * L_EDGE[layer] - h * 0.72f;
        float step = w + L_GAP[layer];
        float x0 = -(((t * L_SPEED[layer] + L_SHIFT[layer]) % step) + step) % step;
        for (float x = x0; x < 400f; x += step) {
            if (L_FLIP[layer]) {
                canvas.save();
                canvas.translate(x + w, top);
                canvas.scale(-1f, 1f);
                baseDst.set(0f, 0f, w, h);
                canvas.drawBitmap(b, null, baseDst, p);
                canvas.restore();
            } else {
                baseDst.set(x, top, x + w, top + h);
                canvas.drawBitmap(b, null, baseDst, p);
            }
        }
    }

    /**
     * The storm cloud layers: three free cloud videos (Pexels 35602534, 36306743,
     * 5535208) with the sky keyed out and graded to a stormy night. Back layer
     * small and high, front layer large and dark; the clouds move by themselves.
     */
    private final ClipPlayer[] layerClips = {
            new ClipPlayer("sc7/%03d.webp", 70, 1, 4f, 0, 1920, 1080, (sh, tile, out) -> out.set(0, 0, 1920, 1080)),
            new ClipPlayer("sc8/%03d.webp", 64, 1, 4f, 0, 1920, 1080, (sh, tile, out) -> out.set(0, 0, 1920, 1080)),
            new ClipPlayer("sc10/%03d.webp", 104, 1, 3f, 0, 2560, 1440, (sh, tile, out) -> out.set(0, 0, 2560, 1440))};
    {
        for (ClipPlayer c : layerClips) {
            c.keepSoftEdges();
        }
    }

    private static final float[] SC_W = {1.0f, 1.12f, 1.3f};
    private static final float[] SC_A = {0.72f, 0.88f, 1f};
    private static final float[] SC_X = {-30f, 40f, 0f};
    private final android.graphics.RectF layerRect = new android.graphics.RectF();

    private void layerRect(int layer, float height) {
        float w = 400f * SC_W[layer];
        float h = w * 1080f / 1920f;
        // On a tall (folded) screen the deck must reach the very top: grow the
        // clip with the layer's depth on the screen, keeping its shape.
        float need = layerEdge(layer, height) * 1.45f;
        if (h < need) {
            h = need;
            w = h * 1920f / 1080f;
        }
        float bottom = layerEdge(layer, height) + h * 0.08f;
        float cx = 200f + SC_X[layer];
        layerRect.set(cx - w / 2f, bottom - h, cx + w / 2f, bottom);
    }

    /** Seconds one cloud mass takes to swirl in from the edge and recede. */
    private static final float[] SC_PERIOD = {70f, 55f, 44f};
    /** Which side each layer comes in from: -1 left, 1 right. */
    private static final float[] SC_SIDE = {1f, -1f, -1f};

    /**
     * Moves the canvas for copy {@code copy} of {@code layer} at time t: the mass
     * comes in on a slant from a lower outer corner, turning as it goes, and
     * recedes (smaller) toward the middle top. Returns how visible it is.
     */
    private final android.graphics.Matrix swirlM = new android.graphics.Matrix();

    private float swirl(Canvas canvas, int layer, int copy, float height, float t) {
        float a = swirlMatrix(layer, copy, height, t);
        canvas.concat(swirlM);
        return a;
    }

    /** Fills {@link #swirlM} for this copy and returns how visible it is. */
    private float swirlMatrix(int layer, int copy, float height, float t) {
        float u = t / SC_PERIOD[layer] + copy / (float) COPIES + layer * 0.21f;
        u -= (float) Math.floor(u);
        float side = SC_SIDE[layer] * (copy % 2 == 0 ? 1f : -1f);
        float k = 1f - (1f - u) * (1f - u);                // quick at first, easing
        // Recedes (smaller) while it gathers and swells now and then.
        float swell = 1f + 0.14f * (float) Math.sin(t * 0.21f + layer * 1.9f + copy * 3.1f);
        float scale = (1.12f - 0.36f * k) * swell;
        // Near the end it loosens and spreads sideways as it thins out.
        float spread = 1f + 0.4f * Math.max(0f, (u - 0.6f) / 0.4f);
        float sy = scale * (1f + (spread - 1f) * 0.3f);
        // Comes in from its own side and drifts on past the middle, so the masses
        // of one layer never all end up together in the centre.
        float cx = 200f + side * (230f - 290f * k);
        // Keep the mass in the top part of the screen: its soft lower edge sits
        // near the layer edge, and it climbs a little as it recedes.
        float cy = layerEdge(layer, height) - layerRect.height() * sy * 0.36f + height * 0.05f * (1f - k);
        float angle = -side * 14f * k;
        float rcx = layerRect.centerX();
        float rcy = layerRect.centerY();
        swirlM.setTranslate(cx - rcx, cy - rcy);
        swirlM.preRotate(angle, rcx, rcy);
        swirlM.preScale(scale * spread, sy, rcx, rcy);
        float in = Math.min(1f, u / 0.12f);
        float out = Math.min(1f, (1f - u) / 0.3f);
        // Denser while swollen, thinner while it shrinks or spreads.
        float dense = 0.84f + 0.16f * (swell - 0.86f) / 0.28f;
        return 0.85f * in * in * (3f - 2f * in) * out * out * (3f - 2f * out) * dense / spread;
    }

    /** Cloud masses per layer; staggered in time so one is always well in view. */
    private static final int COPIES = 3;

    /**
     * Hides the flash behind the clouds of the layers in front of the strike, so
     * it shows only through their gaps and under their base, shaped by them.
     */
    private void cutFlash(Canvas canvas, int front, float height, float t) {
        for (int layer = front; layer < LAYERS; layer++) {
            for (int copy = 0; copy < COPIES; copy++) {
                layerRect(layer, height);
                canvas.save();
                float a = swirl(canvas, layer, copy, height, t);
                if (a > 0.003f) {
                    layerClips[layer].cutOut(canvas, layerRect, Math.min(1f, 1.15f * a * SC_A[layer]));
                }
                canvas.restore();
            }
        }
    }

    private void drawLayer(Canvas canvas, float height, float t, float f, int layer) {
        for (int copy = 0; copy < COPIES; copy++) {
            layerRect(layer, height);
            canvas.save();
            float a = swirl(canvas, layer, copy, height, t);
            if (a > 0.003f) {
                layerClips[layer].draw(assets, canvas, t + copy * 7.3f, layerRect, 0.2f, null, solid(f) * SC_A[layer] * a);
            }
            canvas.restore();
        }
    }

    /**
     * Light on one cloud layer from a strike. {@code front}: the layer is behind
     * the strike and lit from the front (bright, wide). Otherwise it is in front
     * of the strike and only its thin edges catch the light from behind.
     */
    private void drawLayerLit(Canvas canvas, float height, float t, int layer, float x, float y, float r, float alpha, boolean front) {
        if (alpha <= 0.003f) {
            return;
        }
        for (int copy = 0; copy < COPIES; copy++) {
            layerRect(layer, height);
            float[] local = mapToLayer(layer, copy, height, t, x, y);
            canvas.save();
            float a = swirl(canvas, layer, copy, height, t);
            if (a > 0.003f) {
                float rx = r * (front ? 1.5f : 1.2f);
                float ry = r * (front ? 0.9f : 0.6f);
                float cy = front ? local[1] : local[1] - ry * 0.3f;
                layerClips[layer].drawLit(canvas, layerRect, null, local[0], cy, rx, ry, Math.min(1f, (front ? 1.1f : 0.6f) * alpha * a));
            }
            canvas.restore();
        }
    }

    /** A screen point in the coordinates of a moved layer copy. */
    private float[] mapToLayer(int layer, int copy, float height, float t, float x, float y) {
        swirlMatrix(layer, copy, height, t);
        android.graphics.Matrix inv = new android.graphics.Matrix();
        swirlM.invert(inv);
        float[] pt = {x, y};
        inv.mapPoints(pt);
        return pt;
    }

    private static final Shader FLASH = new RadialGradient(0f, 0f, 1f,
            new int[]{0xFFFFFFFF, 0xFFF4F1FF, 0xD0D8D0FF, 0x70A89EF0, 0x20807AD8, 0x00807AD8},
            new float[]{0f, 0.12f, 0.3f, 0.55f, 0.8f, 1f}, Shader.TileMode.CLAMP);

    private final Path scratch = new Path();
    private static final Shader COLUMN = new RadialGradient(0f, 0f, 1f,
            new int[]{0xD0E6E2FF, 0x80BEB6F6, 0x30948CE6, 0x00948CE6}, new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP);
    private static final android.graphics.Xfermode SCREEN = new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SCREEN);
    private static final Shader BURST = new RadialGradient(0f, 0f, 1f,
            new int[]{0xFFFFFFFF, 0xF0F4F2FF, 0x80D8CCFF, 0x00D8CCFF}, new float[]{0f, 0.18f, 0.45f, 1f}, Shader.TileMode.CLAMP);
    private static final Shader CLOUD_GLOW = new RadialGradient(0f, 0f, 1f,
            new int[]{0xFFF1E9FF, 0xB0C9B8F0, 0x40806FC0, 0x00806FC0}, new float[]{0f, 0.25f, 0.6f, 1f}, Shader.TileMode.CLAMP);

    private final Path ribbonPath = new Path();

    /** Width along the channel: even almost all the way, thinner over the last stretch. */
    private static float taper(float u) {
        return u < 0.8f ? 1f : 1f - 0.72f * (u - 0.8f) / 0.2f;
    }

    /** The channel as a filled band whose width follows {@link #taper}. */
    private void ribbon(Canvas canvas, Paint paint, Bolt bolt, int shown, int color, float width, float alpha) {
        int n = bolt.px.length - 1;
        ribbonPath.reset();
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k <= shown; k++) {
                int i = pass == 0 ? k : shown - k;
                int a = Math.max(0, i - 1);
                int c = Math.min(shown, i + 1);
                float dx = bolt.px[c] - bolt.px[a];
                float dy = bolt.py[c] - bolt.py[a];
                float d = (float) Math.hypot(dx, dy);
                if (d < 1e-3f) {
                    dx = 0f;
                    dy = 1f;
                    d = 1f;
                }
                float hw = width * 0.5f * taper(i / (float) n) * (pass == 0 ? 1f : -1f);
                float x = bolt.px[i] - dy / d * hw;
                float y = bolt.py[i] + dx / d * hw;
                if (k == 0 && pass == 0) {
                    ribbonPath.moveTo(x, y);
                } else {
                    ribbonPath.lineTo(x, y);
                }
            }
        }
        ribbonPath.close();
        paint.setColor(color);
        paint.setAlpha(clamp255(alpha));
        canvas.drawPath(ribbonPath, paint);
    }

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
        // How deep among the cloud layers this strike is.
        float d = r.nextFloat();
        bolt.depth = d < 0.1f ? 0 : 1 + Math.min(LAYERS - 1, (int) ((d - 0.1f) / 0.9f * LAYERS));
        bolt.scale = 0.62f + 0.48f * bolt.depth / LAYERS;
        bolt.near = bolt.depth >= LAYERS / 2;
        // Some bolts are thicker than others.
        bolt.thick = 0.75f + 0.85f * r.nextFloat() * r.nextFloat();
        // Behind every layer only the glow in the clouds shows; otherwise the bolt is seen.
        bolt.hidden = bolt.depth == 0;
        int n = bolt.px.length - 1;
        bolt.topX = 40f + 320f * r.nextFloat();
        // Just above the underside of the nearest layer in front, so that
        // layer hides the upper part of the flash.
        float edge = bolt.depth < LAYERS ? layerEdge(bolt.depth, height) : layerEdge(LAYERS - 1, height) + height * 0.02f;
        bolt.topY = edge - height * (0.035f - 0.03f * r.nextFloat());
        // Long strokes that run down a good part of the screen.
        float len = height * (0.34f + 0.24f * r.nextFloat()) * (0.8f + 0.2f * bolt.scale);
        len = Math.min(len, height * 0.97f - bolt.topY);
        bolt.px[0] = bolt.topX;
        bolt.py[0] = bolt.topY;
        float lean = (r.nextFloat() - 0.5f) * 0.4f;
        if (r.nextFloat() < 0.4f) {
            // A slanting bolt (30-50 degrees), leaning toward the middle so it stays on screen.
            float side = bolt.topX < 200f ? 1f : -1f;
            lean = side * (0.52f + 0.35f * r.nextFloat());
            len *= 0.85f;
        }
        walk(bolt.px, bolt.py, 0, n, lean, len, r);
        bolt.main.reset();
        bolt.main.moveTo(bolt.px[0], bolt.py[0]);
        for (int i = 1; i <= n; i++) {
            bolt.main.lineTo(bolt.px[i], bolt.py[i]);
        }
        bolt.forks.reset();
        int forks = (bolt.near ? 4 : 2) + r.nextInt(bolt.near ? 6 : 2);
        for (int k = 0; k < forks; k++) {
            int at = 4 + r.nextInt(n * 3 / 4);
            fork(bolt.forks, bolt.px[at], bolt.py[at], len * (0.1f + 0.25f * r.nextFloat()), r, 1);
        }
    }

    /**
     * A lightning channel as a random walk: short steps of uneven length, each
     * turning a little at random, now and then a sharp kink, always heading
     * roughly downward (around {@code lean} radians from straight down).
     */
    private static void walk(float[] x, float[] y, int from, int to, float lean, float len, Random r) {
        int steps = to - from;
        float[] seg = new float[steps];
        float sum = 0f;
        for (int i = 0; i < steps; i++) {
            seg[i] = 0.4f + r.nextFloat() * 1.2f;
            sum += seg[i];
        }
        float dir = lean;
        for (int i = 0; i < steps; i++) {
            float turn = (r.nextFloat() - 0.5f) * 0.9f;
            if (r.nextFloat() < 0.12f) {
                turn += (r.nextBoolean() ? 1f : -1f) * (0.6f + 0.5f * r.nextFloat());
            }
            // Pull back toward the overall heading so the channel keeps going down.
            dir += turn - (dir - lean) * 0.35f;
            float d = seg[i] / sum * len * 1.15f;
            x[from + i + 1] = x[from + i] + (float) Math.sin(dir) * d;
            y[from + i + 1] = y[from + i] + Math.abs((float) Math.cos(dir)) * d;
        }
    }

    private static void fork(Path out, float x0, float y0, float len, Random r, int level) {
        float[] x = new float[17];
        float[] y = new float[17];
        x[0] = x0;
        y[0] = y0;
        float lean = (r.nextBoolean() ? 1f : -1f) * (0.4f + 0.7f * r.nextFloat());
        walk(x, y, 0, 16, lean, len, r);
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
