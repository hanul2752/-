package kr.weathermood.app;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import kr.weathermood.app.OvercastMotion;

/* loaded from: classes.dex */
public final class OvercastMotion {
    private OvercastMotioz regular;
    private Thunder thunder;

    public boolean draw(AssetManager assetManager, Canvas canvas, float f, float f2, float f3, float f4) {
        float f5;
        if (f4 >= 0.0f) {
            f5 = f4;
        } else {
            if (this.thunder == null) {
                this.thunder = new Thunder(null);
            }
            if (this.thunder.draw(assetManager, canvas, f, f2, f3)) {
                return true;
            }
            f5 = 0.0f;
        }
        if (this.regular == null) {
            this.regular = new OvercastMotioz();
        }
        return this.regular.draw(assetManager, canvas, f, f2, f3, f5);
    }

    static final class Thunder {
        private static final int CHUNKS = 66;
        private static final int HEIGHT = 396;
        private static final ExecutorService LOADER = Executors.newSingleThreadExecutor(new ThreadFactory() { // from class: kr.weathermood.app.OvercastMotion$Thunder$$ExternalSyntheticLambda0
            @Override // java.util.concurrent.ThreadFactory
            public final Thread newThread(Runnable runnable) {
                return OvercastMotion.Thunder.lambda$0(runnable);
            }
        });
        private static final int ORIGINAL_WIDTH = 372;
        private static final float SCENE_WIDTH = 400.0f;
        private static final int STRIDE = 398;
        private static final int TILES = 10;
        private static final int WIDTH = 700;
        private volatile Clip buffered;
        private Clip current;
        private final RectF destination;
        private volatile boolean loading;
        private float origin;
        private final Paint paint;
        private int shownTile;
        private final Rect source;
        private volatile boolean unavailable;

        private Thunder() {
            this.paint = new Paint(2);
            this.source = new Rect();
            this.destination = new RectF();
            this.origin = Float.NaN;
        }

        /* synthetic */ Thunder(Thunder thunder) {
            this();
        }

        static /* synthetic */ Thread lambda$0(Runnable runnable) {
            Thread thread = new Thread(runnable, "WeatherLive thunder frames");
            thread.setDaemon(true);
            return thread;
        }

        boolean draw(AssetManager assetManager, Canvas canvas, float f, float f2, float f3) {
            if (this.unavailable) {
                return false;
            }
            Clip clip = this.buffered;
            if (Float.isNaN(this.origin) && clip != null && clip.index == 0) {
                this.origin = f2;
            }
            float max = Float.isNaN(this.origin) ? 0.0f : Math.max(0.0f, f2 - this.origin);
            int i = ((int) (30.0f * max)) % 660;
            int i2 = i / TILES;
            if (clip != null && clip.index == i2) {
                this.current = clip;
                this.buffered = null;
            }
            if (this.current != null && this.current.index == i2) {
                this.shownTile = i % TILES;
                request(assetManager, (i2 + 1) % CHUNKS);
            } else {
                request(assetManager, i2);
            }
            if (this.current == null) {
                return true;
            }
            float min = Math.min(f * 0.6f, 425.80646f);
            int min2 = Math.min(WIDTH, Math.max(ORIGINAL_WIDTH, Math.round(158400.0f / min)));
            int r0 = (700 - min2) / 2;
            int round = r0 + Math.round(Math.min(r0, (min2 - 372) / 4) * ((float) Math.sin(max * 0.28559933214452665d)));
            int i3 = this.shownTile * STRIDE;
            this.source.set(round, i3, min2 + round, i3 + HEIGHT);
            this.destination.set(0.0f, 0.0f, SCENE_WIDTH, min);
            this.paint.setAlpha(Math.round(Math.max(0.0f, Math.min(1.0f, f3)) * 255.0f));
            canvas.drawBitmap(this.current.bitmap, this.source, this.destination, this.paint);
            return true;
        }

        private void request(final AssetManager assetManager, final int i) {
            if (this.loading) {
                return;
            }
            if (this.buffered != null && this.buffered.index == i) {
                return;
            }
            this.loading = true;
            LOADER.execute(new Runnable() { // from class: kr.weathermood.app.OvercastMotion$Thunder$$ExternalSyntheticLambda1
                @Override // java.lang.Runnable
                public final void run() {
                    OvercastMotion.Thunder.this.m32lambda$1$krweathermoodappOvercastMotion$Thunder(i, assetManager);
                }
            });
        }

        /* renamed from: lambda$1$kr-weathermood-app-OvercastMotion$Thunder, reason: not valid java name */
        /* synthetic */ void m32lambda$1$krweathermoodappOvercastMotion$Thunder(int i, AssetManager assetManager) {
            try (InputStream open = assetManager.open("thunder/" + (i < 10 ? "00" : "0") + i + ".webp")) {
                Bitmap decodeStream = BitmapFactory.decodeStream(open);
                if (decodeStream != null && decodeStream.getWidth() == WIDTH && decodeStream.getHeight() == 3980) {
                    this.buffered = new Clip(i, decodeStream);
                } else {
                    this.unavailable = true;
                }
            } catch (IOException e) {
                this.unavailable = true;
            } finally {
                this.loading = false;
            }
        }
    }

    private static final class Clip {
        final Bitmap bitmap;
        final int index;

        Clip(int i, Bitmap bitmap) {
            this.index = i;
            this.bitmap = bitmap;
        }
    }
}
