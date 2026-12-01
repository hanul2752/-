package kr.weathermood.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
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
    private static final String[] TABS = {"시간별예보", "주간예보", "전국날씨", "미세먼지", "영상"};

    private SharedPreferences prefs;
    private EffectsView effects;
    private TextView place;
    private Button updateBar;
    private FrameLayout page;
    private final Button[] tabButtons = new Button[TABS.length];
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
        if (key.equals("airAt") || key.equals("weeklyAt") || key.equals("weeklyError") || key.equals("forecastAt") || key.equals("forecastError") || key.equals("weatherAt") || key.equals("placeName")
                || key.equals("status") || key.equals("weatherError") || key.equals("apiKey")) {
            handler.post(this::render);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = Settings.get(this);
        tab = savedInstanceState != null ? savedInstanceState.getInt("tab", 0) : 0;
        media = savedInstanceState != null ? savedInstanceState.getInt("media", 0) : 0;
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
        bar.setPadding(dp(8), dp(4), dp(8), dp(4));
        Button menu = button("☰");
        menu.setContentDescription("설정");
        menu.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class)));
        bar.addView(menu, new LinearLayout.LayoutParams(dp(48), dp(44)));
        place = text("", 20, TEXT);
        place.setTypeface(Typeface.DEFAULT_BOLD);
        place.setPadding(dp(14), 0, 0, 0);
        bar.addView(place, new LinearLayout.LayoutParams(0, -2, 1.0f));
        column.addView(bar, new LinearLayout.LayoutParams(-1, -2));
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

        page = new FrameLayout(this);
        column.addView(page, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        LinearLayout nav = new LinearLayout(this);
        nav.setPadding(dp(8), dp(6), dp(8), dp(6));
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            Button b = button(TABS[i]);
            b.setTextSize(TABS.length > 4 ? 12 : 13);
            b.setPadding(dp(2), 0, dp(2), 0);
            b.setMinWidth(0);
            b.setMinimumWidth(0);
            b.setOnClickListener(v -> {
                tab = index;
                render();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1.0f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            nav.addView(b, lp);
            tabButtons[i] = b;
        }
        column.addView(nav, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        prefs.registerOnSharedPreferenceChangeListener(changes);
        effects.start();
        UpdateManager.check(this, false);
        if (WeatherRepository.configured(prefs)) {
            if (!WeatherRepository.hasLocation(this)) {
                if (askedLocation) {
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
        }
        render();
        handler.postDelayed(minuteTick, 60000L);
    }

    @Override
    protected void onPause() {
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
        String name = PlaceName.cached(prefs);
        place.setText(name.isEmpty() ? "현재 위치" : name);
        for (int i = 0; i < tabButtons.length; i++) {
            tabButtons[i].setActivated(i == tab);
            tabButtons[i].setTextColor(i == tab ? TEXT : MUTED);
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
            page.addView(notice("기상청 인증키를 등록하면 예보를 볼 수 있어요.\n왼쪽 위 ☰ 설정에서 ‘인증키 등록’을 눌러 주세요.", true));
            return;
        }
        if (!WeatherRepository.hasLocation(this)) {
            page.addView(notice("현재 위치의 예보를 보려면 위치 권한이 필요해요.\n권한을 허용한 뒤 다시 열어 주세요.", false));
            return;
        }
        page.addView(tab == 0 ? hourlyPage() : tab == 1 ? weeklyPage() : airPage());
    }

    /** Banner shown only when a newer version is published, with download progress or error. */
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
        LinearLayout switcher = new LinearLayout(this);
        String[] names = {"레이더", "위성", "낙뢰", "바람"};
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            Button b = button(names[i]);
            b.setTextSize(14);
            b.setActivated(i == media);
            b.setTextColor(i == media ? TEXT : MUTED);
            b.setOnClickListener(v -> {
                if (media != index) {
                    media = index;
                    render();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1.0f);
            lp.setMargins(dp(4), 0, dp(4), dp(8));
            switcher.addView(b, lp);
        }
        content.addView(switcher, new LinearLayout.LayoutParams(-1, -2));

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
        JSONObject data = AirRepository.load(this);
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
        TextView h = text(headline, 16, TEXT);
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
            TextView legend = text("● 좋음  ● 보통  ● 나쁨  ● 매우나쁨   ·   기준: 환경부 대기환경기준", 12, MUTED);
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
            uvText = text(data == null ? "자외선 지수를 불러오는 중입니다…" : "지금 시간의 자외선 지수가 없습니다", 15, TEXT);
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
        JSONObject weekly = WeeklyRepository.load(this);
        String error = prefs.getString("weeklyError", "");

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
        java.util.List<WeeklyDays.Day> days = WeeklyDays.build(ForecastRepository.load(this), weekly, today);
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

    private View hourlyPage() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(8), dp(12), dp(12));
        scroll.addView(content);

        // Current conditions.
        LinearLayout now = new LinearLayout(this);
        now.setGravity(Gravity.CENTER_VERTICAL);
        boolean haveNow = prefs.contains("weatherAt");
        float temp = prefs.getFloat("observedTemp", prefs.getFloat("temp", 0.0f));
        TextView big = text(haveNow ? String.format(Locale.KOREA, "%.1f°", temp) : "--°", 72, TEMP);
        big.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        now.addView(big, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setGravity(Gravity.END);
        int code = prefs.getInt("code", -1);
        TextView sky = text(haveNow ? WeatherRules.description(code) : "", 20, TEXT);
        sky.setGravity(Gravity.END);
        side.addView(sky);
        Button refresh = button("새로고침");
        refresh.setOnClickListener(v -> refreshNow());
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, dp(40));
        rp.topMargin = dp(8);
        side.addView(refresh, rp);
        now.addView(side, new LinearLayout.LayoutParams(-2, -2));
        content.addView(now);

        TextView details = text(currentDetails(), 14, TEXT);
        details.setPadding(0, dp(4), 0, dp(10));
        content.addView(details);

        // Hourly table.
        JSONObject forecast = ForecastRepository.load(this);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(CARD, 18));
        card.setPadding(dp(6), dp(10), dp(6), dp(10));
        if (forecast == null) {
            String error = prefs.getString("forecastError", "");
            String weatherError = prefs.getString("weatherError", "");
            String message;
            if (!error.isEmpty()) {
                message = "예보를 불러오지 못했습니다\n" + error;
            } else if (!prefs.contains("nx") && !weatherError.isEmpty()) {
                message = "기상청 연결에 실패해 예보를 불러오지 못했습니다\n" + weatherError + "\n\n☰ 설정에서 인증키를 확인한 뒤 ‘새로고침’을 눌러 주세요.";
            } else {
                message = "예보를 불러오는 중입니다…";
            }
            TextView m = text(message, 15, TEXT);
            m.setLineSpacing(0, 1.2f);
            m.setPadding(dp(8), dp(4), dp(8), dp(4));
            card.addView(m);
        } else {
            ZonedDateTime n = Instant.now().atZone(KmaLogic.KST);
            String nowStamp = KmaLogic.date(n) + n.format(DateTimeFormatter.ofPattern("HH")) + "00";
            LinearLayout row = new LinearLayout(this);
            HourlyChartView labels = new HourlyChartView(this, true);
            row.addView(labels);
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            HourlyChartView chart = new HourlyChartView(this, false);
            chart.setHours(forecast.optJSONArray("hours"), nowStamp, KmaLogic.date(n));
            hs.addView(chart);
            row.addView(hs, new LinearLayout.LayoutParams(0, -2, 1.0f));
            card.addView(row);
            String base = forecast.optString("base");
            if (base.length() == 12) {
                TextView source = text("기상청 단기예보 · " + base.substring(4, 6) + "/" + base.substring(6, 8) + " " + base.substring(8, 10) + ":" + base.substring(10) + " 발표", 12, MUTED);
                source.setPadding(dp(8), dp(6), 0, 0);
                card.addView(source);
            }
        }
        content.addView(card, new LinearLayout.LayoutParams(-1, -2));

        String status = prefs.getString("weatherError", "");
        if (!status.isEmpty() && forecast != null) {
            TextView s = text(status, 12, MUTED);
            s.setPadding(dp(4), dp(8), dp(4), 0);
            content.addView(s);
        }
        return scroll;
    }

    private String currentDetails() {
        StringBuilder sb = new StringBuilder();
        JSONObject today = todayRange();
        if (today != null) {
            sb.append(String.format(Locale.KOREA, "최고 %d° / 최저 %d°", Math.round(today.optDouble("TMX")), Math.round(today.optDouble("TMN"))));
        }
        if (prefs.contains("weatherAt")) {
            if (sb.length() > 0) {
                sb.append("  ·  ");
            }
            sb.append(String.format(Locale.KOREA, "바람 %.1fm/s %s", prefs.getFloat("wind", 0.0f), HourlyChartView.direction(prefs.getFloat("windDirection", 0.0f))));
        }
        if (prefs.contains("lat")) {
            ZonedDateTime[] sun = SunTimes.of(LocalDate.now(KmaLogic.KST), prefs.getFloat("lat", 0.0f), prefs.getFloat("lon", 0.0f), KmaLogic.KST);
            if (sun != null) {
                DateTimeFormatter f = DateTimeFormatter.ofPattern("HH:mm");
                sb.append("\n일출 ").append(sun[0].format(f)).append("  ·  일몰 ").append(sun[1].format(f));
            }
        }
        long at = prefs.getLong("weatherAt", 0L);
        if (at > 0) {
            sb.append("  ·  ").append(Instant.ofEpochMilli(at).atZone(KmaLogic.KST).format(DateTimeFormatter.ofPattern("HH:mm"))).append(" 갱신");
        }
        return sb.toString();
    }

    /** Today's high and low: the forecast's TMX/TMN, or the hourly range when those are missing. */
    private JSONObject todayRange() {
        JSONObject forecast = ForecastRepository.load(this);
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

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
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
