package kr.weathermood.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import java.io.IOException;
import java.io.InputStream;

/* loaded from: classes.dex */
final class FrostTexture {
    private Bitmap atlas;
    private boolean attempted;
    private float layoutHeight;
    private final FrostLayout layout = new FrostLayout();
    private long layoutEpoch = Long.MIN_VALUE;
    private final Paint ice = new Paint(3);
    private final Paint mask = new Paint(1);
    private final Rect source = new Rect();
    private final RectF target = new RectF();
    private final Matrix revealMatrix = new Matrix();
    private final Shader reveal = new RadialGradient(0.0f, 0.0f, 1.0f, new int[]{-1, -1, 0}, new float[]{0.0f, 0.48f, 1.0f}, Shader.TileMode.CLAMP);

    boolean draw(Canvas canvas, Context context, float f, float f2, float f3, long j) {
        load(context);
        if (this.atlas == null) {
            return false;
        }
        if (this.layoutEpoch != j || this.layoutHeight != f) {
            this.layout.generate(j, f);
            this.layoutEpoch = j;
            this.layoutHeight = f;
        }
        float f4 = f3 * 5.1f;
        for (int i = 0; i < this.layout.count; i++) {
            float f5 = f4 - this.layout.depth[i];
            if (f5 > 0.0f) {
                float f6 = this.layout.width[i];
                int tile = this.layout.tile[i];
                int min = ((tile & 3) * 45) + Math.min(44, Math.round((f5 * 44.0f) / (((tile >>> 2) & 511) * 0.0129f)));
                int i2 = (min % 15) * 208;
                int i3 = (min / 15) * 208;
                this.source.set(i2, i3, i2 + 208, i3 + 208);
                float f7 = f6 * 0.5f;
                float f8 = -f7;
                this.target.set(f8, f8, f7, f7);
                this.ice.setAlpha(Math.min(255, Math.round((tile >>> 11) * f2 * 1.5f)));
                canvas.save();
                canvas.translate(this.layout.x[i], this.layout.y[i]);
                canvas.rotate(-this.layout.angle[i]);
                canvas.drawBitmap(this.atlas, this.source, this.target, this.ice);
                canvas.restore();
            }
        }
        rim(canvas, f, f2 * Math.min(1.0f, f3 * 1.4f));
        return true;
    }

    private final Paint rimPaint = new Paint(1);
    private Shader rimTop;
    private Shader rimSide;
    private float rimHeight = -1.0f;

    /** A thin frosted haze along the edges of the glass, thickest in the corners. */
    private void rim(Canvas canvas, float height, float alpha) {
        if (alpha <= 0.001f) {
            return;
        }
        if (this.rimHeight != height) {
            this.rimHeight = height;
            this.rimTop = new LinearGradient(0.0f, 0.0f, 0.0f, 64.0f, new int[]{0x50EAF2FA, 0x00EAF2FA}, null, Shader.TileMode.CLAMP);
            this.rimSide = new LinearGradient(0.0f, 0.0f, 56.0f, 0.0f, new int[]{0x50EAF2FA, 0x00EAF2FA}, null, Shader.TileMode.CLAMP);
        }
        this.rimPaint.setAlpha(Math.round(Math.min(1.0f, alpha) * 255.0f));
        for (int k = 0; k < 2; k++) {
            canvas.save();
            if (k == 1) {
                canvas.translate(400.0f, height);
                canvas.rotate(180.0f);
            }
            this.rimPaint.setShader(this.rimTop);
            canvas.drawRect(0.0f, 0.0f, 400.0f, 64.0f, this.rimPaint);
            this.rimPaint.setShader(this.rimSide);
            canvas.drawRect(0.0f, 0.0f, 56.0f, height, this.rimPaint);
            canvas.restore();
        }
        this.rimPaint.setShader(null);
    }

    FrostTexture() {
        // Lift the crystals toward a bright icy white so they never read as grey stains.
        this.ice.setColorFilter(new ColorMatrixColorFilter(new float[]{
                0.5f, 0.0f, 0.0f, 0.0f, 124.0f,
                0.0f, 0.5f, 0.0f, 0.0f, 128.0f,
                0.0f, 0.0f, 0.5f, 0.0f, 134.0f,
                0.0f, 0.0f, 0.0f, 1.0f, 0.0f}));
        this.mask.setAntiAlias(false);
        this.mask.setShader(this.reveal);
        this.mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }

    private void load(Context context) {
        if (this.attempted) {
            return;
        }
        this.attempted = true;
        try (InputStream open = context.getAssets().open("frost-variety-atlas.webp")) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 1;
            this.atlas = BitmapFactory.decodeStream(open, null, options);
        } catch (IOException e) {
            // Frost falls back to the drawn haze.
        }
    }

    void close() {
        if (this.atlas != null) {
            this.atlas.recycle();
            this.atlas = null;
        }
    }
}
