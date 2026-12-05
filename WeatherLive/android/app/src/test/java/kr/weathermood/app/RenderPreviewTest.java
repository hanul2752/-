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
                .put("air", new JSONObject().put("khaiGrade", System.getenv().getOrDefault("AIR_GRADE", "1")).put("pm10Value", "18").put("pm25Value", "9")).put("airError", "").put("uvError", "");
        if (System.getenv("AIR_ERROR") != null) {
            air.remove("air");
            air.put("airError", System.getenv("AIR_ERROR"));
        }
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
        Object[][] c = {{"서울", 37.57, 126.98, 315, 4.0}, {"인천", 37.46, 126.71, 300, 2.0}, {"춘천", 37.88, 127.73, 290, 2.0}, {"강릉", 37.75, 128.88, 270, 2.0},
                {"대전", 36.35, 127.38, 320, 2.0}, {"청주", 36.64, 127.49, 310, 1.0}, {"전주", 35.82, 127.15, 330, 2.0}, {"광주", 35.16, 126.85, 340, 1.0},
                {"대구", 35.87, 128.6, 290, 1.0}, {"부산", 35.18, 129.08, 300, 2.0}, {"울산", 35.54, 129.31, 290, 2.0}, {"제주", 33.5, 126.53, 350, 3.0},
                {"목포", 34.81, 126.39, 345, 1.0}, {"안동", 36.57, 128.73, 285, 3.0}, {"포항", 36.02, 129.37, 280, 3.0}, {"울릉도", 37.51, 130.86, 270, 3.0}};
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

    /** No streak may vanish from visible to gone in one frame (fade in and out only). */
    @Test
    public void windStreaksFadeSmoothly() throws Exception {
        assumeTrue(System.getenv("PREVIEW_DIR") != null);
        Application app = RuntimeEnvironment.getApplication();
        JSONArray cities = new JSONArray();
        Object[][] c = {{"서울", 37.57, 126.98, 315, 4.0}, {"부산", 35.18, 129.08, 300, 2.0}, {"제주", 33.5, 126.53, 350, 3.0}, {"강릉", 37.75, 128.88, 270, 2.0}};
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
        java.lang.reflect.Method level = WindMapView.class.getDeclaredMethod("fadeLevel", int.class);
        level.setAccessible(true);
        java.lang.reflect.Field pxField = WindMapView.class.getDeclaredField("px");
        pxField.setAccessible(true);
        int n = ((float[]) pxField.get(v)).length;
        int[] last = new int[n];
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b);
        int jumps = 0;
        for (int frame = 0; frame < 300; frame++) {
            b.eraseColor(0xFF0E1622);
            v.draw(canvas);
            for (int p = 0; p < n; p++) {
                int now = (Integer) level.invoke(v, p);
                if (frame > 0 && last[p] - now > 1) {
                    jumps++;
                }
                last[p] = now;
            }
            if (frame >= 150 && frame % 3 == 0) {
                save(Bitmap.createScaledBitmap(b, w / 3, h / 3, true), String.format(java.util.Locale.ROOT, "windf_%03d.png", frame));
            }
        }
        org.junit.Assert.assertEquals("streaks that vanished in one frame", 0, jumps);
    }

    /** Every effect over a plain backdrop at three moments, for review. */
    @Test
    public void renderEffects() throws Exception {
        assumeTrue(System.getenv("EFFECTS_DIR") != null);
        Application app = RuntimeEnvironment.getApplication();
        float dens = app.getResources().getDisplayMetrics().density;
        // EFFECT_SIZE "wxh" in dp (default a phone), EFFECT_BG a photo to draw over.
        String[] size = System.getenv().getOrDefault("EFFECT_SIZE", "390x844").split("x");
        int w = Math.round(Integer.parseInt(size[0]) * dens / 2);
        int h = Math.round(Integer.parseInt(size[1]) * dens / 2);
        Bitmap bg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas bc = new Canvas(bg);
        android.graphics.Paint gp = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
        if (System.getenv("EFFECT_BG") != null) {
            Bitmap photo = android.graphics.BitmapFactory.decodeFile(System.getenv("EFFECT_BG"));
            bc.drawBitmap(photo, null, new android.graphics.Rect(0, 0, w, h), gp);
        } else {
            gp.setShader(new android.graphics.LinearGradient(0, 0, 0, h, new int[]{0xFF4E6A86, 0xFF7E93A6, 0xFF3A4636}, null, android.graphics.Shader.TileMode.CLAMP));
            bc.drawRect(0, 0, w, h, gp);
        }
        for (String e : System.getenv().getOrDefault("EFFECTS", String.join(",", WeatherRules.EFFECTS)).split(",")) {
            Settings.get(app).edit().putBoolean("auto", false).putBoolean("random", false).putString("effect", e)
                    .putFloat("observedTemp", e.equals("frost") ? -6f : 5f).putLong("observedAt", System.currentTimeMillis()).apply();
            java.util.concurrent.atomic.AtomicLong clock = new java.util.concurrent.atomic.AtomicLong(1000);
            long wallBase = System.currentTimeMillis();
            Settings.get(app).edit().putBoolean("frostCold", false).apply();
            MoodRenderer r = new MoodRenderer(app, clock::get, () -> wallBase + clock.get());
            r.setRainBackground(bg, 0.5f, 0.5f, 1f);
            r.settle();
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            String frames = "," + System.getenv().getOrDefault("FRAMES", "120,270,420") + ",";
            int last = 0;
            for (String fs : frames.split(",")) {
                if (!fs.isEmpty()) {
                    last = Math.max(last, Integer.parseInt(fs));
                }
            }
            for (int i = 0; i <= last; i++) {
                clock.addAndGet(33);
                c.drawBitmap(bg, 0, 0, null);
                r.drawWallpaper(c, w, h, true); // exactly as the live wallpaper draws
                if (i % 30 == 0) {
                    Thread.sleep(400); // let frame chunks load
                }
                if (frames.contains("," + i + ",")) {
                    try (FileOutputStream f = new FileOutputStream(new File(System.getenv("EFFECTS_DIR"), e + "_" + i + ".png"))) {
                        b.compress(Bitmap.CompressFormat.PNG, 100, f);
                    }
                }
            }
            r.close();
        }
    }

    /** Snow, then a switch to rain: the snow must be gone within a few seconds. */
    @Test
    public void snowLeavesAfterSwitch() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        Settings.get(app).edit().putBoolean("auto", false).putBoolean("random", false).putString("effect", "snow").apply();
        int w = 200, h = 430;
        java.util.concurrent.atomic.AtomicLong clock = new java.util.concurrent.atomic.AtomicLong(1000);
        MoodRenderer r = new MoodRenderer(app, clock::get, System::currentTimeMillis);
        r.settle();
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        for (int i = 0; i < 300; i++) {
            clock.addAndGet(33);
            b.eraseColor(0);
            r.draw(c, w, h, true);
        }
        org.junit.Assert.assertTrue("snow is drawn", lit(b) > 0);
        Settings.get(app).edit().putString("effect", "none").apply();
        for (int i = 0; i < 100; i++) { // 3.3 s
            clock.addAndGet(33);
            b.eraseColor(0);
            r.draw(c, w, h, true);
        }
        // Cloud frames load from assets in the background; snow pixels are white and small.
        org.junit.Assert.assertEquals("snow left after the switch", 0, white(b));
        r.close();
    }

    private static int lit(Bitmap b) {
        int n = 0;
        for (int y = 0; y < b.getHeight(); y++) {
            for (int x = 0; x < b.getWidth(); x++) {
                if (android.graphics.Color.alpha(b.getPixel(x, y)) > 40) {
                    n++;
                }
            }
        }
        return n;
    }

    private static int white(Bitmap b) {
        int n = 0;
        for (int y = 0; y < b.getHeight(); y++) {
            for (int x = 0; x < b.getWidth(); x++) {
                int p = b.getPixel(x, y);
                if (android.graphics.Color.alpha(p) > 40 && android.graphics.Color.red(p) > 230 && android.graphics.Color.blue(p) > 230 && android.graphics.Color.green(p) > 230) {
                    n++;
                }
            }
        }
        return n;
    }

    @Test
    public void renderSnow() throws Exception {
        assumeTrue(System.getenv("PREVIEW_DIR") != null);
        Application app = RuntimeEnvironment.getApplication();
        Settings.get(app).edit().putBoolean("auto", false).putBoolean("random", false).putString("effect", "snow").apply();
        float dens = app.getResources().getDisplayMetrics().density;
        int w = Math.round(390 * dens / 2);
        int h = Math.round(844 * dens / 2);
        java.util.concurrent.atomic.AtomicLong clock = new java.util.concurrent.atomic.AtomicLong(1000);
        MoodRenderer r = new MoodRenderer(app, clock::get, System::currentTimeMillis);
        r.settle();
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        for (int i = 0; i < 260; i++) {
            clock.addAndGet(33);
            b.eraseColor(0xFF1B2838);
            r.draw(c, w, h, true);
            if (i >= 140 && i % 3 == 0) {
                save(b, String.format(java.util.Locale.ROOT, "snowf_%03d.png", i));
            }
        }
        r.close();
    }

    @Test
    public void renderWallpaperSetup() throws Exception {
        assumeTrue(System.getenv("PREVIEW_DIR") != null);
        WallpaperSetupActivity a = Robolectric.buildActivity(WallpaperSetupActivity.class).setup().get();
        ShadowLooper.idleMainLooper();
        View root = a.getWindow().getDecorView();
        int w = root.getResources().getDisplayMetrics().widthPixels;
        int h = root.getResources().getDisplayMetrics().heightPixels;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        save(b, "wallpaper_setup.png");
    }

    /** Two fingers spreading apart zoom the wallpaper photo in and update the slider. */
    @Test
    public void photoPinchZooms() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        PhotoPositionView v = new PhotoPositionView(app);
        v.setPhoto(Bitmap.createBitmap(800, 1200, Bitmap.Config.ARGB_8888));
        v.useDraft(0.5f, 0.5f, 1.0f);
        v.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 400, 800);
        android.widget.FrameLayout parent = new android.widget.FrameLayout(app);
        parent.addView(v);
        final int[] calls = {0};
        v.setZoomListener(() -> calls[0]++);
        long t = android.os.SystemClock.uptimeMillis();
        android.view.MotionEvent.PointerProperties[] props = new android.view.MotionEvent.PointerProperties[2];
        for (int i = 0; i < 2; i++) {
            props[i] = new android.view.MotionEvent.PointerProperties();
            props[i].id = i;
            props[i].toolType = android.view.MotionEvent.TOOL_TYPE_FINGER;
        }
        v.onTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, 200, 380, 0));
        float gap = 300;
        for (int step = 0; step <= 12; step++) {
            android.view.MotionEvent.PointerCoords[] coords = new android.view.MotionEvent.PointerCoords[2];
            coords[0] = new android.view.MotionEvent.PointerCoords();
            coords[1] = new android.view.MotionEvent.PointerCoords();
            coords[0].x = 200;
            coords[0].y = 400 - gap;
            coords[1].x = 200;
            coords[1].y = 400 + gap;
            int action = step == 0 ? (android.view.MotionEvent.ACTION_POINTER_DOWN | (1 << android.view.MotionEvent.ACTION_POINTER_INDEX_SHIFT)) : android.view.MotionEvent.ACTION_MOVE;
            v.onTouchEvent(android.view.MotionEvent.obtain(t, t + 20 * (step + 1), action, 2, props, coords, 0, 0, 1, 1, 0, 0, 0, 0));
            gap += 40;
        }
        System.out.println("zoom after pinch " + v.zoom() + " listener calls " + calls[0]);
        org.junit.Assert.assertTrue("zoom " + v.zoom(), v.zoom() > 1.5f);
        org.junit.Assert.assertTrue(calls[0] > 0);
        long u = t + 2000;
        for (int tap = 0; tap < 2; tap++) {
            long d = u + tap * 120;
            v.onTouchEvent(android.view.MotionEvent.obtain(d, d, android.view.MotionEvent.ACTION_DOWN, 200, 400, 0));
            v.onTouchEvent(android.view.MotionEvent.obtain(d, d + 40, android.view.MotionEvent.ACTION_UP, 200, 400, 0));
            ShadowLooper.idleMainLooper();
        }
        System.out.println("zoom after double tap " + v.zoom() + " anchor " + v.anchorX() + "," + v.anchorY());
        org.junit.Assert.assertEquals(1.0f, v.zoom(), 0.001f);
        org.junit.Assert.assertEquals(0.5f, v.anchorX(), 0.001f);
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

    private static boolean clickText(View v, String text) {
        if (v instanceof android.widget.TextView && text.contentEquals(((android.widget.TextView) v).getText())) {
            v.performClick();
            return true;
        }
        if (v instanceof android.view.ViewGroup) {
            for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) {
                if (clickText(((android.view.ViewGroup) v).getChildAt(i), text)) {
                    return true;
                }
            }
        }
        return false;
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
    public void renderWidgetKinds() throws Exception {
        assumeTrue(System.getenv("PREVIEW_DIR") != null && System.getenv("LIVE_DIR") != null);
        Application app = seed("rain");
        Settings.get(app).edit().putBoolean("wallpaperEnabled", true).putInt("widgetOpacity", Integer.parseInt(System.getenv().getOrDefault("OPACITY", "60"))).apply();
        WidgetRenderer r = new WidgetRenderer(app);
        int[] kinds = {WidgetProvider.CLOCK_NOW, WidgetProvider.HOURS, WidgetProvider.DAYS, WidgetProvider.CLOCK_HOURS, WidgetProvider.CLOCK_DAYS};
        String[] names = {"w_clock_now", "w_hours", "w_days", "w_clock_hours", "w_clock_days"};
        for (int i = 0; i < kinds.length; i++) {
            boolean tall = kinds[i] == WidgetProvider.CLOCK_HOURS || kinds[i] == WidgetProvider.CLOCK_DAYS;
            Bitmap b = widgetImage(app, r, kinds[i], 360, tall ? 200 : 110, 0xFF3A5A70, false);
            save(b, names[i] + ".png");
        }
    }

    /** Widget picker previews (Korean, a fixed time, a full week) written into the app's resources. */
    @Test
    @Config(sdk = 34, qualifiers = "ko-rKR-w411dp-h891dp-xxhdpi")
    public void renderWidgetPreviews() throws Exception {
        String out = System.getenv("PREVIEW_RES");
        assumeTrue(out != null && System.getenv("LIVE_DIR") != null);
        Application app = seed("sun");
        String live = System.getenv("LIVE_DIR");
        JSONObject land = new JSONObject(new String(Files.readAllBytes(Paths.get(live, "land.json")), StandardCharsets.UTF_8))
                .getJSONObject("response").getJSONObject("body").getJSONObject("items").getJSONArray("item").getJSONObject(0);
        JSONObject ta = new JSONObject(new String(Files.readAllBytes(Paths.get(live, "ta.json")), StandardCharsets.UTF_8))
                .getJSONObject("response").getJSONObject("body").getJSONObject("items").getJSONArray("item").getJSONObject(0);
        String today = java.time.LocalDate.now(KmaLogic.KST).format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
        Files.write(WeeklyRepository.file(app).toPath(), new JSONObject().put("tmFc", today + "0600").put("fetchedAt", System.currentTimeMillis())
                .put("land", land).put("ta", ta).toString().getBytes(StandardCharsets.UTF_8));
        Settings.get(app).edit().putBoolean("wallpaperEnabled", true).putInt("widgetOpacity", 85).putInt("code", 0).apply();
        WidgetRenderer r = new WidgetRenderer(app);
        Object[][] list = {{WidgetProvider.SMALL, "small", 180, 90}, {WidgetProvider.HOURS, "hours", 340, 105}, {WidgetProvider.DAYS, "days", 340, 105},
                {WidgetProvider.CLOCK_NOW, "clock_now", 340, 105}, {WidgetProvider.CLOCK_HOURS, "clock_hours", 340, 200},
                {WidgetProvider.CLOCK_DAYS, "clock_days", 340, 200}};
        for (Object[] o : list) {
            Bitmap b = widgetImage(app, r, (Integer) o[0], (Integer) o[2], (Integer) o[3], 0x00000000, true);
            Bitmap small = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * 0.62f), Math.round(b.getHeight() * 0.62f), true);
            try (FileOutputStream f = new FileOutputStream(new File(out, "widget_preview_" + o[1] + ".png"))) {
                small.compress(Bitmap.CompressFormat.PNG, 100, f);
            }
        }
    }

    /** One widget drawn through its real layout, with its list rows drawn where the lists are. */
    private static Bitmap widgetImage(Application app, WidgetRenderer r, int kind, int wDp, int hDp, int backdrop, boolean fixedClock) throws Exception {
        float d = app.getResources().getDisplayMetrics().density;
        int w = Math.round(wDp * d);
        int h = Math.round(hDp * d);
        java.time.LocalDate today = java.time.LocalDate.now(KmaLogic.KST);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.eraseColor(backdrop);
        Canvas c = new Canvas(b);
        if (kind == WidgetProvider.SMALL) {
            c.drawBitmap(r.render(WidgetRenderer.SMALL, w, h), 0, 0, null);
            return b;
        }
        android.widget.RemoteViews rv = WidgetProvider.build(app, kind, 1, r, w, h);
        android.app.Activity act = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        android.widget.FrameLayout host = new android.widget.FrameLayout(act);
        act.setContentView(host);
        ShadowLooper.idleMainLooper();
        View v = rv.apply(app, host);
        host.addView(v);
        if (fixedClock && host.findViewById(R.id.clock_time) != null) {
            android.widget.TextClock time = host.findViewById(R.id.clock_time);
            android.widget.TextClock date = host.findViewById(R.id.clock_date);
            time.setFormat12Hour("'3:23'");
            time.setFormat24Hour("'3:23'");
            date.setFormat12Hour("'12월 1일 (화) 오후'");
            date.setFormat24Hour("'12월 1일 (화) 오후'");
        }
        ShadowLooper.idleMainLooper();
        host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        host.layout(0, 0, w, h);
        host.draw(c);
        for (int li = 0; li < 1; li++) {
            View list = host.findViewById(R.id.widget_list);
            if (list == null) {
                continue;
            }
            android.widget.LinearLayout rows = new android.widget.LinearLayout(app);
            rows.setOrientation(android.widget.LinearLayout.VERTICAL);
            JSONObject forecast = ForecastRepository.load(app);
            boolean days = kind == WidgetProvider.DAYS || kind == WidgetProvider.CLOCK_DAYS || li == 1;
            if (days) {
                for (WeeklyDays.Day[] row : WidgetRows.dayRows(WeeklyDays.build(forecast, WeeklyRepository.load(app), today))) {
                    rows.addView(WidgetRows.dayRow(app, row, today).apply(app, rows));
                }
            } else {
                String now = WidgetRows.nowStamp();
                for (JSONObject[] row : WidgetRows.hourRows(forecast, now)) {
                    rows.addView(WidgetRows.hourRow(app, row, now).apply(app, rows));
                }
            }
            int lw = list.getWidth();
            rows.measure(View.MeasureSpec.makeMeasureSpec(lw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            rows.layout(0, 0, lw, rows.getMeasuredHeight());
            float top = 0;
            for (View p = list; p != host; p = (View) p.getParent()) {
                top += p.getTop();
            }
            c.save();
            c.clipRect(0, top, w, top + list.getHeight());
            c.translate(list.getLeft(), top);
            rows.draw(c);
            c.restore();
        }
        return b;
    }

    @Test
    public void renderLauncherIcon() throws Exception {
        assumeTrue(System.getenv("PREVIEW_DIR") != null);
        Application app = RuntimeEnvironment.getApplication();
        android.graphics.drawable.Drawable icon = app.getDrawable(R.mipmap.app_launcher);
        int s = 432;
        Bitmap full = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        icon.setBounds(0, 0, s, s);
        icon.draw(new Canvas(full));
        // The adaptive icon draws with the system mask already applied.
        Bitmap out = Bitmap.createBitmap(s * 3, s, Bitmap.Config.ARGB_8888);
        out.eraseColor(0xFFF3F6FA);
        Canvas c = new Canvas(out);
        c.drawBitmap(full, 0, 0, null);
        Bitmap small = Bitmap.createScaledBitmap(full, s / 3, s / 3, true);
        c.drawBitmap(small, s + s / 3f, s / 3f, null);
        android.graphics.drawable.Drawable mono = app.getDrawable(R.drawable.ic_launcher);
        mono.setBounds(2 * s + s / 4, s / 4, 3 * s - s / 4, s - s / 4);
        mono.setTint(0xFF1C2733);
        mono.draw(c);
        save(out, "launcher.png");
    }

    @Test
    @Config(sdk = 34, qualifiers = "ko-rKR-w411dp-h891dp-xxhdpi")
    public void renderSettings() throws Exception {
        assumeTrue(System.getenv("PREVIEW_DIR") != null && System.getenv("LIVE_DIR") != null);
        Application app = seed("sun");
        org.robolectric.Shadows.shadowOf(app).grantPermissions("android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_FINE_LOCATION");
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper();
        if (System.getenv("LIVE_TAB") != null) {
            clickText(a.getWindow().getDecorView(), "날씨라이브");
            ShadowLooper.idleMainLooper();
        }
        View root = a.getWindow().getDecorView();
        int w = root.getResources().getDisplayMetrics().widthPixels;
        int h = 9000;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
        // Draw the scrolling content at full length.
        android.view.ViewGroup content = a.findViewById(android.R.id.content);
        View inner = content.getChildAt(0);
        while (inner instanceof android.view.ViewGroup && !(inner instanceof android.widget.ScrollView) && ((android.view.ViewGroup) inner).getChildCount() > 0) {
            View next = null;
            for (int i = 0; i < ((android.view.ViewGroup) inner).getChildCount(); i++) {
                if (((android.view.ViewGroup) inner).getChildAt(i) instanceof android.widget.ScrollView) {
                    next = ((android.view.ViewGroup) inner).getChildAt(i);
                }
            }
            if (next == null) {
                break;
            }
            inner = next;
        }
        View target = inner instanceof android.widget.ScrollView ? ((android.widget.ScrollView) inner).getChildAt(0) : content;
        target.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        target.layout(0, 0, w, target.getMeasuredHeight());
        Bitmap b = Bitmap.createBitmap(w, target.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFF0E1622);
        target.draw(new Canvas(b));
        save(b, "settings.png");
    }

    @Test
    @Config(sdk = 34, qualifiers = "ko-rKR-w411dp-h891dp-xxhdpi")
    public void renderPlaces() throws Exception {
        assumeTrue(System.getenv("PREVIEW_DIR") != null && System.getenv("LIVE_DIR") != null);
        Application app = seed("sun");
        org.robolectric.Shadows.shadowOf(app).grantPermissions("android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_FINE_LOCATION");
        Settings.get(app).edit().putString("places", new JSONArray()
                .put(new JSONObject().put("id", "p1").put("name", "해운대구").put("admin", "부산광역시").put("lat", 35.16).put("lon", 129.16))
                .put(new JSONObject().put("id", "p2").put("name", "제주시").put("admin", "제주특별자치도").put("lat", 33.5).put("lon", 126.53)).toString()).apply();
        byte[] f = Files.readAllBytes(ForecastRepository.file(app).toPath());
        Files.write(new File(app.getFilesDir(), "forecast-p1.json").toPath(), f);
        ForecastActivity a = Robolectric.buildActivity(ForecastActivity.class).setup().get();
        ShadowLooper.idleMainLooper();
        java.lang.reflect.Method swipe = ForecastActivity.class.getDeclaredMethod("swipePlace", float.class);
        swipe.setAccessible(true);
        swipe.invoke(a, -200f);
        ShadowLooper.idleMainLooper();
        org.junit.Assert.assertEquals(1, Places.activeIndex(app));
        java.lang.reflect.Method show = ForecastActivity.class.getDeclaredMethod("showPlaces");
        show.setAccessible(true);
        show.invoke(a);
        ShadowLooper.idleMainLooper();
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        saveDialog(d, "places.png");
        java.lang.reflect.Method add = ForecastActivity.class.getDeclaredMethod("addPlace");
        add.setAccessible(true);
        add.invoke(a);
        ShadowLooper.idleMainLooper();
        saveDialog(org.robolectric.shadows.ShadowDialog.getLatestDialog(), "place_add.png");
    }

    private static void saveDialog(android.app.Dialog d, String name) throws Exception {
        View root = d.getWindow().getDecorView();
        int w = root.getResources().getDisplayMetrics().widthPixels;
        int h = root.getResources().getDisplayMetrics().heightPixels;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFF0E1622);
        root.draw(new Canvas(b));
        save(b, name);
    }

    @Test
    public void renderToday() throws Exception {
        assumeTrue(System.getenv("PREVIEW_DIR") != null && System.getenv("LIVE_DIR") != null);
        Application app = seed("rain");
        org.robolectric.Shadows.shadowOf(app).grantPermissions("android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_FINE_LOCATION");
        if (System.getenv("WALLPAPER_LOST") != null) {
            Settings.get(app).edit().putBoolean("wallpaperEnabled", true).apply();
            Files.write(MoodWallpaperService.photoFile(app).toPath(), new byte[]{1});
        }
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

    @Test
    public void renderTabs() throws Exception {
        assumeTrue(System.getenv("PREVIEW_DIR") != null && System.getenv("LIVE_DIR") != null);
        Application app = seed("rain");
        org.robolectric.Shadows.shadowOf(app).grantPermissions("android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_FINE_LOCATION");
        ForecastActivity a = Robolectric.buildActivity(ForecastActivity.class).setup().get();
        View root = a.getWindow().getDecorView();
        String[] tabs = {"오늘", "주간", "전국", "대기", "영상"};
        for (int i = 0; i < tabs.length; i++) {
            java.util.ArrayList<View> found = new java.util.ArrayList<>();
            root.findViewsWithText(found, tabs[i], View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            for (View v : found) {
                if (v.isClickable()) {
                    v.performClick();
                    break;
                }
            }
            ShadowLooper.idleMainLooper();
            int w = root.getResources().getDisplayMetrics().widthPixels;
            int h = root.getResources().getDisplayMetrics().heightPixels;
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, w, h);
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            root.draw(new Canvas(b));
            save(b, "tab" + i + ".png");
        }
    }
}
