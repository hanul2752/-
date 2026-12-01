package kr.weathermood.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Hourly forecast table: one column per hour with date, time, icon, sky text,
 * a temperature line, precipitation chance and amount, humidity and wind.
 * With labels=true it draws only the fixed row titles on the left.
 */
final class HourlyChartView extends View {
    static final int TEXT = -1182470;
    static final int MUTED = -5983290;
    static final int RAIN = 0xFFE3C35A;
    static final int LINE = 0xFF9DB8E0;
    private static final String[] DAYS = {"월", "화", "수", "목", "금", "토", "일"};
    private static final String[] DIRS = {"북", "북동", "동", "남동", "남", "남서", "서", "북서"};
    // Row tops in dp.
    private static final float DATE = 0, TIME = 36, ICON = 70, SKY = 112, GRAPH = 138, POP = 232, PCP = 258, REH = 284, WSD = 310, VEC = 336, END = 364;

    private final boolean labels;
    private final float d;
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint band = new Paint();
    private final Path path = new Path();
    private final List<JSONObject> hours = new ArrayList<>();
    private final List<EffectIcon> icons = new ArrayList<>();
    private String today = "";
    private float min;
    private float max;

    HourlyChartView(Context context, boolean labels) {
        super(context);
        this.labels = labels;
        this.d = context.getResources().getDisplayMetrics().density;
        text.setTextAlign(Paint.Align.CENTER);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(1.5f * d);
        line.setColor(LINE);
        dot.setColor(-1);
        band.setColor(0x22FFFFFF);
    }

    static float height(float density) {
        return END * density;
    }

    float columnWidth() {
        return 64 * d;
    }

    void setHours(JSONArray all, String nowStamp, String todayDate) {
        hours.clear();
        icons.clear();
        today = todayDate;
        min = Float.MAX_VALUE;
        max = -Float.MAX_VALUE;
        for (int i = 0; all != null && i < all.length(); i++) {
            JSONObject h = all.optJSONObject(i);
            if (h == null || h.optString("t").compareTo(nowStamp) < 0 || !h.has("TMP")) {
                continue;
            }
            hours.add(h);
            float t = (float) h.optDouble("TMP");
            min = Math.min(min, t);
            max = Math.max(max, t);
            icons.add(new EffectIcon(ForecastRepository.icon(h), TEXT, Math.round(30 * d)));
        }
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = labels ? Math.round(64 * d) : Math.round(Math.max(1, hours.size()) * columnWidth());
        setMeasuredDimension(w, Math.round(END * d));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (labels) {
            drawLabels(canvas);
            return;
        }
        float cw = columnWidth();
        for (int i = 0; i < hours.size(); i++) {
            canvas.drawRect(i * cw + 2 * d, POP * d, (i + 1) * cw - 2 * d, (END - 2) * d, band);
        }
        path.reset();
        for (int i = 0; i < hours.size(); i++) {
            JSONObject h = hours.get(i);
            float cx = i * cw + cw / 2;
            String stamp = h.optString("t");
            String date = stamp.substring(0, 8);
            if (i == 0 || !date.equals(hours.get(i - 1).optString("t").substring(0, 8))) {
                drawDate(canvas, cx, date);
            }
            draw(canvas, stamp.substring(8, 10), cx, (TIME + 24) * d, 22, TEXT, false);
            EffectIcon icon = icons.get(i);
            int s = Math.round(30 * d);
            icon.setBounds(Math.round(cx - s / 2f), Math.round((ICON + 4) * d), Math.round(cx + s / 2f), Math.round((ICON + 4) * d) + s);
            icon.draw(canvas);
            draw(canvas, ForecastRepository.describe(h), cx, (SKY + 16) * d, 12, TEXT, false);
            float y = tempY((float) h.optDouble("TMP"));
            if (i == 0) {
                path.moveTo(cx, y);
            } else {
                path.lineTo(cx, y);
            }
            draw(canvas, Math.round(h.optDouble("TMP")) + "°", cx, y - 8 * d, 17, LINE, false);
            draw(canvas, h.optInt("POP") + "%", cx, (POP + 18) * d, 14, RAIN, false);
            draw(canvas, amount(h.optString("PCP")), cx, (PCP + 18) * d, 13, TEXT, false);
            draw(canvas, h.has("REH") ? h.optInt("REH") + "%" : "-", cx, (REH + 18) * d, 13, TEXT, false);
            draw(canvas, h.has("WSD") ? String.format(Locale.KOREA, "%.1fm/s", h.optDouble("WSD")) : "-", cx, (WSD + 18) * d, 13, TEXT, false);
            draw(canvas, h.has("VEC") ? direction(h.optDouble("VEC")) : "-", cx, (VEC + 18) * d, 13, TEXT, false);
        }
        canvas.drawPath(path, line);
        for (int i = 0; i < hours.size(); i++) {
            canvas.drawCircle(i * cw + cw / 2, tempY((float) hours.get(i).optDouble("TMP")), 3 * d, dot);
        }
    }

    private void drawLabels(Canvas canvas) {
        float cx = 32 * d;
        draw(canvas, "날짜", cx, (DATE + 24) * d, 14, TEXT, false);
        draw(canvas, "시간", cx, (TIME + 22) * d, 14, TEXT, false);
        draw(canvas, "날씨", cx, (ICON + 30) * d, 14, TEXT, false);
        draw(canvas, "기온", cx, (GRAPH + 50) * d, 14, TEXT, false);
        draw(canvas, "강수확률", cx, (POP + 18) * d, 12, TEXT, false);
        draw(canvas, "강수량", cx, (PCP + 18) * d, 12, TEXT, false);
        draw(canvas, "습도", cx, (REH + 18) * d, 12, TEXT, false);
        draw(canvas, "풍속", cx, (WSD + 18) * d, 12, TEXT, false);
        draw(canvas, "풍향", cx, (VEC + 18) * d, 12, TEXT, false);
    }

    private void drawDate(Canvas canvas, float cx, String date) {
        LocalDate day = LocalDate.parse(date, DateTimeFormatter.BASIC_ISO_DATE);
        String name = DAYS[day.getDayOfWeek().getValue() - 1];
        String when = date.equals(today) ? "오늘" : date.equals(LocalDate.parse(today, DateTimeFormatter.BASIC_ISO_DATE).plusDays(1).format(DateTimeFormatter.BASIC_ISO_DATE)) ? "내일" : "";
        draw(canvas, "(" + name + ") " + when, cx, (DATE + 13) * d, 11, MUTED, false);
        draw(canvas, day.getMonthValue() + "/" + day.getDayOfMonth(), cx, (DATE + 30) * d, 14, TEXT, false);
    }

    private float tempY(float t) {
        float top = (GRAPH + 30) * d;
        float bottom = (POP - 12) * d;
        if (max - min < 0.5f) {
            return (top + bottom) / 2;
        }
        return bottom - (t - min) / (max - min) * (bottom - top);
    }

    private void draw(Canvas canvas, String s, float x, float y, float sp, int color, boolean bold) {
        text.setTextSize(sp * Settings.textScale(Settings.get(getContext())) * getResources().getDisplayMetrics().scaledDensity);
        text.setColor(color);
        text.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        canvas.drawText(s, x, y, text);
    }

    private static String amount(String pcp) {
        if (pcp == null || pcp.isEmpty() || pcp.equals("강수없음")) {
            return "0.0mm";
        }
        return pcp.replace("미만", "↓");
    }

    static String direction(double degrees) {
        int index = (int) Math.floor(((degrees % 360 + 360) % 360 + 22.5d) / 45.0d) % 8;
        return DIRS[index];
    }
}
