package kr.weathermood.app;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import java.io.InputStream;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Plays a cloud clip stored as numbered frame sheets in the assets, drawn at
 * the top of the screen. Compared with the first players:
 * <ul>
 * <li>never skips: if the next sheet is not decoded yet, the current frame is
 * held a moment instead of freezing and then jumping ahead;</li>
 * <li>the loop point cross-fades (the last sheet blends into the sheet the
 * loop returns to), so there is no cut every lap;</li>
 * <li>the bottom of the clip fades softly into the photo instead of ending in
 * a straight line, and the light fringe around cut-out clouds is trimmed;</li>
 * <li>it reports how bright the current frame is, so the whole screen can
 * flash with the lightning in the clip.</li>
 * </ul>
 */
final class ClipPlayer {
    /** Where one frame sits in a sheet. */
    interface Layout {
        void source(Bitmap sheet, int tile, Rect out);
    }

    private static final ExecutorService LOADER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "WeatherLive clip");
        t.setDaemon(true);
        return t;
    });

    private final String pattern;
    private final int sheets;
    private final int tiles;
    private final float fps;
    /** Sheet the loop returns to; the sheet before it is the blend partner of the last sheet. */
    private final int loopSheet;
    private final Layout layout;
    private final int width;
    private final int height;

    private Sheet current;
    private int shownTile;
    private final Paint litPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint litMask = new Paint();
    private final Paint screen = new Paint();
    private final android.graphics.Matrix litMatrix = new android.graphics.Matrix();
    private static final Shader LIT_MASK = new android.graphics.RadialGradient(0f, 0f, 1f,
            new int[]{0xFFFFFFFF, 0xC0FFFFFF, 0x50FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.3f, 0.65f, 1f}, Shader.TileMode.CLAMP);
    private Sheet partner;
    private volatile Sheet ready;
    private volatile boolean loading;
    private volatile boolean unavailable;
    private float position;
    private float lastT = Float.NaN;
    private float baseline = -1f;
    private float flash;

    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint fade = new Paint();
    private final Rect src = new Rect();
    private final RectF dst = new RectF();
    private Shader fadeShader;
    private float fadeTop = -1f;
    private float fadeBottom = -1f;

    private static final class Sheet {
        final int index;
        final Bitmap bitmap;
        final float[] light;

        Sheet(int index, Bitmap bitmap, float[] light) {
            this.index = index;
            this.bitmap = bitmap;
            this.light = light;
        }
    }

    ClipPlayer(String pattern, int sheets, int tiles, float fps, int loopSheet, int width, int height, Layout layout) {
        this.pattern = pattern;
        this.sheets = sheets;
        this.tiles = tiles;
        this.fps = fps;
        this.loopSheet = loopSheet;
        this.width = width;
        this.height = height;
        this.layout = layout;
        // Trim the light fringe left around cut-out clouds: alpha' = 1.3 a - 0.3.
        paint.setColorFilter(new ColorMatrixColorFilter(new float[]{
                1f, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f,
                0f, 0f, 0f, 1.3f, -76f}));
        fade.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        // Light from inside: brightness of the cloud -> lavender-white light, strong contrast.
        float[] lm = new float[20];
        // Warm white at the brightest (the reference cloud base goes almost pure white).
        float[] gain = {2.9f, 2.6f, 2.6f};
        float[] lift = {48f, 40f, 66f};
        for (int row = 0; row < 3; row++) {
            lm[row * 5] = 0.3f * gain[row];
            lm[row * 5 + 1] = 0.59f * gain[row];
            lm[row * 5 + 2] = 0.11f * gain[row];
            lm[row * 5 + 4] = lift[row];
        }
        lm[18] = 1f;
        litPaint.setColorFilter(new ColorMatrixColorFilter(lm));
        litMask.setShader(LIT_MASK);
        litPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
        litMask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        screen.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
        // Occluder: alpha from darkness (dark cloud -> opaque, sky gaps -> clear).
        occluder.setColorFilter(new ColorMatrixColorFilter(new float[]{
                0f, 0f, 0f, 0f, 0f,
                0f, 0f, 0f, 0f, 0f,
                0f, 0f, 0f, 0f, 0f,
                -1.09f, -2.15f, -0.4f, 0f, 408f}));
        cutOut.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        // Front cloud: brightness 40 or less -> fully solid, 90 or more -> clear.
        frontCloud.setColorFilter(new ColorMatrixColorFilter(new float[]{
                0f, 0f, 0f, 0f, 0f,
                0f, 0f, 0f, 0f, 0f,
                0f, 0f, 0f, 0f, 0f,
                -1.53f, -3.01f, -0.56f, 0f, 459f}));
        frontCut.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        cutOut.setAlpha(205); // a little light still comes through thick cloud
    }

    private float tone = 1f;
    private boolean raggedBase;
    private final Paint keepDark = new Paint(Paint.FILTER_BITMAP_FLAG);

    /** Near the bottom of the clip keep only thick (dark) cloud, so its base is uneven like a real cloud deck. */
    void setRaggedBase(boolean on) {
        raggedBase = on;
        if (on && keepDark.getColorFilter() == null) {
            // brightness 70 or less kept, 130 or more removed.
            keepDark.setColorFilter(new ColorMatrixColorFilter(new float[]{
                    0f, 0f, 0f, 0f, 0f,
                    0f, 0f, 0f, 0f, 0f,
                    0f, 0f, 0f, 0f, 0f,
                    -1.275f, -2.51f, -0.47f, 0f, 552f}));
            keepDark.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        }
    }

    /** Darkens (below 1) the clip's colours; the fringe trim stays. */
    void setTone(float k) {
        if (k == tone) {
            return;
        }
        tone = k;
        paint.setColorFilter(new ColorMatrixColorFilter(new float[]{
                k, 0f, 0f, 0f, 0f,
                0f, k, 0f, 0f, 0f,
                0f, 0f, k * 1.02f, 0f, 0f,
                0f, 0f, 0f, 1.3f, -76f}));
    }

    /**
     * Lights the clouds of the frame now shown from inside, around (x, y): the
     * frame itself is redrawn as lavender-white light (brighter where the cloud
     * is brighter, so its shape shows) and added onto the scene, fading out
     * over an irregular ellipse of radii rx, ry.
     */
    void drawLit(Canvas canvas, RectF dest, Rect crop, float x, float y, float rx, float ry, float alpha) {
        Sheet s = current;
        if (s == null || alpha <= 0.003f) {
            return;
        }
        float l = Math.max(dest.left, x - rx);
        float t = Math.max(dest.top, y - ry);
        float r = Math.min(dest.right, x + rx);
        float b = Math.min(dest.bottom + ry * 0.4f, y + ry);
        if (r <= l || b <= t) {
            return;
        }
        // Drawn straight onto the canvas (no layer): the frame, faded by the
        // light's soft ellipse, brightened into light and screened on.
        if (litShaderFor != s.bitmap) {
            litShaderFor = s.bitmap;
            litBitmap = new android.graphics.BitmapShader(s.bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            litCompose = new android.graphics.ComposeShader(litBitmap, LIT_MASK, PorterDuff.Mode.DST_IN);
        }
        layout.source(s.bitmap, shownTile, src);
        if (crop != null) {
            src.set(src.left + crop.left, src.top + crop.top, src.left + crop.right, src.top + crop.bottom);
        }
        litSrc.set(src);
        litBitmapMatrix.setRectToRect(litSrc, dest, android.graphics.Matrix.ScaleToFit.FILL);
        litBitmap.setLocalMatrix(litBitmapMatrix);
        litMatrix.setScale(rx, ry);
        litMatrix.postTranslate(x, y);
        LIT_MASK.setLocalMatrix(litMatrix);
        litPaint.setShader(litCompose);
        litPaint.setAlpha(Math.max(0, Math.min(255, Math.round(Math.min(1f, alpha) * 255f))));
        canvas.drawRect(l, t, r, Math.min(b, dest.bottom), litPaint);
        litPaint.setShader(null);
    }

    private final Paint cutPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

    /** Erases what is under the clouds of the frame now shown (as solid as they are drawn). */
    void cutOut(Canvas canvas, RectF dest, float alpha) {
        Sheet s = current;
        if (s == null || alpha <= 0.003f) {
            return;
        }
        if (cutPaint.getXfermode() == null) {
            if (trim) cutPaint.setColorFilter(new ColorMatrixColorFilter(new float[]{
                    1f, 0f, 0f, 0f, 0f,
                    0f, 1f, 0f, 0f, 0f,
                    0f, 0f, 1f, 0f, 0f,
                    0f, 0f, 0f, 1.3f, -76f}));
            cutPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        }
        drawTile(canvas, s.bitmap, shownTile, dest, null, 1f, cutPaint, alpha);
    }

    private Bitmap litShaderFor;
    private android.graphics.BitmapShader litBitmap;
    private Shader litCompose;
    private final RectF litSrc = new RectF();
    private final android.graphics.Matrix litBitmapMatrix = new android.graphics.Matrix();

    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint occluder = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint cutOut = new Paint();
    private final Paint fadeIn = new Paint();
    private final android.graphics.Matrix glowMatrix = new android.graphics.Matrix();
    private static final Shader GLOW = new android.graphics.RadialGradient(0f, 0f, 1f,
            new int[]{0xFFFFFFFF, 0xF2F4F0FF, 0xA0C8BEF4, 0x408A82D8, 0x008A82D8},
            new float[]{0f, 0.18f, 0.45f, 0.75f, 1f}, Shader.TileMode.CLAMP);

    /**
     * Light under and behind the clouds, as when lightning lights the rain and
     * air below the cloud base: a glow around (x, y) that thick, dark cloud in
     * the frame now shown hides, so the cloud's underside stands out against it.
     */
    void drawGlowBehind(Canvas canvas, RectF dest, Rect crop, float fadePart, float x, float y, float rx, float ry, float alpha) {
        Sheet s = current;
        if (alpha <= 0.003f) {
            return;
        }
        float l = x - rx;
        float t = y - ry;
        float r = x + rx;
        float b = y + ry;
        int save = canvas.saveLayer(l, t, r, b, screen);
        glowMatrix.setScale(rx, ry);
        glowMatrix.postTranslate(x, y);
        GLOW.setLocalMatrix(glowMatrix);
        glowPaint.setShader(GLOW);
        glowPaint.setAlpha(Math.max(0, Math.min(255, Math.round(alpha * 255f))));
        canvas.drawRect(l, t, r, b, glowPaint);
        if (s != null) {
            // Cut the glow where the cloud is thick (dark), fading like the clip itself.
            int cut = canvas.saveLayer(Math.max(l, dest.left), Math.max(t, dest.top), Math.min(r, dest.right), Math.min(b, dest.bottom + 2f), cutOut);
            drawTile(canvas, s.bitmap, shownTile, dest, crop, 1f, occluder, 1f);
            canvas.drawRect(dest.left - 2f, dest.top - 2f, dest.right + 2f, dest.bottom + 2f, fade);
            canvas.restoreToCount(cut);
        }
        canvas.restoreToCount(save);
    }

    private final Paint frontCloud = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint frontCut = new Paint();

    /**
     * Treats the clouds of the frame now shown as standing in front of whatever
     * was drawn in the current layer (a flash behind them): thick, dark cloud
     * hides that light completely, so its outline shows sharply against it;
     * thin edges let some light through, so they glow at the rim.
     */
    void cutByCloud(Canvas canvas, RectF dest, Rect crop, float l, float t, float r, float b, float strength) {
        Sheet s = current;
        if (s == null) {
            return;
        }
        frontCut.setAlpha(Math.max(0, Math.min(255, Math.round(strength * 255f))));
        int cut = canvas.saveLayer(Math.max(l, dest.left), Math.max(t, dest.top), Math.min(r, dest.right), Math.min(b, dest.bottom + 2f), frontCut);
        drawTile(canvas, s.bitmap, shownTile, dest, crop, 1f, frontCloud, 1f);
        canvas.drawRect(dest.left - 2f, dest.top - 2f, dest.right + 2f, dest.bottom + 2f, fade);
        canvas.restoreToCount(cut);
    }

    /** Colour grading for the whole clip (4x5 colour matrix; alpha row is kept as the fringe trim). */
    /** For clips keyed cleanly ahead of time: no fringe trim, so soft edges stay soft. */
    void keepSoftEdges() {
        trim = false;
        paint.setColorFilter(null);
    }

    private boolean trim = true;

    void setGrade(float[] m) {
        float[] g = m.clone();
        g[15] = 0f;
        g[16] = 0f;
        g[17] = 0f;
        g[18] = 1.3f;
        g[19] = -76f;
        paint.setColorFilter(new ColorMatrixColorFilter(g));
    }

    boolean unavailable() {
        return unavailable;
    }

    /** 0..1: how much brighter than usual the shown frame is (lightning in the clip). */
    float flash() {
        return flash;
    }

    private int next(int index) {
        return index + 1 < sheets ? index + 1 : loopSheet;
    }

    /**
     * Draws the clip into {@code dest} (scene units), fading out over its lower
     * {@code fadePart}. {@code crop} picks the part of the frame shown
     * (null for the whole frame).
     */
    boolean draw(AssetManager assets, Canvas canvas, float t, RectF dest, float fadePart, Rect crop, float alpha) {
        if (unavailable) {
            return false;
        }
        Sheet arrived = ready;
        if (arrived != null) {
            if (current == null && arrived.index == 0) {
                current = arrived;
                ready = null;
            } else if (loopSheet > 0 && current != null && current.index == sheets - 1 && arrived.index == loopSheet - 1 && partner == null) {
                partner = arrived;
                ready = null;
            }
        }
        if (current == null) {
            request(assets, 0);
            lastT = t;
            return true;
        }
        float dt = Float.isNaN(lastT) ? 0f : Math.max(0f, Math.min(0.25f, t - lastT));
        lastT = t;
        position += dt * fps;
        if (position >= tiles) {
            // Move to the next sheet only when it is decoded; otherwise hold the last frame.
            Sheet nextSheet = null;
            int want = current.index == sheets - 1 ? loopSheet : current.index + 1;
            Sheet r = ready;
            if (r != null && r.index == want) {
                nextSheet = r;
                ready = null;
            }
            if (nextSheet != null) {
                if (current.index == sheets - 1 && partner != null) {
                    partner = null;
                }
                current = nextSheet;
                position -= tiles;
                if (position >= tiles) {
                    position = 0f;
                }
            } else {
                position = tiles - 0.001f;
                request(assets, want);
            }
        }
        // Keep the following sheet coming: on the last sheet, first the blend partner.
        if (current.index == sheets - 1 && partner == null && loopSheet > 0) {
            request(assets, loopSheet - 1);
        } else {
            request(assets, current.index == sheets - 1 ? loopSheet : next(current.index));
        }
        int tile = Math.min(tiles - 1, (int) position);
        shownTile = tile;
        float lum = current.light[tile];
        float blend = 0f;
        if (current.index == sheets - 1 && partner != null) {
            blend = (position + 1f) / (tiles + 1f);
            lum = lum * (1f - blend) + partner.light[tile] * blend;
        }
        baseline = baseline < 0f ? lum : Math.min(lum, baseline + 0.002f);
        flash = Math.max(0f, Math.min(1f, (lum - baseline - 0.025f) * 5f));

        if (fadeShader == null || fadeTop != dest.top || fadeBottom != dest.bottom) {
            fadeTop = dest.top;
            fadeBottom = dest.bottom;
            float start = dest.bottom - dest.height() * fadePart;
            fadeShader = new LinearGradient(0f, start, 0f, dest.bottom, 0xFF000000, 0x00000000, Shader.TileMode.CLAMP);
            fade.setShader(fadeShader);
        }
        int save = canvas.saveLayer(dest.left - 1f, dest.top - 1f, dest.right + 1f, dest.bottom + 1f, null);
        drawTile(canvas, current.bitmap, tile, dest, crop, alpha * (1f - blend));
        if (blend > 0f) {
            drawTile(canvas, partner.bitmap, tile, dest, crop, alpha * blend);
        } else {
            // Played slowly, frames are blended into the next one so motion stays smooth.
            float frac = position - (float) Math.floor(position);
            if (frac > 0.02f) {
                if (tile + 1 < tiles) {
                    drawTile(canvas, current.bitmap, tile + 1, dest, crop, alpha * frac);
                } else {
                    int want = current.index == sheets - 1 ? loopSheet : current.index + 1;
                    Sheet r = ready;
                    if (r != null && r.index == want) {
                        drawTile(canvas, r.bitmap, 0, dest, crop, alpha * frac);
                    }
                }
            }
        }
        if (raggedBase) {
            canvas.save();
            canvas.clipRect(dest.left - 2f, dest.bottom - dest.height() * fadePart * 1.8f, dest.right + 2f, dest.bottom + 2f);
            drawTile(canvas, current.bitmap, tile, dest, crop, 1f, keepDark, 1f);
            canvas.restore();
        }
        // A little past the edges so no partial pixel row escapes the fade.
        canvas.drawRect(dest.left - 2f, dest.top - 2f, dest.right + 2f, dest.bottom + 2f, fade);
        canvas.restoreToCount(save);
        return true;
    }

    private void drawTile(Canvas canvas, Bitmap sheet, int tile, RectF dest, Rect crop, float alpha) {
        drawTile(canvas, sheet, tile, dest, crop, 1f, paint, alpha);
    }

    private void drawTile(Canvas canvas, Bitmap sheet, int tile, RectF dest, Rect crop, float unused, Paint p0, float alpha) {
        Paint p = p0;
        layout.source(sheet, tile, src);
        if (crop != null) {
            src.set(src.left + crop.left, src.top + crop.top, src.left + crop.right, src.top + crop.bottom);
        }
        p.setAlpha(Math.max(0, Math.min(255, Math.round(alpha * 255f))));
        canvas.drawBitmap(sheet, src, dest, p);
    }

    private void request(AssetManager assets, int index) {
        if (loading) {
            return;
        }
        Sheet r = ready;
        if (r != null && r.index == index) {
            return;
        }
        if ((current != null && current.index == index) || (partner != null && partner.index == index)) {
            return;
        }
        loading = true;
        LOADER.execute(() -> {
            try (InputStream in = assets.open(String.format(Locale.ROOT, pattern, index))) {
                Bitmap b = BitmapFactory.decodeStream(in);
                if (b == null || b.getWidth() != width || b.getHeight() != height) {
                    unavailable = true;
                    return;
                }
                ready = new Sheet(index, b, measure(b));
            } catch (Exception e) {
                unavailable = true;
            } finally {
                loading = false;
            }
        });
    }

    /** Average brightness of each frame (sparse samples), for flashes. */
    private float[] measure(Bitmap b) {
        float[] out = new float[tiles];
        Rect r = new Rect();
        for (int i = 0; i < tiles; i++) {
            layout.source(b, i, r);
            float sum = 0f;
            int n = 0;
            for (int y = 0; y < 12; y++) {
                for (int x = 0; x < 12; x++) {
                    int px = b.getPixel(r.left + (x * 2 + 1) * r.width() / 24, r.top + (y * 2 + 1) * r.height() / 24);
                    float a = ((px >>> 24) & 255) / 255f;
                    sum += a * (0.3f * ((px >> 16) & 255) + 0.59f * ((px >> 8) & 255) + 0.11f * (px & 255)) / 255f;
                    n++;
                }
            }
            out[i] = sum / n;
        }
        return out;
    }
}
