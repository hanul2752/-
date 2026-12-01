package kr.weathermood.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** South Korea outline with a small card (name, icon, temperature) per city. */
final class NationalMapView extends View {
    private final float d;
    private final List<double[][]> outline;
    private final Paint land = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint card = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final List<JSONObject> cities = new ArrayList<>();
    private final List<EffectIcon> icons = new ArrayList<>();

    NationalMapView(Context context) {
        super(context);
        d = context.getResources().getDisplayMetrics().density;
        land.setColor(0x40FFFFFF);
        card.setColor(0xCC10161F);
        text.setTextAlign(Paint.Align.CENTER);
        outline = KoreaMap.outline(context);
    }

    void setCities(JSONArray list) {
        cities.clear();
        icons.clear();
        int s = Math.round(30 * d);
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject c = list.optJSONObject(i);
            if (c != null) {
                cities.add(c);
                icons.add(new EffectIcon(NationalRepository.icon(c), HourlyChartView.TEXT, s));
            }
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        KoreaMap f = new KoreaMap(getWidth(), getHeight());
        f.drawOutline(canvas, outline, land, path);
        // Smaller cards on narrow screens such as a folded cover screen.
        float k = Math.max(0.8f, Math.min(1.0f, getWidth() / (440 * d)));
        float cw = 54 * d * k;
        float ch = 64 * d * k;
        float[][] pos = layout(f, cw, ch);
        float sp = getResources().getDisplayMetrics().scaledDensity * k;
        for (int i = 0; i < cities.size(); i++) {
            JSONObject c = cities.get(i);
            float cx = pos[i][0];
            float top = pos[i][1] - ch / 2;
            rect.set(cx - cw / 2, top, cx + cw / 2, top + ch);
            canvas.drawRoundRect(rect, 8 * d, 8 * d, card);
            text.setTextSize(13 * sp);
            text.setColor(HourlyChartView.TEXT);
            canvas.drawText(c.optString("name"), cx, top + 15 * d * k, text);
            EffectIcon icon = icons.get(i);
            int s = Math.round(24 * d * k);
            int iconTop = Math.round(top + 19 * d * k);
            icon.setBounds(Math.round(cx - s / 2f), iconTop, Math.round(cx + s / 2f), iconTop + s);
            icon.draw(canvas);
            text.setTextSize(15 * sp);
            text.setColor(0xFFF0D9A0);
            canvas.drawText(c.has("temp") ? String.format(Locale.KOREA, "%.1f°", c.optDouble("temp")) : "-", cx, top + 59 * d * k, text);
        }
    }

    /** City card centres, nudged apart so cards do not overlap. */
    private float[][] layout(KoreaMap f, float cw, float ch) {
        int n = cities.size();
        float[][] p = new float[n][2];
        for (int i = 0; i < n; i++) {
            p[i] = f.xy(cities.get(i).optDouble("lon"), cities.get(i).optDouble("lat"));
        }
        float gap = 4 * d;
        for (int iter = 0; iter < 80; iter++) {
            boolean moved = false;
            for (int i = 0; i < n; i++) {
                for (int j = i + 1; j < n; j++) {
                    float dx = p[j][0] - p[i][0];
                    float dy = p[j][1] - p[i][1];
                    float ox = cw + gap - Math.abs(dx);
                    float oy = ch + gap - Math.abs(dy);
                    if (ox > 0 && oy > 0) {
                        moved = true;
                        if (ox < oy) {
                            float m = ox / 2 * (dx >= 0 ? 1 : -1);
                            p[i][0] -= m;
                            p[j][0] += m;
                        } else {
                            float m = oy / 2 * (dy >= 0 ? 1 : -1);
                            p[i][1] -= m;
                            p[j][1] += m;
                        }
                    }
                }
            }
            for (float[] q : p) {
                q[0] = Math.max(cw / 2, Math.min(getWidth() - cw / 2, q[0]));
                q[1] = Math.max(ch / 2, Math.min(getHeight() - ch / 2, q[1]));
            }
            if (!moved) {
                break;
            }
        }
        return p;
    }
}
