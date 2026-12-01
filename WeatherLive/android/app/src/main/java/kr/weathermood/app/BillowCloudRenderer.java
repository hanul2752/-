package kr.weathermood.app;

import android.annotation.TargetApi;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/* loaded from: classes.dex */
final class BillowCloudRenderer {
    private Gpu gpu;
    private boolean unavailable;

    BillowCloudRenderer() {
    }

    boolean draw(Context context, Canvas canvas, float f, float f2, float f3, int i, boolean z, float f4) {
        if (this.unavailable || Build.VERSION.SDK_INT < 33 || !canvas.isHardwareAccelerated()) {
            return false;
        }
        try {
            if (this.gpu == null) {
                this.gpu = new Gpu(context);
            }
            this.gpu.draw(canvas, f, f2, f3, i, z, f4);
            return true;
        } catch (IOException | RuntimeException e) {
            Log.w("WeatherLive", "Billow cloud renderer unavailable", e);
            close();
            this.unavailable = true;
            return false;
        }
    }

    void close() {
        if (this.gpu != null) {
            this.gpu.close();
            this.gpu = null;
        }
    }

    @TargetApi(33)
    private static final class Gpu {
        private final Bitmap density;
        private final Paint paint = new Paint();
        private final RuntimeShader shader;

        Gpu(Context context) throws IOException {
            try (InputStream open = context.getAssets().open("cloud-billow.agsl")) {
                ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                byte[] bArr = new byte[2048];
                while (true) {
                    int read = open.read(bArr);
                    if (read == -1) {
                        break;
                    }
                    byteArrayOutputStream.write(bArr, 0, read);
                }
                this.shader = new RuntimeShader(new String(byteArrayOutputStream.toByteArray(), StandardCharsets.UTF_8));
            }
            Bitmap volume;
            try (InputStream open = context.getAssets().open("cloud-billow-volume.webp")) {
                volume = BitmapFactory.decodeStream(open);
            }
            this.density = volume;
            if (this.density == null || this.density.getWidth() != 656 || this.density.getHeight() != 644) {
                if (this.density != null) {
                    this.density.recycle();
                }
                throw new IOException("Invalid cloud volume dimensions");
            }
            BitmapShader bitmapShader = new BitmapShader(this.density, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            bitmapShader.setFilterMode(2);
            this.shader.setInputBuffer("volume", bitmapShader);
            this.paint.setShader(this.shader);
        }

        void draw(Canvas canvas, float f, float f2, float f3, int i, boolean z, float f4) {
            this.shader.setFloatUniform("viewport", 400.0f, f);
            this.shader.setFloatUniform("cloudTime", f2 * 1.2f);
            this.shader.setFloatUniform("coverage", (i * 0.004f) + 0.8f);
            this.shader.setFloatUniform("storm", z ? 1.0f : 0.0f);
            this.shader.setFloatUniform("flash", Math.max(0.0f, Math.min(1.0f, f4)));
            this.paint.setAlpha(Math.round(Math.max(0.0f, Math.min(1.0f, f3)) * 255.0f));
            canvas.drawRect(0.0f, 0.0f, 400.0f, f, this.paint);
        }

        void close() {
            this.paint.setShader(null);
        }
    }
}
