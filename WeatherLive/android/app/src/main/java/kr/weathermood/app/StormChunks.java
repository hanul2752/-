package kr.weathermood.app;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import java.io.IOException;
import java.io.InputStream;

/**
 * Separate storm cloud masses (rendered in 3D, each also rendered lit from
 * below by lightning) that move through depth: most come toward the viewer on
 * a slant (small, faint and high when far; larger, darker and lower as they
 * near), a few drift away. Under the same wind, big masses move slower than
 * small ones. Scene units: 400 wide, {@code height} tall.
 */
final class StormChunks {
    static final int KINDS = 8;
    private static final int SLOTS = 3;

    private final Bitmap[] plain = new Bitmap[KINDS];
    private final Bitmap[] lit = new Bitmap[KINDS];
    private boolean tried;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint litPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint mask = new Paint();
    private final Matrix maskMatrix = new Matrix();
    private final RectF dst = new RectF();
    private static final Shader MASK = new RadialGradient(0f, 0f, 1f,
            new int[]{0xFFFFFFFF, 0xD0FFFFFF, 0x60FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP);

    /** Per-slot state computed for the current frame. */
    private final float[] cx = new float[SLOTS];
    private final float[] baseY = new float[SLOTS];
    private final float[] w = new float[SLOTS];
    private final float[] alpha = new float[SLOTS];
    private final float[] depth = new float[SLOTS];
    private final int[] kind = new int[SLOTS];
    /** The shape it turns into while it moves, and how far along (0..1). */
    private final int[] kind2 = new int[SLOTS];
    private final float[] morph = new float[SLOTS];
    /** Height relative to the picture: flatter or taller masses. */
    private final float[] stretch = new float[SLOTS];
    private final boolean[] flip = new boolean[SLOTS];
    private final int[] order = new int[SLOTS];

    StormChunks() {
        mask.setShader(MASK);
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }

    private boolean load(AssetManager assets) {
        if (!tried && assets != null) {
            tried = true;
            for (int i = 0; i < KINDS; i++) {
                plain[i] = read(assets, "storm/chunk" + i + ".webp");
                lit[i] = read(assets, "storm/chunk" + i + "_lit.webp");
            }
        }
        return plain[0] != null;
    }

    private static Bitmap read(AssetManager assets, String name) {
        try (InputStream in = assets.open(name)) {
            return BitmapFactory.decodeStream(in);
        } catch (IOException e) {
            return null;
        }
    }

    void close() {
        for (int i = 0; i < KINDS; i++) {
            if (plain[i] != null) {
                plain[i].recycle();
                plain[i] = null;
            }
            if (lit[i] != null) {
                lit[i].recycle();
                lit[i] = null;
            }
        }
        tried = false;
    }

    private static float hash(int a, int b) {
        double v = Math.sin(a * 127.1 + b * 311.7) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    private static float smooth(float x) {
        x = Math.max(0f, Math.min(1f, x));
        return x * x * (3f - 2f * x);
    }

    /** Per-slot motion: how far it has turned (radians at its centre), how far it has spread (0..1). */
    private final float[] twist = new float[SLOTS];
    private final float[] spread = new float[SLOTS];

    /**
     * Positions every mass for time t. Each one is born gathered at a point
     * not far away and then recedes: either winding into a vortex as it goes
     * (the inside turns further than the outside) or loosening and spreading
     * out. Either way it thins as it goes, so the photo shows through again.
     */
    private void layout(float height, float t) {
        float horizon = height * 0.1f;
        float nearBase = height * 0.4f;
        for (int s = 0; s < SLOTS; s++) {
            // Size class decides speed: big masses take longer for the same trip.
            float size = 0.7f + 0.6f * hash(s, 1);
            float period = 40f * size * size + 16f;
            float phase = t / period + hash(s, 2);
            int cycle = (int) Math.floor(phase);
            float u = phase - cycle;
            int id = s * 31 + cycle;
            boolean swirl = hash(id, 3) < 0.5f;
            float spin = hash(id, 9) < 0.5f ? -1f : 1f;
            float z = 0.15f + 0.85f * u;              // 0 near (birth) .. 1 far
            float persp = 1f / (0.45f + 1.2f * z);    // 1.7 near .. 0.6 far
            // Already gathered, it comes in from beyond the left or right edge
            // and travels inward as it recedes.
            boolean fromLeft = hash(id, 4) < 0.5f;
            float wNear = 120f * size * (1f / (0.45f + 1.2f * 0.15f));
            float start = fromLeft ? -wNear * 0.55f : 400f + wNear * 0.55f;
            // Ends cluster near a couple of spots that drift slowly, so masses meet and merge.
            float meet = 200f + 110f * (float) Math.sin(t * 0.02f + (hash(id, 5) < 0.5f ? 0f : 2.6f));
            float end = meet + (hash(id, 12) - 0.5f) * 90f;
            float k = 1f - (1f - u) * (1f - u);       // fast at first, easing as it goes
            cx[s] = start + (end - start) * k;
            baseY[s] = nearBase - (nearBase - horizon) * (float) Math.pow(u, 0.8f);
            // Real size grows as it spreads; on screen distance shrinks it.
            float grow = swirl ? 1f + 0.35f * u : 1f + 0.9f * u;
            w[s] = 120f * size * persp * grow;
            twist[s] = swirl ? spin * 2.6f * u : spin * 0.5f * u;
            spread[s] = swirl ? 0.25f * u : u;
            // Gathers in quickly, then thins out as it leaves.
            // Fully formed from the start (it was already there off screen); thins out as it leaves.
            float life = 1f - smooth((u - 0.45f) / 0.55f);
            alpha[s] = life;
            depth[s] = z;
            kind[s] = (int) (hash(id, 7) * KINDS) % KINDS;
            kind2[s] = (kind[s] + 1 + (int) (hash(id, 10) * (KINDS - 1))) % KINDS;
            // Turns into the other shape and partly back, unevenly.
            morph[s] = smooth(u * 1.6f) * (0.6f + 0.4f * (float) Math.sin(t * 0.35f + s * 2.1f));
            stretch[s] = 0.72f + 0.6f * hash(id, 11);
            flip[s] = hash(id, 8) < 0.5f;
        }
        // Far ones first.
        for (int i = 0; i < SLOTS; i++) {
            order[i] = i;
        }
        for (int i = 1; i < SLOTS; i++) {
            for (int j = i; j > 0 && depth[order[j - 1]] < depth[order[j]]; j--) {
                int tmp = order[j];
                order[j] = order[j - 1];
                order[j - 1] = tmp;
            }
        }
    }

    private boolean place(int s, Bitmap b) {
        if (b == null || alpha[s] <= 0.003f) {
            return false;
        }
        float h = w[s] * b.getHeight() / b.getWidth() * stretch[s];
        // The picture's underside sits about 80% down.
        float top = baseY[s] - h * 0.92f;
        dst.set(cx[s] - w[s] / 2f, top, cx[s] + w[s] / 2f, top + h);
        return dst.right > -20f && dst.left < 420f;
    }

    private static final int MW = 14;
    private static final int MH = 9;
    private final float[] verts = new float[(MW + 1) * (MH + 1) * 2];
    private final int[] colors = new int[(MW + 1) * (MH + 1)];
    private float now;
    private final SmokeWisps wisps = new SmokeWisps();
    private final float[] wx = new float[SLOTS];
    private final float[] wy = new float[SLOTS];
    private final float[] ww = new float[SLOTS];
    private final float[] wa = new float[SLOTS];

    /**
     * Draws the picture on a mesh whose points swell and shrink slowly, so the
     * mass keeps changing shape (billowing) as it moves: top and sides move
     * most, the underside a little.
     */
    private void drawBitmap(Canvas canvas, Bitmap b, int s, Paint p) {
        // Nearest other mass: when they come close they reach into each other and merge.
        float nx = 0f;
        float ny = 0f;
        float pull = 0f;
        for (int o = 0; o < SLOTS; o++) {
            if (o == s || alpha[o] <= 0.05f) {
                continue;
            }
            float dx = cx[o] - cx[s];
            float dy = baseY[o] - baseY[s];
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            float reach = (w[s] + w[o]) * 0.55f;
            float pp = Math.max(0f, 1f - d / reach) * Math.min(1f, alpha[o] * 1.5f);
            if (pp > pull) {
                pull = pp;
                nx = cx[o];
                ny = baseY[o] - (dst.bottom - dst.top) * 0.4f;
            }
        }
        Billow.mesh(verts, colors, MW, MH, dst, now, s * 7.3f, flip[s], twist[s], spread[s], nx, ny, pull);
        canvas.drawBitmapMesh(b, MW, MH, verts, 0, colors, 0, p);
    }

    /**
     * Draws the masses far to near; near those within {@code r} of a strike
     * (lx, ly; any number) the lit render is shown, brightest at the strike.
     */
    void draw(AssetManager assets, Canvas canvas, float height, float t, float f,
              float[] lx, float[] ly, float[] lb, int strikes, float r) {
        if (!load(assets)) {
            return;
        }
        layout(height, t);
        now = t;
        // Threads of smoke tearing off the masses, behind and among them.
        int n = 0;
        for (int s = 0; s < SLOTS; s++) {
            wx[n] = cx[s];
            wy[n] = baseY[s];
            ww[n] = w[s];
            wa[n] = alpha[s];
            n++;
        }
        float fl = 0f;
        for (int k = 0; k < strikes; k++) {
            fl = Math.max(fl, lb[k]);
        }
        wisps.draw(canvas, t, wx, wy, ww, wa, n, f, fl);
        for (int i = 0; i < SLOTS; i++) {
            int s = order[i];
            Bitmap b = plain[kind[s]];
            if (!place(s, b)) {
                continue;
            }
            // Two shapes dissolving into each other while both churn: the mass keeps changing.
            float m = morph[s];
            Bitmap b2 = plain[kind2[s]];
            paint.setAlpha(Math.max(0, Math.min(255, Math.round(alpha[s] * f * (b2 != null ? 1f - 0.85f * m : 1f) * 255f))));
            drawBitmap(canvas, b, s, paint);
            if (b2 != null && m > 0.02f) {
                paint.setAlpha(Math.max(0, Math.min(255, Math.round(alpha[s] * f * m * 255f))));
                drawBitmap(canvas, b2, s, paint);
            }
            Bitmap l = lit[kind[s]];
            for (int k = 0; k < strikes && l != null; k++) {
                if (lb[k] <= 0.003f || dst.right < lx[k] - r * 1.6f || dst.left > lx[k] + r * 1.6f) {
                    continue;
                }
                float rx = r * 1.6f;
                float ry = r;
                int save = canvas.saveLayer(lx[k] - rx, ly[k] - ry, lx[k] + rx, ly[k] + ry, null);
                litPaint.setAlpha(Math.max(0, Math.min(255, Math.round(Math.min(1f, lb[k]) * alpha[s] * f * 255f))));
                drawBitmap(canvas, l, s, litPaint);
                maskMatrix.setScale(rx, ry);
                maskMatrix.postTranslate(lx[k], ly[k]);
                MASK.setLocalMatrix(maskMatrix);
                canvas.drawRect(lx[k] - rx - 2f, ly[k] - ry - 2f, lx[k] + rx + 2f, ly[k] + ry + 2f, mask);
                canvas.restoreToCount(save);
            }
        }
    }
}
