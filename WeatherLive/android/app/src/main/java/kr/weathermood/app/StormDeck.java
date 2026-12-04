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
 * The storm cloud deck, rendered offline in 3D (Blender, volumetric clouds)
 * as a wide panorama that tiles left-right, plus the same deck lit from
 * below by lightning at five places. The deck drifts slowly across the top
 * of the screen; when lightning strikes, the matching lit render is revealed
 * around the strike, so the cloud lights up in its own shape.
 * Scene units: 400 wide, {@code height} tall.
 */
final class StormDeck {
    static final int LIT = 5;
    /** Where each lit render's light sits, as a fraction of the panorama width. */
    private static final float[] LIT_AT = {0.187f, 0.337f, 0.617f, 0.853f, 0.02f};
    /** Underside of the deck, as a fraction of the panorama height. */
    static final float BASE = 0.86f;
    /** Part of the panorama width shown across the screen. */
    private static final float VIEW = 0.5f;

    private Bitmap base;
    private final Bitmap[] lit = new Bitmap[LIT];
    private boolean tried;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint litPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint mask = new Paint();
    private final Matrix maskMatrix = new Matrix();
    private final RectF dst = new RectF();
    private static final Shader MASK = new RadialGradient(0f, 0f, 1f,
            new int[]{0xFFFFFFFF, 0xD0FFFFFF, 0x60FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP);

    /** Scale (scene units per panorama pixel), offset and top of the last draw. */
    private float scale;
    private float offset;
    private float top;

    StormDeck() {
        mask.setShader(MASK);
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }

    private boolean load(AssetManager assets) {
        if (!tried && assets != null) {
            tried = true;
            base = read(assets, "storm/base.webp");
            for (int i = 0; i < LIT; i++) {
                lit[i] = read(assets, "storm/lit" + i + ".webp");
            }
        }
        return base != null;
    }

    private static Bitmap read(AssetManager assets, String name) {
        try (InputStream in = assets.open(name)) {
            return BitmapFactory.decodeStream(in);
        } catch (IOException e) {
            return null;
        }
    }

    void close() {
        if (base != null) {
            base.recycle();
            base = null;
        }
        for (int i = 0; i < LIT; i++) {
            if (lit[i] != null) {
                lit[i].recycle();
                lit[i] = null;
            }
        }
        tried = false;
    }

    /** Height on screen of the deck's underside (where lightning leaves it). */
    float baseY(float height) {
        if (base == null) {
            return height * 0.36f;
        }
        layout(height, 0f);
        return top + base.getHeight() * scale * BASE;
    }

    private void layout(float height, float t) {
        float w = base.getWidth();
        float h = base.getHeight();
        // Fill the width; tall enough that the deck reaches the top of the screen
        // while its underside sits at about 36% of the screen height.
        scale = Math.max(400f / (w * VIEW), height * 0.36f / (h * BASE));
        top = height * 0.36f - h * scale * BASE;
        float span = w * scale;
        now = t;
        offset = ((t * 0.7f) % span + span) % span; // far backdrop: barely moves
    }

    private static final int MW = 30;
    private static final int MH = 7;
    private final float[] verts = new float[(MW + 1) * (MH + 1) * 2];
    private float now;

    private void tile(Canvas canvas, Bitmap b, Paint p) {
        float span = b.getWidth() * scale;
        for (float x = -offset; x < 400f; x += span) {
            dst.set(x, top, x + span, top + b.getHeight() * scale);
            // Gently billowing, so the deck changes shape instead of sliding as one piece.
            Billow.tiled(verts, MW, MH, dst, now, dst.height() * 0.035f);
            canvas.drawBitmapMesh(b, MW, MH, verts, 0, null, 0, p);
        }
    }

    void draw(AssetManager assets, Canvas canvas, float height, float t, float alpha) {
        if (!load(assets)) {
            return;
        }
        layout(height, t);
        if (canvas == null) {
            return;
        }
        paint.setAlpha(Math.max(0, Math.min(255, Math.round(alpha * 255f))));
        tile(canvas, base, paint);
    }

    /** Screen x of the lit render's light nearest to screen x (lightning is placed there). */
    float nearestLight(float height, float t, float x) {
        if (base == null) {
            return x;
        }
        layout(height, t);
        float span = base.getWidth() * scale;
        float best = x;
        float bestD = Float.MAX_VALUE;
        for (int i = 0; i < LIT; i++) {
            if (lit[i] == null) {
                continue;
            }
            for (int k = -1; k <= 1; k++) {
                float sx = LIT_AT[i] * span - offset + k * span;
                if (sx < 30f || sx > 370f) {
                    continue;
                }
                float d = Math.abs(sx - x);
                if (d < bestD) {
                    bestD = d;
                    best = sx;
                }
            }
        }
        return best;
    }

    /** Reveals the deck lit by the strike at screen x, brightest around (x, y). */
    void drawLit(Canvas canvas, float height, float t, float x, float y, float r, float alpha) {
        if (base == null || alpha <= 0.003f) {
            return;
        }
        layout(height, t);
        float w = base.getWidth();
        float px = (((x + offset) / scale) % w + w) % w;
        int best = -1;
        float bestD = Float.MAX_VALUE;
        for (int i = 0; i < LIT; i++) {
            float d = Math.abs(px - LIT_AT[i] * w);
            d = Math.min(d, w - d);
            if (lit[i] != null && d < bestD) {
                bestD = d;
                best = i;
            }
        }
        if (best < 0) {
            return;
        }
        float rx = r * 1.6f;
        float ry = r * 1.0f;
        int save = canvas.saveLayer(x - rx, y - ry, x + rx, y + ry, null);
        litPaint.setAlpha(Math.max(0, Math.min(255, Math.round(Math.min(1f, alpha) * 255f))));
        tile(canvas, lit[best], litPaint);
        maskMatrix.setScale(rx, ry);
        maskMatrix.postTranslate(x, y);
        MASK.setLocalMatrix(maskMatrix);
        canvas.drawRect(x - rx - 2f, y - ry - 2f, x + rx + 2f, y + ry + 2f, mask);
        canvas.restoreToCount(save);
    }
}
