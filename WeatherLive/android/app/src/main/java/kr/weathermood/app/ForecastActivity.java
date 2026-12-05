package kr.weathermood.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.json.JSONObject;

/** First screen: forecast tabs over the live weather effects. Settings open from the menu. */
public class ForecastActivity extends Activity {
    private static final int TEXT = HourlyChartView.TEXT;
    private static final int MUTED = HourlyChartView.MUTED;
    private static final int TEMP = 0xFFE8C95A;
    private static final int CARD = 0x80141E2A;
    private static final String[] TABS = {"오늘", "주간", "전국", "대기", "영상"};
    private static final int[] TAB_ICONS = {NavIconView.TODAY, NavIconView.WEEK, NavIconView.MAP, NavIconView.AIR, NavIconView.MEDIA};
    private static final int GOLD = 0xFFE8D29A;
    private static final int SOFT = 0xFFC9D4DF;
    private static final int RAIN = 0xFF7FB8F0;
    private static final int GLASS = 0xB8141E2C;

    private SharedPreferences prefs;
    private EffectsView effects;
    private TextView place;
    private Button updateBar;
    private FrameLayout page;
    private final NavIconView[] tabIcons = new NavIconView[TABS.length];
    private final TextView[] tabLabels = new TextView[TABS.length];
    private LinearLayout dots;
    private LinearLayout wallpaperBar;
    private int tab;
    /** 0 radar, 1 satellite. */
    private int media;
    private FramePlayerView player;
    private String playerKey = "";
    private WindMapView wind;
    private String windKey = "";
    private boolean windForced;
    private boolean askedLocation;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable minuteTick = new Runnable() {
        @Override
        public void run() {
            render();
            handler.postDelayed(this, 60000L);
        }
    };
    private final SharedPreferences.OnSharedPreferenceChangeListener changes = (p, key) -> {
        if (key == null) {
            return;
        }
        if (key.equals("nx") || key.equals("ny") || key.equals("weatherAt")) {
            ForecastRepository.refresh(this, false);
            WeeklyRepository.refresh(this, false);
            AirRepository.refresh(this, false);
            PlaceName.update(this);
        }
        if ((key.equals("nationalAt") || key.equals("extrasAt")) && (tab == 2 || tab == 4)) {
            handler.post(this::render);
        }
        if (key.startsWith("update")) {
            handler.post(this::render);
        }
        if (key.equals("placeAdmin")) {
            AirRepository.refresh(this, false);
        }
        if (key.equals("placeIndex") || key.equals("places")) {
            handler.post(() -> {
                refreshPlace(false);
                render();
            });
        }
        if (key.equals("forecastAt") || key.equals("weatherAt")) {
            handler.post(this::rebuildPlaces);
        }
        if (key.equals("airAt") || key.equals("weeklyAt") || key.startsWith("weeklyError") || key.equals("forecastAt") || key.startsWith("forecastError") || key.equals("weatherAt") || key.equals("placeName")
                || key.equals("status") || key.equals("weatherError") || key.equals("apiKey")) {
            handler.post(this::render);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Settings.applyInstallDefaults(this);
        prefs = Settings.get(this);
        tab = savedInstanceState != null ? savedInstanceState.getInt("tab", 0) : 0;
        media = savedInstanceState != null ? savedInstanceState.getInt("media", 0) : 0;
        if (savedInstanceState == null) {
            // A fresh start always opens on the current location.
            Places.select(this, 0);
        }
        getWindow().setBackgroundDrawable(new ColorDrawable(-16051680));
        getWindow().setStatusBarColor(-16051680);
        getWindow().setNavigationBarColor(-16051680);

        FrameLayout root = new FrameLayout(this);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{-16051680, -15456717, -16051680}));
        effects = new EffectsView(this);
        root.addView(effects, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            int bottom = insets.getSystemWindowInsetBottom();
            column.setPadding(0, top, 0, bottom);
            return insets;
        });

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(8), dp(16), 0);
        FrameLayout add = iconButton(NavIconView.PLUS, 0xFF0E1622, GOLD, "지역 추가");
        add.setOnClickListener(v -> addPlace());
        bar.addView(add, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout pill = new LinearLayout(this);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(14), 0, dp(16), 0);
        GradientDrawable pillBg = round(0x0FFFFFFF, 20);
        pillBg.setStroke(dp(1), 0x2EFFFFFF);
        pill.setBackground(pillBg);
        pill.addView(new NavIconView(this, NavIconView.PIN, GOLD), new LinearLayout.LayoutParams(dp(16), dp(16)));
        place = text("", 15, TEXT);
        place.setPadding(dp(6), 0, 0, 0);
        place.setSingleLine();
        place.setEllipsize(android.text.TextUtils.TruncateAt.END);
        pill.addView(place, new LinearLayout.LayoutParams(-2, -2));
        pill.setClickable(true);
        pill.setContentDescription("지역 선택");
        pill.setOnClickListener(v -> showPlaces());
        LinearLayout middle = new LinearLayout(this);
        middle.setGravity(Gravity.CENTER);
        middle.setPadding(dp(8), 0, dp(8), 0);
        middle.addView(pill, new LinearLayout.LayoutParams(-2, dp(40)));
        bar.addView(middle, new LinearLayout.LayoutParams(0, -2, 1.0f));
        // Settings: a labelled pill (앱 설정 and 날씨라이브 effects inside).
        LinearLayout menu = new LinearLayout(this);
        menu.setGravity(Gravity.CENTER_VERTICAL);
        menu.setPadding(dp(12), 0, dp(14), 0);
        menu.setBackground(round(0x14FFFFFF, 22));
        menu.setClickable(true);
        menu.setContentDescription("설정");
        menu.addView(new NavIconView(this, NavIconView.MENU, TEXT), new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView menuText = text("설정", 14, TEXT);
        menuText.setTypeface(Typeface.DEFAULT_BOLD);
        menuText.setPadding(dp(6), 0, 0, 0);
        menu.addView(menuText);
        menu.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class)));
        bar.addView(menu, new LinearLayout.LayoutParams(-2, dp(44)));
        column.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, dp(8), 0, 0);
        column.addView(dots, new LinearLayout.LayoutParams(-1, -2));
        updateBar = button("");
        updateBar.setTextSize(14);
        updateBar.setOnClickListener(v -> {
            if (UpdateManager.available(prefs) && !UpdateManager.busy()) {
                UpdateManager.install(this);
                render();
            }
        });
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(-1, dp(44));
        ulp.setMargins(dp(12), 0, dp(12), dp(4));
        column.addView(updateBar, ulp);
        // Shown when the live wallpaper was turned off by the system (for example after an update).
        wallpaperBar = new LinearLayout(this);
        wallpaperBar.setGravity(Gravity.CENTER_VERTICAL);
        wallpaperBar.setPadding(dp(16), 0, dp(4), 0);
        wallpaperBar.setBackground(round(0xF2E8D29A, 22));
        TextView wallpaperText = new TextView(this);
        wallpaperText.setText("업데이트 후 배경화면이 해제됐어요 · 눌러서 다시 적용");
        wallpaperText.setTextColor(0xFF0E1622);
        wallpaperText.setTextSize(14);
        wallpaperText.setTypeface(Typeface.DEFAULT_BOLD);
        wallpaperText.setMaxLines(2);
        wallpaperBar.addView(wallpaperText, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView wallpaperClose = new TextView(this);
        wallpaperClose.setText("✕");
        wallpaperClose.setTextColor(0xFF0E1622);
        wallpaperClose.setTextSize(18);
        wallpaperClose.setGravity(Gravity.CENTER);
        wallpaperClose.setContentDescription("그만 보기");
        wallpaperClose.setOnClickListener(v -> {
            prefs.edit().putBoolean("liveWallpaperSet", false).apply();
            renderWallpaperBar();
        });
        wallpaperBar.addView(wallpaperClose, new LinearLayout.LayoutParams(dp(44), dp(44)));
        wallpaperBar.setClickable(true);
        wallpaperBar.setOnClickListener(v -> {
            try {
                startActivity(WallpaperSetupActivity.previewIntent(this));
            } catch (RuntimeException e) {
                startActivity(new Intent(this, WallpaperSetupActivity.class));
            }
        });
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-1, -2);
        wlp.setMargins(dp(12), dp(6), dp(12), dp(4));
        wallpaperBar.setMinimumHeight(dp(48));
        column.addView(wallpaperBar, wlp);

        page = new FrameLayout(this);
        column.addView(page, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        LinearLayout nav = new LinearLayout(this);
        GradientDrawable navBg = round(0xE6141E2C, 32);
        navBg.setStroke(dp(1), 0x1AFFFFFF);
        nav.setBackground(navBg);
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setClickable(true);
            item.setContentDescription(TABS[i]);
            item.setOnClickListener(v -> {
                tab = index;
                render();
            });
            NavIconView icon = new NavIconView(this, TAB_ICONS[i], MUTED);
            item.addView(icon, new LinearLayout.LayoutParams(dp(22), dp(22)));
            TextView label = new TextView(this);
            label.setText(TABS[i]);
            label.setTextSize(13);
            label.setTypeface(Typeface.DEFAULT_BOLD);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0, dp(2), 0, 0);
            item.addView(label, new LinearLayout.LayoutParams(-2, -2));
            nav.addView(item, new LinearLayout.LayoutParams(0, -1, 1.0f));
            tabIcons[i] = icon;
            tabLabels[i] = label;
        }
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-1, dp(64));
        nlp.setMargins(dp(16), dp(6), dp(16), dp(12));
        column.addView(nav, nlp);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // First use: once the location question has been answered, show what the live effects look like.
        if (!prefs.getBoolean("tourShown", false) && (askedLocation || WeatherRepository.hasLocation(this))) {
            handler.postDelayed(() -> EffectTour.showOnce(this), 600L);
        }
        prefs.registerOnSharedPreferenceChangeListener(changes);
        effects.start();
        UpdateManager.check(this, false);
        UmbrellaAlert.schedule(this);
        // The umbrella alert needs notification permission on Android 13+; asked once.
        if (Build.VERSION.SDK_INT >= 33 && UmbrellaAlert.enabled(prefs) && !prefs.getBoolean("askedNotify", false)
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED
                && WeatherRepository.hasLocation(this)) {
            prefs.edit().putBoolean("askedNotify", true).apply();
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 11);
        }
        if (WeatherRepository.configured(prefs)) {
            if (!WeatherRepository.hasLocation(this)) {
                if (askedLocation) {
                    refreshPlace(false);
                    render();
                    handler.postDelayed(minuteTick, 60000L);
                    return;
                }
                askedLocation = true;
                requestPermissions(new String[]{"android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_FINE_LOCATION"}, 10);
            } else {
                WeatherRepository.refresh(this, false);
            }
            ForecastRepository.refresh(this, false);
            WeeklyRepository.refresh(this, false);
            AirRepository.refresh(this, false);
            PlaceName.update(this);
            refreshPlace(false);
        }
        render();
        handler.postDelayed(minuteTick, 60000L);
    }

    @Override
    protected void onPause() {
        // Effect or settings changes show up on the widgets when leaving the app.
        WidgetProvider.updateAll(this);
        handler.removeCallbacks(minuteTick);
        prefs.unregisterOnSharedPreferenceChangeListener(changes);
        effects.stop();
        WeatherRepository.stopForegroundLocation();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        effects.close();
        if (player != null) {
            player.close();
        }
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", tab);
        outState.putInt("media", media);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 10 && WeatherRepository.hasLocation(this)) {
            WeatherRepository.refresh(this, true);
        }
        render();
    }

    private void refreshNow() {
        if (WeatherRepository.configured(prefs) && WeatherRepository.hasLocation(this)) {
            WeatherRepository.refresh(this, true);
        }
        ForecastRepository.refresh(this, true);
        WeeklyRepository.refresh(this, true);
        AirRepository.refresh(this, true);
        refreshPlace(true);
        UpdateManager.check(this, true);
        if (tab == 2) {
            NationalRepository.refresh(this, true);
        }
        if (tab == 2 || tab == 4) {
            ExtrasRepository.refresh(this, true);
        }
        render();
    }

    private void render() {
        renderUpdate();
        renderWallpaperBar();
        place.setText(placeLabel(Places.active(this)));
        effects.setForcedEffect(placeEffect(Places.active(this)));
        for (int i = 0; i < TABS.length; i++) {
            int c = i == tab ? GOLD : 0xFF8E9DAD;
            tabIcons[i].setColor(c);
            tabLabels[i].setTextColor(c);
        }
        renderDots();
        for (TextView l : tabLabels) {
            l.setTextSize(Math.max(10, 11 + 2 * Settings.textStep(prefs)));
        }
        page.removeAllViews();
        if (tab == 2) {
            NationalRepository.refresh(this, false);
            ExtrasRepository.refresh(this, false);
            page.addView(nationalPage());
            return;
        }
        if (tab == 4) {
            ExtrasRepository.refresh(this, false);
            if (media == 3) {
                NationalRepository.refresh(this, false);
            }
            page.addView(mediaPage());
            return;
        }
        if (!WeatherRepository.configured(prefs)) {
            page.addView(notice("기상청 인증키를 등록하면 예보를 볼 수 있어요.\n오른쪽 위 ☰ 설정에서 ‘인증키 등록’을 눌러 주세요.", true));
            return;
        }
        if (Places.active(this) == null) {
            page.addView(notice("현재 위치의 예보를 보려면 위치 권한이 필요해요.\n권한을 허용하거나, 왼쪽 위 + 버튼으로 지역을 추가해 주세요.", false));
            return;
        }
        page.addView(tab == 0 ? todayPage() : tab == 1 ? weeklyPage() : airPage());
    }

    /** Banner shown only when a newer version is published, with download progress or error. */
    /**
     * Remembers that our live wallpaper is in use; when the system later drops it
     * (as some phones do on an app update), offers to apply it again.
     */
    private void renderWallpaperBar() {
        boolean selected = MoodWallpaperService.selected(this);
        if (selected && !prefs.getBoolean("liveWallpaperSet", false)) {
            prefs.edit().putBoolean("liveWallpaperSet", true).apply();
        }
        // Before this check existed: effects on and a photo saved means it had been applied.
        boolean was = prefs.contains("liveWallpaperSet") ? prefs.getBoolean("liveWallpaperSet", false)
                : prefs.getBoolean("wallpaperEnabled", false) && MoodWallpaperService.photoFile(this).exists();
        wallpaperBar.setVisibility(!selected && was ? View.VISIBLE : View.GONE);
    }

    private void renderUpdate() {
        if (!UpdateManager.available(prefs)) {
            updateBar.setVisibility(View.GONE);
            return;
        }
        updateBar.setVisibility(View.VISIBLE);
        String error = prefs.getString("updateError", "");
        if (prefs.contains("updateProgress") && error.isEmpty()) {
            int pct = prefs.getInt("updateProgress", 0);
            updateBar.setText(pct >= 100 ? "설치 화면을 여는 중…" : "새 버전 " + UpdateManager.newVersion(prefs) + " 내려받는 중 " + pct + "%");
        } else if (!error.isEmpty()) {
            updateBar.setText(error + " · 눌러서 다시 시도");
        } else {
            updateBar.setText("새 버전 " + UpdateManager.newVersion(prefs) + " · 눌러서 업데이트");
        }
    }

    private View nationalPage() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(8), dp(12), dp(12));
        JSONObject data = NationalRepository.load(this);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(CARD, 18));
        card.setPadding(dp(6), dp(8), dp(6), dp(8));
        if (data == null) {
            TextView t = text(WeatherRepository.configured(prefs) ? "전국 날씨를 불러오는 중입니다…" : "기상청 인증키를 등록하면 전국 날씨를 볼 수 있어요.", 15, TEXT);
            t.setPadding(dp(10), dp(10), dp(10), dp(10));
            card.addView(t);
            content.addView(card, new LinearLayout.LayoutParams(-1, -2));
        } else {
            NationalMapView map = new NationalMapView(this);
            map.setCities(data.optJSONArray("cities"));
            card.addView(map, new LinearLayout.LayoutParams(-1, 0, 1.0f));
            String at = Instant.ofEpochMilli(data.optLong("fetchedAt")).atZone(KmaLogic.KST).format(DateTimeFormatter.ofPattern("MM/dd HH:mm"));
            String error = data.optString("error", "");
            TextView src = text("기상청 초단기실황·예보 · " + at + " 기준" + (error.isEmpty() ? "" : " · 일부 도시 실패: " + error), 12, MUTED);
            src.setPadding(dp(10), dp(4), dp(10), 0);
            card.addView(src);
            content.addView(card, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        }
        content.addView(warningsCard(), new LinearLayout.LayoutParams(-1, -2));
        return content;
    }

    /** Warnings in effect, a few lines; tap for the full text and the recent announcements. */
    private View warningsCard() {
        JSONObject extras = ExtrasRepository.load(this);
        JSONObject w = extras == null ? null : extras.optJSONObject("warnings");
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(CARD, 18));
        card.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        TextView title = text("기상특보", 15, TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);
        String body;
        if (w == null) {
            String error = extras == null ? "" : extras.optString("warningsError", "");
            body = !error.isEmpty() ? error.replaceFirst("^[^·]*· ", "")
                    : WeatherRepository.configured(prefs) ? "불러오는 중입니다…" : "기상청 인증키를 등록하면 볼 수 있어요.";
        } else {
            String status = w.optString("status");
            body = status.isEmpty() || status.contains("없음") ? "현재 발효 중인 특보가 없어요." : status;
            String pre = w.optString("preliminary");
            if (!pre.isEmpty() && !pre.contains("없음")) {
                body += "\n[예비특보]\n" + pre;
            }
        }
        TextView t = text(body, 13, TEXT);
        t.setMaxLines(4);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setLineSpacing(0, 1.15f);
        t.setPadding(0, dp(4), 0, 0);
        card.addView(t);
        if (w != null) {
            TextView more = text(ExtrasRepository.issued(w.optString("tmFc")) + " · 눌러서 자세히", 12, MUTED);
            more.setPadding(0, dp(4), 0, 0);
            card.addView(more);
            final String full = body;
            card.setOnClickListener(v -> showWarnings(full, w));
        }
        lp.topMargin = dp(8);
        card.setLayoutParams(lp);
        return card;
    }

    private void showWarnings(String body, JSONObject w) {
        StringBuilder sb = new StringBuilder(body);
        org.json.JSONArray list = w.optJSONArray("list");
        if (list != null && list.length() > 0) {
            sb.append("\n\n[최근 발표]");
            for (int i = 0; i < list.length(); i++) {
                sb.append("\n").append(list.optString(i));
            }
        }
        sb.append("\n\n").append(ExtrasRepository.issued(w.optString("tmFc"))).append(" · 기상청 기상특보");
        TextView t = new TextView(this);
        t.setText(sb);
        t.setTextSize(14);
        t.setTextIsSelectable(true);
        t.setPadding(dp(22), dp(12), dp(22), dp(8));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(t);
        new android.app.AlertDialog.Builder(this).setTitle("기상특보").setView(scroll).setPositiveButton("닫기", null).show();
    }

    private void lightningCard(LinearLayout card) {
        JSONObject extras = ExtrasRepository.load(this);
        org.json.JSONArray strikes = extras == null ? null : extras.optJSONArray("lightning");
        if (strikes == null) {
            String error = extras == null ? "" : extras.optString("lightningError", "");
            TextView t = text(!error.isEmpty() ? error.replaceFirst("^[^·]*· ", "")
                    : !WeatherRepository.configured(prefs) ? "기상청 인증키를 등록하면 볼 수 있어요." : "낙뢰 자료를 불러오는 중입니다…", 15, TEXT);
            t.setPadding(dp(10), dp(10), dp(10), dp(10));
            card.addView(t);
            return;
        }
        LightningMapView map = new LightningMapView(this);
        long at = extras.optLong("fetchedAt");
        map.setStrikes(strikes, at);
        card.addView(map, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        String when = Instant.ofEpochMilli(at).atZone(KmaLogic.KST).format(DateTimeFormatter.ofPattern("MM/dd HH:mm"));
        TextView src = text((strikes.length() == 0 ? "최근 1시간 낙뢰 없음" : "최근 1시간 낙뢰 " + strikes.length() + "회")
                + " · 노랑 10분 이내, 주황 30분 이내, 빨강 1시간 이내 · 기상청 " + when + " 기준", 12, MUTED);
        src.setPadding(dp(10), dp(2), dp(10), 0);
        card.addView(src);
    }

    private void windCard(LinearLayout card) {
        JSONObject data = NationalRepository.load(this);
        org.json.JSONArray cities = data == null ? null : data.optJSONArray("cities");
        String key = data == null ? "" : String.valueOf(data.optLong("fetchedAt"));
        if (wind == null || !key.equals(windKey)) {
            wind = new WindMapView(this);
            windKey = key;
            if (wind.setCities(cities) == 0) {
                wind = null;
                // Data saved by an older version has no wind: fetch once now.
                if (data != null && !windForced) {
                    windForced = true;
                    NationalRepository.refresh(this, true);
                }
            }
        }
        if (wind == null) {
            TextView t = text(!WeatherRepository.configured(prefs) ? "기상청 인증키를 등록하면 볼 수 있어요." : "바람 자료를 불러오는 중입니다…", 15, TEXT);
            t.setPadding(dp(10), dp(10), dp(10), dp(10));
            card.addView(t);
            return;
        }
        if (wind.getParent() != null) {
            ((android.view.ViewGroup) wind.getParent()).removeView(wind);
        }
        card.addView(wind, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        String when = Instant.ofEpochMilli(data.optLong("fetchedAt")).atZone(KmaLogic.KST).format(DateTimeFormatter.ofPattern("MM/dd HH:mm"));
        TextView src = text("도시 20곳 실황 풍향·풍속(m/s)을 이어 그린 바람 흐름 · 색: 하늘 2 미만, 초록 5, 노랑 9, 주황 14, 빨강 그 이상 · " + when + " 기준", 12, MUTED);
        src.setPadding(dp(10), dp(2), dp(10), 0);
        card.addView(src);
    }

    /** Radar and satellite animations. The player is kept across re-renders so it keeps playing. */
    private View mediaPage() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(8), dp(12), dp(12));
        // Segmented pill: the selected item is gold, like the bottom menu.
        LinearLayout switcher = new LinearLayout(this);
        GradientDrawable sw = round(0xE6141E2C, 22);
        sw.setStroke(dp(1), 0x1AFFFFFF);
        switcher.setBackground(sw);
        switcher.setPadding(dp(4), dp(4), dp(4), dp(4));
        String[] names = {"레이더", "위성", "낙뢰", "바람"};
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            TextView b = new TextView(this);
            b.setText(names[i]);
            b.setTextSize(16);
            b.setGravity(Gravity.CENTER);
            b.setTextColor(i == media ? 0xFF0E1622 : 0xFFB9C6D3);
            b.setTypeface(i == media ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            if (i == media) {
                b.setBackground(round(GOLD, 18));
            }
            b.setClickable(true);
            b.setOnClickListener(v -> {
                if (media != index) {
                    media = index;
                    render();
                }
            });
            switcher.addView(b, new LinearLayout.LayoutParams(0, dp(36), 1.0f));
        }
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(-1, -2);
        swLp.bottomMargin = dp(10);
        content.addView(switcher, swLp);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(CARD, 18));
        card.setPadding(dp(6), dp(8), dp(6), dp(8));
        content.addView(card, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        if (media == 2) {
            lightningCard(card);
            return content;
        }
        if (media == 3) {
            windCard(card);
            return content;
        }
        JSONObject extras = ExtrasRepository.load(this);
        org.json.JSONArray frames = null;
        String note;
        String kind = "radar";
        if (media == 0) {
            frames = extras == null ? null : extras.optJSONArray("radar");
            note = "기상청 레이더 합성영상 · 10분 간격 2시간";
        } else {
            JSONObject sat = extras == null ? null : extras.optJSONObject("satellite");
            frames = sat == null ? null : sat.optJSONArray("frames");
            kind = sat == null ? "sat" : sat.optString("kind");
            note = "천리안 2A호 " + ("rgbt".equals(kind) ? "컬러 영상" : "적외 영상(밤)") + " · 10분 간격 1시간";
        }
        if (frames == null || frames.length() == 0) {
            String error = extras == null ? "" : extras.optString(media == 0 ? "radarError" : "satelliteError", "");
            String msg = !error.isEmpty() ? error.replaceFirst("^[^·]*· ", "")
                    : !WeatherRepository.configured(prefs) ? "기상청 인증키를 등록하면 볼 수 있어요."
                    : extras == null ? "영상 목록을 불러오는 중입니다…" : "표시할 영상이 없어요. 잠시 후 다시 확인해 주세요.";
            TextView t = text(msg, 15, TEXT);
            t.setPadding(dp(10), dp(10), dp(10), dp(10));
            card.addView(t);
            return content;
        }
        String key = media + ":" + extras.optLong("fetchedAt");
        if (player == null || !key.equals(playerKey)) {
            if (player != null) {
                player.close();
            }
            player = new FramePlayerView(this, frames, TEXT, MUTED);
            playerKey = key;
        }
        if (player.getParent() != null) {
            ((android.view.ViewGroup) player.getParent()).removeView(player);
        }
        card.addView(player, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        TextView src = text(note, 12, MUTED);
        src.setPadding(dp(10), dp(2), dp(10), 0);
        card.addView(src);
        return content;
    }

    private static final String[] AIR_MESSAGES = {"공기가 깨끗해요", "대기가 평범한 상태예요", "공기가 좋지 않아요. 바깥 활동을 줄여 주세요", "공기가 매우 나빠요. 외출을 삼가 주세요"};

    private View airPage() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(8), dp(12), dp(12));
        scroll.addView(content);
        JSONObject data = AirRepository.load(this, Places.active(this));
        JSONObject air = data != null ? data.optJSONObject("air") : null;

        LinearLayout summary = new LinearLayout(this);
        summary.setGravity(Gravity.CENTER_VERTICAL);
        summary.setBackground(round(CARD, 18));
        summary.setPadding(dp(16), dp(16), dp(16), dp(16));
        int grade = -1;
        if (air != null) {
            try {
                grade = Integer.parseInt(air.optString("khaiGrade", "")) - 1;
            } catch (NumberFormatException e) {
                grade = -1;
            }
            if (grade < 0 || grade > 3) {
                grade = Math.max(AirBarsView.grade(AirBarsView.ITEMS[0], AirBarsView.value(air, "pm10Value")),
                        AirBarsView.grade(AirBarsView.ITEMS[1], AirBarsView.value(air, "pm25Value")));
            }
        }
        TextView badge = text(grade >= 0 ? AirBarsView.GRADES[grade] : "-", 30, -1);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(round(grade >= 0 ? AirBarsView.COLORS[grade] : 0x55FFFFFF, 10));
        summary.addView(badge, new LinearLayout.LayoutParams(dp(120), dp(76)));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(14), 0, 0, 0);
        String airError = data != null ? data.optString("airError", "") : "";
        String headline;
        if (!ApiKeys.key(prefs, ApiKeys.AIR).isEmpty() && data == null) {
            headline = "미세먼지를 불러오는 중입니다…";
        } else if (air == null) {
            headline = "미세먼지를 불러오지 못했습니다\n" + airError
                    + "\n\n공공데이터포털에서 ‘에어코리아 대기오염정보’와 ‘측정소정보’ 활용신청을 확인하고, 필요하면 ☰ 설정 → ‘인증키 등록’에 넣어 주세요.";
        } else {
            headline = grade >= 0 ? AIR_MESSAGES[grade] : "측정값이 없습니다";
        }
        // Without readings the grade box is empty: hide it so the message uses the full width.
        if (air == null) {
            badge.setVisibility(View.GONE);
            info.setPadding(0, 0, 0, 0);
        }
        TextView h = text(headline, air == null ? 14 : 16, TEXT);
        h.setLineSpacing(0, 1.2f);
        info.addView(h);
        if (air != null) {
            info.addView(text(air.optString("dataTime", "") + " 측정 · " + data.optString("station", "") + " 측정소", 13, MUTED));
            if (!data.optString("stationNote").isEmpty()) {
                info.addView(text(data.optString("stationNote"), 12, MUTED));
            }
        }
        summary.addView(info, new LinearLayout.LayoutParams(0, -2, 1.0f));
        content.addView(summary, new LinearLayout.LayoutParams(-1, -2));

        if (air != null) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(round(CARD, 18));
            card.setPadding(dp(4), dp(12), dp(4), dp(10));
            AirBarsView bars = new AirBarsView(this);
            bars.setAir(air);
            card.addView(bars, new LinearLayout.LayoutParams(-1, -2));
            TextView legend = text("● 좋음  ● 보통  ● 나쁨  ● 매우나쁨   ·   기준: 환경부 대기환경기준\n자료: 한국환경공단 에어코리아 (실시간 자료는 미확정 측정값)", 12, MUTED);
            android.text.SpannableString span = new android.text.SpannableString(legend.getText());
            int at = 0;
            for (int i = 0; i < 4; i++) {
                at = span.toString().indexOf('●', at);
                span.setSpan(new android.text.style.ForegroundColorSpan(AirBarsView.COLORS[i]), at, at + 1, 0);
                at++;
            }
            legend.setText(span);
            legend.setPadding(dp(12), dp(4), 0, 0);
            card.addView(legend);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(10);
            content.addView(card, lp);
        }

        LinearLayout uvCard = new LinearLayout(this);
        uvCard.setOrientation(LinearLayout.VERTICAL);
        uvCard.setBackground(round(CARD, 18));
        uvCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        int uv = data != null ? AirRepository.uvNow(data.optJSONObject("uv"), data.optString("uvIssue", ""), Instant.now()) : -1;
        String uvError = data != null ? data.optString("uvError", "") : "";
        TextView uvText;
        if (uv >= 0) {
            uvText = text("자외선 지수 " + uv + " · " + AirRepository.uvGrade(uv), 18, TEXT);
        } else if (!uvError.isEmpty()) {
            uvText = text("자외선 지수를 불러오지 못했습니다\n" + uvError
                    + "\n\n공공데이터포털에서 ‘기상청_생활기상지수 조회서비스’ 활용신청을 확인해 주세요.", 14, TEXT);
        } else {
            uvText = text(data == null ? "자외선 지수를 불러오는 중입니다…"
                    : "밤에는 없음".equals(uvMissing(data)) ? "밤에는 자외선 지수가 없어요" : "지금 시간의 자외선 지수가 없습니다", 15, TEXT);
        }
        uvText.setLineSpacing(0, 1.2f);
        uvCard.addView(uvText);
        if (uv >= 0) {
            uvCard.addView(text(PlaceName.admin(prefs) + " · 기상청 생활기상지수", 12, MUTED));
        }
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(-1, -2);
        ulp.topMargin = dp(10);
        content.addView(uvCard, ulp);
        return scroll;
    }

    private View weeklyPage() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(8), dp(12), dp(12));
        scroll.addView(content);
        Places.Place active = Places.active(this);
        JSONObject weekly = WeeklyRepository.load(this, active);
        String error = prefs.getString(active.key("weeklyError"), "");

        LinearLayout outlook = new LinearLayout(this);
        outlook.setOrientation(LinearLayout.VERTICAL);
        outlook.setBackground(round(CARD, 18));
        outlook.setPadding(dp(16), dp(14), dp(16), dp(14));
        String text = weekly != null ? weekly.optString("outlook", "").trim() : "";
        if (text.isEmpty()) {
            text = weekly == null
                    ? (error.isEmpty() ? "주간예보를 불러오는 중입니다…" : "주간예보를 불러오지 못했습니다\n" + error
                        + "\n\n공공데이터포털에서 ‘기상청_중기예보 조회서비스’ 활용신청이 승인됐는지 확인하고, ☰ 설정 → ‘인증키 등록’의 중기예보 칸에 그 인증키를 넣어 주세요.")
                    : "기상청 주간 전망 글이 아직 없습니다.";
        }
        TextView t = text(text.replace("\r", "").replace("○", "●").replaceAll("\n{2,}", "\n").trim(), 15, TEXT);
        t.setLineSpacing(0, 1.25f);
        outlook.addView(t);
        content.addView(outlook, new LinearLayout.LayoutParams(-1, -2));

        LocalDate today = LocalDate.now(KmaLogic.KST);
        java.util.List<WeeklyDays.Day> days = WeeklyDays.build(ForecastRepository.load(this, active), weekly, today);
        if (!days.isEmpty()) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(round(CARD, 18));
            card.setPadding(dp(4), dp(10), dp(4), dp(10));
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            WeeklyChartView chart = new WeeklyChartView(this);
            chart.setDays(days, today);
            hs.addView(chart);
            card.addView(hs);
            StringBuilder source = new StringBuilder("기상청 단기예보");
            if (weekly != null && weekly.optString("tmFc").length() == 12) {
                String tm = weekly.optString("tmFc");
                source.append(" + 중기예보(").append(weekly.optString("city")).append(") ")
                        .append(tm, 4, 6).append("/").append(tm, 6, 8).append(" ").append(tm, 8, 10).append(":00 발표");
            } else if (!error.isEmpty() && weekly == null) {
                source.append(" · 중기예보 연결 실패");
            }
            TextView src = text(source.toString(), 12, MUTED);
            src.setPadding(dp(10), dp(6), 0, 0);
            card.addView(src);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(10);
            content.addView(card, lp);
        }
        return scroll;
    }


    /**
     * Background effect for an added place in automatic mode, from its current
     * conditions; null keeps the current location's effect (and the user's own choice in manual mode).
     */
    private String placeEffect(Places.Place p) {
        if (p == null || p.here() || !prefs.getBoolean("auto", true)) {
            return null;
        }
        JSONObject f = ForecastRepository.load(this, p);
        if (f == null) {
            return null;
        }
        ZonedDateTime n = Instant.now().atZone(KmaLogic.KST);
        JSONObject hour = hourAt(f.optJSONArray("hours"), KmaLogic.date(n) + n.format(DateTimeFormatter.ofPattern("HH")) + "00");
        JSONObject now = f.optJSONObject("now");
        int sky = hour != null ? hour.optInt("SKY", 1) : 1;
        int pty;
        if (now != null && now.has("pty")) {
            pty = now.optInt("pty", 0);
            sky = now.optInt("sky", sky);
        } else if (hour != null) {
            pty = hour.optInt("PTY", 0);
        } else {
            return null;
        }
        double wind = now != null ? now.optDouble("wsd", 0) : hour != null ? hour.optDouble("WSD", 0) : 0;
        return WeatherRules.select(KmaLogic.code(pty, sky, 0), wind, n.getMonthValue(), Settings.isDay(prefs), p.lat);
    }

    private static String placeLabel(Places.Place p) {
        if (p == null) {
            return "지역 없음";
        }
        return p.here() ? (p.name.isEmpty() ? "현재 위치" : p.name) : p.name;
    }

    /** Fetches the selected place when it is not the current location (that one refreshes on its own). */
    private void refreshPlace(boolean force) {
        Places.Place p = Places.active(this);
        if (p == null || p.here()) {
            return;
        }
        ForecastRepository.refresh(this, p, force);
        WeeklyRepository.refresh(this, p, force);
        AirRepository.refresh(this, p, force);
    }

    /** Why there is no UV number: still loading, not connected, or night. */
    private static String uvMissing(JSONObject data) {
        if (data == null) {
            return "불러오는 중";
        }
        if (!data.optString("uvError", "").isEmpty()) {
            return "연결 안 됨";
        }
        int hour = Instant.now().atZone(KmaLogic.KST).getHour();
        return hour < 6 || hour >= 19 ? "밤에는 없음" : "정보 없음";
    }

    private void renderDots() {
        dots.removeAllViews();
        int n = Places.all(this).size();
        if (n < 2) {
            dots.setVisibility(View.GONE);
            return;
        }
        dots.setVisibility(View.VISIBLE);
        int active = Places.activeIndex(this);
        for (int i = 0; i < n; i++) {
            View d = new View(this);
            d.setBackground(round(i == active ? GOLD : 0x4DFFFFFF, 3));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(i == active ? 16 : 6), dp(6));
            lp.setMargins(dp(3), 0, dp(3), 0);
            dots.addView(d, lp);
        }
    }

    private long refreshSpinAt;

    /** Round refresh button; the spin carries over when the screen is rebuilt mid-turn. */
    private FrameLayout refreshButton() {
        FrameLayout f = iconButton(NavIconView.REFRESH, TEXT, 0x1FFFFFFF, "새로고침");
        View icon = f.getChildAt(0);
        long spun = System.currentTimeMillis() - refreshSpinAt;
        if (spun < 700) {
            icon.setRotation(360f * spun / 700f);
            icon.animate().rotation(360f).setDuration(700 - spun).start();
        }
        f.setOnClickListener(v -> {
            refreshSpinAt = System.currentTimeMillis();
            icon.animate().cancel();
            icon.setRotation(0f);
            icon.animate().rotation(360f).setDuration(700).start();
            refreshNow();
        });
        return f;
    }

    private FrameLayout iconButton(int kind, int iconColor, int fill, String description) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(round(fill, 22));
        f.setClickable(true);
        f.setContentDescription(description);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(20), dp(20));
        lp.gravity = Gravity.CENTER;
        f.addView(new NavIconView(this, kind, iconColor), lp);
        return f;
    }

    private android.app.Dialog placesDialog;
    private android.app.Dialog addDialog;
    private boolean placesEditing;
    private static final String[] POPULAR = {"서울", "부산", "대구", "인천", "광주", "대전", "울산", "세종",
            "수원", "춘천", "강릉", "청주", "전주", "포항", "여수", "제주"};

    private android.app.Dialog fullDialog() {
        android.app.Dialog d = new android.app.Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar);
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawable(new ColorDrawable(0xFF0E1622));
            d.getWindow().setStatusBarColor(0xFF0E1622);
            d.getWindow().setNavigationBarColor(0xFF0E1622);
        }
        return d;
    }

    /** Header for the place screens: back, title, optional action on the right. */
    private LinearLayout screenHeader(String title, android.app.Dialog dialog, String action, View.OnClickListener onAction) {
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(12), dp(16), dp(8));
        TextView back = text("‹", 22, TEXT);
        back.setGravity(Gravity.CENTER);
        back.setBackground(round(0x14FFFFFF, 22));
        back.setContentDescription("닫기");
        back.setOnClickListener(v -> dialog.dismiss());
        header.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView t = text(title, 17, TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        header.addView(t, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView act = text(action == null ? "" : action, 15, GOLD);
        act.setGravity(Gravity.CENTER);
        if (onAction != null) {
            act.setOnClickListener(onAction);
        }
        header.addView(act, new LinearLayout.LayoutParams(dp(64), dp(44)));
        return header;
    }

    /** Current temperature and icon of a place, from what is already saved. */
    private Object[] placeNow(Places.Place p) {
        if (p.here()) {
            if (prefs.contains("weatherAt")) {
                int code = prefs.getInt("code", -1);
                String icon = code >= 95 ? "thunder" : code >= 71 && code <= 86 && !(code >= 80 && code <= 82) ? "snow" : code >= 51 ? "rain" : code >= 1 ? "cloud" : "sun";
                return new Object[]{(double) prefs.getFloat("observedTemp", prefs.getFloat("temp", 0f)), icon, WeatherRules.description(code)};
            }
        }
        JSONObject f = ForecastRepository.load(this, p);
        if (f == null) {
            return null;
        }
        ZonedDateTime n = Instant.now().atZone(KmaLogic.KST);
        JSONObject hour = hourAt(f.optJSONArray("hours"), KmaLogic.date(n) + n.format(DateTimeFormatter.ofPattern("HH")) + "00");
        JSONObject now = f.optJSONObject("now");
        try {
            if (now != null && now.has("temp")) {
                JSONObject h = new JSONObject().put("PTY", now.optInt("pty", 0)).put("SKY", now.optInt("sky", hour == null ? 1 : hour.optInt("SKY", 1)));
                return new Object[]{now.optDouble("temp"), ForecastRepository.icon(h), ForecastRepository.describe(h)};
            }
        } catch (org.json.JSONException e) {
            // Fall back to the forecast hour.
        }
        if (hour != null && hour.has("TMP")) {
            return new Object[]{hour.optDouble("TMP"), ForecastRepository.icon(hour), ForecastRepository.describe(hour)};
        }
        return null;
    }

    /** 지역 관리: a card per place with its weather; 편집 shows reorder and delete. */
    private void showPlaces() {
        placesEditing = false;
        placesDialog = fullDialog();
        placesDialog.setOnDismissListener(d -> placesDialog = null);
        for (Places.Place p : Places.saved(prefs)) {
            ForecastRepository.refresh(this, p, false);
        }
        rebuildPlaces();
        placesDialog.show();
    }

    private void rebuildPlaces() {
        if (placesDialog == null) {
            return;
        }
        java.util.List<Places.Place> list = Places.all(this);
        int savedCount = Places.saved(prefs).size();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.addView(screenHeader("지역 관리", placesDialog, savedCount > 0 ? (placesEditing ? "완료" : "편집") : null,
                savedCount > 0 ? v -> {
                    placesEditing = !placesEditing;
                    rebuildPlaces();
                } : null));
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(4), dp(16), dp(16));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        int active = Places.activeIndex(this);
        for (int i = 0; i < list.size(); i++) {
            final int index = i;
            Places.Place p = list.get(i);
            LinearLayout card = glass(20);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(16), dp(14), dp(12), dp(14));
            if (i == active) {
                GradientDrawable g = round(GLASS, 20);
                g.setStroke(dp(2), GOLD);
                card.setBackground(g);
            }
            LinearLayout names = new LinearLayout(this);
            names.setOrientation(LinearLayout.VERTICAL);
            TextView name = text(placeLabel(p), 17, TEXT);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            names.addView(name);
            String sub = p.here() ? "현재 위치" : (p.admin.isEmpty() ? "추가한 지역" : p.admin);
            Object[] now = placeNow(p);
            if (now != null) {
                sub += " · " + now[2];
            }
            names.addView(text(sub, 13, SOFT));
            card.addView(names, new LinearLayout.LayoutParams(0, -2, 1.0f));
            if (placesEditing && !p.here()) {
                String id = p.id;
                int savedIndex = p.here() ? -1 : i - (list.get(0).here() ? 1 : 0);
                card.addView(editButton("↑", savedIndex > 0, v -> {
                    Places.move(this, id, -1);
                    rebuildPlaces();
                }));
                card.addView(editButton("↓", savedIndex < savedCount - 1, v -> {
                    Places.move(this, id, 1);
                    rebuildPlaces();
                }));
                card.addView(editButton("✕", true, v -> new android.app.AlertDialog.Builder(this)
                        .setMessage("‘" + p.name + "’ 지역을 삭제할까요?")
                        .setPositiveButton("삭제", (d, w) -> {
                            Places.remove(this, id);
                            rebuildPlaces();
                        })
                        .setNegativeButton("취소", null).show()));
            } else {
                if (now != null) {
                    android.widget.ImageView icon = new android.widget.ImageView(this);
                    icon.setImageDrawable(new EffectIcon((String) now[1], TEXT, dp(30)));
                    card.addView(icon, new LinearLayout.LayoutParams(dp(30), dp(30)));
                }
                TextView temp = text(now == null ? "--°" : Math.round((Double) now[0]) + "°", 26, TEXT);
                temp.setPadding(dp(10), 0, dp(4), 0);
                card.addView(temp);
                card.setOnClickListener(v -> {
                    Places.select(this, index);
                    placesDialog.dismiss();
                });
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(10);
            content.addView(card, lp);
        }
        if (list.isEmpty()) {
            content.addView(text("아직 지역이 없어요. 위치 권한을 허용하거나 아래에서 지역을 추가해 주세요.", 15, SOFT));
        }
        TextView hint = text(placesEditing ? "↑↓로 순서를 바꾸고 ✕로 삭제해요. 현재 위치는 항상 맨 위예요."
                : "카드를 누르면 그 지역으로 바뀌어요. 날씨 화면을 옆으로 밀어도 바꿀 수 있어요.", 13, SOFT);
        hint.setPadding(dp(4), dp(4), dp(4), dp(12));
        content.addView(hint);
        TextView add = text("+ 지역 추가 (" + savedCount + "/" + Places.MAX + ")", 16, savedCount >= Places.MAX ? SOFT : 0xFF0E1622);
        add.setTypeface(Typeface.DEFAULT_BOLD);
        add.setGravity(Gravity.CENTER);
        add.setShadowLayer(0, 0, 0, 0);
        add.setBackground(round(savedCount >= Places.MAX ? 0x22FFFFFF : GOLD, 24));
        add.setOnClickListener(v -> addPlace());
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, dp(52));
        alp.setMargins(dp(16), 0, dp(16), dp(16));
        root.addView(add, alp);
        placesDialog.setContentView(root);
    }

    private TextView editButton(String label, boolean enabled, View.OnClickListener click) {
        TextView b = text(label, 18, enabled ? TEXT : 0x44FFFFFF);
        b.setGravity(Gravity.CENTER);
        b.setBackground(round(0x14FFFFFF, 20));
        if (enabled) {
            b.setOnClickListener(click);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(40));
        lp.setMargins(dp(6), 0, 0, 0);
        b.setLayoutParams(lp);
        return b;
    }

    /** 지역 추가: search field, popular cities, results. */
    private void addPlace() {
        if (Places.saved(prefs).size() >= Places.MAX) {
            new android.app.AlertDialog.Builder(this).setMessage("지역은 " + Places.MAX + "곳까지 추가할 수 있어요. 지역 관리의 ‘편집’에서 하나를 삭제한 뒤 다시 추가해 주세요.")
                    .setPositiveButton("확인", null).show();
            return;
        }
        if (!android.location.Geocoder.isPresent()) {
            new android.app.AlertDialog.Builder(this).setMessage("이 휴대폰에서는 지역 검색을 쓸 수 없어요.").setPositiveButton("확인", null).show();
            return;
        }
        addDialog = fullDialog();
        addDialog.setOnDismissListener(d -> addDialog = null);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.addView(screenHeader("지역 추가 (" + Places.saved(prefs).size() + "/" + Places.MAX + ")", addDialog, null, null));
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(4), dp(16), dp(16));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.EditText field = new android.widget.EditText(this);
        field.setSingleLine();
        field.setHint("시·군·구나 동 이름 (예: 해운대구)");
        field.setTextColor(TEXT);
        field.setHintTextColor(0xFF8E9DAD);
        field.setTextSize(16 + 2 * Math.max(0, Settings.textStep(prefs)) - 2);
        field.setBackground(round(0x14FFFFFF, 22));
        field.setPadding(dp(16), 0, dp(16), 0);
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        searchRow.addView(field, new LinearLayout.LayoutParams(0, dp(48), 1.0f));
        TextView go = text("검색", 15, 0xFF0E1622);
        go.setTypeface(Typeface.DEFAULT_BOLD);
        go.setShadowLayer(0, 0, 0, 0);
        go.setGravity(Gravity.CENTER);
        go.setBackground(round(GOLD, 22));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(dp(72), dp(48));
        glp.setMargins(dp(8), 0, 0, 0);
        searchRow.addView(go, glp);
        content.addView(searchRow);

        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        TextView popularTitle = text("주요 도시", 13, SOFT);
        popularTitle.setPadding(dp(4), dp(16), 0, dp(6));
        content.addView(popularTitle);
        LinearLayout chipRow = null;
        for (int i = 0; i < POPULAR.length; i++) {
            if (i % 4 == 0) {
                chipRow = new LinearLayout(this);
                content.addView(chipRow);
            }
            String city = POPULAR[i];
            TextView chip = text(city, 15, TEXT);
            chip.setGravity(Gravity.CENTER);
            chip.setBackground(round(0x14FFFFFF, 18));
            chip.setOnClickListener(v -> {
                field.setText(city);
                searchPlace(city, results);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1.0f);
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            chipRow.addView(chip, lp);
        }
        TextView resultsTitle = text("", 13, SOFT);
        resultsTitle.setPadding(dp(4), dp(16), 0, dp(6));
        content.addView(resultsTitle);
        content.addView(results);
        results.setTag(resultsTitle);
        go.setOnClickListener(v -> searchPlace(field.getText().toString().trim(), results));
        field.setOnEditorActionListener((v, actionId, e) -> {
            searchPlace(field.getText().toString().trim(), results);
            return true;
        });
        addDialog.setContentView(root);
        addDialog.show();
    }

    private void searchPlace(String query, LinearLayout results) {
        if (query.isEmpty()) {
            return;
        }
        TextView title = (TextView) results.getTag();
        title.setText("‘" + query + "’ 검색 중…");
        results.removeAllViews();
        android.content.Context app = getApplicationContext();
        new Thread(() -> {
            java.util.List<android.location.Address> found;
            try {
                found = new android.location.Geocoder(app, Locale.KOREA).getFromLocationName(query, 8);
            } catch (java.io.IOException | IllegalArgumentException e) {
                found = null;
            }
            java.util.List<android.location.Address> list = new java.util.ArrayList<>();
            if (found != null) {
                for (android.location.Address a : found) {
                    if (a.hasLatitude() && a.getLatitude() > 32.5 && a.getLatitude() < 39 && a.getLongitude() > 124 && a.getLongitude() < 132.5) {
                        list.add(a);
                    }
                }
            }
            handler.post(() -> {
                if (addDialog == null) {
                    return;
                }
                if (list.isEmpty()) {
                    title.setText("‘" + query + "’ 지역을 찾지 못했어요. 시·군·구나 동 이름으로 다시 검색해 주세요.");
                    return;
                }
                title.setText("검색 결과");
                for (android.location.Address a : list) {
                    String line = a.getMaxAddressLineIndex() >= 0 ? a.getAddressLine(0) : null;
                    String shown = line != null ? line.replaceFirst("^대한민국\\s*", "") : PlaceName.pick(a);
                    TextView row = text(shown, 16, TEXT);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(16), 0, dp(16), 0);
                    row.setBackground(round(0x14FFFFFF, 16));
                    row.setOnClickListener(v -> {
                        String name = PlaceName.pick(a);
                        if (name.isEmpty()) {
                            name = query;
                        }
                        if (Places.add(this, name, a.getAdminArea() == null ? "" : a.getAdminArea(), a.getLatitude(), a.getLongitude())) {
                            android.widget.Toast.makeText(this, name + "을(를) 추가했어요", android.widget.Toast.LENGTH_SHORT).show();
                        }
                        if (addDialog != null) {
                            addDialog.dismiss();
                        }
                        if (placesDialog != null) {
                            placesDialog.dismiss();
                        }
                    });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(52));
                    lp.bottomMargin = dp(8);
                    results.addView(row, lp);
                }
            });
        }, "place-search").start();
    }

    /** Horizontal swipe on the forecast pages switches to the previous or next place. */
    private boolean swipePlace(float dx) {
        java.util.List<Places.Place> list = Places.all(this);
        int next = Places.activeIndex(this) + (dx < 0 ? 1 : -1);
        if (list.size() < 2 || next < 0 || next >= list.size()) {
            page.animate().translationX(dx < 0 ? -dp(16) : dp(16)).setDuration(90).withEndAction(() -> page.animate().translationX(0).setDuration(140).start()).start();
            return false;
        }
        Places.select(this, next);
        page.setTranslationX(dx < 0 ? dp(60) : -dp(60));
        page.setAlpha(0.2f);
        page.animate().translationX(0).alpha(1f).setDuration(220).start();
        return true;
    }

    /** True when the touch starts on something that scrolls sideways itself (hourly strip, sliders). */
    private static boolean onSideScroller(View v, float x, float y) {
        if (v.getVisibility() != View.VISIBLE) {
            return false;
        }
        android.graphics.Rect r = new android.graphics.Rect();
        if (!v.getGlobalVisibleRect(r) || !r.contains((int) x, (int) y)) {
            return false;
        }
        if (v instanceof HorizontalScrollView || v instanceof android.widget.SeekBar) {
            return true;
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (onSideScroller(g.getChildAt(i), x, y)) {
                    return true;
                }
            }
        }
        return false;
    }

    private android.view.GestureDetector swipe;
    private boolean swipeBlocked;

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        if (swipe == null) {
            swipe = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onFling(android.view.MotionEvent e1, android.view.MotionEvent e2, float vx, float vy) {
                    if (e1 == null || swipeBlocked || tab == 2 || tab == 4) {
                        return false;
                    }
                    float dx = e2.getRawX() - e1.getRawX();
                    float dy = e2.getRawY() - e1.getRawY();
                    if (Math.abs(dx) < dp(70) || Math.abs(dx) < Math.abs(dy) * 1.6f) {
                        return false;
                    }
                    return swipePlace(dx);
                }
            });
        }
        if (ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
            swipeBlocked = onSideScroller(page, ev.getRawX(), ev.getRawY());
        }
        swipe.onTouchEvent(ev);
        return super.dispatchTouchEvent(ev);
    }

    /** The current hour of the forecast (or the next one). */
    private static JSONObject hourAt(org.json.JSONArray hours, String stamp) {
        for (int i = 0; hours != null && i < hours.length(); i++) {
            JSONObject h = hours.optJSONObject(i);
            if (h != null && h.optString("t").compareTo(stamp) >= 0) {
                return h;
            }
        }
        return null;
    }

    private TextView chip(String s, int fg, int bg) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(13 + 2 * Settings.textStep(prefs));
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setTextColor(fg);
        t.setPadding(dp(12), dp(6), dp(12), dp(6));
        t.setBackground(round(bg, 14));
        return t;
    }

    private LinearLayout glass(int radius) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = round(GLASS, radius);
        g.setStroke(dp(1), 0x14FFFFFF);
        card.setBackground(g);
        return card;
    }

    /** 오늘: current conditions, rain chance and amount, the next hours, tomorrow and UV. */
    private View todayPage() {
        Places.Place active = Places.active(this);
        JSONObject forecast = ForecastRepository.load(this, active);
        JSONObject airData = AirRepository.load(this, active);
        org.json.JSONArray hours = forecast == null ? null : forecast.optJSONArray("hours");
        ZonedDateTime n = Instant.now().atZone(KmaLogic.KST);
        String date = KmaLogic.date(n);
        String nowStamp = date + n.format(DateTimeFormatter.ofPattern("HH")) + "00";
        JSONObject hour = hourAt(hours, nowStamp);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(8), dp(16), dp(12));
        scroll.addView(content);

        // Current conditions: the GPS observation for the current location, the nowcast for an added place.
        double temp = Double.NaN;
        double wind = Double.NaN;
        String sky = "";
        if (active.here()) {
            if (prefs.contains("weatherAt")) {
                temp = prefs.getFloat("observedTemp", prefs.getFloat("temp", 0.0f));
                wind = prefs.getFloat("wind", 0.0f);
                sky = WeatherRules.description(prefs.getInt("code", -1));
            }
        } else if (forecast != null && forecast.optJSONObject("now") != null) {
            JSONObject now = forecast.optJSONObject("now");
            temp = now.optDouble("temp", Double.NaN);
            wind = now.optDouble("wsd", Double.NaN);
            try {
                JSONObject h = new JSONObject().put("PTY", now.optInt("pty", 0)).put("SKY", now.optInt("sky", hour == null ? 1 : hour.optInt("SKY", 1)));
                sky = ForecastRepository.describe(h);
            } catch (org.json.JSONException e) {
                sky = "";
            }
        }
        if (Double.isNaN(temp) && hour != null && hour.has("TMP")) {
            temp = hour.optDouble("TMP");
            sky = ForecastRepository.describe(hour);
        }
        if (Double.isNaN(wind) && hour != null && hour.has("WSD")) {
            wind = hour.optDouble("WSD");
        }
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(0, dp(24), 0, 0);
        double chill = TodayLogic.windChill(temp, wind);
        String top = sky + (Double.isNaN(chill) ? "" : String.format(Locale.KOREA, " · 체감 %d°", Math.round(chill)));
        TextView condition = ctext(top.trim(), 15, SOFT);
        hero.addView(condition);
        TextView big = ctext(Double.isNaN(temp) ? "--°" : Math.round(temp) + "°", 104, TEXT);
        big.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        big.setIncludeFontPadding(false);
        // Temperature stays centred: an empty slot on the left balances the refresh button on the right.
        LinearLayout tempRow = new LinearLayout(this);
        tempRow.setGravity(Gravity.CENTER_HORIZONTAL);
        tempRow.addView(new View(this), new LinearLayout.LayoutParams(dp(44), dp(44)));
        tempRow.addView(big, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(dp(44), dp(44));
        rlp.gravity = Gravity.BOTTOM;
        rlp.setMargins(0, 0, 0, dp(18));
        tempRow.addView(refreshButton(), rlp);
        hero.addView(tempRow, new LinearLayout.LayoutParams(-2, -2));
        JSONObject range = todayRange(forecast);
        if (range != null) {
            hero.addView(ctext(String.format(Locale.KOREA, "최고 %d° · 최저 %d°", Math.round(range.optDouble("TMX")), Math.round(range.optDouble("TMN"))), 15, SOFT));
        }
        // Chips (wrap onto two rows).
        java.util.List<TextView> chips = new java.util.ArrayList<>();
        if (hour != null && hour.has("POP")) {
            chips.add(chip("강수확률 " + hour.optInt("POP") + "%", 0xFFA9D0F5, 0x2E7FB8F0));
        }
        if (hours != null) {
            chips.add(chip("오늘 강수량 " + TodayLogic.dayTotal(hours, date).replace("강수 없음", "없음"), 0xFFA9D0F5, 0x2E7FB8F0));
        }
        if (hour != null && hour.has("REH")) {
            chips.add(chip("습도 " + hour.optInt("REH") + "%", TEXT, 0x14FFFFFF));
        }
        if (!Double.isNaN(wind)) {
            chips.add(chip(String.format(Locale.KOREA, "바람 %.0fm/s", wind), TEXT, 0x14FFFFFF));
        }
        int grade = airGrade(airData == null ? null : airData.optJSONObject("air"));
        if (grade >= 0) {
            int c = AirBarsView.COLORS[grade];
            chips.add(chip("미세먼지 " + AirBarsView.GRADES[grade], blend(c, 0xFFFFFFFF), (c & 0x00FFFFFF) | 0x2E000000));
        }
        LinearLayout row = null;
        int used = 0;
        int max = getResources().getDisplayMetrics().widthPixels - dp(40);
        LinearLayout chipBox = new LinearLayout(this);
        chipBox.setOrientation(LinearLayout.VERTICAL);
        chipBox.setGravity(Gravity.CENTER_HORIZONTAL);
        chipBox.setPadding(0, dp(12), 0, 0);
        for (TextView c : chips) {
            c.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
            int w = c.getMeasuredWidth() + dp(8);
            if (row == null || used + w > max) {
                row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, -2);
                rp.topMargin = dp(8);
                chipBox.addView(row, rp);
                used = 0;
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMargins(dp(4), 0, dp(4), 0);
            row.addView(c, lp);
            used += w;
        }
        hero.addView(chipBox);
        content.addView(hero);

        // Hourly card.
        LinearLayout card = glass(24);
        card.setPadding(dp(12), dp(14), dp(12), dp(12));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.topMargin = dp(24);
        if (hours == null) {
            String error = prefs.getString(active.key("forecastError"), "");
            TextView m = text(!error.isEmpty() ? "예보를 불러오지 못했습니다\n" + error : "예보를 불러오는 중입니다…", 15, TEXT);
            m.setPadding(dp(4), dp(4), dp(4), dp(4));
            card.addView(m);
        } else {
            LinearLayout head = new LinearLayout(this);
            head.setPadding(dp(4), 0, dp(4), dp(10));
            head.addView(text(TodayLogic.summary(hours, nowStamp), 13, SOFT), new LinearLayout.LayoutParams(0, -2, 1.0f));
            TextView more = text("상세보기", 13, GOLD);
            more.setOnClickListener(v -> showHourlyTable(forecast));
            more.setPadding(dp(8), 0, 0, 0);
            head.addView(more);
            card.addView(head);
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout strip = new LinearLayout(this);
            int count = 0;
            for (int i = 0; i < hours.length() && count < 30; i++) {
                JSONObject h = hours.optJSONObject(i);
                if (h == null || h.optString("t").compareTo(nowStamp) < 0) {
                    continue;
                }
                boolean first = count == 0;
                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setGravity(Gravity.CENTER_HORIZONTAL);
                col.setPadding(0, dp(8), 0, dp(8));
                if (first) {
                    col.setBackground(round(0x24E8D29A, 14));
                }
                String t = h.optString("t");
                String label = first ? "지금" : t.substring(8, 10).equals("00") ? t.substring(4, 6).replaceFirst("^0", "") + "/" + t.substring(6, 8).replaceFirst("^0", "") : Integer.parseInt(t.substring(8, 10)) + "시";
                col.addView(ctext(label, 12, first ? GOLD : SOFT));
                android.widget.ImageView icon = new android.widget.ImageView(this);
                icon.setImageDrawable(new EffectIcon(ForecastRepository.icon(h), TEXT, dp(26)));
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(26), dp(26));
                ilp.setMargins(0, dp(6), 0, dp(6));
                col.addView(icon, ilp);
                col.addView(ctext(h.has("TMP") ? Math.round(h.optDouble("TMP")) + "°" : "-", 15, TEXT));
                int pop = h.optInt("POP", 0);
                TextView popText = ctext(pop + "%", 12, pop >= 30 ? RAIN : 0xFF8E9DAD);
                popText.setPadding(0, dp(4), 0, 0);
                col.addView(popText);
                col.addView(ctext(TodayLogic.amount(h), 11, SOFT));
                strip.addView(col, new LinearLayout.LayoutParams(dp(60), -2));
                count++;
            }
            hs.addView(strip);
            card.addView(hs);
            String base = forecast.optString("base");
            if (base.length() == 12) {
                TextView source = text("강수확률 · 강수량 | 기상청 단기예보 " + base.substring(4, 6) + "/" + base.substring(6, 8) + " " + base.substring(8, 10) + ":" + base.substring(10) + " 발표", 11, 0xFF8E9DAD);
                source.setPadding(dp(4), dp(8), 0, 0);
                card.addView(source);
            }
        }
        content.addView(card, cardLp);

        // Tomorrow and UV tiles.
        LinearLayout tiles = new LinearLayout(this);
        LinearLayout.LayoutParams tilesLp = new LinearLayout.LayoutParams(-1, -2);
        tilesLp.topMargin = dp(12);
        String tomorrow = "-";
        if (forecast != null) {
            String d1 = KmaLogic.date(n.plusDays(1));
            JSONObject day = forecast.optJSONObject("days") == null ? null : forecast.optJSONObject("days").optJSONObject(d1);
            JSONObject noon = hourAt(hours, d1 + "1200");
            if (noon != null && noon.optString("t").startsWith(d1)) {
                tomorrow = ForecastRepository.describe(noon);
                if (day != null && day.has("TMN") && day.has("TMX")) {
                    tomorrow += String.format(Locale.KOREA, " · %d° / %d°", Math.round(day.optDouble("TMN")), Math.round(day.optDouble("TMX")));
                }
            }
        }
        int uv = airData != null ? AirRepository.uvNow(airData.optJSONObject("uv"), airData.optString("uvIssue", ""), Instant.now()) : -1;
        tiles.addView(tile("내일", tomorrow), new LinearLayout.LayoutParams(0, -2, 1.0f));
        View gap = new View(this);
        tiles.addView(gap, new LinearLayout.LayoutParams(dp(12), 1));
        tiles.addView(tile("자외선", uv >= 0 ? AirRepository.uvGrade(uv) + " · " + uv : uvMissing(airData)), new LinearLayout.LayoutParams(0, -2, 1.0f));
        content.addView(tiles, tilesLp);

        // Sun times and update time (refresh is the top-bar button).
        StringBuilder foot = new StringBuilder();
        ZonedDateTime[] sun = SunTimes.of(LocalDate.now(KmaLogic.KST), active.lat, active.lon, KmaLogic.KST);
        if (sun != null) {
            DateTimeFormatter f = DateTimeFormatter.ofPattern("HH:mm");
            foot.append("일출 ").append(sun[0].format(f)).append(" · 일몰 ").append(sun[1].format(f));
        }
        long at = active.here() ? prefs.getLong("weatherAt", 0L) : forecast == null ? 0L : forecast.optLong("fetchedAt");
        if (at > 0) {
            foot.append(foot.length() > 0 ? " · " : "").append(Instant.ofEpochMilli(at).atZone(KmaLogic.KST).format(DateTimeFormatter.ofPattern("HH:mm"))).append(" 갱신");
        }
        LinearLayout footRow = new LinearLayout(this);
        footRow.setGravity(Gravity.CENTER_VERTICAL);
        footRow.setPadding(dp(4), dp(14), 0, dp(4));
        footRow.addView(text(foot.toString(), 12, 0xFF8E9DAD), new LinearLayout.LayoutParams(0, -2, 1.0f));
        content.addView(footRow);
        if (active.here()) {
            String status = prefs.getString("weatherError", "");
            if (!status.isEmpty()) {
                TextView st = text(status, 12, MUTED);
                st.setPadding(dp(4), dp(4), dp(4), 0);
                content.addView(st);
            }
        }
        return scroll;
    }

    private TextView ctext(String s, int sp, int color) {
        TextView t = text(s, sp, color);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        return t;
    }

    private static int blend(int a, int b) {
        int r = (((a >> 16) & 0xFF) + ((b >> 16) & 0xFF)) / 2;
        int g = (((a >> 8) & 0xFF) + ((b >> 8) & 0xFF)) / 2;
        int bl = ((a & 0xFF) + (b & 0xFF)) / 2;
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private View tile(String title, String value) {
        LinearLayout t = glass(20);
        t.setPadding(dp(16), dp(14), dp(16), dp(14));
        t.addView(text(title, 12, SOFT));
        TextView v = text(value, 16, TEXT);
        v.setPadding(0, dp(4), 0, 0);
        t.addView(v);
        return t;
    }

    /** Air quality grade 0..3 (좋음..매우나쁨) or -1. */
    static int airGrade(JSONObject air) {
        if (air == null) {
            return -1;
        }
        int grade;
        try {
            grade = Integer.parseInt(air.optString("khaiGrade", "")) - 1;
        } catch (NumberFormatException e) {
            grade = -1;
        }
        if (grade < 0 || grade > 3) {
            grade = Math.max(AirBarsView.grade(AirBarsView.ITEMS[0], AirBarsView.value(air, "pm10Value")),
                    AirBarsView.grade(AirBarsView.ITEMS[1], AirBarsView.value(air, "pm25Value")));
        }
        return grade;
    }

    /** The full hourly table (humidity, wind and the rest) in a dialog. */
    private void showHourlyTable(JSONObject forecast) {
        ZonedDateTime n = Instant.now().atZone(KmaLogic.KST);
        String nowStamp = KmaLogic.date(n) + n.format(DateTimeFormatter.ofPattern("HH")) + "00";
        LinearLayout row = new LinearLayout(this);
        row.setBackgroundColor(0xFF0E1622);
        row.setPadding(dp(6), dp(10), dp(6), dp(10));
        row.addView(new HourlyChartView(this, true));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        HourlyChartView chart = new HourlyChartView(this, false);
        chart.setHours(forecast.optJSONArray("hours"), nowStamp, KmaLogic.date(n));
        hs.addView(chart);
        row.addView(hs, new LinearLayout.LayoutParams(0, -2, 1.0f));
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("시간별 상세보기").setView(row)
                .setPositiveButton("닫기", null).show();
    }

    /** Today's high and low: the forecast's TMX/TMN, or the hourly range when those are missing. */
    static JSONObject todayRange(JSONObject forecast) {
        if (forecast == null) {
            return null;
        }
        String date = KmaLogic.date(Instant.now().atZone(KmaLogic.KST));
        JSONObject day = forecast.optJSONObject("days") != null ? forecast.optJSONObject("days").optJSONObject(date) : null;
        double hi = day != null ? day.optDouble("TMX", Double.NaN) : Double.NaN;
        double lo = day != null ? day.optDouble("TMN", Double.NaN) : Double.NaN;
        if (Double.isNaN(hi) || Double.isNaN(lo)) {
            double h = -Double.MAX_VALUE;
            double l = Double.MAX_VALUE;
            org.json.JSONArray hours = forecast.optJSONArray("hours");
            for (int i = 0; hours != null && i < hours.length(); i++) {
                JSONObject o = hours.optJSONObject(i);
                if (o != null && o.optString("t").startsWith(date) && o.has("TMP")) {
                    h = Math.max(h, o.optDouble("TMP"));
                    l = Math.min(l, o.optDouble("TMP"));
                }
            }
            if (h == -Double.MAX_VALUE) {
                return null;
            }
            hi = Double.isNaN(hi) ? h : hi;
            lo = Double.isNaN(lo) ? l : lo;
        }
        try {
            return new JSONObject().put("TMX", hi).put("TMN", lo);
        } catch (org.json.JSONException e) {
            return null;
        }
    }

    private View notice(String message, boolean settingsButton) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(20), dp(20), dp(20), dp(20));
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(CARD, 18));
        card.setPadding(dp(20), dp(20), dp(20), dp(20));
        TextView t = text(message, 16, TEXT);
        t.setLineSpacing(0, 1.2f);
        card.addView(t);
        if (settingsButton) {
            Button open = button("설정 열기");
            open.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(44));
            lp.topMargin = dp(14);
            card.addView(open, lp);
        }
        box.addView(card, new LinearLayout.LayoutParams(-1, -2));
        return box;
    }

    /** Text sized for easy reading: small sizes are raised and set in medium weight. */
    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp <= 18 ? Math.max(10, sp + 2 * Settings.textStep(prefs)) : sp);
        if (sp <= 18) {
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
        t.setTextColor(color);
        t.setShadowLayer(dp(3), 0, dp(1), Color.argb(140, 0, 0, 0));
        return t;
    }

    private Button button(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(TEXT);
        b.setTextSize(15);
        b.setPadding(dp(10), 0, dp(10), 0);
        b.setBackground(GlassButtonBackground.create(getResources().getDisplayMetrics().density));
        b.setStateListAnimator(null);
        return b;
    }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
