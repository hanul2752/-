package kr.weathermood.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.os.SystemClock;
import android.service.wallpaper.WallpaperService;
import android.util.DisplayMetrics;
import android.view.WindowManager;

/* loaded from: classes.dex */
final class WallpaperViewport {
    private boolean haveOffsets;
    private int offsetX;
    private int offsetY;
    private long recheckAt;
    private int screenHeight;
    private int screenWidth;
    private final ViewportGeometry visible = new ViewportGeometry();
    private final RectF target = new RectF();
    private final Paint paint = new Paint(2);
    private float fractionX = Float.NaN;
    private float fractionY = Float.NaN;

    WallpaperViewport() {
    }

    void surfaceChanged() {
        this.recheckAt = 0L;
    }

    void offsetsChanged(float f, float f2, int i, int i2) {
        this.fractionX = f;
        this.fractionY = f2;
        this.offsetX = i;
        this.offsetY = i2;
        this.haveOffsets = true;
    }

    void draw(WallpaperService.Engine engine, Canvas canvas, Bitmap bitmap, MoodRenderer moodRenderer, float f, float f2, float f3, boolean z) {
        int i;
        int i2;
        boolean isPreview = engine.isPreview();
        long uptimeMillis = SystemClock.uptimeMillis();
        if (!isPreview && uptimeMillis >= this.recheckAt) {
            readDisplay(engine);
            this.recheckAt = uptimeMillis + 250;
        }
        ViewportGeometry viewportGeometry = this.visible;
        int width = canvas.getWidth();
        int height = canvas.getHeight();
        if (!isPreview) {
            i = this.screenWidth;
        } else {
            i = 0;
        }
        if (!isPreview) {
            i2 = this.screenHeight;
        } else {
            i2 = 0;
        }
        viewportGeometry.update(width, height, i, i2, !isPreview && this.haveOffsets, this.offsetX, this.offsetY, this.fractionX, this.fractionY);
        // Always fill the frame first: a frame posted without drawing shows as a black
        // (or stale) flash, especially behind see-through apps.
        canvas.drawColor(-15655899);
        if (this.visible.width <= 0 || this.visible.height <= 0) {
            if (bitmap != null && !bitmap.isRecycled()) {
                MoodWallpaperService.paintBackground(canvas, bitmap, f, f2, f3);
            }
            return;
        }
        int save = canvas.save();
        try {
            canvas.translate(this.visible.left, this.visible.top);
            int i5 = this.visible.width;
            int i6 = this.visible.height;
            if (bitmap != null && !bitmap.isRecycled()) {
                float width2 = bitmap.getWidth();
                float height2 = bitmap.getHeight();
                float f4 = i5;
                float f5 = i6;
                float scale = PhotoFraming.scale(width2, height2, f4, f5, f3);
                float left = PhotoFraming.left(width2, height2, f4, f5, f, f3);
                float top = PhotoFraming.top(width2, height2, f4, f5, f2, f3);
                this.target.set(left, top, left + (width2 * scale), (height2 * scale) + top);
                canvas.drawBitmap(bitmap, (Rect) null, this.target, this.paint);
            }
            moodRenderer.setRainBackground(bitmap, f, f2, f3);
            canvas.clipRect(0, 0, i5, i6);
            int saveLayerAlpha = canvas.saveLayerAlpha(0.0f, 0.0f, i5, i6, 179);
            try {
                moodRenderer.drawOverlay(canvas, i5, i6, z);
            } finally {
                canvas.restoreToCount(saveLayerAlpha);
            }
        } finally {
            canvas.restoreToCount(save);
        }
    }

    private void readDisplay(WallpaperService.Engine engine) {
        Context displayContext;
        WindowManager windowManager;
        if (Build.VERSION.SDK_INT >= 29 && (displayContext = engine.getDisplayContext()) != null) {
            if (Build.VERSION.SDK_INT >= 30 && (windowManager = (WindowManager) displayContext.getSystemService(WindowManager.class)) != null) {
                try {
                    Rect bounds = windowManager.getMaximumWindowMetrics().getBounds();
                    if (bounds.width() > 0 && bounds.height() > 0) {
                        this.screenWidth = bounds.width();
                        this.screenHeight = bounds.height();
                        return;
                    }
                } catch (RuntimeException e) {
                }
            }
            DisplayMetrics displayMetrics = displayContext.getResources().getDisplayMetrics();
            this.screenWidth = displayMetrics.widthPixels;
            this.screenHeight = displayMetrics.heightPixels;
        }
    }
}
