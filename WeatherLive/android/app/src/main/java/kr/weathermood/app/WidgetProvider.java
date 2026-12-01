package kr.weathermood.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.RemoteViews;

/**
 * Home screen widgets (2x1, 4x1, 4x2). Each draws one image with
 * {@link WidgetRenderer}; they are redrawn when the weather is updated and
 * at the system's update period, which also asks for fresh data.
 */
public abstract class WidgetProvider extends AppWidgetProvider {
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static final Runnable[] PENDING = new Runnable[1];

    abstract int kind();

    public static final class Small extends WidgetProvider {
        @Override
        int kind() {
            return WidgetRenderer.SMALL;
        }
    }

    public static final class Medium extends WidgetProvider {
        @Override
        int kind() {
            return WidgetRenderer.MEDIUM;
        }
    }

    public static final class Large extends WidgetProvider {
        @Override
        int kind() {
            return WidgetRenderer.LARGE;
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        draw(context, getClass(), kind(), ids, goAsync());
        // Fresh data redraws every widget when it arrives (see updateAll).
        Context app = context.getApplicationContext();
        if (WeatherRepository.configured(Settings.get(app))) {
            WeatherRepository.refresh(app, false);
            ForecastRepository.refresh(app, false);
            WeeklyRepository.refresh(app, false);
            AirRepository.refresh(app, false);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        draw(context, getClass(), kind(), new int[]{id}, goAsync());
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
                AppWidgetManager m = AppWidgetManager.getInstance(app);
                Class<?>[] classes = {Small.class, Medium.class, Large.class};
                int[] kinds = {WidgetRenderer.SMALL, WidgetRenderer.MEDIUM, WidgetRenderer.LARGE};
                for (int i = 0; i < classes.length; i++) {
                    int[] ids = m.getAppWidgetIds(new ComponentName(app, classes[i]));
                    if (ids != null && ids.length > 0) {
                        draw(app, classes[i], kinds[i], ids, null);
                    }
                }
            };
            HANDLER.postDelayed(PENDING[0], 1500);
        });
    }

    private static void draw(Context context, Class<?> cls, int kind, int[] ids, PendingResult async) {
        Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                AppWidgetManager m = AppWidgetManager.getInstance(app);
                WidgetRenderer renderer = new WidgetRenderer(app);
                float density = app.getResources().getDisplayMetrics().density;
                for (int id : ids) {
                    Bundle o = m.getAppWidgetOptions(id);
                    int[] defaults = kind == WidgetRenderer.SMALL ? new int[]{150, 80} : kind == WidgetRenderer.MEDIUM ? new int[]{320, 80} : new int[]{320, 170};
                    int wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
                    int hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
                    wDp = wDp > 0 ? wDp : defaults[0];
                    hDp = hDp > 0 ? hDp : defaults[1];
                    int w = Math.round(wDp * density);
                    int h = Math.round(hDp * density);
                    // Keep the image within the widget memory limit.
                    float k = Math.min(1f, 1400f / Math.max(w, h));
                    Bitmap bmp = renderer.render(kind, Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)));
                    RemoteViews views = new RemoteViews(app.getPackageName(), R.layout.widget_image);
                    views.setImageViewBitmap(R.id.widget_image, bmp);
                    views.setContentDescription(R.id.widget_image, "날씨라이브 위젯");
                    Intent open = new Intent(app, ForecastActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    views.setOnClickPendingIntent(R.id.widget_image,
                            PendingIntent.getActivity(app, kind, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
                    m.updateAppWidget(id, views);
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
}
