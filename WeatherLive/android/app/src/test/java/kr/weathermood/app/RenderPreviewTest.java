package kr.weathermood.app;

import static org.junit.Assume.assumeTrue;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.ZonedDateTime;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/** Renders the widgets and the 오늘 screen to PNG files; skipped unless PREVIEW_DIR (output) and LIVE_DIR (saved responses) are set. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RenderPreviewTest {
    private static void save(Bitmap b, String name) throws Exception {
        try (FileOutputStream out = new FileOutputStream(new File(System.getenv("PREVIEW_DIR"), name))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    private static Application seed(String effect) throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        String live = System.getenv("LIVE_DIR");
        JSONObject body = new JSONObject(new String(Files.readAllBytes(Paths.get(live, "vilage.json")), StandardCharsets.UTF_8));
        JSONArray items = body.getJSONObject("response").getJSONObject("body").getJSONObject("items").getJSONArray("item");
        String bd = items.getJSONObject(0).getString("baseDate");
        String bt = items.getJSONObject(0).getString("baseTime");
        ZonedDateTime base = ZonedDateTime.of(Integer.parseInt(bd.substring(0, 4)), Integer.parseInt(bd.substring(4, 6)), Integer.parseInt(bd.substring(6, 8)),
                Integer.parseInt(bt.substring(0, 2)), 0, 0, 0, KmaLogic.KST);
        JSONObject forecast = ForecastRepository.build(items, base, new int[]{60, 127});
        Files.write(ForecastRepository.file(app).toPath(), forecast.toString().getBytes(StandardCharsets.UTF_8));
        JSONObject air = new JSONObject().put("lat", 37.56).put("lon", 126.9).put("fetchedAt", System.currentTimeMillis())
                .put("air", new JSONObject().put("khaiGrade", "1").put("pm10Value", "18").put("pm25Value", "9")).put("airError", "").put("uvError", "");
        Files.write(AirRepository.file(app).toPath(), air.toString().getBytes(StandardCharsets.UTF_8));
        Settings.get(app).edit().clear()
                .putString("apiKey", "test").putFloat("lat", 37.56f).putFloat("lon", 126.91f).putInt("nx", 60).putInt("ny", 127)
                .putString("placeName", "마포구").putString("placeAdmin", "서울특별시")
                .putFloat("placeLat", 37.56f).putFloat("placeLon", 126.91f)
                .putLong("weatherAt", System.currentTimeMillis()).putFloat("observedTemp", 6.2f).putFloat("temp", 6.2f)
                .putInt("code", effect.equals("rain") ? 61 : 0).putFloat("wind", 3.4f)
                .putBoolean("auto", false).putString("effect", effect)
                .putLong("updateCheckedAt", System.currentTimeMillis())
                .apply();
        return app;
    }

    @Test
    public void renderWidgets() throws Exception {
        assumeTrue(System.getenv("PREVIEW_DIR") != null && System.getenv("LIVE_DIR") != null);
        Application app = seed("rain");
        WidgetRenderer r = new WidgetRenderer(app);
        float d = app.getResources().getDisplayMetrics().density;
        save(r.render(WidgetRenderer.SMALL, Math.round(170 * d), Math.round(90 * d)), "widget_small.png");
        save(r.render(WidgetRenderer.MEDIUM, Math.round(360 * d), Math.round(90 * d)), "widget_medium.png");
        save(r.render(WidgetRenderer.LARGE, Math.round(360 * d), Math.round(190 * d)), "widget_large.png");
        Settings.get(app).edit().putBoolean("wallpaperEnabled", true).apply();
        save(r.render(WidgetRenderer.LARGE, Math.round(360 * d), Math.round(190 * d)), "widget_large_glass.png");
    }

    @Test
    public void renderMedia() throws Exception {
        assumeTrue(System.getenv("PREVIEW_DIR") != null && System.getenv("LIVE_DIR") != null);
        Application app = seed("sun");
        org.robolectric.Shadows.shadowOf(app).grantPermissions("android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_FINE_LOCATION");
        ForecastActivity a = Robolectric.buildActivity(ForecastActivity.class).setup().get();
        ViewGroupClick.click(a.getWindow().getDecorView(), "영상");
        ShadowLooper.idleMainLooper();
        shot(a, "media.png");
    }

    @Test
    public void renderWind() throws Exception {
        assumeTrue(System.getenv("PREVIEW_DIR") != null);
        Application app = RuntimeEnvironment.getApplication();
        Object[][] c = {{"서울", 37.57, 126.98, 315, 4.0}, {"인천", 37.46, 126.71, 300, 6.5}, {"춘천", 37.88, 127.73, 290, 2.0}, {"강릉", 37.75, 128.88, 270, 7.5},
                {"대전", 36.35, 127.38, 320, 3.0}, {"청주", 36.64, 127.49, 310, 2.5}, {"전주", 35.82, 127.15, 330, 3.5}, {"광주", 35.16, 126.85, 340, 4.0},
                {"대구", 35.87, 128.6, 290, 2.0}, {"부산", 35.18, 129.08, 300, 8.0}, {"울산", 35.54, 129.31, 290, 6.0}, {"제주", 33.5, 126.53, 350, 10.5},
                {"목포", 34.81, 126.39, 345, 9.0}, {"안동", 36.57, 128.73, 285, 1.5}, {"포항", 36.02, 129.37, 280, 5.0}, {"울릉도", 37.51, 130.86, 270, 9.0}};
        JSONArray cities = new JSONArray();
        for (Object[] o : c) {
            cities.put(new JSONObject().put("name", o[0]).put("lat", o[1]).put("lon", o[2]).put("vec", o[3]).put("wsd", o[4]));
        }
        float dens = app.getResources().getDisplayMetrics().density;
        int w = Math.round(380 * dens);
        int h = Math.round(560 * dens);
        WindMapView v = new WindMapView(app);
        v.setCities(cities);
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b);
        for (int i = 0; i < 260; i++) {
            b.eraseColor(0xFF0E1622);
            v.draw(canvas);
        }
        save(b, "wind.png");
    }

    @Test
    public void renderNational() throws Exception {
        assumeTrue(System.getenv("PREVIEW_DIR") != null);
        Application app = RuntimeEnvironment.getApplication();
        JSONArray cities = new JSONArray();
        int i = 0;
        for (Object[] c : NationalRepository.CITIES) {
            cities.put(new JSONObject().put("name", c[0]).put("lat", c[1]).put("lon", c[2]).put("temp", 8 + (i++ % 7)).put("sky", 1).put("pty", 0));
        }
        float dens = app.getResources().getDisplayMetrics().density;
        int w = Math.round(380 * dens);
        int h = Math.round(560 * dens);
        NationalMapView v = new NationalMapView(app);
        v.setCities(cities);
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFF0E1622);
        v.draw(new Canvas(b));
        save(b, "national.png");
    }

    private static void shot(ForecastActivity a, String name) throws Exception {
        View root = a.getWindow().getDecorView();
        int w = root.getResources().getDisplayMetrics().widthPixels;
        int h = root.getResources().getDisplayMetrics().heightPixels;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        save(b, name);
    }

    /** Clicks the first view whose content description is the given text. */
    static final class ViewGroupClick {
        static boolean click(View v, String desc) {
            if (desc.contentEquals(v.getContentDescription() == null ? "" : v.getContentDescription())) {
                v.performClick();
                return true;
            }
            if (v instanceof android.view.ViewGroup) {
                android.view.ViewGroup g = (android.view.ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    if (click(g.getChildAt(i), desc)) {
                        return true;
                    }
                }
            }
            return false;
        }
    }

    @Test
    public void renderToday() throws Exception {
        assumeTrue(System.getenv("PREVIEW_DIR") != null && System.getenv("LIVE_DIR") != null);
        Application app = seed("rain");
        org.robolectric.Shadows.shadowOf(app).grantPermissions("android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_FINE_LOCATION");
        ForecastActivity a = Robolectric.buildActivity(ForecastActivity.class).setup().get();
        ShadowLooper.idleMainLooper();
        View root = a.getWindow().getDecorView();
        int w = root.getResources().getDisplayMetrics().widthPixels;
        int h = root.getResources().getDisplayMetrics().heightPixels;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        save(b, "today.png");
    }
}
