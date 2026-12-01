package kr.weathermood.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Weekly table: per day the date, morning and afternoon sky with rain chance, and high/low lines. */
final class WeeklyChartView extends View {
    private static final int TEXT = HourlyChartView.TEXT;
    private static final int MUTED = HourlyChartView.MUTED;
    private static final int RAIN = HourlyChartView.RAIN;
    private static final int HIGH = 0xFFF0D9A0;
    private static final int LOW = HourlyChartView.LINE;
    private static final String[] NAMES = {"월", "화", "수", "목", "금", "토", "일"};
    // Row tops in dp.
    private static final float DATE = 0, HALF = 30, ICON = 52, SKY = 92, POP = 128, GRAPH = 150, END = 320;

    private final float d;
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint divider = new Paint();
    private final Path path = new Path();
    private final List<WeeklyDays.Day> days = new ArrayList<>();
    private final List<EffectIcon[]> icons = new ArrayList<>();
    private LocalDate today = LocalDate.now(KmaLogic.KST);
    private double top;
    private double bottom;

    WeeklyChartView(Context context) {
        super(context);
        d = context.getResources().getDisplayMetrics().density;
        text.setTextAlign(Paint.Align.CENTER);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(1.5f * d);
        divider.setColor(0x26FFFFFF);
        dot.setColor(-1);
    }

    void setDays(List<WeeklyDays.Day> list, LocalDate todayDate) {
        days.clear();
        days.addAll(list);
        today = todayDate;
        icons.clear();
        top = -Double.MAX_VALUE;
        bottom = Double.MAX_VALUE;
        int s = Math.round(32 * d);
        for (WeeklyDays.Day day : days) {
            icons.add(new EffectIcon[]{new EffectIcon(day.amIcon, TEXT, s), new EffectIcon(day.pmIcon, TEXT, s)});
            if (!Double.isNaN(day.max)) {
                top = Math.max(top, day.max);
                bottom = Math.min(bottom, day.max);
            }
            if (!Double.isNaN(day.min)) {
                top = Math.max(top, day.min);
                bottom = Math.min(bottom, day.min);
            }
        }
        requestLayout();
        invalidate();
    }

    private float columnWidth() {
        return 104 * d;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(Math.round(Math.max(1, days.size()) * columnWidth()), Math.round(END * d));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cw = columnWidth();
        for (int i = 0; i < days.size(); i++) {
            WeeklyDays.Day day = days.get(i);
            float x0 = i * cw;
            float cx = x0 + cw / 2;
            if (i > 0) {
                canvas.drawLine(x0, 4 * d, x0, (END - 4) * d, divider);
            }
            long offset = day.date.toEpochDay() - today.toEpochDay();
            String label = offset == 0 ? "오늘" : offset == 1 ? "내일" : day.date.getMonthValue() + "/" + day.date.getDayOfMonth();
            String name = NAMES[day.date.getDayOfWeek().getValue() - 1];
            int dayColor = day.date.getDayOfWeek().getValue() == 7 ? 0xFFFF9A8A : day.date.getDayOfWeek().getValue() == 6 ? 0xFF9AC4FF : TEXT;
            draw(canvas, label + " " + name, cx, (DATE + 20) * d, 16, dayColor);
            for (int half = 0; half < 2; half++) {
                float hx = x0 + cw * (half == 0 ? 0.27f : 0.73f);
                draw(canvas, half == 0 ? "오전" : "오후", hx, (HALF + 16) * d, 12, MUTED);
                EffectIcon icon = icons.get(i)[half];
                int s = Math.round(32 * d);
                icon.setBounds(Math.round(hx - s / 2f), Math.round(ICON * d), Math.round(hx + s / 2f), Math.round(ICON * d) + s);
                icon.draw(canvas);
                String sky = half == 0 ? day.amText : day.pmText;
                drawSky(canvas, sky, hx, (SKY + 12) * d);
                int pop = half == 0 ? day.amPop : day.pmPop;
                draw(canvas, pop >= 0 ? pop + "%" : "", hx, (POP + 14) * d, 12, RAIN);
            }
        }
        drawLine(canvas, true);
        drawLine(canvas, false);
    }

    private void drawLine(Canvas canvas, boolean high) {
        float cw = columnWidth();
        path.reset();
        boolean started = false;
        line.setColor(high ? HIGH : LOW);
        for (int i = 0; i < days.size(); i++) {
            double t = high ? days.get(i).max : days.get(i).min;
            if (Double.isNaN(t)) {
                continue;
            }
            float cx = i * cw + cw / 2;
            float y = y(t);
            if (!started) {
                path.moveTo(cx, y);
                started = true;
            } else {
                path.lineTo(cx, y);
            }
            canvas.drawCircle(cx, y, 3 * d, dot);
            draw(canvas, Math.round(t) + "°", cx, high ? y - 9 * d : y + 22 * d, 17, high ? HIGH : LOW);
        }
        canvas.drawPath(path, line);
    }

    private float y(double t) {
        float hi = (GRAPH + 30) * d;
        float lo = (END - 34) * d;
        if (top - bottom < 0.5) {
            return (hi + lo) / 2;
        }
        return (float) (lo - (t - bottom) / (top - bottom) * (lo - hi));
    }

    /** Sky text, split in two lines when long ("흐리고 한때 비"). */
    private void drawSky(Canvas canvas, String s, float x, float y) {
        if (s.length() <= 5) {
            draw(canvas, s, x, y, 12, TEXT);
            return;
        }
        int cut = s.indexOf(' ');
        if (cut < 0) {
            cut = s.length() / 2;
        }
        draw(canvas, s.substring(0, cut).trim(), x, y - 7 * d, 11, TEXT);
        draw(canvas, s.substring(cut).trim(), x, y + 7 * d, 11, TEXT);
    }

    private void draw(Canvas canvas, String s, float x, float y, float sp, int color) {
        text.setTextSize(sp * Settings.textScale(Settings.get(getContext())) * getResources().getDisplayMetrics().scaledDensity);
        text.setColor(color);
        canvas.drawText(s, x, y, text);
    }
}
