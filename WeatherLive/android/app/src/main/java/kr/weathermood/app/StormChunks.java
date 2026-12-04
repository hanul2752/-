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

    /** Positions every mass for time t. */
    private void layout(float height, float t) {
        float horizon = height * 0.12f;
        float nearBase = height * 0.44f;
        for (int s = 0; s < SLOTS; s++) {
            // Size class decides speed: big masses take longer for the same trip.
            float size = 0.7f + 0.6f * hash(s, 1);
            float period = 55f * size * size + 18f;
            float phase = t / period + hash(s, 2);
            int cycle = (int) Math.floor(phase);
            float u = phase - cycle;
            // Mostly drifting away (clouds thin out into the distance), now and then one comes nearer.
            boolean toward = hash(s * 31 + cycle, 3) < 0.2f;
            float z = toward ? 1f - u : u;           // 1 far, 0 near
            float zz = 0.12f + 0.88f * z;
            float persp = 1f / (0.35f + 1.3f * zz);   // 0.6 (far) .. 2.9 (near)
            float side = hash(s * 31 + cycle, 4) < 0.5f ? -1f : 1f;
            float x0 = 30f + 340f * hash(s * 31 + cycle, 5);
            // Slanting path: sideways while coming nearer (perspective spreads it out).
            cx[s] = 200f + (x0 - 200f) * persp * 0.55f + side * (1f - zz) * 120f;
            baseY[s] = horizon + (nearBase - horizon) * (1f - zz) * (0.85f + 0.15f * hash(s, 6));
            w[s] = 125f * size * persp;
            // Fade in far away, out as it passes overhead / leaves; haze when far.
            float life = smooth(u / 0.18f) * smooth((1f - u) / 0.22f);
            alpha[s] = life * (0.55f + 0.45f * (1f - zz));
            depth[s] = zz;
            kind[s] = (int) (hash(s * 31 + cycle, 7) * KINDS) % KINDS;
            flip[s] = hash(s * 31 + cycle, 8) < 0.5f;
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
        float h = w[s] * b.getHeight() / b.getWidth();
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

    /**
     * Draws the picture on a mesh whose points swell and shrink slowly, so the
     * mass keeps changing shape (billowing) as it moves: top and sides move
     * most, the underside a little.
     */
    private void drawBitmap(Canvas canvas, Bitmap b, int s, Paint p) {
        Billow.mesh(verts, colors, MW, MH, dst, now, s * 7.3f, flip[s]);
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
        for (int i = 0; i < SLOTS; i++) {
            int s = order[i];
            Bitmap b = plain[kind[s]];
            if (!place(s, b)) {
                continue;
            }
            paint.setAlpha(Math.max(0, Math.min(255, Math.round(alpha[s] * f * 255f))));
            drawBitmap(canvas, b, s, paint);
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
