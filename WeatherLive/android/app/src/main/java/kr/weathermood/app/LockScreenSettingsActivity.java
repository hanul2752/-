package kr.weathermood.app;

import android.annotation.TargetApi;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/* loaded from: classes.dex */
public final class LockScreenSettingsActivity extends Activity {
    private boolean awaiting;
    private EffectsView effects;
    private int homeBefore;
    private ImageView photo;
    private TextView status;

    static Intent previewIntent(Context context) {
        return new Intent("android.service.wallpaper.CHANGE_LIVE_WALLPAPER").putExtra("android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT", new ComponentName(context, (Class<?>) LockEffectsWallpaperService.class));
    }

    private Button button(String str, LinearLayout linearLayout) {
        Button button = new Button(this);
        button.setText(str);
        linearLayout.addView(button, new LinearLayout.LayoutParams(-1, -2));
        return button;
    }

    @Override // android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        if (bundle != null) {
            this.awaiting = bundle.getBoolean("awaiting");
            this.homeBefore = bundle.getInt("homeBefore");
        }
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(24, 40, 24, 24);
        linearLayout.setBackgroundColor(-15260883);
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFitsSystemWindows(true);
        scrollView.addView(linearLayout);
        setContentView(scrollView);
        TextView textView = new TextView(this);
        textView.setText("잠금화면만 별도 설정");
        textView.setTextColor(-1);
        textView.setTextSize(23.0f);
        linearLayout.addView(textView);
        TextView textView2 = new TextView(this);
        textView2.setText("홈 배경은 이 앱에서 변경하지 않습니다. 움직이는 잠금 배경은 기기의 시스템 설정에서 ‘잠금화면만’ 선택을 지원해야 합니다. ‘홈’ 또는 ‘홈 및 잠금화면’만 나오면 적용하지 말고 취소하세요. 자동 잠금에도 시스템 잠금 배경으로 표시됩니다.");
        textView2.setTextColor(-3351327);
        linearLayout.addView(textView2);
        FrameLayout frameLayout = new FrameLayout(this);
        linearLayout.addView(frameLayout, new LinearLayout.LayoutParams(-1, Math.round(getResources().getDisplayMetrics().density * 260.0f)));
        this.photo = new ImageView(this);
        this.photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frameLayout.addView(this.photo, new FrameLayout.LayoutParams(-1, -1));
        this.effects = new EffectsView(this);
        frameLayout.addView(this.effects, new FrameLayout.LayoutParams(-1, -1));
        loadPhoto();
        this.status = new TextView(this);
        this.status.setTextColor(-1);
        this.status.setText("기기별 잠금화면 단독 적용 지원 여부는 시스템 선택 화면에서 확인합니다.");
        linearLayout.addView(this.status);
        button("잠금화면 사진 선택", linearLayout).setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.LockScreenSettingsActivity$$ExternalSyntheticLambda4
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                LockScreenSettingsActivity.this.m5lambda$0$krweathermoodappLockScreenSettingsActivity(view);
            }
        });
        button("잠금화면만 적용 · 시스템 선택", linearLayout).setOnClickListener(new View.OnClickListener() { // from class: kr.weathermood.app.LockScreenSettingsActivity$$ExternalSyntheticLambda5
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                LockScreenSettingsActivity.this.m6lambda$1$krweathermoodappLockScreenSettingsActivity(view);
            }
        });
    }

    /* renamed from: lambda$0$kr-weathermood-app-LockScreenSettingsActivity, reason: not valid java name */
    /* synthetic */ void m5lambda$0$krweathermoodappLockScreenSettingsActivity(View view) {
        try {
            startActivityForResult(new Intent("android.intent.action.OPEN_DOCUMENT").setType("image/*").addCategory("android.intent.category.OPENABLE"), 31);
        } catch (ActivityNotFoundException e) {
            this.status.setText("사진 선택 앱을 열 수 없습니다.");
        }
    }

    /* renamed from: lambda$1$kr-weathermood-app-LockScreenSettingsActivity, reason: not valid java name */
    /* synthetic */ void m6lambda$1$krweathermoodappLockScreenSettingsActivity(View view) {
        if (Build.VERSION.SDK_INT < 34) {
            this.status.setText("이 버전에서는 잠금화면 단독 라이브 배경을 지원하지 않을 수 있어 자동 적용하지 않습니다.");
        } else if (LockEffectsWallpaperService.lockPhoto(this).isFile()) {
            new AlertDialog.Builder(this).setTitle("잠금화면만 선택하세요").setMessage("다음 시스템 화면에서 ‘잠금화면’만 선택하세요. 그 선택지가 없으면 취소하세요. 이 앱은 홈 배경을 자동으로 변경하거나 두 화면에 함께 적용하지 않습니다.").setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("시스템 선택 화면 열기", new DialogInterface.OnClickListener() { // from class: kr.weathermood.app.LockScreenSettingsActivity$$ExternalSyntheticLambda6
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    LockScreenSettingsActivity.this.m7lambda$2$krweathermoodappLockScreenSettingsActivity(dialogInterface, i);
                }
            }).show();
        } else {
            this.status.setText("잠금화면에 쓸 사진을 먼저 선택하세요. 홈 사진에는 영향을 주지 않습니다.");
        }
    }

    /* renamed from: lambda$2$kr-weathermood-app-LockScreenSettingsActivity, reason: not valid java name */
    /* synthetic */ void m7lambda$2$krweathermoodappLockScreenSettingsActivity(DialogInterface dialogInterface, int i) {
        try {
            this.homeBefore = WallpaperManager.getInstance(this).getWallpaperId(1);
            this.awaiting = true;
            Settings.get(this).edit().putBoolean("wallpaperEnabled", true).apply();
            startActivity(previewIntent(this));
        } catch (ActivityNotFoundException | SecurityException e) {
            this.awaiting = false;
            this.status.setText("이 기기에서는 잠금화면 단독 설정을 열 수 없습니다. 홈 배경은 변경하지 않았습니다.");
        }
    }

    private void loadPhoto() {
        if (this.photo == null) {
            return;
        }
        this.photo.setImageBitmap(BitmapFactory.decodeFile(LockEffectsWallpaperService.lockPhoto(this).getAbsolutePath()));
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        super.onActivityResult(i, i2, intent);
        if (i != 31 || i2 != -1 || intent == null || intent.getData() == null) {
            return;
        }
        final Uri data = intent.getData();
        this.status.setText("잠금화면 사진 준비 중…");
        new Thread(new Runnable() { // from class: kr.weathermood.app.LockScreenSettingsActivity$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                LockScreenSettingsActivity.this.m8lambda$3$krweathermoodappLockScreenSettingsActivity(data);
            }
        }, "lock-photo").start();
    }

    /* renamed from: lambda$3$kr-weathermood-app-LockScreenSettingsActivity, reason: not valid java name */
    /* synthetic */ void m8lambda$3$krweathermoodappLockScreenSettingsActivity(Uri uri) {
        File file = new File(getFilesDir(), "lock-background.tmp");
        Bitmap bitmap = null;
        try {
            if (Build.VERSION.SDK_INT >= 28) {
                bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri), LockScreenSettingsActivity::lambda$4);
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
            }
            if (!file.renameTo(LockEffectsWallpaperService.lockPhoto(this))) {
                throw new IOException();
            }
            runOnUiThread(this::m9lambda$5$krweathermoodappLockScreenSettingsActivity);
        } catch (IOException | RuntimeException e) {
            file.delete();
            runOnUiThread(this::m10lambda$6$krweathermoodappLockScreenSettingsActivity);
        } finally {
            if (bitmap != null) {
                bitmap.recycle();
            }
        }
    }

    @TargetApi(28)
    static /* synthetic */ void lambda$4(ImageDecoder imageDecoder, ImageDecoder.ImageInfo imageInfo, ImageDecoder.Source source) {
        imageDecoder.setAllocator(1);
        float min = Math.min(1.0f, 2048.0f / Math.max(imageInfo.getSize().getWidth(), imageInfo.getSize().getHeight()));
        imageDecoder.setTargetSize(Math.max(1, Math.round(imageInfo.getSize().getWidth() * min)), Math.max(1, Math.round(imageInfo.getSize().getHeight() * min)));
    }

    /* renamed from: lambda$5$kr-weathermood-app-LockScreenSettingsActivity, reason: not valid java name */
    /* synthetic */ void m9lambda$5$krweathermoodappLockScreenSettingsActivity() {
        loadPhoto();
        Settings.get(this).edit().putLong("wallpaperPhotoRevision", System.currentTimeMillis()).apply();
        this.status.setText("잠금화면용 사진을 준비했습니다. 아직 시스템 배경은 변경하지 않았습니다.");
    }

    /* renamed from: lambda$6$kr-weathermood-app-LockScreenSettingsActivity, reason: not valid java name */
    /* synthetic */ void m10lambda$6$krweathermoodappLockScreenSettingsActivity() {
        this.status.setText("사진을 준비하지 못했습니다. 기존 배경은 유지됩니다.");
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        this.effects.start();
        if (this.awaiting) {
            this.awaiting = false;
            this.status.setText(WallpaperManager.getInstance(this).getWallpaperId(1) == this.homeBefore ? "홈 배경 ID는 그대로입니다. 잠금화면 적용 결과를 직접 확인하세요." : "시스템에서 홈 배경 ID가 변경되었습니다. 홈 배경 설정을 확인하세요. 잠금화면만 선택할 수 없는 기기에서는 적용을 취소해야 합니다.");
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
        bundle.putInt("homeBefore", this.homeBefore);
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        if (this.effects != null) {
            this.effects.close();
        }
        super.onDestroy();
    }
}
