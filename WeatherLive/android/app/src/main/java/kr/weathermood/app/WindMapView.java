package kr.weathermood.app;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Flowing wind map: city observations (VEC/WSD) are interpolated over the map
 * (inverse distance weighting) and particles drift along the field, each
 * drawing its recent path as a tapered, shadowed streak.
 */
final class WindMapView extends View {
    private static final int GRID = 56;
    private final float d;
    private final List<double[][]> outline;
    private final Paint land = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Random random = new Random();
    /** lon, lat, u (east m/s), v (north m/s), speed. */
    private final List<double[]> points = new ArrayList<>();
    private final List<String> names = new ArrayList<>();
    private KoreaMap map;
    private float[] gu;
    private float[] gv;
    private int gw;
    private int gh;
    private float[] px;
    private float[] py;
    private int[] age;

    WindMapView(Context context) {
        super(context);
        d = context.getResources().getDisplayMetrics().density;
        outline = KoreaMap.outline(context);
        land.setColor(0x40FFFFFF);
        line.setStrokeWidth(1.6f * d);
        line.setStrokeCap(Paint.Cap.ROUND);
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(HourlyChartView.TEXT);
        text.setShadowLayer(3 * d, 0, d, 0xA0000000);
    }

    /** Cities from national.json; returns the number with wind data. */
    int setCities(JSONArray list) {
        points.clear();
        names.clear();
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject c = list.optJSONObject(i);
            if (c == null || !c.has("vec") || !c.has("wsd")) {
                continue;
            }
            double[] uv = uv(c.optDouble("vec"), c.optDouble("wsd"));
            double[] at = KoreaMap.adjust(c.optDouble("lon"), c.optDouble("lat"));
            points.add(new double[]{at[0], at[1], uv[0], uv[1], c.optDouble("wsd")});
            names.add(c.optString("name"));
        }
        buildField();
        return points.size();
    }

    /** Meteorological direction (where the wind comes from, clockwise from north) to east/north components. */
    static double[] uv(double vec, double wsd) {
        double r = Math.toRadians(vec);
        return new double[]{-wsd * Math.sin(r), -wsd * Math.cos(r)};
    }

    /** Inverse-distance weighted wind at a point (power 2, in km-ish units). */
    static double[] interpolate(List<double[]> pts, double lon, double lat) {
        double su = 0;
        double sv = 0;
        double sw = 0;
        double kx = Math.cos(Math.toRadians(lat));
        for (double[] p : pts) {
            double dx = (lon - p[0]) * kx;
            double dy = lat - p[1];
            double dist2 = dx * dx + dy * dy;
            if (dist2 < 1e-6) {
                return new double[]{p[2], p[3]};
            }
            double w = 1 / dist2;
            su += p[2] * w;
            sv += p[3] * w;
            sw += w;
        }
        return sw == 0 ? new double[]{0, 0} : new double[]{su / sw, sv / sw};
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        map = new KoreaMap(w, h);
        buildField();
    }

    private void buildField() {
        if (map == null || getWidth() == 0 || points.isEmpty()) {
            gu = null;
            return;
        }
        gw = GRID;
        gh = Math.max(2, Math.round(GRID * getHeight() / (float) getWidth()));
        gu = new float[gw * gh];
        gv = new float[gw * gh];
        for (int j = 0; j < gh; j++) {
            for (int i = 0; i < gw; i++) {
                float x = (i + 0.5f) * getWidth() / gw;
                float y = (j + 0.5f) * getHeight() / gh;
                double[] uv = interpolate(points, map.lon(x), map.lat(y));
                gu[j * gw + i] = (float) uv[0];
                gv[j * gw + i] = (float) uv[1];
            }
        }
        spacing = 3.2f * d;
        int n = Math.round(Math.min(520, getWidth() * getHeight() / (850 * d * d)));
        px = new float[n];
        py = new float[n];
        age = new int[n];
        life = new int[n];
        hist = new float[n][TAIL * 2];
        head = new int[n];
        len = new int[n];
        speed = new float[n];
        for (int k = 0; k < n; k++) {
            respawn(k);
            age[k] = random.nextInt(life[k]);
        }
        for (int c = 0; c < COLORS.length * LEVELS; c++) {
            for (int t = 0; t < TAIL; t++) {
                buckets[c][t] = new float[n * 4];
            }
            tips[c] = new float[n * 2];
        }
    }

    private void respawn(int k) {
        px[k] = random.nextFloat() * getWidth();
        py[k] = random.nextFloat() * getHeight();
        age[k] = 0;
        life[k] = 120 + random.nextInt(80);
        len[k] = 0;
    }

    private static final int TAIL = 34;
    /** Distance between recorded tail points. */
    private float spacing;
    private static final int[] COLORS = {0xFFBFD9FF, 0xFF7FE0C8, 0xFFF0E06A, 0xFFF59A4A, 0xFFF0545A};
    private int[] life;
    /** Last TAIL positions per particle (ring buffer), newest at head. */
    private float[][] hist;
    private int[] head;
    private int[] len;
    private float[] speed;
    /** Fade steps: a streak fades in when born and out at the end of its life, all of it at once. */
    private static final int LEVELS = 4;
    private static final int FADE_IN = 24;
    private static final int FADE_OUT = 40;
    private final float[][][] buckets = new float[COLORS.length * LEVELS][TAIL][];
    private final int[][] counts = new int[COLORS.length * LEVELS][TAIL];
    private final float[][] tips = new float[COLORS.length * LEVELS][];
    private final int[] tipCounts = new int[COLORS.length * LEVELS];

    /** 0 (invisible) .. LEVELS (full) from the particle's age. */
    private int fadeLevel(int p) {
        float in = Math.min(1f, age[p] / (float) FADE_IN);
        float out = Math.min(1f, (life[p] - age[p]) / (float) FADE_OUT);
        return Math.round(Math.max(0f, Math.min(in, out)) * LEVELS);
    }

    private static int colorIndex(float speed) {
        return speed < 2 ? 0 : speed < 5 ? 1 : speed < 9 ? 2 : speed < 14 ? 3 : 4;
    }

    /** Bilinear wind at a screen point, for smooth curved paths. */
    private void wind(float x, float y, float[] out) {
        float fx = Math.max(0, Math.min(gw - 1.001f, x * gw / getWidth() - 0.5f));
        float fy = Math.max(0, Math.min(gh - 1.001f, y * gh / getHeight() - 0.5f));
        int i = (int) fx;
        int j = (int) fy;
        float tx = fx - i;
        float ty = fy - j;
        int a = j * gw + i;
        int b = a + 1;
        int c = a + gw;
        int e = c + 1;
        out[0] = (gu[a] * (1 - tx) + gu[b] * tx) * (1 - ty) + (gu[c] * (1 - tx) + gu[e] * tx) * ty;
        out[1] = (gv[a] * (1 - tx) + gv[b] * tx) * (1 - ty) + (gv[c] * (1 - tx) + gv[e] * tx) * ty;
    }

    private final float[] uvTmp = new float[2];

    private void step() {
        // 10 m/s crosses the map width in about 4 seconds at 60 frames per second.
        float k = getWidth() / 2400f;
        for (int p = 0; p < px.length; p++) {
            if (age[p] >= life[p]) {
                // Fully faded out: start again elsewhere (invisible, so no jump).
                respawn(p);
                continue;
            }
            if ((px[p] < 0 || py[p] < 0 || px[p] > getWidth() || py[p] > getHeight()) && life[p] - age[p] > FADE_OUT) {
                // Leaving the map: start the normal fade-out now, so it dims gradually instead of being cut.
                life[p] = age[p] + FADE_OUT;
            }
            age[p]++;
            wind(px[p], py[p], uvTmp);
            float sp = (float) Math.hypot(uvTmp[0], uvTmp[1]);
            speed[p] = sp;
            // Light air still drifts visibly; direction always follows the field.
            float boost = sp > 0.01f ? Math.max(sp, 1.6f) / sp : 0;
            px[p] += uvTmp[0] * k * boost;
            py[p] -= uvTmp[1] * k * boost;
            // Tail points are spaced by distance, not by frame, so slow wind keeps a long tail.
            int prev = (head[p] - 1 + TAIL) % TAIL;
            if (len[p] < 2 || Math.hypot(px[p] - hist[p][prev * 2], py[p] - hist[p][prev * 2 + 1]) >= spacing) {
                head[p] = (head[p] + 1) % TAIL;
                len[p] = Math.min(TAIL, len[p] + 1);
            }
            hist[p][head[p] * 2] = px[p];
            hist[p][head[p] * 2 + 1] = py[p];
        }
    }

    /**
     * Each particle's recent path drawn as segments that taper from a thick,
     * bright head to a thin, clear tail, over a soft offset shadow, with a
     * light tip: the streaks read as lifted above the map.
     */
    private void drawTrails(Canvas canvas) {
        for (int c = 0; c < COLORS.length * LEVELS; c++) {
            java.util.Arrays.fill(counts[c], 0);
            tipCounts[c] = 0;
        }
        for (int p = 0; p < px.length; p++) {
            int level = fadeLevel(p);
            if (level == 0) {
                continue;
            }
            int c = colorIndex(speed[p]) * LEVELS + (level - 1);
            for (int t = 0; t + 1 < len[p]; t++) {
                int i0 = ((head[p] - t) % TAIL + TAIL) % TAIL;
                int i1 = ((head[p] - t - 1) % TAIL + TAIL) % TAIL;
                float[] b = buckets[c][t];
                int n = counts[c][t];
                b[n] = hist[p][i0 * 2];
                b[n + 1] = hist[p][i0 * 2 + 1];
                b[n + 2] = hist[p][i1 * 2];
                b[n + 3] = hist[p][i1 * 2 + 1];
                counts[c][t] = n + 4;
            }
            if (len[p] > 1) {
                int n = tipCounts[c];
                tips[c][n] = px[p];
                tips[c][n + 1] = py[p];
                tipCounts[c] = n + 2;
            }
        }
        line.setStrokeCap(Paint.Cap.BUTT);
        float sx = 0.9f * d;
        float sy = 1.4f * d;
        canvas.save();
        canvas.translate(sx, sy);
        for (int t = 0; t < TAIL / 2; t++) {
            float f = 1 - t / (float) (TAIL - 1);
            line.setStrokeWidth((0.8f + 3.2f * f) * d);
            for (int c = 0; c < COLORS.length * LEVELS; c++) {
                if (counts[c][t] > 0) {
                    float fade = (c % LEVELS + 1) / (float) LEVELS;
                    line.setColor(Color.argb(Math.round(70 * f * f * fade), 0, 0, 0));
                    canvas.drawLines(buckets[c][t], 0, counts[c][t], line);
                }
            }
        }
        canvas.restore();
        for (int t = TAIL - 2; t >= 0; t--) {
            float f = 1 - t / (float) (TAIL - 1);
            line.setStrokeWidth((0.5f + 2.3f * f * f) * d);
            float base = 235 * (float) Math.pow(f, 1.6);
            for (int c = 0; c < COLORS.length * LEVELS; c++) {
                if (counts[c][t] > 0) {
                    float fade = (c % LEVELS + 1) / (float) LEVELS;
                    line.setColor((COLORS[c / LEVELS] & 0x00FFFFFF) | (Math.round(base * fade) << 24));
                    canvas.drawLines(buckets[c][t], 0, counts[c][t], line);
                }
            }
        }
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeWidth(2.4f * d);
        for (int c = 0; c < COLORS.length * LEVELS; c++) {
            if (tipCounts[c] > 0) {
                float fade = (c % LEVELS + 1) / (float) LEVELS;
                int tip = blendWhite(COLORS[c / LEVELS]);
                line.setColor((tip & 0x00FFFFFF) | (Math.round(0xF0 * fade) << 24));
                canvas.drawPoints(tips[c], 0, tipCounts[c], line);
            }
        }
    }

    private static int blendWhite(int c) {
        int r = (((c >> 16) & 0xFF) + 255 * 2) / 3;
        int g = (((c >> 8) & 0xFF) + 255 * 2) / 3;
        int b = ((c & 0xFF) + 255 * 2) / 3;
        return 0xF0000000 | (r << 16) | (g << 8) | b;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (map == null) {
            return;
        }
        map.drawOutline(canvas, outline, land, path);
        if (gu != null) {
            step();
            drawTrails(canvas);
        }
        text.setTextSize(13 * getResources().getDisplayMetrics().scaledDensity);
        for (int i = 0; i < points.size(); i++) {
            double[] p = points.get(i);
            float x = map.x(p[0]);
            float y = map.y(p[1]);
            canvas.drawText(names.get(i) + " " + String.format(Locale.KOREA, "%.0f", p[4]), x, y + 4 * d, text);
        }
        if (isAttachedToWindow() && gu != null) {
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        invalidate();
    }
}
