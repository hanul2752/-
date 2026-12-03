package kr.weathermood.app;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.RemoteViews;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/** Rows of seven hours or seven days for the scrolling widgets (drag up and down for the next row). */
final class WidgetRows {
    static final int PER_ROW = 7;
    /** Hourly rows cover two days from now. */
    static final int MAX_HOURS = 49;
    private static final int[] LABEL = {R.id.c0_label, R.id.c1_label, R.id.c2_label, R.id.c3_label, R.id.c4_label, R.id.c5_label, R.id.c6_label};
    private static final int[] ICON = {R.id.c0_icon, R.id.c1_icon, R.id.c2_icon, R.id.c3_icon, R.id.c4_icon, R.id.c5_icon, R.id.c6_icon};
    private static final int[] TEMP = {R.id.c0_temp, R.id.c1_temp, R.id.c2_temp, R.id.c3_temp, R.id.c4_temp, R.id.c5_temp, R.id.c6_temp};
    private static final int[] POP = {R.id.c0_pop, R.id.c1_pop, R.id.c2_pop, R.id.c3_pop, R.id.c4_pop, R.id.c5_pop, R.id.c6_pop};
    /** Marks the percentage as the chance of rain (text-style umbrella, not the colour emoji). */
    static final String UMBRELLA = "\u2602\uFE0E";
    private static final int RAIN = 0xFF8EC3F5;
    private static final int SOFT = 0xFFB9C6D3;
    private static final int GOLD = 0xFFE8D29A;
    private static final int COLD = 0xFF8EC3F5;
    private static final Map<String, Bitmap> ICONS = new HashMap<>();

    private WidgetRows() {
    }

    static String nowStamp() {
        ZonedDateTime n = Instant.now().atZone(KmaLogic.KST);
        return KmaLogic.date(n) + n.format(DateTimeFormatter.ofPattern("HH")) + "00";
    }

    /** Forecast hours from now (at most two days), six per row. */
    static List<JSONObject[]> hourRows(JSONObject forecast, String nowStamp) {
        List<JSONObject> hours = new ArrayList<>();
        JSONArray list = forecast == null ? null : forecast.optJSONArray("hours");
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject h = list.optJSONObject(i);
            if (h != null && h.optString("t").compareTo(nowStamp) >= 0 && h.has("TMP") && hours.size() < MAX_HOURS) {
                hours.add(h);
            }
        }
        List<JSONObject[]> rows = new ArrayList<>();
        for (int i = 0; i < hours.size(); i += PER_ROW) {
            rows.add(hours.subList(i, Math.min(hours.size(), i + PER_ROW)).toArray(new JSONObject[0]));
        }
        return rows;
    }

    static List<WeeklyDays.Day[]> dayRows(List<WeeklyDays.Day> days) {
        List<WeeklyDays.Day[]> rows = new ArrayList<>();
        for (int i = 0; days != null && i < days.size(); i += PER_ROW) {
            rows.add(days.subList(i, Math.min(days.size(), i + PER_ROW)).toArray(new WeeklyDays.Day[0]));
        }
        return rows;
    }

    /** "지금", "16시", "내일 0시", "모레 6시" (a day word on midnight and on each row's first cell). */
    static String hourLabel(String stamp, String nowStamp, boolean firstOfRow) {
        if (stamp.equals(nowStamp)) {
            return "지금";
        }
        LocalDate today = LocalDate.parse(nowStamp.substring(0, 8), DateTimeFormatter.BASIC_ISO_DATE);
        LocalDate day = LocalDate.parse(stamp.substring(0, 8), DateTimeFormatter.BASIC_ISO_DATE);
        int hour = Integer.parseInt(stamp.substring(8, 10));
        long diff = day.toEpochDay() - today.toEpochDay();
        String word = diff == 0 ? "" : diff == 1 ? "내일 " : diff == 2 ? "모레 " : day.getDayOfMonth() + "일 ";
        return (hour == 0 || firstOfRow ? word : "") + hour + "시";
    }

    /** "12/2 화" on the first cell of a row and on the 1st of a month, "3 수" otherwise. */
    static String dayLabel(LocalDate date, LocalDate today, boolean firstOfRow) {
        String dow = date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.KOREA);
        if (date.equals(today)) {
            return "오늘";
        }
        return (firstOfRow || date.getDayOfMonth() == 1 ? date.getMonthValue() + "/" : "") + date.getDayOfMonth() + " " + dow;
    }

    static synchronized Bitmap icon(Context context, String name) {
        Bitmap b = ICONS.get(name);
        if (b == null) {
            int px = Math.round(28 * context.getResources().getDisplayMetrics().density);
            b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            EffectIcon icon = new EffectIcon(name, 0xFFEEF2F6, px);
            icon.setBounds(0, 0, px, px);
            icon.draw(new Canvas(b));
            ICONS.put(name, b);
        }
        return b;
    }

    private static void clearCell(RemoteViews v, int i) {
        v.setTextViewText(LABEL[i], "");
        v.setTextViewText(TEMP[i], "");
        v.setTextViewText(POP[i], "");
        v.setViewVisibility(ICON[i], View.INVISIBLE);
    }

    static RemoteViews hourRow(Context context, JSONObject[] row, String nowStamp) {
        RemoteViews v = new RemoteViews(context.getPackageName(), R.layout.widget_row6);
        for (int i = 0; i < PER_ROW; i++) {
            if (i >= row.length) {
                clearCell(v, i);
                continue;
            }
            JSONObject h = row[i];
            String t = h.optString("t");
            v.setTextViewText(LABEL[i], hourLabel(t, nowStamp, i == 0));
            v.setTextColor(LABEL[i], t.equals(nowStamp) ? GOLD : SOFT);
            v.setViewVisibility(ICON[i], View.VISIBLE);
            v.setImageViewBitmap(ICON[i], icon(context, ForecastRepository.icon(h)));
            v.setTextViewText(TEMP[i], Math.round(h.optDouble("TMP")) + "°");
            int pop = h.optInt("POP", 0);
            v.setTextViewText(POP[i], UMBRELLA + pop + "%");
            v.setTextColor(POP[i], pop >= 30 ? RAIN : SOFT);
        }
        v.setOnClickFillInIntent(R.id.row, new Intent());
        return v;
    }

    static RemoteViews dayRow(Context context, WeeklyDays.Day[] row, LocalDate today) {
        RemoteViews v = new RemoteViews(context.getPackageName(), R.layout.widget_row6);
        for (int i = 0; i < PER_ROW; i++) {
            if (i >= row.length) {
                clearCell(v, i);
                continue;
            }
            WeeklyDays.Day d = row[i];
            v.setTextViewText(LABEL[i], dayLabel(d.date, today, i == 0));
            v.setTextColor(LABEL[i], d.date.equals(today) ? GOLD : SOFT);
            v.setViewVisibility(ICON[i], View.VISIBLE);
            v.setImageViewBitmap(ICON[i], icon(context, d.pmIcon));
            SpannableStringBuilder sb = new SpannableStringBuilder();
            String lo = Double.isNaN(d.min) ? "-" : Math.round(d.min) + "°";
            sb.append(lo);
            sb.setSpan(new ForegroundColorSpan(COLD), 0, lo.length(), 0);
            sb.append(" ").append(Double.isNaN(d.max) ? "-" : Math.round(d.max) + "°");
            v.setTextViewText(TEMP[i], sb);
            v.setTextViewTextSize(TEMP[i], android.util.TypedValue.COMPLEX_UNIT_SP, 14);
            int pop = Math.max(d.amPop, d.pmPop);
            v.setTextViewText(POP[i], pop >= 0 ? UMBRELLA + pop + "%" : "");
            v.setTextColor(POP[i], pop >= 30 ? RAIN : SOFT);
        }
        v.setOnClickFillInIntent(R.id.row, new Intent());
        return v;
    }
}
