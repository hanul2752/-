package kr.weathermood.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** South Korea outline and the lon/lat to screen projection shared by the map views. */
final class KoreaMap {
    /** Frame of the mainland with Jeju and Ulleungdo drawn closer than they are (see {@link #adjust}). */
    static final double LON0 = 125.85, LON1 = 130.15, LAT0 = 33.7, LAT1 = 38.75;
    private static final double KX = Math.cos(Math.toRadians(36.0));
    private static List<double[][]> outline;

    final float scale;
    final float offX;
    final float offY;

    KoreaMap(float w, float h) {
        double spanX = (LON1 - LON0) * KX;
        double spanY = LAT1 - LAT0;
        scale = (float) Math.min(w / spanX, h / spanY);
        offX = (float) ((w - spanX * scale) / 2);
        offY = (float) ((h - spanY * scale) / 2);
    }

    /**
     * Where a real position is drawn: Jeju moves 0.6° north and Ulleungdo 1.15°
     * west, so the map can be larger. Everything else stays where it is.
     */
    static double[] adjust(double lon, double lat) {
        if (lat < 33.75 && lon > 125.9 && lon < 127.2) {
            return new double[]{lon, lat + 0.6};
        }
        if (lon > 130.5 && lat > 37.2 && lat < 37.8) {
            return new double[]{lon - 1.15, lat};
        }
        return new double[]{lon, lat};
    }

    /** Screen x, y of a real position (adjusted). */
    float[] xy(double lon, double lat) {
        double[] a = adjust(lon, lat);
        return new float[]{x(a[0]), y(a[1])};
    }

    float x(double lon) {
        return offX + (float) ((lon - LON0) * KX * scale);
    }

    float y(double lat) {
        return offY + (float) ((LAT1 - lat) * scale);
    }

    double lon(float x) {
        return LON0 + (x - offX) / (KX * scale);
    }

    double lat(float y) {
        return LAT1 - (y - offY) / scale;
    }

    static synchronized List<double[][]> outline(Context context) {
        if (outline != null) {
            return outline;
        }
        List<double[][]> out = new ArrayList<>();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(context.getAssets().open("kr-outline.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                if (line.startsWith("#") || line.trim().isEmpty()) {
                    continue;
                }
                String[] pts = line.trim().split(" ");
                double[][] poly = new double[pts.length][2];
                for (int i = 0; i < pts.length; i++) {
                    String[] xy = pts[i].split(",");
                    poly[i][0] = Double.parseDouble(xy[0]);
                    poly[i][1] = Double.parseDouble(xy[1]);
                }
                out.add(poly);
            }
        } catch (IOException | NumberFormatException e) {
            return Collections.emptyList();
        }
        outline = out;
        return out;
    }

    void drawOutline(Canvas canvas, List<double[][]> polys, Paint paint, Path path) {
        for (double[][] poly : polys) {
            path.reset();
            for (int i = 0; i < poly.length; i++) {
                float[] p = xy(poly[i][0], poly[i][1]);
                if (i == 0) {
                    path.moveTo(p[0], p[1]);
                } else {
                    path.lineTo(p[0], p[1]);
                }
            }
            path.close();
            canvas.drawPath(path, paint);
        }
    }
}
