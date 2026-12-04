package kr.weathermood.app;

import android.graphics.RectF;

/** Slowly churning mesh offsets that make a cloud picture billow and change shape. */
final class Billow {
    private Billow() {
    }

    /** Smooth value noise. */
    private static float noise(float x, float y) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        float fx = x - x0;
        float fy = y - y0;
        fx = fx * fx * (3f - 2f * fx);
        fy = fy * fy * (3f - 2f * fy);
        float a = lattice(x0, y0);
        float b = lattice(x0 + 1, y0);
        float c = lattice(x0, y0 + 1);
        float d = lattice(x0 + 1, y0 + 1);
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
    }

    private static float lattice(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535f;
    }

    /** The swirling flow's stream function, for things carried by it (smoke threads). */
    static float flow(float x, float y, float t) {
        return psi(x, y, t);
    }

    /** Stream function: big slow eddies plus weaker small ones (Kolmogorov-like falloff). */
    private static float psi(float x, float y, float t) {
        return noise(x * 1.2f + t * 0.1f, y * 1.2f - t * 0.06f)
                + 0.45f * noise(x * 2.6f - t * 0.18f, y * 2.6f + t * 0.12f + 7.1f)
                + 0.2f * noise(x * 5.5f + t * 0.3f + 3.3f, y * 5.5f - t * 0.2f);
    }

    /**
     * Fills {@code verts} for a (mw+1) x (mh+1) mesh over {@code r}, moving the
     * points along a curl-noise flow (swirling, like smoke) whose pattern is
     * carried downwind through the cloud, so it rolls and changes shape rather
     * than wobbling in place. {@code colors} (may be null) gets per-point alpha:
     * the outer parts thin out and fill in again over time.
     */
    static void mesh(float[] verts, int[] colors, int mw, int mh, RectF r, float t, float seed, boolean flip) {
        mesh(verts, colors, mw, mh, r, t, seed, flip, 0f, 0f);
    }

    /**
     * As above, and also {@code twist}: radians the middle has turned (the
     * outside less, so it winds into a vortex), {@code spread}: 0..1, how far
     * the mass has loosened outward (it also thins, unevenly).
     */
    static void mesh(float[] verts, int[] colors, int mw, int mh, RectF r, float t, float seed, boolean flip,
                     float twist, float spread) {
        mesh(verts, colors, mw, mh, r, t, seed, flip, twist, spread, 0f, 0f, 0f);
    }

    /**
     * As above, and a neighbouring mass at (nx, ny) pulling with {@code pull}
     * (0..1): the side facing it stretches toward it, so close masses reach
     * into each other and merge.
     */
    static void mesh(float[] verts, int[] colors, int mw, int mh, RectF r, float t, float seed, boolean flip,
                     float twist, float spread, float nx, float ny, float pull) {
        float w = r.width();
        float h = r.height();
        float amp = Math.min(w, h * 1.6f) * 0.2f;
        float e = 0.02f;
        int k = 0;
        int c = 0;
        for (int j = 0; j <= mh; j++) {
            float v = j / (float) mh;
            float weight = 0.35f + 0.65f * Math.max(0f, Math.min(1f, (0.9f - v) / 0.5f));
            for (int i = 0; i <= mw; i++) {
                float u = i / (float) mw;
                // Pseudo-advection: sample the flow where this point was, upwind.
                float px = u * 2.2f + seed - t * 0.07f;
                float py = v * 1.4f + seed * 0.37f;
                float dpdy = (psi(px, py + e, t) - psi(px, py - e, t)) / (2f * e);
                float dpdx = (psi(px + e, py, t) - psi(px - e, py, t)) / (2f * e);
                float dx = dpdy * amp * 0.25f * weight;
                float dy = -dpdx * amp * 0.18f * weight;
                float bx = (flip ? 1f - u : u) * w + (flip ? -dx : dx);
                float by = v * h + dy;
                // Vortex: rotate about the middle, the centre more than the rim.
                float ox = bx - w * 0.5f;
                float oy = (by - h * 0.55f) * 1.6f;
                float rad = (float) Math.sqrt(ox * ox + oy * oy) / (w * 0.5f);
                float ang = twist * (float) Math.pow(Math.max(0f, 1f - Math.min(1f, rad)), 1.4f);
                float ca = (float) Math.cos(ang);
                float sa = (float) Math.sin(ang);
                float rx = ox * ca - oy * sa;
                float ry = ox * sa + oy * ca;
                // Spread: loosen outward, unevenly.
                float loose = 1f + spread * (0.35f + 0.5f * noise(u * 3f + seed, v * 3f + t * 0.05f));
                float fx = r.left + w * 0.5f + rx * loose;
                float fy = r.top + h * 0.55f + ry / 1.6f * loose;
                if (pull > 0.001f) {
                    // Points on the side facing the neighbour reach toward it.
                    float tx = nx - (r.left + w * 0.5f);
                    float ty = ny - (r.top + h * 0.55f);
                    float tl = (float) Math.sqrt(tx * tx + ty * ty) + 1e-3f;
                    float face = (rx * tx + ry / 1.6f * ty) / (tl * (w * 0.5f));
                    float reach = Math.max(0f, face) * pull * Math.min(tl * 0.45f, w * 0.4f);
                    fx += tx / tl * reach;
                    fy += ty / tl * reach;
                }
                verts[k++] = fx;
                verts[k++] = fy;
                if (colors != null) {
                    float edge = Math.max(Math.abs(u - 0.5f) * 2f, 1f - v * 1.6f);
                    float thin = noise(px * 1.7f + 11f, py * 1.7f + t * 0.08f);
                    float a = 1f - Math.max(0f, edge - 0.55f) / 0.45f * (0.35f + 0.65f * thin);
                    // Spreading opens holes: the sky (photo) shows through.
                    a *= 1f - spread * Math.max(0f, Math.min(1f, (thin - 0.35f) / 0.35f)) * 0.9f;
                    int al = Math.max(0, Math.min(255, Math.round(a * 255f)));
                    colors[c++] = (al << 24) | 0xFFFFFF;
                }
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
