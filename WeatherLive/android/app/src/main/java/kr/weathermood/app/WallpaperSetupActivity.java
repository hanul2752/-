package kr.weathermood.app;

import android.annotation.TargetApi;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

/* loaded from: classes.dex */
public final class WallpaperSetupActivity extends Activity {
    private boolean awaiting;
    private File draft;
    private EffectsView effects;
    private boolean importing;
    private PhotoPositionView photo;
    private TextView status;
    private SeekBar zoom;

    static Intent previewIntent(Context context) {
        return new Intent("android.service.wallpaper.CHANGE_LIVE_WALLPAPER").putExtra("android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT", new ComponentName(context, (Class<?>) MoodWallpaperService.class));
    }

    private Button button(String str, LinearLayout linearLayout) {
        Button button = new Button(this);
        button.setText(str);
        button.setAllCaps(false);
        button.setTextSize(14.0f);
        button.setTextColor(-1379080);
        button.setTypeface(Typeface.create("sans-serif-medium", 0));
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor((str.equals("사진·구도 적용") || str.equals("홈·잠금화면에 적용")) ? -13933987 : -14997189);
        gradientDrawable.setCornerRadius(getResources().getDisplayMetrics().density * 16.0f);
        button.setBackground(gradientDrawable);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, Math.round(getResources().getDisplayMetrics().density * 54.0f));
        layoutParams.setMargins(0, 8, 0, 8);
        linearLayout.addView(button, layoutParams);
        return button;
    }

    @Override // android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        this.awaiting = bundle != null && bundle.getBoolean("awaiting");
        this.draft = new File(getFilesDir(), bundle == null ? "wallpaper-draft-" + UUID.randomUUID() + ".jpg" : bundle.getString("draft"));
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        int round = Math.round(getResources().getDisplayMetrics().density * 20.0f);
        linearLayout.setPadding(round, round, round, round);
        linearLayout.setBackgroundColor(-16051680);
        ScrollView scrollView = new ScrollView(this);
        scrollView.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() { // from class: kr.weathermood.app.WallpaperSetupActivity$$ExternalSyntheticLambda5
            @Override // android.view.View.OnApplyWindowInsetsListener
            public final WindowInsets onApplyWindowInsets(View view, WindowInsets windowInsets) {
                return WallpaperSetupActivity.lambda$0(view, windowInsets);
            }
        });
        scrollView.addView(linearLayout);
        setContentView(scrollView);
        TextView textView = new TextView(this);
        textView.setText("홈·잠금 배경사진");
        textView.setTextColor(-1);
        textView.setTextSize(24.0f);
        textView.setTypeface(Typeface.create("sans-serif-medium", 0));
        textView.setPadding(0, 8, 0, 16);
        linearLayout.addView(textView);
        button("이전 메뉴", linearLayout).setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.WallpaperSetupActivity$$ExternalSyntheticLambda6
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                WallpaperSetupActivity.this.m35lambda$1$krweathermoodappWallpaperSetupActivity(view);
            }
        });
        // The main action sits at the top so it is found without scrolling.
        button("홈·잠금화면에 적용", linearLayout).setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.WallpaperSetupActivity$$ExternalSyntheticLambda10
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                WallpaperSetupActivity.this.m41lambda$5$krweathermoodappWallpaperSetupActivity(view);
            }
        });
        button("배경사진 선택 · 갤러리", linearLayout).setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.WallpaperSetupActivity$$ExternalSyntheticLambda7
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                WallpaperSetupActivity.this.m38lambda$2$krweathermoodappWallpaperSetupActivity(view);
            }
        });
        button("사진·구도 적용", linearLayout).setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.WallpaperSetupActivity$$ExternalSyntheticLambda8
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                WallpaperSetupActivity.this.m39lambda$3$krweathermoodappWallpaperSetupActivity(view);
            }
        });
        this.status = new TextView(this);
        this.status.setTextColor(-1);
        this.status.setText("사진을 고르고 아래 미리보기에서 끌어서 위치를, 두 손가락으로 확대를 조절하세요. ‘사진·구도 적용’을 누르기 전에는 실제 배경이 바뀌지 않습니다.");
        linearLayout.addView(this.status);
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(1);
        linearLayout.addView(linearLayout2);
        button("사진 위치 가운데로", linearLayout2).setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.WallpaperSetupActivity$$ExternalSyntheticLambda9
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                WallpaperSetupActivity.this.m40lambda$4$krweathermoodappWallpaperSetupActivity(view);
            }
        });
        TextView textView2 = new TextView(this);
        textView2.setText("사진 확대 · 1~3배 · 미리보기를 두 손가락으로 벌려도 돼요");
        textView2.setTextColor(-1);
        linearLayout2.addView(textView2);
        this.zoom = new SeekBar(this);
        this.zoom.setMax(200);
        linearLayout2.addView(this.zoom);
        FrameLayout frameLayout = new FrameLayout(this) { // from class: kr.weathermood.app.WallpaperSetupActivity.1
            private final Rect screen = new Rect();

            @Override // android.widget.FrameLayout, android.view.View
            protected void onMeasure(int i, int i2) {
                if (Build.VERSION.SDK_INT >= 30) {
                    this.screen.set(WallpaperSetupActivity.this.getWindowManager().getCurrentWindowMetrics().getBounds());
                } else {
                    this.screen.set(0, 0, getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
                }
                // 80% of the width with the screen's shape: a margin on each side
                // lets the page scroll without moving the photo.
                float shape = this.screen.height() / (float) Math.max(1, this.screen.width());
                int width = Math.max(1, Math.round(View.MeasureSpec.getSize(i) * 0.8f));
                int height = Math.round(width * shape);
                super.onMeasure(View.MeasureSpec.makeMeasureSpec(width, 1073741824), View.MeasureSpec.makeMeasureSpec(Math.max(1, height), 1073741824));
            }
        };
        LinearLayout.LayoutParams previewLp = new LinearLayout.LayoutParams(-2, -2);
        previewLp.gravity = 1;
        previewLp.topMargin = 24;
        linearLayout.addView(frameLayout, previewLp);
        this.photo = new PhotoPositionView(this);
        frameLayout.addView(this.photo, new FrameLayout.LayoutParams(-1, -1));
        this.effects = new EffectsView(this);
        this.effects.setClickable(false);
        frameLayout.addView(this.effects, new FrameLayout.LayoutParams(-1, -1));
        SharedPreferences sharedPreferences = Settings.get(this);
        this.photo.useDraft(bundle == null ? sharedPreferences.getFloat("photoAnchorX", 0.5f) : bundle.getFloat("x", 0.5f), bundle == null ? sharedPreferences.getFloat("photoAnchorY", 0.5f) : bundle.getFloat("y", 0.5f), bundle == null ? sharedPreferences.getFloat("photoZoom", 1.0f) : bundle.getFloat("zoom", 1.0f));
        loadPhoto();
        this.zoom.setProgress(Math.round((this.photo.zoom() - 1.0f) * 100.0f));
        this.photo.setZoomListener(new Runnable() {
            @Override
            public void run() {
                WallpaperSetupActivity.this.zoom.setProgress(Math.round((WallpaperSetupActivity.this.photo.zoom() - 1.0f) * 100.0f));
            }
        });
        this.zoom.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: kr.weathermood.app.WallpaperSetupActivity.2
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar, int i, boolean z) {
                if (z) {
                    WallpaperSetupActivity.this.photo.setZoom((i / 100.0f) + 1.0f);
                }
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        if (bundle != null || !getIntent().getBooleanExtra("choosePhoto", false)) {
            return;
        }
        scrollView.post(new Runnable() { // from class: kr.weathermood.app.WallpaperSetupActivity$$ExternalSyntheticLambda11
            @Override // java.lang.Runnable
            public final void run() {
                WallpaperSetupActivity.this.openGallery();
            }
        });
    }

    static /* synthetic */ WindowInsets lambda$0(View view, WindowInsets windowInsets) {
        view.setPadding(windowInsets.getSystemWindowInsetLeft(), windowInsets.getSystemWindowInsetTop(), windowInsets.getSystemWindowInsetRight(), windowInsets.getSystemWindowInsetBottom());
        return windowInsets.consumeSystemWindowInsets();
    }

    /* renamed from: lambda$1$kr-weathermood-app-WallpaperSetupActivity, reason: not valid java name */
    /* synthetic */ void m35lambda$1$krweathermoodappWallpaperSetupActivity(View view) {
        finish();
    }

    /* renamed from: lambda$2$kr-weathermood-app-WallpaperSetupActivity, reason: not valid java name */
    /* synthetic */ void m38lambda$2$krweathermoodappWallpaperSetupActivity(View view) {
        openGallery();
    }

    /* renamed from: lambda$3$kr-weathermood-app-WallpaperSetupActivity, reason: not valid java name */
    /* synthetic */ void m39lambda$3$krweathermoodappWallpaperSetupActivity(View view) {
        applyPhoto();
    }

    /* renamed from: lambda$4$kr-weathermood-app-WallpaperSetupActivity, reason: not valid java name */
    /* synthetic */ void m40lambda$4$krweathermoodappWallpaperSetupActivity(View view) {
        this.photo.center();
    }

    /* renamed from: lambda$5$kr-weathermood-app-WallpaperSetupActivity, reason: not valid java name */
    /* synthetic */ void m41lambda$5$krweathermoodappWallpaperSetupActivity(View view) {
        applyPhoto();
    }

    private void loadPhoto() {
        this.photo.setPhoto(BitmapFactory.decodeFile((this.draft.isFile() ? this.draft : MoodWallpaperService.photoFile(this)).getAbsolutePath()));
    }

    static Intent galleryIntent() {
        return new Intent("android.intent.action.PICK").setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*").addFlags(1);
    }

    public void openGallery() {
        if (this.importing) {
            return;
        }
        try {
            startActivityForResult(galleryIntent(), 31);
        } catch (ActivityNotFoundException | SecurityException e) {
            if (Build.VERSION.SDK_INT >= 33) {
                try {
                    startActivityForResult(new Intent("android.provider.action.PICK_IMAGES").setType("image/*"), 31);
                    return;
                } catch (ActivityNotFoundException e2) {
                    startActivityForResult(Intent.createChooser(new Intent("android.intent.action.GET_CONTENT").setType("image/*").addCategory("android.intent.category.OPENABLE"), "갤러리에서 사진 선택"), 31);
                } catch (SecurityException e3) {
                    startActivityForResult(Intent.createChooser(new Intent("android.intent.action.GET_CONTENT").setType("image/*").addCategory("android.intent.category.OPENABLE"), "갤러리에서 사진 선택"), 31);
                }
            }
            try {
                startActivityForResult(Intent.createChooser(new Intent("android.intent.action.GET_CONTENT").setType("image/*").addCategory("android.intent.category.OPENABLE"), "갤러리에서 사진 선택"), 31);
            } catch (ActivityNotFoundException | SecurityException e4) {
                this.status.setText("사진 선택 앱을 열지 못했습니다. 갤러리 앱 사용 가능 여부를 확인하세요.");
            }
        }
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        super.onActivityResult(i, i2, intent);
        if (i != 31) {
            return;
        }
        if (i2 != -1 || intent == null || intent.getData() == null) {
            this.status.setText("사진 선택을 취소했습니다. 적용된 배경은 유지됩니다.");
            return;
        }
        final Uri data = intent.getData();
        this.status.setText("배경사진 준비 중…");
        this.importing = true;
        new Thread(new Runnable() { // from class: kr.weathermood.app.WallpaperSetupActivity$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                WallpaperSetupActivity.this.m42lambda$7$krweathermoodappWallpaperSetupActivity(data);
            }
        }, "wallpaper-photo-import").start();
    }

    /* renamed from: lambda$7$kr-weathermood-app-WallpaperSetupActivity, reason: not valid java name */
    /* synthetic */ void m42lambda$7$krweathermoodappWallpaperSetupActivity(Uri uri) {
        File file = new File(String.valueOf(this.draft.getPath()) + ".tmp");
        Bitmap bitmap = null;
        boolean saved;
        try {
            if (Build.VERSION.SDK_INT >= 28) {
                bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri), WallpaperSetupActivity::lambda$8);
            } else {
                try (InputStream openInputStream = getContentResolver().openInputStream(uri)) {
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inSampleSize = 4;
                    bitmap = BitmapFactory.decodeStream(openInputStream, null, options);
                }
            }
            if (bitmap == null) {
                throw new IOException();
            }
            try (FileOutputStream fileOutputStream = new FileOutputStream(file)) {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, fileOutputStream)) {
                    throw new IOException();
                }
                fileOutputStream.getFD().sync();
            }
            if (!file.renameTo(this.draft)) {
                throw new IOException();
            }
            saved = true;
        } catch (IOException | RuntimeException e) {
            file.delete();
            saved = false;
        } finally {
            if (bitmap != null) {
                bitmap.recycle();
            }
        }
        final boolean result = saved;
        runOnUiThread(() -> m43lambda$9$krweathermoodappWallpaperSetupActivity(result));
    }

    @TargetApi(28)
    static /* synthetic */ void lambda$8(ImageDecoder imageDecoder, ImageDecoder.ImageInfo imageInfo, ImageDecoder.Source source) {
        imageDecoder.setAllocator(1);
        float min = Math.min(1.0f, 2048.0f / Math.max(imageInfo.getSize().getWidth(), imageInfo.getSize().getHeight()));
        imageDecoder.setTargetSize(Math.max(1, Math.round(imageInfo.getSize().getWidth() * min)), Math.max(1, Math.round(imageInfo.getSize().getHeight() * min)));
    }

    /* renamed from: lambda$9$kr-weathermood-app-WallpaperSetupActivity, reason: not valid java name */
    /* synthetic */ void m43lambda$9$krweathermoodappWallpaperSetupActivity(boolean z) {
        TextView textView;
        String str;
        this.importing = false;
        if (isDestroyed()) {
            if (isFinishing()) {
                this.draft.delete();
                return;
            }
            return;
        }
        if (z) {
            this.photo.useDraft(0.5f, 0.5f, 1.0f);
            this.zoom.setProgress(0);
            loadPhoto();
            textView = this.status;
            str = "사진을 움직이거나 확대하고 ‘사진·구도 적용’을 누르세요.";
        } else {
            textView = this.status;
            str = "사진을 준비하지 못했습니다. 기존 배경은 유지됩니다. 다시 선택하세요.";
        }
        textView.setText(str);
    }

    private void applyPhoto() {
        if (this.importing) {
            this.status.setText("사진 준비가 끝난 뒤 적용하세요.");
            return;
        }
        if (!this.draft.isFile() && !MoodWallpaperService.photoFile(this).isFile()) {
            this.status.setText("사용할 사진을 먼저 선택하세요.");
            return;
        }
        if (this.draft.isFile()) {
            try {
                File file = new File(getFilesDir(), "wallpaper-apply.tmp");
                try (FileInputStream fileInputStream = new FileInputStream(this.draft);
                     FileOutputStream fileOutputStream = new FileOutputStream(file)) {
                    byte[] bArr = new byte[16384];
                    while (true) {
                        int read = fileInputStream.read(bArr);
                        if (read == -1) {
                            break;
                        }
                        fileOutputStream.write(bArr, 0, read);
                    }
                    fileOutputStream.getFD().sync();
                }
                if (!file.renameTo(MoodWallpaperService.photoFile(this))) {
                    throw new IOException();
                }
                this.draft.delete();
            } catch (IOException e) {
                this.status.setText("사진을 저장하지 못했습니다. 다시 적용하세요.");
                return;
            }
        }
        SharedPreferences sharedPreferences = Settings.get(this);
        if (!sharedPreferences.edit().putFloat("photoAnchorX", this.photo.anchorX()).putFloat("photoAnchorY", this.photo.anchorY()).putFloat("photoZoom", this.photo.zoom()).putLong("wallpaperPhotoRevision", Math.max(System.currentTimeMillis(), sharedPreferences.getLong("wallpaperPhotoRevision", 0L) + 1)).putBoolean("wallpaperEnabled", true).putBoolean("overlayEnabled", false).commit()) {
            this.status.setText("사진 설정을 저장하지 못했습니다. 다시 적용하세요.");
            return;
        }
        stopService(new Intent(this, (Class<?>) HomeEffectsService.class));
        if (!MoodWallpaperService.selected(this)) {
            new AlertDialog.Builder(this).setTitle("홈 및 잠금화면 선택").setMessage("사진과 구도를 저장했습니다. 다음 시스템 화면에서 적용할 화면을 선택하세요. 시스템 화면을 취소하면 라이브 배경화면 적용은 완료되지 않습니다.").setNegativeButton("나중에 · 메뉴로", new DialogInterface.OnClickListener() { // from class: kr.weathermood.app.WallpaperSetupActivity$$ExternalSyntheticLambda3
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    WallpaperSetupActivity.this.m36lambda$10$krweathermoodappWallpaperSetupActivity(dialogInterface, i);
                }
            }).setPositiveButton("시스템 선택 화면 열기", new DialogInterface.OnClickListener() { // from class: kr.weathermood.app.WallpaperSetupActivity$$ExternalSyntheticLambda4
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    WallpaperSetupActivity.this.m37lambda$11$krweathermoodappWallpaperSetupActivity(dialogInterface, i);
                }
            }).show();
        } else {
            // Already the wallpaper on this screen. Foldables keep a separate
            // wallpaper for the cover screen, so still offer the system picker.
            new AlertDialog.Builder(this).setTitle("사진·구도 적용됨").setMessage("현재 화면에 적용했습니다. 접은 화면(커버 화면)처럼 아직 적용하지 않은 화면이 있으면, 그 화면에서 시스템 선택 화면을 열어 적용하세요.").setNegativeButton("완료", this::m36lambda$10$krweathermoodappWallpaperSetupActivity).setPositiveButton("시스템 선택 화면 열기", this::m37lambda$11$krweathermoodappWallpaperSetupActivity).show();
        }
    }

    /* renamed from: lambda$10$kr-weathermood-app-WallpaperSetupActivity, reason: not valid java name */
    /* synthetic */ void m36lambda$10$krweathermoodappWallpaperSetupActivity(DialogInterface dialogInterface, int i) {
        setResult(-1);
        finish();
    }

    /* renamed from: lambda$11$kr-weathermood-app-WallpaperSetupActivity, reason: not valid java name */
    /* synthetic */ void m37lambda$11$krweathermoodappWallpaperSetupActivity(DialogInterface dialogInterface, int i) {
        try {
            this.awaiting = true;
            startActivity(previewIntent(this));
            setResult(-1);
            finish();
        } catch (ActivityNotFoundException | SecurityException e) {
            this.awaiting = false;
            this.status.setText("시스템 배경화면 설정을 열 수 없습니다.");
        }
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        this.effects.start();
        if (this.awaiting) {
            this.awaiting = false;
            setResult(-1);
            finish();
        }
    }

    @Override // android.app.Activity
    protected void onPause() {
        this.effects.stop();
        super.onPause();
    }

    @Override // android.app.Activity
    protected void onSaveInstanceState(Bundle bundle) {
        super.onSaveInstanceState(bundle);
        bundle.putBoolean("awaiting", this.awaiting);
        bundle.putString("draft", this.draft.getName());
        bundle.putFloat("x", this.photo.anchorX());
        bundle.putFloat("y", this.photo.anchorY());
        bundle.putFloat("zoom", this.photo.zoom());
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        if (this.effects != null) {
            this.effects.close();
        }
        if (this.photo != null) {
            this.photo.close();
        }
        if (isFinishing() && !this.importing && this.draft != null) {
            this.draft.delete();
        }
        super.onDestroy();
    }
}
