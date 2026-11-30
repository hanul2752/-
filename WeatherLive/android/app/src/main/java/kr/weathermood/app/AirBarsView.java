package kr.weathermood.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import java.util.Locale;
import org.json.JSONObject;

/** Six pollutant rows: name, value with grade, and a bar split at the grade thresholds (환경부 기준). */
final class AirBarsView extends View {
    static final int[] COLORS = {0xFF4A90E2, 0xFF5CC85C, 0xFFF5C242, 0xFFE5534B};
    static final String[] GRADES = {"좋음", "보통", "나쁨", "매우나쁨"};

    static final class Item {
        final String name;
        final String field;
        final double[] limits; // upper limits of 좋음, 보통, 나쁨
        final String format;

        Item(String name, String field, double[] limits, String format) {
            this.name = name;
            this.field = field;
            this.limits = limits;
            this.format = format;
        }
    }

    static final Item[] ITEMS = {
        new Item("미세먼지 PM10", "pm10Value", new double[]{30, 80, 150}, "%.0f"),
        new Item("초미세먼지 PM2.5", "pm25Value", new double[]{15, 35, 75}, "%.0f"),
        new Item("오존 O3", "o3Value", new double[]{0.030, 0.090, 0.150}, "%.3f"),
        new Item("이산화질소 NO2", "no2Value", new double[]{0.030, 0.060, 0.200}, "%.3f"),
        new Item("일산화탄소 CO", "coValue", new double[]{2.0, 9.0, 15.0}, "%.1f"),
        new Item("아황산가스 SO2", "so2Value", new double[]{0.020, 0.050, 0.150}, "%.3f"),
    };

    private static final float ROW = 66;
    private final float d;
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private JSONObject air;

    AirBarsView(Context context) {
        super(context);
        d = context.getResources().getDisplayMetrics().density;
    }

    void setAir(JSONObject air) {
        this.air = air;
        invalidate();
    }

    /** Grade index 0..3 for a value, or -1 when missing. */
    static int grade(Item item, double v) {
        if (Double.isNaN(v) || v < 0) {
            return -1;
        }
        for (int i = 0; i < item.limits.length; i++) {
            if (v <= item.limits[i]) {
                return i;
            }
        }
        return 3;
    }

    static double value(JSONObject air, String field) {
        if (air == null) {
            return Double.NaN;
        }
        try {
            return Double.parseDouble(air.optString(field, "-"));
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), Math.round(ITEMS.length * ROW * d));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float pad = 12 * d;
        float sp = getResources().getDisplayMetrics().scaledDensity;
        for (int r = 0; r < ITEMS.length; r++) {
            Item item = ITEMS[r];
            float top = r * ROW * d;
            double v = value(air, item.field);
            int g = grade(item, v);
            text.setTextSize(15 * sp);
            text.setColor(HourlyChartView.TEXT);
            text.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(item.name, pad, top + 22 * d, text);
            text.setTextAlign(Paint.Align.RIGHT);
            String label = g < 0 ? "-" : GRADES[g] + " " + String.format(Locale.KOREA, item.format, v);
            text.setColor(g < 0 ? HourlyChartView.MUTED : HourlyChartView.TEXT);
            canvas.drawText(label, w - pad, top + 22 * d, text);
            if (g >= 0) {
                bar.setColor(COLORS[g]);
                canvas.drawCircle(w - pad - text.measureText(label) - 9 * d, top + 17 * d, 5 * d, bar);
            }
            // Four segments, each a quarter of the width, value placed inside its grade segment.
            float x0 = pad;
            float span = (w - 2 * pad) / 4f;
            float by = top + 32 * d;
            for (int s = 0; s < 4; s++) {
                bar.setColor(0x33FFFFFF);
                rect.set(x0 + s * span + d, by, x0 + (s + 1) * span - d, by + 7 * d);
                canvas.drawRoundRect(rect, 3 * d, 3 * d, bar);
            }
            if (g >= 0) {
                double lo = g == 0 ? 0 : item.limits[g - 1];
                double hi = g < 3 ? item.limits[g] : item.limits[2] * 2;
                float frac = (float) Math.min(1, Math.max(0.04, (v - lo) / (hi - lo)));
                bar.setColor(COLORS[g]);
                for (int s = 0; s <= g; s++) {
                    float end = s < g ? x0 + (s + 1) * span - d : x0 + s * span + span * frac;
                    rect.set(x0 + s * span + d, by, end, by + 7 * d);
                    canvas.drawRoundRect(rect, 3 * d, 3 * d, bar);
                }
            }
            text.setTextSize(11 * sp);
            text.setColor(HourlyChartView.MUTED);
            text.setTextAlign(Paint.Align.CENTER);
            for (int s = 0; s < 3; s++) {
                canvas.drawText(String.format(Locale.KOREA, item.format, item.limits[s]), x0 + (s + 1) * span, by + 22 * d, text);
            }
        }
    }
}
