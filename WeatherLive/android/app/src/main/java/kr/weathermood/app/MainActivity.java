package kr.weathermood.app;

import android.annotation.TargetApi;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/* loaded from: classes.dex */
public final class MainActivity extends Activity {
    private static final int ACCENT = -5839144;
    private static final int BG = -16051680;
    private static final int CARD = -15392976;
    private static final ColorStateList GLASS_TEXT = new ColorStateList(new int[][]{new int[]{android.R.attr.state_activated}, new int[0]}, new int[]{-3014670, -2299148});
    private static final int MUTED = -5983290;
    private static final int TEXT = -1182470;
    private boolean active;
    private LinearLayout content;
    private View effectLamp;
    private TextView effectState;
    private Switch effectSwitch;
    private LinearLayout effects;
    private Button enable;
    private Button frostMinus;
    private Button frostPlus;
    private TextView frostTemperature;
    private TextView homeStatus;
    private View keyLamp;
    private TextView locationStatus;
    private Button modeAuto;
    private Button modeManual;
    private boolean pendingEnable;
    private SharedPreferences prefs;
    private EffectsView preview;
    private Bitmap previewBitmap;
    private ImageView previewPhoto;
    private Button randomMode;
    private TextView refreshInfo;
    private TextView keyStatus;
    private Runnable releaseBackCallback;
    private TextView status;
    private TextView summary;
    private boolean updatingSwitch;
    private final Map<String, Switch> switches = new HashMap();
    private final Map<String, SeekBar> profileBars = new HashMap();
    private final Map<String, TextView> profileNumbers = new HashMap();
    private final Handler infoHandler = new Handler(Looper.getMainLooper());
    private final Runnable infoTick = new Runnable() { // from class: kr.weathermood.app.MainActivity.1
        @Override // java.lang.Runnable
        public void run() {
            if (MainActivity.this.active) {
                MainActivity.this.updateStatus();
                MainActivity.this.infoHandler.postDelayed(this, 60000L);
            }
        }
    };
    private final Handler refreshHandler = new Handler(Looper.getMainLooper());
    private final Runnable periodicRefresh = new Runnable() { // from class: kr.weathermood.app.MainActivity.2
        @Override // java.lang.Runnable
        public void run() {
            if (MainActivity.this.active) {
                if (!WallpaperSessionService.running) {
                    WeatherRepository.refresh(MainActivity.this, true);
                    MainActivity.this.prefs.edit().putLong("nextWeatherAt", System.currentTimeMillis() + PowerPolicy.weatherInterval(false, false)).apply();
                }
                MainActivity.this.updateStatus();
                MainActivity.this.refreshHandler.postDelayed(this, PowerPolicy.weatherInterval(false, false));
            }
        }
    };
    private final SharedPreferences.OnSharedPreferenceChangeListener changes = new SharedPreferences.OnSharedPreferenceChangeListener() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda4
        @Override // android.content.SharedPreferences.OnSharedPreferenceChangeListener
        public final void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String str) {
            MainActivity.this.m11lambda$0$krweathermoodappMainActivity(sharedPreferences, str);
        }
    };

    private void frostTemperatureControl(LinearLayout linearLayout) {
    }

    /* renamed from: toggle, reason: merged with bridge method [inline-methods] */
    public void m21lambda$19$krweathermoodappMainActivity(View view) {
        String key = (String) ((Button) view).getTag();
        this.prefs.edit().putBoolean(key, !this.prefs.getBoolean(key, true)).apply();
        updateStatus();
    }

    /* renamed from: lambda$11$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m13lambda$11$krweathermoodappMainActivity(String str, View view) {
        SharedPreferences.Editor putBoolean = this.prefs.edit().putString("effect", str).putBoolean("auto", false).putBoolean("random", false);
        if ("frost".equals(str)) {
            putBoolean = putBoolean.putBoolean("frostEnabled", true).putBoolean("frostCold", true).putLong("frostEpoch", System.currentTimeMillis());
        }
        putBoolean.apply();
    }

    /* renamed from: lambda$0$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m11lambda$0$krweathermoodappMainActivity(SharedPreferences sharedPreferences, String str) {
        runOnUiThread(new Runnable() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.updateStatus();
            }
        });
    }

    @Override // android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        if (Build.VERSION.SDK_INT >= 33) {
            this.releaseBackCallback = BackApi33.install(this);
        }
        this.prefs = Settings.get(this);
        int i = 1;
        this.pendingEnable = bundle != null && bundle.getBoolean("pendingEnable", false);
        getWindow().clearFlags(1048576);
        getWindow().setFormat(-1);
        getWindow().setBackgroundDrawable(new ColorDrawable(BG));
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{BG, -15456717, BG}));
        scrollView.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda7
            @Override // android.view.View.OnApplyWindowInsetsListener
            public final WindowInsets onApplyWindowInsets(View view, WindowInsets windowInsets) {
                return MainActivity.lambda$2(view, windowInsets);
            }
        });
        this.content = new LinearLayout(this);
        this.content.setOrientation(1);
        this.content.setPadding(dp(20.0f), dp(22.0f), dp(20.0f), dp(28.0f));
        scrollView.addView(this.content);
        setContentView(scrollView);
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        this.content.addView(linearLayout);
        LinearLayout row = row(linearLayout);
        ImageView imageView = new ImageView(this);
        imageView.setImageResource(R.drawable.app_icon);
        imageView.setContentDescription("날씨라이브 앱 아이콘");
        imageView.setBackground(round(BG, 12));
        imageView.setClipToOutline(true);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(dp(42.0f), dp(42.0f));
        layoutParams.setMargins(0, 0, dp(12.0f), 0);
        row.addView(imageView, layoutParams);
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(1);
        row.addView(linearLayout2, new LinearLayout.LayoutParams(0, -2, 1.0f));
        text("WEATHER, IN MOTION", 10, MUTED, linearLayout2);
        TextView title = text("", 28, TEXT, linearLayout2);
        title.setTypeface(Typeface.create("sans-serif-medium", 0));
        android.text.SpannableStringBuilder titleText = new android.text.SpannableStringBuilder("날씨라이브 설정  v" + BuildConfig.VERSION_NAME);
        titleText.setSpan(new android.text.style.RelativeSizeSpan(0.5f), 8, titleText.length(), 0);
        titleText.setSpan(new android.text.style.ForegroundColorSpan(MUTED), 8, titleText.length(), 0);
        title.setText(titleText);
        Button button = button("닫기", false, row);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(dp(80.0f), dp(48.0f));
        layoutParams2.setMargins(dp(8.0f), 0, 0, 0);
        button.setLayoutParams(layoutParams2);
        button.setContentDescription("설정 닫기 · ON 효과는 유지");
        button.setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda11
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.m23lambda$3$krweathermoodappMainActivity(view);
            }
        });
        text("내 화면에 흐르는 날씨", 14, MUTED, linearLayout);
        space(this.content, 12);
        LinearLayout row2 = row(card(this.content));
        Button button2 = button("홈, 잠금화면 설정", false, row2);
        this.enable = button2;
        button2.setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda12
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.m24lambda$4$krweathermoodappMainActivity(view);
            }
        });
        Button button3 = button("위치·날씨 새로고침", true, row2);
        button3.setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda14
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.m26lambda$6$krweathermoodappMainActivity(view);
            }
        });
        Button button4 = button("날씨라이브 OFF", false, row2);
        this.effectState = button4;
        button4.setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.m20lambda$18$krweathermoodappMainActivity(view);
            }
        });
        int dp = dp(4.0f);
        button2.setPadding(dp, 0, dp, 0);
        button3.setPadding(dp, 0, dp, 0);
        button4.setPadding(dp, 0, dp, 0);
        button4.setCompoundDrawablePadding(dp);
        button4.setHorizontallyScrolling(false);
        button4.setAutoSizeTextTypeUniformWithConfiguration(9, 13, 1, 2);
        space(this.content, 16);
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackground(round(-14664376, 24));
        frameLayout.setClipToOutline(true);
        this.content.addView(frameLayout, new LinearLayout.LayoutParams(-1, dp(220.0f)));
        this.previewPhoto = new ImageView(this);
        this.previewPhoto.setScaleType(ImageView.ScaleType.MATRIX);
        frameLayout.addView(this.previewPhoto, new FrameLayout.LayoutParams(-1, -1));
        this.previewPhoto.addOnLayoutChangeListener(new View.OnLayoutChangeListener() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda15
            @Override // android.view.View.OnLayoutChangeListener
            public final void onLayoutChange(View view, int i2, int i3, int i4, int i5, int i6, int i7, int i8, int i9) {
                MainActivity.this.m27lambda$7$krweathermoodappMainActivity(view, i2, i3, i4, i5, i6, i7, i8, i9);
            }
        });
        this.preview = new EffectsView(this);
        frameLayout.addView(this.preview, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout linearLayout3 = new LinearLayout(this);
        linearLayout3.setOrientation(1);
        linearLayout3.setPadding(dp(14.0f), dp(12.0f), dp(14.0f), dp(12.0f));
        frameLayout.addView(linearLayout3, new FrameLayout.LayoutParams(-1, -1));
        text("LIVE PREVIEW", 10, -2822422, linearLayout3).setShadowLayer(dp(3.0f), 0.0f, dp(1.0f), -16777216);
        this.summary = text("", 23, TEXT, linearLayout3);
        this.summary.setShadowLayer(dp(3.0f), 0.0f, dp(1.0f), -16777216);
        space(this.content, 12);
        LinearLayout card = card(this.content);
        slider("투명도", "transparency", 50, card);
        slider("효과의 양", "amount", 45, card);
        slider("움직임 속도", "speed", 45, card);
        text("투명도를 낮추면 선명해져요. 효과의 양 0%도 표시됩니다. 꽃잎·낙엽 3~10개, 창문 물방울 2~5개. OFF로 바꾸면 멈춰요.", 11, MUTED, card);
        this.homeStatus = text("", 12, MUTED, card);
        text("좋아하는 사진에 지금의 분위기를 더해보세요.", 12, MUTED, card);
        space(this.content, 16);
        LinearLayout card2 = card(this.content);
        int i2 = 18;
        text("오늘의 분위기", 18, TEXT, card2);
        LinearLayout row3 = row(card2);
        this.modeAuto = button("날씨 자동", false, row3);
        this.modeManual = button("내 기분", false, row3);
        this.modeAuto.setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda16
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.m28lambda$8$krweathermoodappMainActivity(view);
            }
        });
        this.modeManual.setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda17
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.m29lambda$9$krweathermoodappMainActivity(view);
            }
        });
        this.randomMode = button("랜덤 · 화면 켤 때마다", false, card2);
        this.randomMode.setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda18
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.m12lambda$10$krweathermoodappMainActivity(view);
            }
        });
        this.effects = new LinearLayout(this);
        this.effects.setOrientation(1);
        card2.addView(this.effects);
        int i3 = getResources().getConfiguration().screenWidthDp >= 600 ? 3 : 3;
        int i4 = 0;
        while (i4 < ((WeatherRules.EFFECTS.length + i3) - i) / i3) {
            LinearLayout row4 = row(this.effects);
            for (int i5 = 0; i5 < i3; i5++) {
                int i6 = (i4 * i3) + i5;
                if (i6 >= WeatherRules.EFFECTS.length) {
                    break;
                }
                final String str = WeatherRules.EFFECTS[i6];
                Button button5 = button(WeatherRules.NAMES[i6], false, row4);
                button5.setTag(str);
                button5.getLayoutParams().height = dp(76.0f);
                button5.setCompoundDrawablesWithIntrinsicBounds((Drawable) null, new EffectIcon(str, -4335393, dp(28.0f)), (Drawable) null, (Drawable) null);
                button5.setCompoundDrawablePadding(dp(4.0f));
                button5.setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda19
                    @Override // android.view.View.OnClickListener
                    public final void onClick(View view) {
                        MainActivity.this.m13lambda$11$krweathermoodappMainActivity(str, view);
                    }
                });
            }
            i4++;
            i = 1;
            i2 = 18;
        }
        space(this.content, 16);
        LinearLayout widgetCard = card(this.content);
        text("위젯", i2, TEXT, widgetCard);
        final TextView widgetLabel = text("", 12, MUTED, widgetCard);
        android.widget.SeekBar widgetBar = new android.widget.SeekBar(this);
        widgetBar.setMax(100);
        widgetBar.setProgress(WidgetRenderer.opacity(this.prefs));
        widgetLabel.setText("배경 불투명도 " + widgetBar.getProgress() + "% · 0%는 완전히 투명");
        widgetBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar bar, int value, boolean fromUser) {
                widgetLabel.setText("배경 불투명도 " + value + "% · 0%는 완전히 투명");
                if (fromUser) {
                    MainActivity.this.prefs.edit().putInt("widgetOpacity", value).apply();
                }
            }

            @Override
            public void onStartTrackingTouch(android.widget.SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(android.widget.SeekBar bar) {
                WidgetProvider.updateAll(MainActivity.this);
            }
        });
        widgetCard.addView(widgetBar, new LinearLayout.LayoutParams(-1, -2));
        space(this.content, 16);
        LinearLayout card3 = card(this.content);
        text("지금의 날씨", i2, TEXT, card3);
        this.status = text("", 12, MUTED, card3);
        this.locationStatus = text("", 12, MUTED, card3);
        this.refreshInfo = text("", 12, MUTED, card3);
        this.keyStatus = text("", 12, TEXT, card3);
        LinearLayout row5 = row(card3);
        if (!WeatherRepository.usesRelay()) {
            Button button6 = button("인증키 등록", false, row5);
            this.keyLamp = button6;
            button6.setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda8
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    MainActivity.this.m14lambda$12$krweathermoodappMainActivity(view);
                }
            });
            int dp2 = dp(4.0f);
            button6.setCompoundDrawablePadding(dp2);
            button6.setPadding(dp2, dp2, dp2, dp2);
        }
        button("권한·개인정보 안내", false, row5).setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda9
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.m15lambda$13$krweathermoodappMainActivity(view);
            }
        });
        button("효과 설정 기본값 복원", false, row5).setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda10
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.m16lambda$14$krweathermoodappMainActivity(view);
            }
        });
        LinearLayout row6 = row(card3);
        View.OnClickListener onClickListener = new View.OnClickListener() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.m21lambda$19$krweathermoodappMainActivity(view);
            }
        };
        Button button7 = button("배터리 절약 모드 · 권장", false, row6);
        this.frostMinus = button7;
        button7.setTag("eco");
        button7.setOnClickListener(onClickListener);
        Button button8 = button("배터리·발열 자동 품질 조절", false, row6);
        this.frostPlus = button8;
        button8.setTag("adaptiveQuality");
        button8.setOnClickListener(onClickListener);
        updateStatus();
    }

    static /* synthetic */ WindowInsets lambda$2(View view, WindowInsets windowInsets) {
        view.setPadding(windowInsets.getSystemWindowInsetLeft(), windowInsets.getSystemWindowInsetTop(), windowInsets.getSystemWindowInsetRight(), windowInsets.getSystemWindowInsetBottom());
        return windowInsets.consumeSystemWindowInsets();
    }

    /* renamed from: lambda$3$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m23lambda$3$krweathermoodappMainActivity(View view) {
        finish();
    }

    /* renamed from: lambda$4$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m24lambda$4$krweathermoodappMainActivity(View view) {
        startActivity(new Intent(this, (Class<?>) WallpaperSetupActivity.class));
    }

    /* renamed from: lambda$5$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m25lambda$5$krweathermoodappMainActivity(CompoundButton compoundButton, boolean z) {
        if (this.updatingSwitch) {
            return;
        }
        if (z) {
            beginEnable();
        } else {
            Settings.closeEffects(this);
            updateStatus();
        }
    }

    /* renamed from: lambda$6$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m26lambda$6$krweathermoodappMainActivity(View view) {
        connectWeather();
    }

    /* renamed from: lambda$7$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m27lambda$7$krweathermoodappMainActivity(View view, int i, int i2, int i3, int i4, int i5, int i6, int i7, int i8) {
        framePreviewPhoto();
    }

    /* renamed from: lambda$8$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m28lambda$8$krweathermoodappMainActivity(View view) {
        this.prefs.edit().putBoolean("auto", true).apply();
        updateStatus();
    }

    /* renamed from: lambda$9$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m29lambda$9$krweathermoodappMainActivity(View view) {
        this.prefs.edit().putBoolean("auto", false).putBoolean("random", false).apply();
    }

    /* renamed from: lambda$10$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m12lambda$10$krweathermoodappMainActivity(View view) {
        Settings.startRandom(this.prefs);
    }

    /* renamed from: lambda$12$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m14lambda$12$krweathermoodappMainActivity(View view) {
        showKey();
    }

    /* renamed from: lambda$13$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m15lambda$13$krweathermoodappMainActivity(View view) {
        new AlertDialog.Builder(this).setTitle("라이브 배경화면과 권한").setMessage("사진은 사용자가 선택한 파일만 앱 안에 저장합니다. 시스템 적용 화면에서 홈 및 잠금화면을 선택해야 합니다. 다른 앱 위에 표시·사용정보 접근·접근성 권한은 이 방식에 필요하지 않습니다.\n\n자동 날씨와 서리는 일반 위치 권한 및 기상청 자료가 필요합니다. 앱을 열 때와 효과 실행 중 잠금 해제 때 위치를 최대 15초 확인하고 날씨를 갱신합니다. 새 위치를 받지 못하면 이전 위치 사용 여부를 표시합니다. 위치·날씨 새로고침 버튼으로 직접 갱신할 수 있습니다. 화면이 꺼지면 모션을 멈추며 잠금을 해제하지 않습니다. 앱 화면을 닫아도 효과는 유지됩니다. 상단 버튼에서 OFF로 바꾸면 효과만 멈춥니다.").setPositiveButton("확인", (DialogInterface.OnClickListener) null).show();
    }

    /* renamed from: lambda$14$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m16lambda$14$krweathermoodappMainActivity(View view) {
        new AlertDialog.Builder(this).setTitle("효과 설정을 복원할까요?").setMessage("효과별 양·속도, 투명도, 모드와 성에 설정을 기본값으로 되돌립니다. 사진·구도·인증키·날씨 자료는 보존합니다.").setPositiveButton("복원", new DialogInterface.OnClickListener() { // from class: kr.weathermood.app.MainActivity$$ExternalSyntheticLambda3
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                MainActivity.this.m17lambda$15$krweathermoodappMainActivity(dialogInterface, i);
            }
        }).setNegativeButton("취소", (DialogInterface.OnClickListener) null).show();
    }

    /* renamed from: lambda$15$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m17lambda$15$krweathermoodappMainActivity(DialogInterface dialogInterface, int i) {
        Settings.resetVisualDefaults(this.prefs);
        updateStatus();
    }

    private void beginEnable() {
        this.prefs.edit().putBoolean("wallpaperEnabled", true).putBoolean("overlayEnabled", false).apply();
        stopService(new Intent(this, (Class<?>) HomeEffectsService.class));
        try {
            startForegroundService(new Intent(this, (Class<?>) WallpaperSessionService.class));
        } catch (IllegalStateException | SecurityException e) {
            toast("효과 유지 서비스를 시작하지 못했습니다. 권한과 휴대폰의 배경 실행 설정을 확인해 주세요.");
        }
        if (!MoodWallpaperService.selected(this)) {
            startActivity(new Intent(this, (Class<?>) WallpaperSetupActivity.class).putExtra("choosePhoto", true));
        }
        updateStatus();
    }

    public void updateStatus() {
        String str;
        if (this.status == null) {
            return;
        }
        if (this.keyStatus != null) {
            this.keyStatus.setText(ApiKeys.statusText(this, this.prefs));
        }
        boolean z = true;
        if (this.keyLamp != null) {
            boolean z2 = !this.prefs.getString("apiKey", "").trim().isEmpty();
            View view = this.keyLamp;
            GradientDrawable round = round(z2 ? -13051515 : -42142, 11);
            Button button = (Button) view;
            int dp = dp(8.0f);
            round.setSize(dp, dp);
            button.setCompoundDrawablesWithIntrinsicBounds((Drawable) null, (Drawable) null, round, (Drawable) null);
            button.setContentDescription(z2 ? "인증키 등록됨" : "인증키 미등록");
        }
        long j = 0;
        long j2 = this.prefs.getLong("nextWeatherAt", 0L);
        this.refreshInfo.setText(String.format(Locale.KOREA, "다음 자동 갱신 %s", j2 > 0 ? String.format(Locale.KOREA, "약 %d분 후", Long.valueOf(Math.max(0L, ((j2 - System.currentTimeMillis()) + 59999) / 60000))) : "화면을 켜고 사용하면 재개"));
        for (String str2 : this.profileBars.keySet()) {
            boolean z3 = z;
            int transparencyLevel = "transparency".equals(str2) ? Settings.transparencyLevel(this.prefs) : Settings.effectValue(this.prefs, str2, Settings.effect(this.prefs));
            this.profileBars.get(str2).setProgress(transparencyLevel);
            this.profileNumbers.get(str2).setText(String.format(Locale.KOREA, "%d%%", Integer.valueOf(transparencyLevel)));
            z = z3;
            j = 0;
        }
        for (String str3 : this.switches.keySet()) {
            this.switches.get(str3).setChecked(this.prefs.getBoolean(str3, !"forecast".equals(str3)));
            z = true;
            j = 0;
        }
        boolean z4 = false;
        boolean z5 = (MoodWallpaperService.selected(this) && this.prefs.getBoolean("wallpaperEnabled", false)) ? z : false;
        Button button2 = (Button) this.effectState;
        button2.setText(effectLabel(z5));
        button2.setActivated(z5);
        button2.setContentDescription(z5 ? "효과 ON · 누르면 중지" : "효과 OFF · 누르면 시작");
        GradientDrawable round2 = round(z5 ? -13051515 : -42142, 11);
        int dp2 = dp(8.0f);
        round2.setSize(dp2, dp2);
        button2.setCompoundDrawablesWithIntrinsicBounds((Drawable) null, (Drawable) null, round2, (Drawable) null);
        Button button3 = this.frostMinus;
        boolean z6 = this.prefs.getBoolean("eco", z);
        button3.setActivated(z6);
        GradientDrawable round3 = round(z6 ? -13051515 : -42142, 11);
        int dp3 = dp(8.0f);
        round3.setSize(dp3, dp3);
        button3.setCompoundDrawablesWithIntrinsicBounds((Drawable) null, (Drawable) null, round3, (Drawable) null);
        Button button4 = this.frostPlus;
        boolean z7 = this.prefs.getBoolean("adaptiveQuality", z);
        button4.setActivated(z7);
        GradientDrawable round4 = round(z7 ? -13051515 : -42142, 11);
        int dp4 = dp(8.0f);
        round4.setSize(dp4, dp4);
        button4.setCompoundDrawablesWithIntrinsicBounds((Drawable) null, (Drawable) null, round4, (Drawable) null);
        boolean z8 = this.prefs.getBoolean("auto", z);
        boolean random = Settings.random(this.prefs);
        this.modeAuto.setActivated(z8);
        this.modeManual.setActivated((z8 || random) ? false : z);
        this.randomMode.setActivated(random);
        for (int i = 0; i < this.effects.getChildCount(); i++) {
            LinearLayout linearLayout = (LinearLayout) this.effects.getChildAt(i);
            for (int i2 = 0; i2 < linearLayout.getChildCount(); i2++) {
                Button button5 = (Button) linearLayout.getChildAt(i2);
                boolean z10 = !z8 && !random && button5.getTag().equals(Settings.effect(this.prefs));
                button5.setActivated(z10);
                button5.setCompoundDrawablesWithIntrinsicBounds((Drawable) null, new EffectIcon(button5.getTag().toString(), z10 ? ACCENT : -4335393, dp(28.0f)), (Drawable) null, (Drawable) null);
            }
        }
        this.summary.setText(String.format(Locale.KOREA, "%s · %s", z8 ? "날씨 자동" : random ? "랜덤 · 화면 켤 때마다" : "내 기분", WeatherRules.name(Settings.effect(this.prefs))));
        this.enable.setText("홈, 잠금화면 설정");
        TextView textView = this.homeStatus;
        if (MoodWallpaperService.selected(this)) {
            str = this.prefs.getBoolean("wallpaperEnabled", z) ? "라이브 배경 선택됨 · 두 화면 적용 여부는 휴대폰에서 확인하세요." : "효과 OFF · 상단 ON/OFF로 시작";
        } else {
            str = "시스템에서 홈 및 잠금화면으로 적용하세요.";
        }
        textView.setText(str);
        String string = this.prefs.getString("status", "현재 위치의 기상청 자료를 연결하면 자동 모드와 성에를 사용할 수 있어요.");
        if (this.prefs.contains("weatherAt")) {
            string = String.format(Locale.KOREA, "%s · %.1f°C · 바람 %.1fm/s\n갱신 %s%s\n%s", WeatherRules.description(this.prefs.getInt("code", -1)), Float.valueOf(this.prefs.getFloat("observedTemp", this.prefs.getFloat("temp", 0.0f))), Float.valueOf(this.prefs.getFloat("wind", 0.0f)), new SimpleDateFormat("MM.dd HH:mm", Locale.KOREA).format(new Date(this.prefs.getLong("weatherAt", j))), System.currentTimeMillis() - this.prefs.getLong("weatherAt", j) > FrostPolicy.MAX_OBSERVATION_AGE_MS ? " · 오래된 자료" : "", string);
        }
        String str4 = string;
        if (this.locationStatus != null) {
            if (this.prefs.contains("queryLat")) {
                long j3 = this.prefs.getLong("locationAt", j);
                String format = j3 > j ? new SimpleDateFormat("MM.dd HH:mm", Locale.KOREA).format(new Date(j3)) : "시각 미확인";
                String string2 = this.prefs.getString("locationProvider", "저장 위치");
                if ("gps".equals(string2)) {
                    string2 = "GPS";
                } else if ("network".equals(string2)) {
                    string2 = "네트워크";
                }
                String str5 = string2;
                float f = this.prefs.getFloat("locationAccuracy", -1.0f);
                this.locationStatus.setText(String.format(Locale.KOREA, "조회 위치 %.4f, %.4f · 격자 %d, %d\n%s · 위치 확인 %s%s%s", Float.valueOf(this.prefs.getFloat("queryLat", 0.0f)), Float.valueOf(this.prefs.getFloat("queryLon", 0.0f)), Integer.valueOf(this.prefs.getInt("queryNx", z4 ? 1 : 0)), Integer.valueOf(this.prefs.getInt("queryNy", z4 ? 1 : 0)), str5, format, f >= 0.0f ? String.format(Locale.KOREA, " · 약 %.0fm", Float.valueOf(f)) : "", this.prefs.getString("locationNote", "").isEmpty() ? "" : "\n" + this.prefs.getString("locationNote", "")));
            } else {
                this.locationStatus.setText("앱 진입·잠금 해제·30분 간격으로 위치와 날씨를 확인합니다. 위치 권한에서 ‘정확한 위치’를 켜 주세요.");
            }
        }
        this.status.setText(str4);
        if (this.preview != null && this.active) {
            this.preview.invalidate();
        }
    }

    private void connectWeather() {
        if (!WeatherRepository.configured(this.prefs)) {
            showKey();
        } else if (!WeatherRepository.hasLocation(this)) {
            requestPermissions(new String[]{"android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_FINE_LOCATION"}, 10);
        } else {
            WeatherRepository.refresh(this, true);
            refreshServiceLocation();
        }
    }

    private void refreshServiceLocation() {
        if (this.active && this.prefs.getBoolean("wallpaperEnabled", false) && WeatherRepository.hasLocation(this) && WeatherRepository.configured(this.prefs)) {
            try {
                startForegroundService(new Intent(this, (Class<?>) WallpaperSessionService.class));
            } catch (IllegalStateException | SecurityException e) {
                toast("위치 자동갱신을 시작하지 못했습니다. 앱에서 위치·날씨 새로고침을 이용해 주세요.");
            }
        }
        if (HomeEffectsService.running) {
            try {
                startForegroundService(new Intent(this, (Class<?>) HomeEffectsService.class));
            } catch (IllegalStateException e2) {
            } catch (SecurityException e3) {
            }
        }
    }

    @Override // android.app.Activity
    public void onRequestPermissionsResult(int i, String[] strArr, int[] iArr) {
        super.onRequestPermissionsResult(i, strArr, iArr);
        if (i == 10) {
            if (!WeatherRepository.hasLocation(this)) {
                toast("위치 권한 없이도 내 기분 효과는 사용할 수 있어요.");
            } else {
                WeatherRepository.refresh(this, true);
                refreshServiceLocation();
            }
        }
    }

    /** One field per data.go.kr service; an empty field shows which key is used instead. */
    private void showKey() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20.0f), dp(8.0f), dp(20.0f), 0);
        TextView intro = new TextView(this);
        intro.setText("공공데이터포털에서 서비스마다 활용신청한 일반 인증키(Decoding)를 넣어 주세요. 이 휴대폰에만 보관합니다.");
        intro.setTextSize(14);
        box.addView(intro);
        final EditText[] fields = new EditText[ApiKeys.ALL.length];
        for (int i = 0; i < ApiKeys.ALL.length; i++) {
            final ApiKeys.Service service = ApiKeys.ALL[i];
            TextView title = new TextView(this);
            title.setText(service.title);
            title.setTextSize(15);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setPadding(0, dp(16.0f), 0, dp(2.0f));
            box.addView(title);
            LinearLayout line = new LinearLayout(this);
            line.setGravity(16);
            EditText field = new EditText(this);
            field.setSingleLine();
            field.setInputType(129);
            field.setHint(service.hint);
            field.setText(ApiKeys.own(this.prefs, service));
            line.addView(field, new LinearLayout.LayoutParams(0, -2, 1.0f));
            Button page = new Button(this);
            page.setText("발급");
            page.setAllCaps(false);
            page.setOnClickListener(v -> {
                try {
                    startActivity(new Intent("android.intent.action.VIEW", Uri.parse(service.page)));
                } catch (ActivityNotFoundException e) {
                    toast("브라우저를 찾지 못했어요.");
                }
            });
            line.addView(page, new LinearLayout.LayoutParams(-2, -2));
            box.addView(line);
            fields[i] = field;
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        new AlertDialog.Builder(this).setTitle("기상청 인증키 등록").setView(scroll).setPositiveButton("저장·연결", (dialog, which) -> {
            SharedPreferences.Editor edit = this.prefs.edit();
            boolean midChanged = false;
            for (int i = 0; i < ApiKeys.ALL.length; i++) {
                String value = fields[i].getText().toString().trim();
                if (ApiKeys.ALL[i] == ApiKeys.MID && !value.equals(ApiKeys.own(this.prefs, ApiKeys.MID))) {
                    midChanged = true;
                }
                edit.putString(ApiKeys.ALL[i].pref, value);
            }
            edit.putLong("attemptAt", 0L).remove("weeklyError").apply();
            if (!ApiKeys.own(this.prefs, ApiKeys.SHORT).isEmpty()) {
                connectWeather();
            }
            if (midChanged || !ApiKeys.key(this.prefs, ApiKeys.MID).isEmpty()) {
                WeeklyRepository.refresh(this, true);
            }
            AirRepository.refresh(this, true);
            ExtrasRepository.refresh(this, true);
            updateStatus();
        }).setNegativeButton("취소", (DialogInterface.OnClickListener) null).show();
    }

    /* renamed from: lambda$17$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m19lambda$17$krweathermoodappMainActivity(DialogInterface dialogInterface, int i) {
        try {
            startActivity(new Intent("android.intent.action.VIEW", Uri.parse("https://www.data.go.kr/data/15084084/openapi.do")));
        } catch (ActivityNotFoundException e) {
            toast("브라우저를 찾지 못했어요.");
        }
    }

    private void openSettings(String str, Uri uri) {
        try {
            Intent intent = new Intent(str);
            if (uri != null) {
                intent.setData(uri);
            }
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            this.pendingEnable = false;
            toast("휴대폰 설정에서 해당 권한을 열어 주세요.");
        }
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        this.active = true;
        this.prefs.registerOnSharedPreferenceChangeListener(this.changes);
        this.preview.start();
        loadPreviewPhoto();
        updateStatus();
        refreshServiceLocation();
        if (WeatherRepository.configured(this.prefs) && WeatherRepository.hasLocation(this)) {
            WeatherRepository.refresh(this, true);
        }
        WeeklyRepository.refresh(this, false);
        AirRepository.refresh(this, false);
        ExtrasRepository.refresh(this, false);
        if (!WallpaperSessionService.running) {
            this.prefs.edit().putLong("nextWeatherAt", System.currentTimeMillis() + PowerPolicy.weatherInterval(false, false)).apply();
        }
        this.infoHandler.postDelayed(this.infoTick, 60000L);
        this.refreshHandler.removeCallbacks(this.periodicRefresh);
        this.refreshHandler.postDelayed(this.periodicRefresh, PowerPolicy.weatherInterval(false, false));
    }

    @Override // android.app.Activity
    protected void onPause() {
        this.infoHandler.removeCallbacks(this.infoTick);
        if (!WallpaperSessionService.running) {
            this.prefs.edit().putLong("nextWeatherAt", 0L).apply();
        }
        this.refreshHandler.removeCallbacks(this.periodicRefresh);
        WeatherRepository.stopForegroundLocation();
        this.active = false;
        this.prefs.unregisterOnSharedPreferenceChangeListener(this.changes);
        this.preview.stop();
        super.onPause();
    }

    @Override // android.app.Activity
    protected void onSaveInstanceState(Bundle bundle) {
        super.onSaveInstanceState(bundle);
        bundle.putBoolean("pendingEnable", this.pendingEnable);
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        if (this.releaseBackCallback != null) {
            this.releaseBackCallback.run();
            this.releaseBackCallback = null;
        }
        if (this.preview != null) {
            this.preview.close();
        }
        if (this.previewBitmap != null) {
            this.previewBitmap.recycle();
            this.previewBitmap = null;
        }
        super.onDestroy();
    }

    @Override // android.app.Activity
    public void onBackPressed() {
        backHint();
    }

    public void backHint() {
        // Settings now sit on top of the forecast screen: back returns there.
        finish();
    }

    @TargetApi(33)
    static final class BackApi33 {
        private BackApi33() {
        }

        static Runnable install(final MainActivity mainActivity) {
            final OnBackInvokedDispatcher onBackInvokedDispatcher = mainActivity.getOnBackInvokedDispatcher();
            mainActivity.getClass();
            final OnBackInvokedCallback onBackInvokedCallback = new OnBackInvokedCallback() { // from class: kr.weathermood.app.MainActivity$BackApi33$$ExternalSyntheticLambda0
                @Override // android.window.OnBackInvokedCallback
                public final void onBackInvoked() {
                    mainActivity.backHint();
                }
            };
            onBackInvokedDispatcher.registerOnBackInvokedCallback(0, onBackInvokedCallback);
            return new Runnable() { // from class: kr.weathermood.app.MainActivity$BackApi33$$ExternalSyntheticLambda1
                @Override // java.lang.Runnable
                public final void run() {
                    onBackInvokedDispatcher.unregisterOnBackInvokedCallback(onBackInvokedCallback);
                }
            };
        }
    }

    private void loadPreviewPhoto() {
        if (this.previewPhoto == null) {
            return;
        }
        Bitmap decodeFile = BitmapFactory.decodeFile(MoodWallpaperService.photoFile(this).getAbsolutePath());
        this.previewPhoto.setImageBitmap(null);
        if (this.previewBitmap != null) {
            this.previewBitmap.recycle();
        }
        this.previewBitmap = decodeFile;
        this.previewPhoto.setImageBitmap(decodeFile);
        framePreviewPhoto();
    }

    private void framePreviewPhoto() {
        if (this.preview != null) {
            this.preview.renderer.setRainBackground(this.previewBitmap, this.prefs.getFloat("photoAnchorX", 0.5f), this.prefs.getFloat("photoAnchorY", 0.5f), this.prefs.getFloat("photoZoom", 1.0f));
        }
        if (this.previewBitmap != null && this.previewPhoto.getWidth() != 0 && this.previewPhoto.getHeight() != 0) {
            float width = this.previewBitmap.getWidth();
            float height = this.previewBitmap.getHeight();
            float width2 = this.previewPhoto.getWidth();
            float height2 = this.previewPhoto.getHeight();
            float f = this.prefs.getFloat("photoZoom", 1.0f);
            float scale = PhotoFraming.scale(width, height, width2, height2, f);
            Matrix matrix = new Matrix();
            matrix.setScale(scale, scale);
            matrix.postTranslate(PhotoFraming.left(width, height, width2, height2, this.prefs.getFloat("photoAnchorX", 0.5f), f), PhotoFraming.top(width, height, width2, height2, this.prefs.getFloat("photoAnchorY", 0.5f), f));
            this.previewPhoto.setImageMatrix(matrix);
        }
    }

    /* renamed from: lambda$18$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m20lambda$18$krweathermoodappMainActivity(View view) {
        changeFrostTemperature(-1);
    }

    private void changeFrostTemperature(int i) {
        if (!MoodWallpaperService.selected(this) || !this.prefs.getBoolean("wallpaperEnabled", false)) {
            beginEnable();
        } else {
            Settings.closeEffects(this);
            updateStatus();
        }
    }

    private void slider(String str, final String str2, int i, LinearLayout linearLayout) {
        int transparencyLevel = "transparency".equals(str2) ? Settings.transparencyLevel(this.prefs) : Math.max(0, Math.min(100, Settings.effectValue(this.prefs, str2, Settings.effect(this.prefs))));
        LinearLayout row = row(linearLayout);
        TextView textView = new TextView(this);
        textView.setText(str);
        textView.setTextColor(TEXT);
        textView.setTextSize(14.0f);
        row.addView(textView, new LinearLayout.LayoutParams(0, dp(34.0f), 1.0f));
        final TextView textView2 = new TextView(this);
        textView2.setText(String.format(Locale.KOREA, "%d%%", Integer.valueOf(transparencyLevel)));
        textView2.setTextColor(ACCENT);
        textView2.setTextSize(14.0f);
        textView2.setTypeface(Typeface.create("sans-serif-medium", 0));
        row.addView(textView2);
        SeekBar seekBar = new SeekBar(this);
        seekBar.setMax(100);
        seekBar.setProgress(transparencyLevel);
        seekBar.setContentDescription(str);
        seekBar.setProgressTintList(ColorStateList.valueOf(ACCENT));
        seekBar.setThumbTintList(ColorStateList.valueOf(ACCENT));
        this.profileBars.put(str2, seekBar);
        this.profileNumbers.put(str2, textView2);
        seekBar.setProgressBackgroundTintList(ColorStateList.valueOf(-13352106));
        linearLayout.addView(seekBar, new LinearLayout.LayoutParams(-1, dp(44.0f)));
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: kr.weathermood.app.MainActivity.3
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar2, int i2, boolean z) {
                textView2.setText(String.format(Locale.KOREA, "%d%%", Integer.valueOf(i2)));
                if (z) {
                    ("transparency".equals(str2) ? MainActivity.this.prefs.edit().putFloat(str2, (i2 * 0.5f) + 50.0f) : MainActivity.this.prefs.edit().putInt(String.valueOf(str2) + "." + Settings.effect(MainActivity.this.prefs), i2)).apply();
                }
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStartTrackingTouch(SeekBar seekBar2) {
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStopTrackingTouch(SeekBar seekBar2) {
            }
        });
        space(linearLayout, 8);
    }

    /* renamed from: lambda$20$kr-weathermood-app-MainActivity, reason: not valid java name */
    /* synthetic */ void m22lambda$20$krweathermoodappMainActivity(String str, CompoundButton compoundButton, boolean z) {
        this.prefs.edit().putBoolean(str, z).apply();
        if (("auto".equals(str) || "frostEnabled".equals(str)) && this.active) {
            refreshServiceLocation();
        }
    }

    private LinearLayout card(LinearLayout linearLayout) {
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(1);
        linearLayout2.setPadding(dp(18.0f), dp(18.0f), dp(18.0f), dp(18.0f));
        linearLayout2.setBackground(round(CARD, 24));
        linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(-1, -2));
        return linearLayout2;
    }

    private LinearLayout row(LinearLayout linearLayout) {
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(-1, -2));
        return linearLayout2;
    }

    private TextView text(String str, int i, int i2, LinearLayout linearLayout) {
        TextView textView = new TextView(this);
        textView.setText(str);
        textView.setTextSize(i);
        textView.setTextColor(i2);
        textView.setPadding(0, dp(4.0f), 0, dp(4.0f));
        textView.setFontFeatureSettings("kern");
        linearLayout.addView(textView, new LinearLayout.LayoutParams(-1, -2));
        return textView;
    }

    private Button button(String str, boolean z, LinearLayout linearLayout) {
        Button button = new Button(this);
        button.setText(str);
        button.setAllCaps(false);
        button.setTextSize(13.0f);
        button.setTextColor(GLASS_TEXT);
        button.setBackground(GlassButtonBackground.create(getResources().getDisplayMetrics().density));
        button.setActivated(z);
        button.setTypeface(Typeface.create("sans-serif-medium", 0));
        button.setStateListAnimator(null);
        button.setPadding(dp(8.0f), dp(5.0f), dp(8.0f), dp(5.0f));
        LinearLayout.LayoutParams layoutParams = linearLayout.getOrientation() == 0 ? new LinearLayout.LayoutParams(0, dp(56.0f), 1.0f) : new LinearLayout.LayoutParams(-1, dp(56.0f));
        layoutParams.setMargins(dp(4.0f), dp(5.0f), dp(4.0f), dp(5.0f));
        linearLayout.addView(button, layoutParams);
        return button;
    }

    private GradientDrawable round(int i, int i2) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i);
        gradientDrawable.setCornerRadius(dp(i2));
        if (i == CARD) {
            gradientDrawable.setStroke(dp(1.0f), -14405049);
        }
        return gradientDrawable;
    }

    private void space(LinearLayout linearLayout, int i) {
        linearLayout.addView(new View(this), new LinearLayout.LayoutParams(1, dp(i)));
    }

    private int dp(float f) {
        return Math.round(f * getResources().getDisplayMetrics().density);
    }

    private CharSequence effectLabel(boolean z) {
        SpannableString spannableString = new SpannableString("날씨라이브 " + (z ? "ON" : "OFF"));
        spannableString.setSpan(new ForegroundColorSpan(TEXT), 0, 5, 33);
        return spannableString;
    }

    private void toast(String str) {
        Toast.makeText(this, str, 1).show();
    }
}
