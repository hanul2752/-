package kr.weathermood.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/**
 * A bright golden ginkgo leaf drawn once into a bitmap: a fan with a small
 * notch in the middle of its wavy outer edge, fine veins spreading from the
 * stem, lighter toward the edge.
 */
final class GinkgoLeaf {
    static final int SIZE = 256;

    private GinkgoLeaf() {
    }

    /** {@code tone} 0..1 shifts from lemon yellow to deep gold. */
    static Bitmap draw(float tone) {
        Bitmap b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float bx = 128f;
        float by = 172f;
        Path fan = new Path();
        fan.moveTo(bx, by);
        int n = 90;
        float half = (float) Math.toRadians(58);
        float[] ex = new float[n + 1];
        float[] ey = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float a = -half + 2f * half * i / n;
            float r = 148f * (1f + 0.025f * (float) Math.sin(a * 11f))
                    * (1f - 0.2f * (float) Math.exp(-(a / 0.07f) * (a / 0.07f)))
                    * (0.86f + 0.14f * (float) Math.cos(a * 1.4f));
            ex[i] = bx + (float) Math.sin(a) * r;
            ey[i] = by - (float) Math.cos(a) * r;
            fan.lineTo(ex[i], ey[i]);
        }
        fan.close();
        int deep = mix(0xFFFFD84A, 0xFFF2A900, tone);
        int light = mix(0xFFFFF27A, 0xFFFFD23C, tone);
        p.setShader(new RadialGradient(bx, by, 160f, new int[]{deep, deep, light}, new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        c.drawPath(fan, p);
        // Fine veins from the stem to the edge.
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.1f);
        p.setColor(0x30B07A00);
        for (int i = 2; i < n; i += 3) {
            c.drawLine(bx, by, bx + (ex[i] - bx) * 0.97f, by + (ey[i] - by) * 0.97f, p);
        }
        // A slightly darker rim and a soft sheen.
        p.setStrokeWidth(2f);
        p.setColor(0x50B88400);
        c.drawPath(fan, p);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(70f, 40f, 170f, 150f, 0x38FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawPath(fan, p);
        p.setShader(null);
        // Stem.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(5f);
        p.setColor(mix(0xFFD8B040, 0xFFC08A20, tone));
        Path stem = new Path();
        stem.moveTo(bx, by - 4f);
        stem.quadTo(bx + 6f, by + 40f, bx - 2f, by + 72f);
        c.drawPath(stem, p);
        return b;
    }

    private static int mix(int a, int b, float t) {
        int r = 0;
        for (int s = 0; s < 32; s += 8) {
            int ca = (a >>> s) & 255;
            int cb = (b >>> s) & 255;
            r |= Math.round(ca + (cb - ca) * t) << s;
        }
        return r;
    }
}
