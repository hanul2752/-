package kr.weathermood.app;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/**
 * Extra lens-flare shapes for the sunny effect, on top of the existing round
 * and hexagonal ghosts: a long blue anamorphic streak through the sun, a faint
 * rainbow ring, octagonal and pentagonal aperture ghosts in soft tints, and a
 * chain of small chromatic dots. All of them lie on the line from the sun
 * through the middle of the screen, as real flares do, and breathe slightly.
 */
final class LensFlares {
    private final Path octagon = polygon(8, 22.5f);
    private final Path pentagon = polygon(5, -90f);
    private final Shader streak = new LinearGradient(-1f, 0f, 1f, 0f,
            new int[]{0x00A8C8FF, 0x5A9CC4FF, 0xC8DDEBFF, 0x5A9CC4FF, 0x00A8C8FF},
            new float[]{0f, 0.3f, 0.5f, 0.7f, 1f}, Shader.TileMode.CLAMP);
    private final Shader rainbow = new RadialGradient(0f, 0f, 1f,
            new int[]{0x00FFFFFF, 0x00FFFFFF, 0x30FF4060, 0x34FFB040, 0x30F8F060, 0x3060E080, 0x304090FF, 0x307050E0, 0x007050E0},
            new float[]{0f, 0.8f, 0.84f, 0.87f, 0.9f, 0.925f, 0.95f, 0.975f, 1f}, Shader.TileMode.CLAMP);
    private final Shader[] tints = {
            ghost(0x40FFD27A), ghost(0x3A86E8C8), ghost(0x38B48CFF), ghost(0x3CFF9AB4), ghost(0x3678C8FF)};
    private final Shader dot = new RadialGradient(0f, 0f, 1f,
            new int[]{0xB0FFFFFF, 0x50FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.4f, 1f}, Shader.TileMode.CLAMP);
    private static final android.graphics.ColorFilter[] DOT_TINTS = {
            tint(0xFFFFE6A0), tint(0xFFB4F0FF), tint(0xFFFFC4E0), tint(0xFFC8FFC0), tint(0xFFD6C8FF)};

    private static android.graphics.ColorFilter tint(int color) {
        return new android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.MULTIPLY);
    }

    private static Shader ghost(int color) {
        int clear = color & 0x00FFFFFF;
        int edge = (Math.min(255, ((color >>> 24) & 255) * 3 / 2) << 24) | clear;
        return new RadialGradient(0f, 0f, 1f, new int[]{color, color, edge, clear},
                new float[]{0f, 0.7f, 0.92f, 1f}, Shader.TileMode.CLAMP);
    }

    private static Path polygon(int sides, float startDeg) {
        Path p = new Path();
        for (int i = 0; i < sides; i++) {
            double a = Math.toRadians(startDeg + i * 360.0 / sides);
            float x = (float) Math.cos(a);
            float y = (float) Math.sin(a);
            if (i == 0) {
                p.moveTo(x, y);
            } else {
                p.lineTo(x, y);
            }
        }
        p.close();
        return p;
    }

    /**
     * @param sx sun position (scene units)
     * @param cx point the flare line passes through (screen middle)
     * @param f overall strength (0..1)
     */
    void draw(Canvas canvas, Paint paint, float sx, float sy, float cx, float cy, float t, float f) {
        if (f <= 0.002f) {
            return;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        // Anamorphic streak through the sun.
        canvas.save();
        canvas.translate(sx, sy);
        canvas.scale(300f + 20f * (float) Math.sin(t * 0.7f), 2.6f);
        paint.setShader(streak);
        paint.setAlpha(alpha(0.75f * f));
        canvas.drawRect(-1f, -1f, 1f, 1f, paint);
        canvas.restore();
        float dx = cx - sx;
        float dy = cy - sy;
        // Rainbow ring, centred a little past the middle of the screen.
        canvas.save();
        canvas.translate(sx + dx * 1.25f, sy + dy * 1.25f);
        float ring = 120f + 8f * (float) Math.sin(t * 0.5f);
        canvas.scale(ring, ring);
        paint.setShader(rainbow);
        paint.setAlpha(alpha(0.85f * f));
        canvas.drawCircle(0f, 0f, 1f, paint);
        canvas.restore();
        // Aperture ghosts of different shapes, sizes and tints along the line.
        float[] at = {0.34f, 0.58f, 0.86f, 1.55f, 1.8f};
        float[] size = {15f, 26f, 11f, 34f, 19f};
        for (int i = 0; i < at.length; i++) {
            float k = at[i] + 0.015f * (float) Math.sin(t * 0.6f + i);
            canvas.save();
            canvas.translate(sx + dx * k, sy + dy * k);
            canvas.rotate(12f * (float) Math.sin(t * 0.3f) + i * 9f);
            float s = size[i] * (1f + 0.08f * (float) Math.sin(t * 0.9f + i * 1.7f));
            canvas.scale(s, s);
            paint.setShader(tints[i % tints.length]);
            paint.setAlpha(alpha(f * (0.75f + 0.25f * (float) Math.sin(t * 1.1f + i))));
            canvas.drawPath(i % 2 == 0 ? octagon : pentagon, paint);
            canvas.restore();
        }
        // A short chain of small chromatic dots.
        for (int i = 0; i < 6; i++) {
            float k = 0.95f + i * 0.07f;
            canvas.save();
            canvas.translate(sx + dx * k, sy + dy * k);
            float s = 2.4f + (i % 3) * 1.3f;
            canvas.scale(s, s);
            paint.setShader(dot);
            paint.setColorFilter(DOT_TINTS[i % DOT_TINTS.length]);
            paint.setAlpha(alpha(0.9f * f));
            canvas.drawCircle(0f, 0f, 1f, paint);
            paint.setColorFilter(null);
            canvas.restore();
        }
        paint.setShader(null);
    }

    private static int alpha(float a) {
        return Math.max(0, Math.min(255, Math.round(a * 255f)));
    }
}
