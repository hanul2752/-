package kr.weathermood.app;

import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.service.wallpaper.WallpaperService;
import android.view.SurfaceHolder;
import java.io.File;
import kr.weathermood.app.MoodWallpaperService;

/* loaded from: classes.dex */
public class MoodWallpaperService extends WallpaperService {
    static File photoFile(Context context) {
        return new File(context.getFilesDir(), "wallpaper-background.jpg");
    }

    static boolean selected(Context context) {
        try {
            WallpaperInfo wallpaperInfo = WallpaperManager.getInstance(context).getWallpaperInfo();
            if (wallpaperInfo != null) {
                if (new ComponentName(context, (Class<?>) MoodWallpaperService.class).equals(wallpaperInfo.getComponent())) {
                    return true;
                }
            }
            return false;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static boolean canAnimate(boolean z, boolean z2, boolean z3, boolean z4, boolean z5, boolean z6) {
        if (z && z2 && z3 && z4) {
            return !z5 || z6;
        }
        return false;
    }

    static void paintBackground(Canvas canvas, Bitmap bitmap) {
        paintBackground(canvas, bitmap, 0.5f, 0.5f);
    }

    static void paintBackground(Canvas canvas, Bitmap bitmap, float f, float f2) {
        paintBackground(canvas, bitmap, f, f2, 1.0f);
    }

    static void paintBackground(Canvas canvas, Bitmap bitmap, float f, float f2, float f3) {
        canvas.drawColor(-15655899);
        if (bitmap == null || bitmap.isRecycled()) {
            return;
        }
        float scale = PhotoFraming.scale(bitmap.getWidth(), bitmap.getHeight(), canvas.getWidth(), canvas.getHeight(), f3);
        float left = PhotoFraming.left(bitmap.getWidth(), bitmap.getHeight(), canvas.getWidth(), canvas.getHeight(), f, f3);
        float pVar = PhotoFraming.top(bitmap.getWidth(), bitmap.getHeight(), canvas.getWidth(), canvas.getHeight(), f2, f3);
        canvas.drawBitmap(bitmap, (Rect) null, new RectF(left, pVar, (bitmap.getWidth() * scale) + left, (bitmap.getHeight() * scale) + pVar), new Paint(2));
    }

    protected File backgroundFile() {
        return photoFile(this);
    }

    class MoodEngine extends WallpaperService.Engine {
        private final WallpaperCanvas canvasRoute;
        private final SharedPreferences.OnSharedPreferenceChangeListener changes;
        private boolean charging;
        private boolean destroyed;
        private final Runnable frame;
        private final Handler handler;
        private boolean lowBattery;
        private Bitmap photo;
        private long photoTriedAt = -10000L;
        private final PowerManager power;
        private final SharedPreferences prefs;
        private final BroadcastReceiver receiver;
        private MoodRenderer renderer;
        private boolean surface;
        private WallpaperViewport viewport;
        private boolean visible;
        private final Runnable weather;

        MoodEngine() {
            this.handler = new Handler(Looper.getMainLooper());
            this.prefs = Settings.get(MoodWallpaperService.this);
            this.power = (PowerManager) MoodWallpaperService.this.getSystemService("power");
            this.canvasRoute = new WallpaperCanvas();
            this.charging = true;
            this.frame = new Runnable() { // from class: kr.weathermood.app.MoodWallpaperService$MoodEngine$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    MoodWallpaperService.MoodEngine.this.draw();
                }
            };
            this.weather = new Runnable() { // from class: kr.weathermood.app.MoodWallpaperService.MoodEngine.1
                @Override // java.lang.Runnable
                public void run() {
                    if (MoodEngine.this.destroyed || !MoodEngine.this.visible || !MoodEngine.this.power.isInteractive() || MoodEngine.this.isPreview() || !MoodEngine.this.prefs.getBoolean("wallpaperEnabled", true)) {
                        return;
                    }
                    if (!WallpaperSessionService.running) {
                        WeatherRepository.refresh(MoodWallpaperService.this, false);
                    }
                    MoodEngine.this.handler.postDelayed(this, PowerPolicy.weatherInterval(MoodEngine.this.prefs.getBoolean("eco", true), MoodEngine.this.power.isPowerSaveMode()));
                }
            };
            this.changes = new SharedPreferences.OnSharedPreferenceChangeListener() { // from class: kr.weathermood.app.MoodWallpaperService$MoodEngine$$ExternalSyntheticLambda1
                @Override // android.content.SharedPreferences.OnSharedPreferenceChangeListener
                public final void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String str) {
                    MoodWallpaperService.MoodEngine.this.m31lambda$1$krweathermoodappMoodWallpaperService$MoodEngine(sharedPreferences, str);
                }
            };
            this.receiver = new BroadcastReceiver() { // from class: kr.weathermood.app.MoodWallpaperService.MoodEngine.2
                @Override // android.content.BroadcastReceiver
                public void onReceive(Context context, Intent intent) {
                    String action = intent.getAction();
                    if ("android.intent.action.BATTERY_CHANGED".equals(action)) {
                        int intExtra = intent.getIntExtra("scale", 100);
                        MoodEngine.this.lowBattery = intExtra > 0 && (intent.getIntExtra("level", 100) * 100) / intExtra <= 15;
                        MoodEngine.this.charging = intent.getIntExtra("plugged", 0) != 0;
                    }
                    if (!MoodEngine.this.isPreview()) {
                        if ("android.intent.action.SCREEN_OFF".equals(action)) {
                            Settings.randomScreenOff(MoodEngine.this.prefs);
                        } else if ("android.intent.action.SCREEN_ON".equals(action) && MoodEngine.this.power.isInteractive()) {
                            Settings.randomScreenOn(MoodEngine.this.prefs);
                        }
                    }
                    if ("android.intent.action.SCREEN_OFF".equals(action) || !MoodEngine.this.power.isInteractive()) {
                        MoodEngine.this.handler.removeCallbacks(MoodEngine.this.frame);
                        MoodEngine.this.handler.removeCallbacks(MoodEngine.this.weather);
                        if (MoodEngine.this.renderer != null) {
                            MoodEngine.this.renderer.pause();
                            return;
                        }
                        return;
                    }
                    MoodEngine.this.requestDraw();
                    MoodEngine.this.requestWeather();
                }
            };
        }

        public void requestWeather() {
            this.handler.removeCallbacks(this.weather);
            if (!this.destroyed && this.visible && this.power.isInteractive() && !isPreview() && this.prefs.getBoolean("wallpaperEnabled", true)) {
                this.handler.post(this.weather);
            }
        }

        /* renamed from: lambda$1$kr-weathermood-app-MoodWallpaperService$MoodEngine, reason: not valid java name */
        /* synthetic */ void m31lambda$1$krweathermoodappMoodWallpaperService$MoodEngine(SharedPreferences sharedPreferences, String str) {
            if ("wallpaperPhotoRevision".equals(str)) {
                loadPhoto();
            }
            requestDraw();
            if ("auto".equals(str) || "frostEnabled".equals(str) || "frostThreshold".equals(str) || "wallpaperEnabled".equals(str) || "eco".equals(str)) {
                requestWeather();
            }
        }

        @Override // android.service.wallpaper.WallpaperService.Engine
        public void onCreate(SurfaceHolder surfaceHolder) {
            super.onCreate(surfaceHolder);
            setTouchEventsEnabled(false);
            this.renderer = new MoodRenderer(MoodWallpaperService.this);
            loadPhoto();
            this.prefs.registerOnSharedPreferenceChangeListener(this.changes);
            IntentFilter intentFilter = new IntentFilter();
            intentFilter.addAction("android.intent.action.SCREEN_OFF");
            intentFilter.addAction("android.intent.action.SCREEN_ON");
            intentFilter.addAction("android.intent.action.BATTERY_CHANGED");
            intentFilter.addAction("android.os.action.POWER_SAVE_MODE_CHANGED");
            Intent registerReceiver = Build.VERSION.SDK_INT >= 33 ? MoodWallpaperService.this.registerReceiver(this.receiver, intentFilter, 4) : MoodWallpaperService.this.registerReceiver(this.receiver, intentFilter);
            if (registerReceiver != null) {
                this.receiver.onReceive(MoodWallpaperService.this, registerReceiver);
            }
        }

        private void loadPhoto() {
            Bitmap decodeFile = BitmapFactory.decodeFile(MoodWallpaperService.this.backgroundFile().getAbsolutePath());
            Bitmap bitmap = this.photo;
            this.photo = decodeFile;
            if (bitmap != null) {
                bitmap.recycle();
            }
        }

        public void requestDraw() {
            this.handler.removeCallbacks(this.frame);
            if (!this.destroyed && this.visible && this.surface && this.power.isInteractive()) {
                this.handler.post(this.frame);
            }
        }

        @Override // android.service.wallpaper.WallpaperService.Engine
        public void onVisibilityChanged(boolean z) {
            this.visible = z;
            if (z && !isPreview()) {
                // The wallpaper shows again: the screen was turned on or the home screen returned.
                UmbrellaAlert.maybeNotify(MoodWallpaperService.this);
            }
            this.handler.removeCallbacks(this.frame);
            this.handler.removeCallbacks(this.weather);
            if (this.renderer != null) {
                this.renderer.pause();
            }
            if (!isPreview()) {
                if (!z && !this.power.isInteractive()) {
                    Settings.randomScreenOff(this.prefs);
                } else if (z && this.power.isInteractive()) {
                    Settings.randomScreenOn(this.prefs);
                }
            }
            if (z) {
                loadPhoto();
                requestDraw();
                requestWeather();
            }
        }

        @Override // android.service.wallpaper.WallpaperService.Engine
        public void onSurfaceCreated(SurfaceHolder surfaceHolder) {
            super.onSurfaceCreated(surfaceHolder);
            this.canvasRoute.reset();
            this.surface = true;
            requestDraw();
        }

        @Override // android.service.wallpaper.WallpaperService.Engine
        public void onSurfaceChanged(SurfaceHolder surfaceHolder, int i, int i2, int i3) {
            super.onSurfaceChanged(surfaceHolder, i, i2, i3);
            this.surface = true;
            foldViewport().surfaceChanged();
            requestDraw();
        }

        @Override // android.service.wallpaper.WallpaperService.Engine
        public void onSurfaceDestroyed(SurfaceHolder surfaceHolder) {
            this.surface = false;
            this.handler.removeCallbacks(this.frame);
            this.handler.removeCallbacks(this.weather);
            if (this.renderer != null) {
                this.renderer.pause();
            }
            super.onSurfaceDestroyed(surfaceHolder);
        }

        private WallpaperViewport foldViewport() {
            if (this.viewport == null) {
                this.viewport = new WallpaperViewport();
            }
            return this.viewport;
        }

        @Override // android.service.wallpaper.WallpaperService.Engine
        public void onSurfaceRedrawNeeded(SurfaceHolder surfaceHolder) {
            super.onSurfaceRedrawNeeded(surfaceHolder);
            foldViewport().surfaceChanged();
            requestDraw();
        }

        @Override // android.service.wallpaper.WallpaperService.Engine
        public void onOffsetsChanged(float f, float f2, float f3, float f4, int i, int i2) {
            super.onOffsetsChanged(f, f2, f3, f4, i, i2);
            foldViewport().offsetsChanged(f, f2, i, i2);
            requestDraw();
        }

        @Override // android.service.wallpaper.WallpaperService.Engine
        public void onDestroy() {
            this.destroyed = true;
            this.handler.removeCallbacksAndMessages(null);
            this.prefs.unregisterOnSharedPreferenceChangeListener(this.changes);
            try {
                MoodWallpaperService.this.unregisterReceiver(this.receiver);
            } catch (IllegalArgumentException e) {
            }
            if (this.renderer != null) {
                this.renderer.close();
            }
            if (this.photo != null) {
                this.photo.recycle();
                this.photo = null;
            }
            super.onDestroy();
        }

        public void draw() {
            this.handler.removeCallbacks(this.frame);
            if (this.destroyed || !this.visible || !this.surface || !this.power.isInteractive()) {
                return;
            }
            boolean canAnimate = MoodWallpaperService.canAnimate(this.visible, this.surface, this.power.isInteractive(), this.prefs.getBoolean("wallpaperEnabled", true), this.lowBattery, this.charging);
            int frameDelay = this.renderer.frameDelay(PowerPolicy.frameDelay(canAnimate, this.power.isInteractive(), false, this.lowBattery, this.charging, this.power.isPowerSaveMode(), this.prefs.getBoolean("eco", true), 50, Settings.amount(this.prefs), Settings.speed(this.prefs)));
            if (frameDelay == 0) {
                this.renderer.settle();
            }
            if ((this.photo == null || this.photo.isRecycled()) && SystemClock.uptimeMillis() - this.photoTriedAt > 5000L
                    && MoodWallpaperService.this.backgroundFile().exists()) {
                // The photo can be missing after memory pressure: reload it rather than show a blank frame.
                this.photoTriedAt = SystemClock.uptimeMillis();
                loadPhoto();
            }
            Canvas canvas = null;
            try {
                canvas = this.canvasRoute.lock(getSurfaceHolder());
                if (canvas != null) {
                    foldViewport().draw(this, canvas, this.photo, this.renderer, this.prefs.getFloat("photoAnchorX", 0.5f), this.prefs.getFloat("photoAnchorY", 0.5f), this.prefs.getFloat("photoZoom", 1.0f), canAnimate);
                }
            } catch (IllegalArgumentException | IllegalStateException e) {
                // The surface went away while drawing.
            } finally {
                if (canvas != null) {
                    try {
                        getSurfaceHolder().unlockCanvasAndPost(canvas);
                    } catch (IllegalArgumentException | IllegalStateException e) {
                        // Already released.
                    }
                }
            }
            if (!canAnimate || Settings.amount(this.prefs) <= 0) {
                return;
            }
            if (!this.renderer.needsParticleFrames()) {
                frameDelay = 0;
            }
            if (frameDelay == 0 && this.renderer.frostActive()) {
                frameDelay = this.power.isPowerSaveMode() ? 100 : 67;
            }
            long nextFrostChange = frameDelay > 0 ? frameDelay : this.renderer.nextFrostChange();
            if (nextFrostChange < Long.MAX_VALUE) {
                this.handler.postDelayed(this.frame, Math.max(1L, nextFrostChange));
            }
        }
    }

    @Override // android.service.wallpaper.WallpaperService
    public WallpaperService.Engine onCreateEngine() {
        return new MoodEngine();
    }
}
