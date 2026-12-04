package kr.weathermood.app;

import android.graphics.RectF;

/** Slowly churning mesh offsets that make a cloud picture billow and change shape. */
final class Billow {
    private Billow() {
    }

    /**
     * Fills {@code verts} for a (mw+1) x (mh+1) mesh over {@code r}. {@code flip}
     * mirrors the picture left-right. Offsets are a few overlapping slow waves
     * (in both directions) so neighbouring parts swell at different times.
     */
    static void mesh(float[] verts, int mw, int mh, RectF r, float t, float seed, boolean flip) {
        float w = r.width();
        float h = r.height();
        float amp = Math.min(w, h * 1.6f) * 0.045f;
        int k = 0;
        for (int j = 0; j <= mh; j++) {
            float v = j / (float) mh;
            // Top and middle billow most; the underside (bottom ~20%) much less.
            float weight = 0.35f + 0.65f * Math.max(0f, Math.min(1f, (0.85f - v) / 0.5f));
            for (int i = 0; i <= mw; i++) {
                float u = i / (float) mw;
                float a = u * 6.1f + v * 3.3f + seed;
                float bb = u * 3.7f - v * 5.2f + seed * 1.7f;
                float dx = (float) (Math.sin(a + t * 0.23f) + 0.6f * Math.sin(bb * 1.9f - t * 0.17f)) * amp * weight;
                float dy = (float) (Math.cos(bb + t * 0.19f) + 0.6f * Math.sin(a * 1.6f + t * 0.29f)) * amp * 0.8f * weight;
                // Edges puff out and in a little more than the middle.
                float edge = Math.abs(u - 0.5f) * 2f;
                float puff = (float) Math.sin(t * 0.21f + seed + u * 4f) * amp * 0.6f * edge;
                float x = r.left + (flip ? 1f - u : u) * w + dx + (u - 0.5f) * puff * (flip ? -1f : 1f);
                float y = r.top + v * h + dy - (1f - v) * puff * 0.4f;
                verts[k++] = x;
                verts[k++] = y;
            }
        }
    }

    /**
     * Mesh over one copy of a left-right tiling panorama; offsets depend on the
     * position within the panorama (whole numbers of waves per width), so copies
     * meet without a seam.
     */
    static void tiled(float[] verts, int mw, int mh, RectF r, float t, float amp) {
        int k = 0;
        float w = r.width();
        float h = r.height();
        double tau = Math.PI * 2;
        for (int j = 0; j <= mh; j++) {
            float v = j / (float) mh;
            float weight = 0.4f + 0.6f * Math.max(0f, Math.min(1f, (0.9f - v) / 0.5f));
            for (int i = 0; i <= mw; i++) {
                float u = i / (float) mw;
                double a = tau * (5 * u) + v * 3.0;
                double b = tau * (9 * u) - v * 4.0;
                float dx = (float) (Math.sin(a + t * 0.2f) + 0.6 * Math.sin(b - t * 0.15f)) * amp * weight;
                float dy = (float) (Math.cos(b + t * 0.17f) + 0.5 * Math.sin(a * 1.0 + t * 0.26f)) * amp * 0.8f * weight;
                // Keep the left and right edges where they are, so tiles still meet.
                float hold = (i == 0 || i == mw) ? 0f : 1f;
                verts[k++] = r.left + u * w + dx * hold;
                verts[k++] = r.top + v * h + dy;
            }
        }
    }
}
