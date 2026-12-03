package kr.weathermood.app;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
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
 * Storm clouds as many separate cloud pieces in ten see-through layers, all in
 * the top 40% of the screen. Far layers are small, faint and bluish; near ones
 * large and dark. Where many pieces overlap the sky goes black, where few do it
 * stays lighter, and each piece keeps its own lit top and dark underside.
 * Lightning sits between two layers: pieces behind it are lit from the front,
 * pieces in front show their outline against the flash.
 * Scene units: 400 wide, {@code height} tall.
 */
final class StormClouds {
    static final int LAYERS = 10;
    private static final int PER_LAYER = 3;
    private static final int SPRITES = 12;
    /** Sprite pixel size (all pieces are the same size). */
    private static final float SW = 640f;
    private static final float SH = 460f;

    private final Bitmap[] sprites = new Bitmap[SPRITES];
    private boolean tried;
    private final Paint[] layerPaint = new Paint[LAYERS];
    private final Paint backLit = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint frontLit = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint screen = new Paint();
    private final Paint mask = new Paint();
    private final Matrix maskMatrix = new Matrix();
    private final RectF dst = new RectF();
    private static final Shader MASK = new RadialGradient(0f, 0f, 1f,
            new int[]{0xFFFFFFFF, 0xC0FFFFFF, 0x50FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP);

    StormClouds() {
        for (int i = 0; i < LAYERS; i++) {
            float far = 1f - i / (float) (LAYERS - 1);
            // Far layers: lifted toward a hazy blue (more air in between).
            float lift = 46f * far;
            layerPaint[i] = new Paint(Paint.FILTER_BITMAP_FLAG);
            layerPaint[i].setColorFilter(new ColorMatrixColorFilter(new float[]{
                    1f, 0f, 0f, 0f, lift * 0.7f,
                    0f, 1f, 0f, 0f, lift * 0.85f,
                    0f, 0f, 1f, 0f, lift * 1.2f,
                    0f, 0f, 0f, 1f, 0f}));
        }
        backLit.setColorFilter(litMatrix(new float[]{3.4f, 3.2f, 3.2f}, new float[]{20f, 18f, 34f}));
        frontLit.setColorFilter(litMatrix(new float[]{4.6f, 4.4f, 4.2f}, new float[]{40f, 38f, 60f}));
        screen.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
        mask.setShader(MASK);
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }

    /** The cloud's own light and dark, turned into lavender-white light. */
    private static ColorMatrixColorFilter litMatrix(float[] gain, float[] lift) {
        float[] m = new float[20];
        for (int row = 0; row < 3; row++) {
            m[row * 5] = 0.3f * gain[row];
            m[row * 5 + 1] = 0.59f * gain[row];
            m[row * 5 + 2] = 0.11f * gain[row];
            m[row * 5 + 4] = lift[row];
        }
        m[18] = 1f;
        return new ColorMatrixColorFilter(m);
    }

    private boolean load(AssetManager assets) {
        if (!tried && assets != null) {
            tried = true;
            for (int i = 0; i < SPRITES; i++) {
                try (InputStream in = assets.open("puffs/" + i + ".webp")) {
                    sprites[i] = BitmapFactory.decodeStream(in);
                } catch (IOException e) {
                    sprites[i] = null;
                }
            }
        }
        return sprites[0] != null;
    }

    void close() {
        for (int i = 0; i < SPRITES; i++) {
            if (sprites[i] != null) {
                sprites[i].recycle();
                sprites[i] = null;
            }
        }
        tried = false;
    }

    private static float hash(int a, int b) {
        double v = Math.sin(a * 127.1 + b * 311.7) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    /** Width in scene units of a piece in this layer. */
    private static float pieceW(int layer) {
        return 150f + 24f * layer;
    }

    /** Places piece {@code k} of {@code layer} into {@link #dst}; returns its sprite index (negative = mirrored). */
    private int place(int layer, int k, float height, float t) {
        float w = pieceW(layer) * (0.85f + 0.3f * hash(layer, k + 20));
        float h = w * SH / SW;
        // Far layers barely move, near ones drift clearly: the overlap shows the motion.
        float speed = 0.6f + 0.09f * layer * layer;
        float span = 400f + w * 1.4f;
        float x = ((hash(layer, k) * span + t * speed) % span + span) % span - w * 0.7f;
        // The band fills the screen from the very top down to 40%. Each piece's
        // underside (about 72% down the picture) is placed at its own height, so
        // the bottom line of the band is uneven; far layers lean higher.
        float under = height * (0.06f + 0.34f * (float) Math.pow(hash(layer, k + 40), 0.8f) * (0.55f + 0.45f * layer / (LAYERS - 1f)));
        float top = under - h * 0.72f;
        dst.set(x, top, x + w, top + h);
        int sprite = (int) (hash(layer, k + 60) * SPRITES) % SPRITES;
        return hash(layer, k + 80) < 0.5f ? sprite : -1 - sprite;
    }

    private void drawPiece(Canvas canvas, int code, Paint p) {
        int sprite = code >= 0 ? code : -1 - code;
        Bitmap b = sprites[sprite];
        if (b == null) {
            return;
        }
        if (code >= 0) {
            canvas.drawBitmap(b, null, dst, p);
        } else {
            canvas.save();
            canvas.translate(dst.right, dst.top);
            canvas.scale(-1f, 1f);
            float w = dst.width();
            float h = dst.height();
            dst.set(0f, 0f, w, h);
            canvas.drawBitmap(b, null, dst, p);
            canvas.restore();
        }
    }

    /** One layer of pieces, more opaque the nearer it is. */
    void drawLayer(AssetManager assets, Canvas canvas, float height, float t, float f, int layer) {
        if (!load(assets)) {
            return;
        }
        Paint p = layerPaint[layer];
        p.setAlpha(clamp255(f * (0.3f + 0.06f * layer)));
        for (int k = 0; k < PER_LAYER; k++) {
            drawPiece(canvas, place(layer, k, height, t), p);
        }
    }

    /**
     * Light from a strike on the pieces of one layer near (x, y). {@code front}:
     * the layer is behind the strike, lit from the front (bright, wide);
     * otherwise only the thin edges of the pieces in front catch the light.
     */
    void drawLit(Canvas canvas, float height, float t, int layer, float x, float y, float r, float alpha, boolean front) {
        if (sprites[0] == null || alpha <= 0.003f) {
            return;
        }
        float rx = r * 1.4f;
        float ry = r * (front ? 0.85f : 0.7f);
        float cy = front ? y : y - ry * 0.3f;
        boolean any = false;
        for (int k = 0; k < PER_LAYER && !any; k++) {
            place(layer, k, height, t);
            any = dst.right > x - rx && dst.left < x + rx && dst.bottom > cy - ry && dst.top < cy + ry;
        }
        if (!any) {
            return;
        }
        int save = canvas.saveLayer(x - rx, cy - ry, x + rx, cy + ry, screen);
        Paint p = front ? frontLit : backLit;
        p.setAlpha(clamp255(Math.min(1f, (front ? 0.85f : 1.0f) * alpha * (0.42f + 0.05f * layer) * 1.6f)));
        for (int k = 0; k < PER_LAYER; k++) {
            drawPiece(canvas, place(layer, k, height, t), p);
        }
        maskMatrix.setScale(rx, ry);
        maskMatrix.postTranslate(x, cy);
        MASK.setLocalMatrix(maskMatrix);
        canvas.drawRect(x - rx - 2f, cy - ry - 2f, x + rx + 2f, cy + ry + 2f, mask);
        canvas.restoreToCount(save);
    }

    private static int clamp255(float a) {
        return Math.max(0, Math.min(255, Math.round(a * 255f)));
    }
}
