package kr.weathermood.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * A band of clouds across the top of the screen that drifts slowly. The
 * cloud picture is generated once (tileable fractal noise, lit from above,
 * thinning out irregularly toward its base) and two copies at different
 * sizes and speeds give depth. Storm clouds are dark navy and can be lit
 * from inside by lightning; overcast clouds are soft grey.
 */
final class CloudLayer {
    private static final int W = 512;
    private static final int H = 224;
    /** Scene units one copy of the picture spans horizontally. */
    private static final float SPAN = 640f;

    private Bitmap storm;
    private Bitmap grey;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint lit = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint mask = new Paint();
    private final RectF dst = new RectF();
    private final RectF bounds = new RectF();
    private final android.graphics.Matrix maskMatrix = new android.graphics.Matrix();
    private static final Shader GLOW_MASK = new RadialGradient(0f, 0f, 1f,
            new int[]{0xFFFFFFFF, 0x99FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);

    CloudLayer() {
        lit.setColorFilter(new PorterDuffColorFilter(0xFFE4DAFF, PorterDuff.Mode.SRC_IN));
        mask.setShader(GLOW_MASK);
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }

    private Bitmap picture(boolean dark) {
        if (dark) {
            if (storm == null) {
                storm = generate(true);
            }
            return storm;
        }
        if (grey == null) {
            grey = generate(false);
        }
        return grey;
    }

    /** Band height in scene units. */
    static float band(float height, boolean dark) {
        return height * (dark ? 0.56f : 0.48f);
    }

    void draw(Canvas canvas, float height, float t, float f, boolean dark) {
        Bitmap b = picture(dark);
        float band = band(height, dark);
        float speed = dark ? 7f : 4.5f;
        paint.setColorFilter(null);
        // Back layer: smaller, slower, a little fainter.
        tile(canvas, b, paint, -wrap(t * speed, SPAN), 0f, SPAN, band, f * 0.8f);
        // Front layer: larger and faster, reaching a bit lower.
        float k = 1.35f;
        tile(canvas, b, paint, -wrap(t * speed * 1.7f + 260f, SPAN * k), -band * 0.12f, SPAN * k, band * k, f * (dark ? 0.85f : 0.7f));
    }

    /** Lights the storm clouds from inside around (x, y), as when lightning flashes in them. */
    void drawLit(Canvas canvas, float height, float t, float x, float y, float radius, float alpha) {
        if (alpha <= 0.003f) {
            return;
        }
        Bitmap b = picture(true);
        float band = band(height, true);
        bounds.set(x - radius, y - radius * 0.7f, x + radius, y + radius * 0.7f);
        int save = canvas.saveLayer(bounds, null);
        float k = 1.35f;
        tile(canvas, b, lit, -wrap(t * 7f, SPAN), 0f, SPAN, band, Math.min(1f, alpha));
        tile(canvas, b, lit, -wrap(t * 7f * 1.7f + 260f, SPAN * k), -band * 0.12f, SPAN * k, band * k, Math.min(1f, alpha));
        // Keep only a soft ellipse of the lit copy; the rectangle around it is cleared too.
        maskMatrix.setScale(radius, radius * 0.7f);
        maskMatrix.postTranslate(x, y);
        GLOW_MASK.setLocalMatrix(maskMatrix);
        canvas.drawRect(bounds.left - 2f, bounds.top - 2f, bounds.right + 2f, bounds.bottom + 2f, mask);
        canvas.restoreToCount(save);
    }

    private void tile(Canvas canvas, Bitmap b, Paint p, float x0, float y0, float w, float h, float alpha) {
        p.setAlpha(Math.max(0, Math.min(255, Math.round(alpha * 255f))));
        for (float x = x0; x < 400f; x += w) {
            dst.set(x, y0, x + w, y0 + h);
            canvas.drawBitmap(b, null, dst, p);
        }
    }

    void close() {
        if (storm != null) {
            storm.recycle();
            storm = null;
        }
        if (grey != null) {
            grey.recycle();
            grey = null;
        }
    }

    /** Tileable (left-right) fractal clouds, thinning toward a bumpy base, lit from above. */
    static Bitmap generate(boolean dark) {
        // Noise over twice the width, then blended so the picture repeats seamlessly.
        int w2 = W * 2;
        float[] raw = new float[w2 * H];
        float[] amps = {1f, 0.5f, 0.27f, 0.14f};
        float[] freq = {2.2f, 4.6f, 9.5f, 19f};
        // Overcast: long flat layers. Storm: rounder, heavier billows.
        float squash = dark ? 1.15f : 1.9f;
        float[] cs = new float[amps.length];
        float[] sn = new float[amps.length];
        for (int o = 0; o < amps.length; o++) {
            cs[o] = (float) Math.cos(0.6f * o);
            sn[o] = (float) Math.sin(0.6f * o);
        }
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < w2; x++) {
                float u = x / (float) W;
                float v = y / (float) H;
                // Domain warp gives rolling, billowing shapes instead of blobs on a grid.
                float wx = noise(u * 1.6f, v * 1.6f, 7) * 0.55f;
                float wy = noise(u * 1.6f + 5.2f, v * 1.6f, 8) * 0.35f;
                float sum = 0f;
                float total = 0f;
                for (int o = 0; o < amps.length; o++) {
                    // Each octave is turned a little so no grid lines line up.
                    float cu = (u + wx) * cs[o] - (v + wy) * sn[o] * squash;
                    float cv = (u + wx) * sn[o] + (v + wy) * cs[o] * squash;
                    sum += amps[o] * noise(cu * freq[o], cv * freq[o], o);
                    total += amps[o];
                }
                raw[y * w2 + x] = sum / total;
            }
        }
        float[] d = new float[W * H];
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                float k = x / (float) W;
                d[y * W + x] = raw[y * w2 + x] * (1f - k) + raw[y * w2 + x + W] * k;
            }
        }
        blur(d);
        float lo = 1f;
        float hi = 0f;
        for (float v : d) {
            lo = Math.min(lo, v);
            hi = Math.max(hi, v);
        }
        for (int i = 0; i < d.length; i++) {
            d[i] = (d[i] - lo) / Math.max(1e-4f, hi - lo);
        }
        int dark0 = dark ? 0x040A22 : 0x3A424C;
        int light0 = dark ? 0x34468C : 0xBCC4CD;
        int[] px = new int[W * H];
        for (int y = 0; y < H; y++) {
            float v = y / (float) H;
            float thr = dark ? 0.12f + 0.62f * (float) Math.pow(v, 1.6) : 0.3f + 0.5f * (float) Math.pow(v, 1.3);
            for (int x = 0; x < W; x++) {
                float dv = d[y * W + x];
                float density = smoothstep(thr, thr + 0.22f, dv);
                if (density <= 0.002f) {
                    px[y * W + x] = 0;
                    continue;
                }
                float up = d[Math.max(0, y - 6) * W + x];
                // Denser here than just above: a rounded top catching the light.
                float shade = clamp(0.3f + (dv - up) * 3.2f + (1f - density) * 0.35f);
                float body = shade * (1f - (dark ? 0.55f : 0.3f) * v) + (dark ? 0.08f * (1f - v) : 0f);
                int r = mix((dark0 >> 16) & 255, (light0 >> 16) & 255, body);
                int g = mix((dark0 >> 8) & 255, (light0 >> 8) & 255, body);
                int bl = mix(dark0 & 255, light0 & 255, body);
                int alpha = Math.round(255f * density * (dark ? 0.97f : 0.85f));
                px[y * W + x] = (alpha << 24) | (r << 16) | (g << 8) | bl;
            }
        }
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, W, 0, 0, W, H);
        return out;
    }

    /** Smooth value noise at any point (bicubic-smoothed lattice). */
    private static float noise(float x, float y, int octave) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        float tx = x - x0;
        float ty = y - y0;
        tx = tx * tx * tx * (tx * (tx * 6f - 15f) + 10f);
        ty = ty * ty * ty * (ty * (ty * 6f - 15f) + 10f);
        float a = lattice(x0, y0, octave);
        float b = lattice(x0 + 1, y0, octave);
        float c = lattice(x0, y0 + 1, octave);
        float e = lattice(x0 + 1, y0 + 1, octave);
        float top = a + (b - a) * tx;
        return top + ((c + (e - c) * tx) - top) * ty;
    }

    /** Two passes of a 5-wide box blur (wraps left-right). */
    private static void blur(float[] d) {
        float[] t = new float[d.length];
        for (int pass = 0; pass < 2; pass++) {
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) {
                    float s = 0f;
                    for (int k = -2; k <= 2; k++) {
                        s += d[y * W + ((x + k + W) % W)];
                    }
                    t[y * W + x] = s / 5f;
                }
            }
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) {
                    float s = 0f;
                    for (int k = -2; k <= 2; k++) {
                        s += t[Math.max(0, Math.min(H - 1, y + k)) * W + x];
                    }
                    d[y * W + x] = s / 5f;
                }
            }
        }
    }

    private static float lattice(int x, int y, int octave) {
        double v = Math.sin(x * 127.1 + y * 311.7 + octave * 74.7 + x * (double) y * 0.013) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    private static float smooth(float t) {
        return t * t * (3f - 2f * t);
    }

    private static float smoothstep(float a, float b, float x) {
        float t = clamp((x - a) / (b - a));
        return t * t * (3f - 2f * t);
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static int mix(int a, int b, float t) {
        return Math.max(0, Math.min(255, Math.round(a + (b - a) * t)));
    }

    private static float wrap(float v, float m) {
        return ((v % m) + m) % m;
    }
}
