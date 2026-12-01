package kr.weathermood.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.view.View;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Flowing wind map: city observations (VEC/WSD) are interpolated over the map
 * (inverse distance weighting) and particles drift along the field, leaving
 * fading trails.
 */
final class WindMapView extends View {
    private static final int GRID = 56;
    private final float d;
    private final List<double[][]> outline;
    private final Paint land = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fade = new Paint();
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
    private Bitmap trails;
    private Canvas trailCanvas;

    WindMapView(Context context) {
        super(context);
        d = context.getResources().getDisplayMetrics().density;
        outline = KoreaMap.outline(context);
        land.setColor(0x40FFFFFF);
        line.setStrokeWidth(1.6f * d);
        line.setStrokeCap(Paint.Cap.ROUND);
        fade.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        fade.setColor(0xEB000000);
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
            points.add(new double[]{c.optDouble("lon"), c.optDouble("lat"), uv[0], uv[1], c.optDouble("wsd")});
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
        if (trails != null) {
            trails.recycle();
            trails = null;
        }
        if (w > 0 && h > 0) {
            trails = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            trailCanvas = new Canvas(trails);
        }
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
        int n = Math.round(Math.min(900, getWidth() * getHeight() / (1100 * d * d)));
        px = new float[n];
        py = new float[n];
        age = new int[n];
        for (int k = 0; k < n; k++) {
            respawn(k);
            age[k] = random.nextInt(80);
        }
        if (trailCanvas != null) {
            trails.eraseColor(0);
        }
    }

    private void respawn(int k) {
        px[k] = random.nextFloat() * getWidth();
        py[k] = random.nextFloat() * getHeight();
        age[k] = 0;
    }

    private static int color(float speed) {
        if (speed < 2) {
            return 0xD0BFD9FF;
        } else if (speed < 5) {
            return 0xE07FE0C8;
        } else if (speed < 9) {
            return 0xF0F0E06A;
        } else if (speed < 14) {
            return 0xFFF59A4A;
        }
        return 0xFFF0545A;
    }

    private void step() {
        if (gu == null || trailCanvas == null) {
            return;
        }
        trailCanvas.drawPaint(fade);
        // 10 m/s crosses the map width in about 4 seconds at 60 frames per second.
        float k = getWidth() / 2400f;
        for (int p = 0; p < px.length; p++) {
            int i = Math.min(gw - 1, Math.max(0, (int) (px[p] * gw / getWidth())));
            int j = Math.min(gh - 1, Math.max(0, (int) (py[p] * gh / getHeight())));
            float u = gu[j * gw + i];
            float v = gv[j * gw + i];
            float nx = px[p] + u * k;
            float ny = py[p] - v * k;
            line.setColor(color((float) Math.hypot(u, v)));
            trailCanvas.drawLine(px[p], py[p], nx, ny, line);
            px[p] = nx;
            py[p] = ny;
            if (++age[p] > 90 || nx < 0 || ny < 0 || nx > getWidth() || ny > getHeight()) {
                respawn(p);
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (map == null) {
            return;
        }
        map.drawOutline(canvas, outline, land, path);
        step();
        if (trails != null) {
            canvas.drawBitmap(trails, 0, 0, null);
        }
        text.setTextSize(11 * getResources().getDisplayMetrics().scaledDensity);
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

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
    }
}
