package kr.weathermood.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;

/* loaded from: classes.dex */
final class RainGlassRenderer {
    private Bitmap background;
    private int[] bg;
    private RainGlassShader gpu;
    private boolean gpuBad;
    private Bitmap gpuBg;
    private int gpuH;
    private int[] output;
    private Bitmap photo;
    RainSimulation sim;
    private Bitmap water;
    private final Paint paint = new Paint(3);
    private final RectF target = new RectF();
    private float lastTime = Float.NaN;
    private float anchorX = 0.5f;
    private float anchorY = 0.5f;
    private float zoom = 1.0f;
    private boolean backgroundDirty = true;

    RainGlassRenderer() {
    }

    void setBackground(Bitmap bitmap, float f, float f2, float f3) {
        if (this.photo == bitmap && f == this.anchorX && f2 == this.anchorY && f3 == this.zoom) {
            return;
        }
        this.photo = bitmap;
        this.anchorX = f;
        this.anchorY = f2;
        this.zoom = f3;
        this.backgroundDirty = true;
    }

    private void ensure(float f) {
        int max = Math.max(180, Math.min(1200, Math.round(f * 0.9f)));
        if (this.sim == null || this.sim.H != max) {
            release();
            this.sim = new RainSimulation(max);
            this.water = Bitmap.createBitmap(RainSimulation.W, max, Bitmap.Config.ARGB_8888);
            int i = max * RainSimulation.W;
            this.output = new int[i];
            this.bg = new int[i];
            this.backgroundDirty = true;
            this.lastTime = Float.NaN;
        }
    }

    private boolean drawGpu(Canvas canvas, float f, float f2, float f3, int i) {
        if (this.gpuBad || Build.VERSION.SDK_INT < 33 || !canvas.isHardwareAccelerated()) {
            return false;
        }
        try {
            int max = Math.max(180, Math.min(1200, Math.round(0.9f * f)));
            if (this.gpu == null) {
                this.gpu = new RainGlassShader();
            }
            if (this.backgroundDirty || this.gpuH != max) {
                this.backgroundDirty = false;
                this.gpuH = max;
                this.gpu.setBackground(null);
                if (this.gpuBg != null) {
                    this.gpuBg.recycle();
                    this.gpuBg = null;
                }
                if (this.photo != null && !this.photo.isRecycled()) {
                    this.gpuBg = Bitmap.createBitmap(RainSimulation.W, max, Bitmap.Config.ARGB_8888);
                    MoodWallpaperService.paintBackground(new Canvas(this.gpuBg), this.photo, this.anchorX, this.anchorY, this.zoom);
                    this.gpu.setBackground(this.gpuBg);
                }
            }
            this.gpu.draw(canvas, f, f2, Math.min(1.0f, f3), (Math.max(0.0f, Math.min(1.0f, (i - 6) / 14.0f)) * 0.85f) + 0.15f);
            return true;
        } catch (RuntimeException e) {
            this.gpuBad = true;
            this.backgroundDirty = true;
            return false;
        }
    }

    void draw(Canvas canvas, float f, float f2, float f3, int i) {
        if (drawGpu(canvas, f, f2, f3, i)) {
            return;
        }
        ensure(f);
        this.sim.setTarget(i);
        if (!Float.isNaN(this.lastTime)) {
            double max = Math.max(0.0d, Math.min(0.3d, f2 - this.lastTime));
            while (max > 0.0d) {
                double min = Math.min(0.025d, max);
                this.sim.step(min);
                max -= min;
            }
        }
        this.lastTime = f2;
        if (this.backgroundDirty) {
            this.backgroundDirty = false;
            if (this.background != null) {
                this.background.recycle();
            }
            this.background = null;
            if (this.photo != null && !this.photo.isRecycled()) {
                this.background = Bitmap.createBitmap(RainSimulation.W, this.sim.H, Bitmap.Config.ARGB_8888);
                MoodWallpaperService.paintBackground(new Canvas(this.background), this.photo, this.anchorX, this.anchorY, this.zoom);
                this.background.getPixels(this.bg, 0, RainSimulation.W, 0, 0, RainSimulation.W, this.sim.H);
            }
        }
        this.sim.raster();
        int i2 = this.sim.H;
        RainOptics.shade(this.sim.field, this.background == null ? null : this.bg, this.output, RainSimulation.W, i2);
        this.water.setPixels(this.output, 0, RainSimulation.W, 0, 0, RainSimulation.W, i2);
        this.paint.setAlpha(channel(Math.abs(f3) * 255.0f));
        this.target.set(0.0f, 0.0f, 400.0f, f);
        canvas.drawBitmap(this.water, (Rect) null, this.target, this.paint);
    }

    private static int channel(float f) {
        return Math.max(0, Math.min(255, Math.round(f)));
    }

    void pause() {
        this.lastTime = Float.NaN;
    }

    void release() {
        if (this.water != null) {
            this.water.recycle();
            this.water = null;
        }
        if (this.background != null) {
            this.background.recycle();
            this.background = null;
        }
    }

    void close() {
        if (this.gpu != null) {
            this.gpu.release();
            this.gpu = null;
        }
        if (this.gpuBg != null) {
            this.gpuBg.recycle();
            this.gpuBg = null;
        }
        release();
        this.sim = null;
        this.photo = null;
        this.output = null;
        this.bg = null;
    }
}
