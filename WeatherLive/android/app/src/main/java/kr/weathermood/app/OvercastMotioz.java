package kr.weathermood.app;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.Log;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/* loaded from: classes.dex */
final class OvercastMotioz {
    private static final int ATLAS_COUNT = 64;
    private static final int FPS = 24;
    private static final int FRAMES_PER_ATLAS = 12;
    private static final int FRAME_HEIGHT = 288;
    private static final int FRAME_WIDTH = 576;
    private volatile Chunk buffered;
    private Chunk current;
    private int displayedTile;
    private volatile boolean loading;
    private volatile boolean unavailable;
    private static final Executor LOADER = Executors.newSingleThreadExecutor(new ThreadFactory() { // from class: kr.weathermood.app.OvercastMotioz$$ExternalSyntheticLambda0
        @Override // java.util.concurrent.ThreadFactory
        public final Thread newThread(Runnable runnable) {
            return OvercastMotioz.lambda$0(runnable);
        }
    });
    private static final ColorMatrixColorFilter[] FLASH_STEPS = makeFlashSteps();
    private final Paint paint = new Paint(2);
    private final Rect source = new Rect();
    private final RectF destination = new RectF();
    private float startedAt = Float.NaN;

    OvercastMotioz() {
    }

    static /* synthetic */ Thread lambda$0(Runnable runnable) {
        Thread thread = new Thread(runnable, "WeatherLive overcast");
        thread.setDaemon(true);
        return thread;
    }

    private static ColorMatrixColorFilter[] makeFlashSteps() {
        ColorMatrixColorFilter[] colorMatrixColorFilterArr = new ColorMatrixColorFilter[13];
        for (int i = 1; i < 13; i++) {
            float f = (i * 0.7f) / FRAMES_PER_ATLAS;
            float f2 = 1.0f - f;
            colorMatrixColorFilterArr[i] = new ColorMatrixColorFilter(new float[]{f2, 0.0f, 0.0f, 0.0f, 232.0f * f, 0.0f, f2, 0.0f, 0.0f, 245.0f * f, 0.0f, 0.0f, f2, 0.0f, f * 255.0f, 0.0f, 0.0f, 0.0f, 1.0f, 0.0f});
        }
        return colorMatrixColorFilterArr;
    }

    boolean draw(AssetManager assetManager, Canvas canvas, float f, float f2, float f3, float f4) {
        if (this.unavailable) {
            return false;
        }
        if (Float.isNaN(this.startedAt)) {
            this.startedAt = f2;
        }
        long max = (long) (Math.max(0.0f, f2 - this.startedAt) * 24.0f);
        long j = 768;
        int i = max < j ? (int) max : ((int) ((max - j) % 744)) + FPS;
        int i2 = i / FRAMES_PER_ATLAS;
        Chunk chunk = this.buffered;
        if (chunk != null && chunk.index == i2) {
            this.current = chunk;
            this.buffered = null;
        }
        if (this.current == null || this.current.index != i2) {
            request(assetManager, i2);
            if (this.current == null) {
                return true;
            }
        } else {
            this.displayedTile = i % FRAMES_PER_ATLAS;
            int i3 = i2 + 1;
            if (i3 >= ATLAS_COUNT) {
                i3 = 2;
            }
            request(assetManager, i3);
        }
        int i4 = ((this.displayedTile % 3) * 580) + 2;
        int i5 = ((this.displayedTile / 3) * 292) + 2;
        this.source.set(i4, i5, i4 + FRAME_WIDTH, i5 + FRAME_HEIGHT);
        float min = Math.min(360.0f, f * 0.6f);
        float f5 = (576.0f * min) / 288.0f;
        this.destination.set((400.0f - f5) * 0.5f, 0.0f, (f5 + 400.0f) * 0.5f, min);
        this.paint.setColorFilter(FLASH_STEPS[Math.round(Math.max(0.0f, Math.min(1.0f, f4)) * 12.0f)]);
        this.paint.setAlpha(Math.round(Math.max(0.0f, Math.min(1.0f, f3)) * 255.0f));
        canvas.drawBitmap(this.current.bitmap, this.source, this.destination, this.paint);
        return true;
    }

    private void request(final AssetManager assetManager, final int i) {
        Chunk chunk = this.buffered;
        if (this.loading) {
            return;
        }
        if (chunk != null && chunk.index == i) {
            return;
        }
        this.loading = true;
        LOADER.execute(new Runnable() { // from class: kr.weathermood.app.OvercastMotioz$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                OvercastMotioz.this.m33lambda$1$krweathermoodappOvercastMotioz(i, assetManager);
            }
        });
    }

    /* renamed from: lambda$1$kr-weathermood-app-OvercastMotioz, reason: not valid java name */
    /* synthetic */ void m33lambda$1$krweathermoodappOvercastMotioz(int i, AssetManager assetManager) {
        String format = String.format(Locale.ROOT, "overcast/%03d.webp", Integer.valueOf(i));
        try (InputStream open = assetManager.open(format)) {
            Bitmap decodeStream = BitmapFactory.decodeStream(open);
            if (decodeStream == null || decodeStream.getWidth() != 1740 || decodeStream.getHeight() != 1168) {
                throw new IOException("Invalid overcast frame atlas: " + format);
            }
            this.buffered = new Chunk(i, decodeStream);
        } catch (IOException | RuntimeException e) {
            Log.w("WeatherLive", "Could not load the overcast animation", e);
            this.unavailable = true;
        } finally {
            this.loading = false;
        }
    }

    private static final class Chunk {
        final Bitmap bitmap;
        final int index;

        Chunk(int i, Bitmap bitmap) {
            this.index = i;
            this.bitmap = bitmap;
        }
    }
}
