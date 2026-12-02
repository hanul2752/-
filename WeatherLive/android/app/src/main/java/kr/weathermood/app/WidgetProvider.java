package kr.weathermood.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.widget.RemoteViews;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Home screen widgets. 2x1 is one drawn image; the others use real views:
 * a clock (TextClock keeps time by itself), the current weather, and rows of
 * six hours or six days that scroll up and down.
 */
public abstract class WidgetProvider extends AppWidgetProvider {
    static final int SMALL = 0, HOURS = 1, CLOCK_HOURS = 2, CLOCK_NOW = 3, DAYS = 4, CLOCK_DAYS = 5, CLOCK_BOTH = 6;
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static final Runnable[] PENDING = new Runnable[1];
    private static final Class<?>[] CLASSES = {Small.class, Medium.class, Large.class, ClockNow.class, Days.class, ClockDays.class, ClockBoth.class};
    private static final int[] KINDS = {SMALL, HOURS, CLOCK_HOURS, CLOCK_NOW, DAYS, CLOCK_DAYS, CLOCK_BOTH};

    abstract int kind();

    /** 2×1 현재. */
    public static final class Small extends WidgetProvider {
        @Override
        int kind() {
            return SMALL;
        }
    }

    /** 4×1 시간별 (the class name is kept so placed widgets keep working). */
    public static final class Medium extends WidgetProvider {
        @Override
        int kind() {
            return HOURS;
        }
    }

    /** 4×2 시계+시간별. */
    public static final class Large extends WidgetProvider {
        @Override
        int kind() {
            return CLOCK_HOURS;
        }
    }

    /** 4×1 시계+현재. */
    public static final class ClockNow extends WidgetProvider {
        @Override
        int kind() {
            return CLOCK_NOW;
        }
    }

    /** 4×1 주간. */
    public static final class Days extends WidgetProvider {
        @Override
        int kind() {
            return DAYS;
        }
    }

    /** 4×2 시계+주간. */
    public static final class ClockDays extends WidgetProvider {
        @Override
        int kind() {
            return CLOCK_DAYS;
        }
    }

    /** 4×3 시계+시간별+주간: two rows that scroll on their own. */
    public static final class ClockBoth extends WidgetProvider {
        @Override
        int kind() {
            return CLOCK_BOTH;
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        draw(context, kind(), ids, goAsync());
        // Fresh data redraws every widget when it arrives (see updateAll).
        Context app = context.getApplicationContext();
        if (WeatherRepository.configured(Settings.get(app))) {
            WeatherRepository.refresh(app, false);
            ForecastRepository.refresh(app, false);
            WeeklyRepository.refresh(app, false);
            AirRepository.refresh(app, false);
        }
    }

    static final String ACTION_REFRESH = "kr.weathermood.app.WIDGET_REFRESH";
    /** How long the refresh spinner may turn when an answer never comes. */
    private static final long REFRESH_WAIT_MS = 20_000L;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (ACTION_REFRESH.equals(intent.getAction())) {
            Context app = context.getApplicationContext();
            Settings.get(app).edit().putLong("widgetRefreshAt", System.currentTimeMillis()).commit();
            redrawAll(app);
            if (WeatherRepository.configured(Settings.get(app))) {
                WeatherRepository.refresh(app, true);
                ForecastRepository.refresh(app, true);
                WeeklyRepository.refresh(app, true);
                AirRepository.refresh(app, true);
            }
            // Stop the spinner even when the network never answers.
            HANDLER.postDelayed(() -> redrawAll(app), REFRESH_WAIT_MS + 500);
            return;
        }
        super.onReceive(context, intent);
    }

    /** True while a tap on ↻ is waiting for a new forecast. */
    static boolean refreshing(Context app) {
        long at = Settings.get(app).getLong("widgetRefreshAt", 0L);
        if (System.currentTimeMillis() - at > REFRESH_WAIT_MS) {
            return false;
        }
        org.json.JSONObject f = ForecastRepository.load(app);
        return f == null || f.optLong("fetchedAt") < at;
    }

    private static void redrawAll(Context app) {
        AppWidgetManager m = AppWidgetManager.getInstance(app);
        for (int i = 0; i < CLASSES.length; i++) {
            int[] ids = m.getAppWidgetIds(new ComponentName(app, CLASSES[i]));
            if (ids != null && ids.length > 0) {
                draw(app, KINDS[i], ids, null);
            }
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        draw(context, kind(), new int[]{id}, goAsync());
    }

    /** Redraws every widget a moment after a burst of updates. Safe to call from any thread. */
    static void updateAll(Context context) {
        Context app = context.getApplicationContext();
        HANDLER.post(() -> {
            if (PENDING[0] != null) {
                HANDLER.removeCallbacks(PENDING[0]);
            }
            PENDING[0] = () -> {
                PENDING[0] = null;
                redrawAll(app);
            };
            HANDLER.postDelayed(PENDING[0], 1500);
        });
    }

    private static void draw(Context context, int kind, int[] ids, PendingResult async) {
        Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                AppWidgetManager m = AppWidgetManager.getInstance(app);
                WidgetRenderer renderer = new WidgetRenderer(app);
                float density = app.getResources().getDisplayMetrics().density;
                for (int id : ids) {
                    Bundle o = m.getAppWidgetOptions(id);
                    boolean tall = kind == CLOCK_HOURS || kind == CLOCK_DAYS || kind == CLOCK_BOTH;
                    int wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
                    int hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
                    wDp = wDp > 0 ? wDp : kind == SMALL ? 150 : 320;
                    hDp = hDp > 0 ? hDp : kind == CLOCK_BOTH ? 260 : tall ? 170 : 90;
                    int w = Math.round(wDp * density);
                    int h = Math.round(hDp * density);
                    // Keep the image within the widget memory limit.
                    float k = Math.min(1f, 1400f / Math.max(w, h));
                    int bw = Math.max(1, Math.round(w * k));
                    int bh = Math.max(1, Math.round(h * k));
                    RemoteViews views = build(app, kind, id, renderer, bw, bh);
                    m.updateAppWidget(id, views);
                    if (kind != SMALL && kind != CLOCK_NOW) {
                        m.notifyAppWidgetViewDataChanged(id, R.id.widget_list);
                    }
                    if (kind == CLOCK_BOTH) {
                        m.notifyAppWidgetViewDataChanged(id, R.id.widget_list2);
                    }
                }
            } catch (RuntimeException e) {
                // Keep the previous image.
            } finally {
                if (async != null) {
                    async.finish();
                }
            }
        }, "widget").start();
    }

    static RemoteViews build(Context app, int kind, int id, WidgetRenderer renderer, int w, int h) {
        Intent open = new Intent(app, ForecastActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent openPi = PendingIntent.getActivity(app, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (kind == SMALL) {
            Bitmap bmp = renderer.render(WidgetRenderer.SMALL, w, h);
            RemoteViews views = new RemoteViews(app.getPackageName(), R.layout.widget_image);
            views.setImageViewBitmap(R.id.widget_image, bmp);
            views.setContentDescription(R.id.widget_image, "날씨라이브 위젯");
            views.setOnClickPendingIntent(R.id.widget_image, openPi);
            return views;
        }
        int layout = kind == CLOCK_NOW ? R.layout.widget_clock_now : kind == HOURS || kind == DAYS ? R.layout.widget_rows
                : kind == CLOCK_BOTH ? R.layout.widget_clock_both : R.layout.widget_clock_rows;
        RemoteViews views = new RemoteViews(app.getPackageName(), layout);
        views.setImageViewBitmap(R.id.widget_bg, renderer.renderBackground(w, h));
        views.setOnClickPendingIntent(R.id.widget_root, openPi);
        WidgetRenderer.Data x = renderer.data();
        if (kind == CLOCK_NOW || kind == CLOCK_HOURS || kind == CLOCK_DAYS || kind == CLOCK_BOTH) {
            fillNow(app, views, x);
            views.setOnClickPendingIntent(R.id.now_block, openPi);
            Class<?> cls = CLASSES[0];
            for (int i = 0; i < KINDS.length; i++) {
                if (KINDS[i] == kind) {
                    cls = CLASSES[i];
                }
            }
            Intent refresh = new Intent(app, cls).setAction(ACTION_REFRESH);
            views.setOnClickPendingIntent(R.id.now_refresh, PendingIntent.getBroadcast(app, 40 + kind, refresh,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            boolean spin = refreshing(app);
            views.setViewVisibility(R.id.now_refresh_icon, spin ? android.view.View.INVISIBLE : android.view.View.VISIBLE);
            views.setViewVisibility(R.id.now_refresh_spin, spin ? android.view.View.VISIBLE : android.view.View.GONE);
        }
        if (kind != CLOCK_NOW) {
            boolean days = kind == DAYS || kind == CLOCK_DAYS;
            list(app, views, R.id.widget_list, days, id, open);
            if (kind == CLOCK_BOTH) {
                list(app, views, R.id.widget_list2, true, id, open);
            }
        }
        if (kind == HOURS || kind == DAYS) {
            String at = x.at > 0 ? Instant.ofEpochMilli(x.at).atZone(KmaLogic.KST).format(DateTimeFormatter.ofPattern("HH:mm")) + " 갱신" : "";
            views.setTextViewText(R.id.widget_footer, x.place + (at.isEmpty() ? "" : " · " + at) + " · 위아래로 넘겨 보기");
        }
        return views;
    }

    private static void list(Context app, RemoteViews views, int viewId, boolean days, int id, Intent open) {
        Intent svc = new Intent(app, WidgetListService.class)
                .putExtra(WidgetListService.EXTRA_MODE, days ? "days" : "hours")
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
        views.setRemoteAdapter(viewId, svc);
        int mutable = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
        views.setPendingIntentTemplate(viewId, PendingIntent.getActivity(app, 1, open, PendingIntent.FLAG_UPDATE_CURRENT | mutable));
    }

    /** Current weather beside the clock: PM2.5 dot, icon, place and temperature. */
    private static void fillNow(Context app, RemoteViews views, WidgetRenderer.Data x) {
        SpannableStringBuilder pm = new SpannableStringBuilder();
        if (x.pm25Grade >= 0) {
            pm.append("●");
            pm.setSpan(new ForegroundColorSpan(AirBarsView.COLORS[x.pm25Grade]), 0, 1, 0);
            pm.append(" ").append(x.pm25).append(" PM2.5");
        }
        views.setTextViewText(R.id.now_pm, pm);
        views.setImageViewBitmap(R.id.now_icon, WidgetRows.icon(app, x.icon));
        views.setTextViewText(R.id.now_place, x.place);
        views.setTextViewText(R.id.now_temp, Double.isNaN(x.temp) ? "--°" : String.format(Locale.KOREA, "%.1f°", x.temp));
    }
}
