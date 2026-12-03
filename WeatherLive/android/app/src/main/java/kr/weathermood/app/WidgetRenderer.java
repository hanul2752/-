package kr.weathermood.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Draws a home screen widget as one image: a still frame of the current
 * weather effect, a dark scrim, then the current location's weather.
 */
final class WidgetRenderer {
    static final int SMALL = 0, MEDIUM = 1, LARGE = 2;
    private static final int TEXT = 0xFFEEF2F6;
    private static final int SOFT = 0xFFB9C6D3;
    private static final int GOLD = 0xFFE8D29A;
    private static final int RAIN = 0xFF8EC3F5;

    private final Context context;
    private final SharedPreferences prefs;
    private final float d;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    WidgetRenderer(Context context) {
        this.context = context;
        this.prefs = Settings.get(context);
        this.d = context.getResources().getDisplayMetrics().density;
        paint.setShadowLayer(2 * d, 0, d, 0x80000000);
    }

    /** The weather shown in every widget (current location). */
    static final class Data {
        String place = "현재 위치";
        double temp = Double.NaN;
        String sky = "";
        String icon = "sun";
        JSONObject range;
        int pop = -1;
        JSONArray hours;
        String nowStamp;
        List<WeeklyDays.Day> days;
        int airGrade = -1;
        /** PM2.5 value and its grade (0..3), or "" / -1. */
        String pm25 = "";
        int pm25Grade = -1;
        long at;
    }

    Data data() {
        Data x = new Data();
        String name = PlaceName.cached(prefs);
        if (!name.isEmpty()) {
            x.place = name;
        }
        ZonedDateTime n = Instant.now().atZone(KmaLogic.KST);
        x.nowStamp = KmaLogic.date(n) + n.format(DateTimeFormatter.ofPattern("HH")) + "00";
        JSONObject forecast = ForecastRepository.load(context);
        x.hours = forecast == null ? null : forecast.optJSONArray("hours");
        JSONObject hour = null;
        for (int i = 0; x.hours != null && i < x.hours.length(); i++) {
            JSONObject h = x.hours.optJSONObject(i);
            if (h != null && h.optString("t").compareTo(x.nowStamp) >= 0) {
                hour = h;
                break;
            }
        }
        if (prefs.contains("weatherAt")) {
            x.temp = prefs.getFloat("observedTemp", prefs.getFloat("temp", 0f));
            int code = prefs.getInt("code", -1);
            x.sky = WeatherRules.description(code);
            x.icon = code >= 95 ? "thunder" : code >= 71 && code <= 86 && !(code >= 80 && code <= 82) ? "snow"
                    : code >= 51 ? "rain" : code >= 1 ? "cloud" : "sun";
            x.at = prefs.getLong("weatherAt", 0L);
        } else if (hour != null && hour.has("TMP")) {
            x.temp = hour.optDouble("TMP");
            x.sky = ForecastRepository.describe(hour);
            x.icon = ForecastRepository.icon(hour);
            x.at = forecast.optLong("fetchedAt");
        }
        if (hour != null && hour.has("POP")) {
            x.pop = hour.optInt("POP");
        }
        x.range = ForecastActivity.todayRange(forecast);
        x.days = WeeklyDays.build(forecast, WeeklyRepository.load(context), LocalDate.now(KmaLogic.KST));
        JSONObject air = AirRepository.load(context);
        JSONObject a = air == null ? null : air.optJSONObject("air");
        x.airGrade = ForecastActivity.airGrade(a);
        if (a != null) {
            double v = AirBarsView.value(a, "pm25Value");
            if (!Double.isNaN(v)) {
                x.pm25 = String.valueOf(Math.round(v));
                x.pm25Grade = AirBarsView.grade(AirBarsView.ITEMS[1], v);
            }
        }
        return x;
    }

    /** Only the background: the effect (or glass when the wallpaper shows it) with rounded corners. */
    Bitmap renderBackground(int w, int h) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        drawBackground(new Canvas(bmp), w, h);
        return bmp;
    }

    /** Opacity actually drawn at the setting's 0%: the widget still reads as a card. */
    static final int MIN_OPACITY = 20;

    /** The setting as the user sees it, 0..100 (setting "widgetOpacity"; 60 by default). */
    static int opacity(SharedPreferences prefs) {
        return Math.max(0, Math.min(100, prefs.getInt("widgetOpacity", 60)));
    }

    /** Opacity drawn for a setting: 0% shows as MIN_OPACITY, 100% stays fully opaque. */
    static int drawnOpacity(int setting) {
        return MIN_OPACITY + Math.round(setting * (100 - MIN_OPACITY) / 100f);
    }

    private void drawBackground(Canvas c, int w, int h) {
        float r = 22 * d;
        Path clip = new Path();
        clip.addRoundRect(0, 0, w, h, r, r, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        int alpha = Math.round(drawnOpacity(opacity(prefs)) * 2.55f);
        Paint bg = new Paint();
        if (wallpaperEffect(prefs)) {
            // The wallpaper already shows the effect: a see-through glass card lets it continue behind the widget.
            bg.setColor((alpha << 24) | 0x0E1622);
            c.drawRect(0, 0, w, h, bg);
            Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Math.max(1, d));
            edge.setColor(Math.min(0x1F, alpha / 5) << 24 | 0xFFFFFF);
            c.drawRoundRect(d / 2, d / 2, w - d / 2, h - d / 2, r, r, edge);
        } else {
            // Effect drawn inside the widget; the whole picture follows the opacity setting.
            c.saveLayerAlpha(0, 0, w, h, alpha);
            bg.setShader(new LinearGradient(0, 0, 0, h, 0xFF1A2B40, 0xFF0E1622, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, bg);
            drawEffect(c, w, h);
            bg.setShader(new LinearGradient(0, 0, w, 0, 0x990B111A, 0x400B111A, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, bg);
            c.restore();
        }
        c.restore();
    }

    Bitmap render(int kind, int w, int h) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        drawBackground(c, w, h);
        Data x = data();
        if (kind == LARGE) {
            float top = h * 0.5f;
            drawRow(c, x, 0, 0, w, top, true);
            Paint line = new Paint();
            line.setColor(0x26FFFFFF);
            c.drawRect(16 * d, top, w - 16 * d, top + Math.max(1, d / 2), line);
            drawDays(c, x, 16 * d, top, w - 16 * d, h - 22 * d);
            String foot = (x.airGrade >= 0 ? "미세먼지 " + AirBarsView.GRADES[x.airGrade] + "  ·  " : "")
                    + (x.at > 0 ? Instant.ofEpochMilli(x.at).atZone(KmaLogic.KST).format(DateTimeFormatter.ofPattern("HH:mm")) + " 갱신" : "");
            text(c, foot, 16 * d, h - 9 * d, 11 * d, SOFT, Paint.Align.LEFT, false);
        } else {
            drawRow(c, x, 0, 0, w, h, kind == MEDIUM);
        }
        return bmp;
    }

    /** True when the live wallpaper or the home screen overlay already draws the effect. */
    static boolean wallpaperEffect(SharedPreferences prefs) {
        return prefs.getBoolean("wallpaperEnabled", false) || prefs.getBoolean("overlayEnabled", false);
    }

    /** A still frame of the app's current background effect, after letting particles spread. */
    private void drawEffect(Canvas c, int w, int h) {
        if ("none".equals(Settings.effect(prefs))) {
            return;
        }
        AtomicLong clock = new AtomicLong(SystemClock.uptimeMillis());
        MoodRenderer renderer = new MoodRenderer(context, clock::get, System::currentTimeMillis);
        Bitmap layer = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas lc = new Canvas(layer);
        try {
            renderer.settle();
            renderer.draw(lc, w, h, true);
            // Textures load in the background on first use.
            SystemClock.sleep(700);
            for (int i = 0; i < 45; i++) {
                clock.addAndGet(40);
                layer.eraseColor(0);
                renderer.draw(lc, w, h, true);
            }
            c.drawBitmap(layer, 0, 0, null);
        } catch (RuntimeException e) {
            // The widget still shows the weather without the effect.
        } finally {
            renderer.close();
            layer.recycle();
        }
    }

    private void text(Canvas c, String s, float x, float y, float size, int color, Paint.Align align, boolean light) {
        paint.setTextSize(size);
        paint.setColor(color);
        paint.setTextAlign(align);
        paint.setTypeface(light ? Typeface.create("sans-serif-light", Typeface.NORMAL) : Typeface.DEFAULT);
        c.drawText(s, x, y, paint);
    }

    private void icon(Canvas c, String name, float cx, float cy, float size) {
        EffectIcon e = new EffectIcon(name, TEXT, Math.round(size));
        e.setBounds(Math.round(cx - size / 2), Math.round(cy - size / 2), Math.round(cx + size / 2), Math.round(cy + size / 2));
        e.draw(c);
    }

    /** Current conditions on the left; the next hours (medium/large) or icon and high/low (small) on the right. */
    private void drawRow(Canvas c, Data x, float left, float top, float right, float bottom, boolean hoursOnRight) {
        float H = bottom - top;
        float pad = 16 * d;
        float big = Math.min(H * 0.46f, 52 * d);
        float small = Math.max(10 * d, Math.min(H * 0.14f, 13 * d));
        float y0 = top + H * 0.5f - (small * 1.2f + big * 0.8f + small * 1.3f) / 2;
        text(c, x.place, left + pad, y0 + small, small, SOFT, Paint.Align.LEFT, false);
        text(c, Double.isNaN(x.temp) ? "--°" : Math.round(x.temp) + "°", left + pad - big * 0.04f, y0 + small * 1.2f + big * 0.82f, big, TEXT, Paint.Align.LEFT, true);
        String sub = x.sky + (x.range != null ? String.format(Locale.KOREA, "  %d°/%d°", Math.round(x.range.optDouble("TMX")), Math.round(x.range.optDouble("TMN"))) : "");
        text(c, sub.trim(), left + pad, y0 + small * 1.2f + big * 0.8f + small * 1.35f, small, SOFT, Paint.Align.LEFT, false);
        if (!hoursOnRight) {
            float cx = right - pad - H * 0.2f;
            icon(c, x.icon, cx, top + H * 0.38f, H * 0.34f);
            if (x.pop >= 0) {
                text(c, "강수 " + x.pop + "%", cx, top + H * 0.38f + H * 0.17f + small * 1.4f, small, x.pop >= 30 ? RAIN : SOFT, Paint.Align.CENTER, false);
            }
            return;
        }
        // Next hours.
        float startX = left + Math.max(pad + big * 2.2f, (right - left) * 0.36f);
        float span = right - pad - startX;
        int cols = Math.max(3, Math.min(6, Math.round(span / (44 * d))));
        float colW = span / cols;
        float s1 = Math.max(9.5f * d, Math.min(H * 0.12f, 12 * d));
        float iconSize = Math.min(H * 0.24f, 26 * d);
        float yTime = top + H * 0.5f - (s1 * 1.3f + iconSize + s1 * 1.5f + s1 * 1.3f) / 2 + s1;
        int col = 0;
        for (int i = 0; x.hours != null && i < x.hours.length() && col < cols; i++) {
            JSONObject h = x.hours.optJSONObject(i);
            if (h == null || h.optString("t").compareTo(x.nowStamp) < 0) {
                continue;
            }
            float cx = startX + colW * (col + 0.5f);
            String t = h.optString("t");
            text(c, col == 0 ? "지금" : Integer.parseInt(t.substring(8, 10)) + "시", cx, yTime, s1, col == 0 ? GOLD : SOFT, Paint.Align.CENTER, false);
            icon(c, ForecastRepository.icon(h), cx, yTime + s1 * 0.4f + iconSize / 2, iconSize);
            float yt = yTime + s1 * 0.4f + iconSize + s1 * 1.3f;
            text(c, h.has("TMP") ? Math.round(h.optDouble("TMP")) + "°" : "-", cx, yt, s1 * 1.15f, TEXT, Paint.Align.CENTER, false);
            int pop = h.optInt("POP", 0);
            text(c, WidgetRows.UMBRELLA + pop + "%", cx, yt + s1 * 1.3f, s1 * 0.95f, pop >= 30 ? RAIN : SOFT, Paint.Align.CENTER, false);
            col++;
        }
    }

    private void drawDays(Canvas c, Data x, float left, float top, float right, float bottom) {
        if (x.days == null || x.days.isEmpty()) {
            text(c, "주간예보를 불러오는 중", left, top + (bottom - top) / 2, 12 * d, SOFT, Paint.Align.LEFT, false);
            return;
        }
        int n = Math.min(5, x.days.size());
        float colW = (right - left) / n;
        float H = bottom - top;
        float s1 = Math.max(9.5f * d, Math.min(H * 0.14f, 12 * d));
        float iconSize = Math.min(H * 0.3f, 26 * d);
        float y = top + H * 0.5f - (s1 * 1.3f + iconSize + s1 * 1.4f) / 2 + s1;
        LocalDate today = LocalDate.now(KmaLogic.KST);
        for (int i = 0; i < n; i++) {
            WeeklyDays.Day day = x.days.get(i);
            float cx = left + colW * (i + 0.5f);
            String label = day.date.equals(today) ? "오늘" : day.date.equals(today.plusDays(1)) ? "내일" : day.date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.KOREA);
            text(c, label, cx, y, s1, i == 0 ? GOLD : SOFT, Paint.Align.CENTER, false);
            icon(c, day.pmIcon, cx, y + s1 * 0.4f + iconSize / 2, iconSize);
            String mm = (Double.isNaN(day.max) ? "-" : Math.round(day.max) + "°") + " " + (Double.isNaN(day.min) ? "-" : Math.round(day.min) + "°");
            text(c, mm, cx, y + s1 * 0.4f + iconSize + s1 * 1.3f, s1, TEXT, Paint.Align.CENTER, false);
        }
    }
}
