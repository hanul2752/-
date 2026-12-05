package kr.weathermood.app;

import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.hardware.input.InputManager;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.view.WindowManager;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.LongSupplier;

/* loaded from: classes.dex */
public final class HomeEffectsService extends Service {
    private static final String CHANNEL = "home_effects_quiet";
    public static final String STOP = "kr.weathermood.app.STOP_EFFECTS";
    private boolean attached;
    private volatile boolean destroyed;
    private EffectsView effects;
    private KeyguardManager keyguard;
    private boolean lowBattery;
    private PowerManager power;
    private SharedPreferences prefs;
    private volatile long queryAt;
    private boolean querying;
    private boolean resumeFramePending;
    private long visibilityEpoch;
    private WindowManager windowManager;
    static volatile boolean running = false;
    static volatile boolean locationActive = false;
    static volatile boolean overlayShowing = false;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ForegroundGate gate = new ForegroundGate();
    private final LongSupplier clock = System::currentTimeMillis;
    private long unlockProbeAt = -1;
    private boolean charging = true;
    private final Runnable poll = new Runnable() { // from class: kr.weathermood.app.HomeEffectsService$$ExternalSyntheticLambda2
        @Override // java.lang.Runnable
        public final void run() {
            HomeEffectsService.this.queryForeground();
        }
    };
    private final Runnable unlockProbe = new Runnable() { // from class: kr.weathermood.app.HomeEffectsService.1
        @Override // java.lang.Runnable
        public void run() {
            HomeEffectsService.this.handler.removeCallbacks(this);
            if (!HomeEffectsService.this.destroyed && HomeEffectsService.this.prefs.getBoolean("overlayEnabled", false) && HomeEffectsService.this.power.isInteractive()) {
                if (HomeEffectsService.this.keyguard.isKeyguardLocked()) {
                    HomeEffectsService.this.handler.postDelayed(this, HomeEffectsService.this.clock.getAsLong() - HomeEffectsService.this.unlockProbeAt < 20000 ? 500 : 2000);
                    return;
                }
                Settings.randomScreenOn(HomeEffectsService.this.prefs);
                HomeEffectsService.this.visibilityEpoch++;
                HomeEffectsService.this.resumeFramePending = true;
                HomeEffectsService.this.refreshHomes();
                HomeEffectsService.this.gate.screenOn(HomeEffectsService.this.clock.getAsLong());
                HomeEffectsService.this.handler.post(HomeEffectsService.this.poll);
            }
        }
    };
    private final Runnable weather = new Runnable() { // from class: kr.weathermood.app.HomeEffectsService.2
        @Override // java.lang.Runnable
        public void run() {
            if (!HomeEffectsService.this.attached || HomeEffectsService.this.destroyed) {
                return;
            }
            WeatherRepository.refresh(HomeEffectsService.this, false);
            HomeEffectsService.this.handler.postDelayed(this, PowerPolicy.weatherInterval(HomeEffectsService.this.prefs.getBoolean("eco", true), HomeEffectsService.this.power.isPowerSaveMode()));
        }
    };
    private final SharedPreferences.OnSharedPreferenceChangeListener changes = new SharedPreferences.OnSharedPreferenceChangeListener() { // from class: kr.weathermood.app.HomeEffectsService$$ExternalSyntheticLambda3
        @Override // android.content.SharedPreferences.OnSharedPreferenceChangeListener
        public final void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String str) {
            HomeEffectsService.this.m2lambda$2$krweathermoodappHomeEffectsService(sharedPreferences, str);
        }
    };
    private final BroadcastReceiver state = new BroadcastReceiver() { // from class: kr.weathermood.app.HomeEffectsService.3
        @Override // android.content.BroadcastReceiver
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if ("android.intent.action.WALLPAPER_CHANGED".equals(action)) {
                HomeEffectsService.this.handler.removeCallbacks(HomeEffectsService.this.poll);
                HomeEffectsService.this.handler.post(HomeEffectsService.this.poll);
                return;
            }
            if ("android.intent.action.BATTERY_CHANGED".equals(action)) {
                int intExtra = intent.getIntExtra("scale", 100);
                HomeEffectsService.this.lowBattery = intExtra > 0 && (intent.getIntExtra("level", 100) * 100) / intExtra <= 15;
                HomeEffectsService.this.charging = intent.getIntExtra("plugged", 0) != 0;
                if (HomeEffectsService.this.effects != null) {
                    HomeEffectsService.this.effects.battery(intent);
                }
            }
            long asLong = HomeEffectsService.this.clock.getAsLong();
            if ("android.intent.action.SCREEN_OFF".equals(action)) {
                Settings.randomScreenOff(HomeEffectsService.this.prefs);
            } else if (("android.intent.action.SCREEN_ON".equals(action) || "android.intent.action.USER_PRESENT".equals(action)) && HomeEffectsService.this.power.isInteractive()) {
                Settings.randomScreenOn(HomeEffectsService.this.prefs);
            }
            boolean z = "android.intent.action.SCREEN_OFF".equals(action) || "android.intent.action.SCREEN_ON".equals(action) || "android.intent.action.USER_PRESENT".equals(action);
            if (z) {
                HomeEffectsService.this.visibilityEpoch++;
                HomeEffectsService.this.resumeFramePending = true;
            }
            if ("android.intent.action.SCREEN_OFF".equals(action) || !HomeEffectsService.this.power.isInteractive() || HomeEffectsService.this.keyguard.isKeyguardLocked()) {
                HomeEffectsService.this.handler.removeCallbacks(HomeEffectsService.this.poll);
                HomeEffectsService.this.handler.removeCallbacks(HomeEffectsService.this.unlockProbe);
                HomeEffectsService.this.gate.screenOff(asLong);
                HomeEffectsService.this.show(false);
                if ("android.intent.action.SCREEN_OFF".equals(action) || !HomeEffectsService.this.power.isInteractive()) {
                    HomeEffectsService.this.unlockProbeAt = -1L;
                    return;
                }
                if ("android.intent.action.SCREEN_ON".equals(action) || HomeEffectsService.this.unlockProbeAt < 0) {
                    HomeEffectsService.this.unlockProbeAt = asLong;
                }
                HomeEffectsService.this.watchUnlock();
                return;
            }
            if (z) {
                HomeEffectsService.this.handler.removeCallbacks(HomeEffectsService.this.unlockProbe);
                HomeEffectsService.this.unlockProbeAt = -1L;
                HomeEffectsService.this.refreshHomes();
                HomeEffectsService.this.gate.screenOn(asLong);
            }
            HomeEffectsService.this.handler.removeCallbacks(HomeEffectsService.this.poll);
            HomeEffectsService.this.handler.post(HomeEffectsService.this.poll);
        }
    };

    public void watchUnlock() {
        this.handler.removeCallbacks(this.unlockProbe);
        if (this.power.isInteractive()) {
            if (this.unlockProbeAt < 0) {
                this.unlockProbeAt = this.clock.getAsLong();
            }
            this.handler.postDelayed(this.unlockProbe, 200L);
        }
    }

    /* renamed from: lambda$2$kr-weathermood-app-HomeEffectsService, reason: not valid java name */
    /* synthetic */ void m2lambda$2$krweathermoodappHomeEffectsService(SharedPreferences sharedPreferences, String str) {
        if (this.destroyed || "homeStatus".equals(str)) {
            return;
        }
        if ("overlayEnabled".equals(str) && !sharedPreferences.getBoolean("overlayEnabled", false)) {
            stopSelf();
            return;
        }
        if ("auto".equals(str) || "frostEnabled".equals(str) || "eco".equals(str)) {
            this.handler.removeCallbacks(this.weather);
            if (this.attached) {
                this.handler.post(this.weather);
            }
        }
        if ("transparency".equals(str) || "amount".equals(str)) {
            this.handler.post(this.poll);
        }
    }

    static boolean usageAllowed(Context context) {
        AppOpsManager appOpsManager = (AppOpsManager) context.getSystemService("appops");
        return (Build.VERSION.SDK_INT >= 29 ? appOpsManager.unsafeCheckOpNoThrow("android:get_usage_stats", Process.myUid(), context.getPackageName()) : appOpsManager.checkOpNoThrow("android:get_usage_stats", Process.myUid(), context.getPackageName())) == 0;
    }

    static boolean permissions(Context context) {
        return android.provider.Settings.canDrawOverlays(context) && usageAllowed(context);
    }

    @Override // android.app.Service
    public void onCreate() {
        super.onCreate();
        this.prefs = Settings.get(this);
        this.power = (PowerManager) getSystemService("power");
        this.keyguard = (KeyguardManager) getSystemService("keyguard");
        this.windowManager = (WindowManager) getSystemService("window");
        running = true;
        this.queryAt = 0L;
        refreshHomes();
        // Android requires a notification while the service runs; keep it as quiet as possible:
        // lowest importance (no sound, no status-bar icon, folded at the bottom), no badge.
        NotificationManager quietManager = (NotificationManager) getSystemService("notification");
        try {
            quietManager.deleteNotificationChannel("home_effects");
        } catch (RuntimeException e) {
            // Still in use by a running service: removed on a later start.
        }
        NotificationChannel quiet = new NotificationChannel(CHANNEL, "홈 화면 효과", NotificationManager.IMPORTANCE_MIN);
        quiet.setShowBadge(false);
        quietManager.createNotificationChannel(quiet);
        this.prefs.registerOnSharedPreferenceChangeListener(this.changes);
        IntentFilter intentFilter = new IntentFilter();
        intentFilter.addAction("android.intent.action.WALLPAPER_CHANGED");
        intentFilter.addAction("android.intent.action.SCREEN_ON");
        intentFilter.addAction("android.intent.action.SCREEN_OFF");
        intentFilter.addAction("android.intent.action.USER_PRESENT");
        intentFilter.addAction("android.intent.action.BATTERY_CHANGED");
        intentFilter.addAction("android.os.action.POWER_SAVE_MODE_CHANGED");
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(this.state, intentFilter, 4);
        } else {
            registerReceiver(this.state, intentFilter);
        }
    }

    public void refreshHomes() {
        Intent addCategory = new Intent("android.intent.action.MAIN").addCategory("android.intent.category.HOME");
        HashSet hashSet = new HashSet();
        for (ResolveInfo resolveInfo : getPackageManager().queryIntentActivities(addCategory, 65536)) {
            if (resolveInfo.activityInfo != null && !"android".equals(resolveInfo.activityInfo.packageName)) {
                hashSet.add(resolveInfo.activityInfo.packageName);
            }
        }
        ResolveInfo resolveActivity = getPackageManager().resolveActivity(addCategory, 65536);
        if (resolveActivity != null && resolveActivity.activityInfo != null && hashSet.contains(resolveActivity.activityInfo.packageName)) {
            hashSet.clear();
            hashSet.add(resolveActivity.activityInfo.packageName);
        }
        this.gate.setHomePackages(hashSet);
    }

    private void promote(boolean z) {
        boolean z2 = false;
        Notification build = new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_launcher).setContentTitle("날씨라이브 효과 켜짐").setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, (Class<?>) MainActivity.class), 201326592)).setOngoing(true).setPriority(Notification.PRIORITY_MIN).setVisibility(Notification.VISIBILITY_SECRET).build();
        LocationManager locationManager = (LocationManager) getSystemService("location");
        boolean isLocationEnabled = Build.VERSION.SDK_INT >= 28 ? locationManager.isLocationEnabled() : locationManager.isProviderEnabled("network") || locationManager.isProviderEnabled("gps");
        if (z && isLocationEnabled && WeatherRepository.hasLocation(this) && WeatherRepository.configured(this.prefs) && (this.prefs.getBoolean("auto", true) || this.prefs.getBoolean("frostEnabled", true))) {
            z2 = true;
        }
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(40, build, z2 ? 1073741832 : 1073741824);
        } else {
            startForeground(40, build);
        }
        locationActive = z2;
    }

    @Override // android.app.Service
    public int onStartCommand(Intent intent, int i, int i2) {
        if (intent != null && STOP.equals(intent.getAction())) {
            this.prefs.edit().putBoolean("overlayEnabled", false).putBoolean("wallpaperEnabled", false).apply();
            stopSelf();
            return 2;
        }
        if (!permissions(this) || !this.prefs.getBoolean("homeConsent", false) || !this.prefs.getBoolean("overlayEnabled", false)) {
            stopSelf();
            return 2;
        }
        try {
            promote(intent != null);
            if (!permissions(this) || !this.prefs.getBoolean("homeConsent", false) || !this.prefs.getBoolean("overlayEnabled", false)) {
                stopSelf();
                return 2;
            }
            if (this.power.isInteractive()) {
                Settings.randomScreenOn(this.prefs);
            } else {
                Settings.randomScreenOff(this.prefs);
            }
            if (this.effects == null) {
                this.effects = new EffectsView(this);
            }
            this.resumeFramePending = true;
            this.handler.removeCallbacks(this.poll);
            this.handler.post(this.poll);
            return 1;
        } catch (IllegalStateException | SecurityException e) {
            status("효과를 켜려면 앱에서 권한을 확인해 주세요.");
            stopSelf();
            return 2;
        }
    }

    private static final class ForegroundEvent {
        final long at;
        final String cls;
        final String pkg;
        final int type;

        ForegroundEvent(UsageEvents.Event event) {
            this.type = event.getEventType();
            this.pkg = event.getPackageName();
            this.cls = event.getClassName();
            this.at = event.getTimeStamp();
        }
    }

    public void queryForeground() {
        this.handler.removeCallbacks(this.poll);
        if (this.destroyed || this.querying) {
            return;
        }
        if (MoodWallpaperService.selected(this)) {
            this.gate.clear();
            show(false);
            return;
        }
        if (!this.prefs.getBoolean("overlayEnabled", false) || !this.prefs.getBoolean("homeConsent", false)) {
            this.gate.clear();
            show(false);
            stopSelf();
            return;
        }
        if (this.prefs.getInt("amount", 50) <= 0) {
            this.gate.clear();
            show(false);
            return;
        }
        if (!this.power.isInteractive() || this.keyguard.isKeyguardLocked()) {
            this.gate.screenOff(this.clock.getAsLong());
            show(false);
            if (this.power.isInteractive()) {
                watchUnlock();
                return;
            }
            return;
        }
        if (!permissions(this)) {
            this.gate.clear();
            show(false);
            status("홈 화면 표시 권한이 해제되어 효과를 중지했어요.");
            stopSelf();
            return;
        }
        final long asLong = this.clock.getAsLong();
        this.gate.screenOn(asLong);
        if (asLong < this.queryAt) {
            this.gate.clear();
            this.queryAt = 0L;
        }
        final long max = this.queryAt <= 0 ? asLong - 900000 : Math.max(0L, this.queryAt - 100);
        final long j = this.visibilityEpoch;
        this.querying = true;
        this.worker.execute(new Runnable() { // from class: kr.weathermood.app.HomeEffectsService$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                HomeEffectsService.this.m3lambda$3$krweathermoodappHomeEffectsService(max, asLong, j);
            }
        });
    }

    /* renamed from: lambda$3$kr-weathermood-app-HomeEffectsService, reason: not valid java name */
    /* synthetic */ void m3lambda$3$krweathermoodappHomeEffectsService(long j, final long j2, final long j3) {
        final ArrayList arrayList = new ArrayList();
        boolean ok;
        try {
            UsageEvents queryEvents = ((UsageStatsManager) getSystemService("usagestats")).queryEvents(j, j2);
            if (queryEvents == null) {
                ok = false;
            } else {
                UsageEvents.Event event = new UsageEvents.Event();
                while (queryEvents.hasNextEvent()) {
                    if (arrayList.size() >= 10000) {
                        throw new IllegalStateException("foreground event limit");
                    }
                    queryEvents.getNextEvent(event);
                    int eventType = event.getEventType();
                    if (eventType == 1 || eventType == 2 || eventType == 23) {
                        arrayList.add(new ForegroundEvent(event));
                    }
                }
                ok = true;
            }
        } catch (RuntimeException e) {
            ok = false;
        }
        final boolean z = ok;
        this.handler.post(() -> m4lambda$4$krweathermoodappHomeEffectsService(j3, z, arrayList, j2));
    }

    /* renamed from: lambda$4$kr-weathermood-app-HomeEffectsService, reason: not valid java name */
    /* synthetic */ void m4lambda$4$krweathermoodappHomeEffectsService(long j, boolean z, List list, long j2) {
        long foregroundPollDelay;
        boolean z2 = false;
        this.querying = false;
        if (this.destroyed) {
            return;
        }
        if (!this.prefs.getBoolean("overlayEnabled", false) || !this.prefs.getBoolean("homeConsent", false)) {
            this.gate.clear();
            show(false);
            stopSelf();
            return;
        }
        if (MoodWallpaperService.selected(this)) {
            this.gate.clear();
            show(false);
            return;
        }
        boolean z3 = this.power.isInteractive() && !this.keyguard.isKeyguardLocked();
        if (j != this.visibilityEpoch) {
            if (z3) {
                this.handler.post(this.poll);
                return;
            }
            return;
        }
        if (!z3) {
            this.gate.screenOff(this.clock.getAsLong());
            show(false);
            if (this.power.isInteractive()) {
                watchUnlock();
                return;
            }
            return;
        }
        if (z) {
            Iterator it = list.iterator();
            while (it.hasNext()) {
                ForegroundEvent foregroundEvent = (ForegroundEvent) it.next();
                this.gate.event(foregroundEvent.type, foregroundEvent.pkg, foregroundEvent.cls, foregroundEvent.at);
            }
            this.queryAt = j2;
            this.gate.queryConfirmed(j2);
        } else {
            this.gate.queryFailed();
        }
        long asLong = this.clock.getAsLong();
        if (z) {
            if (this.gate.visible(asLong, z3, !z3, true) && ((!this.lowBattery || this.charging) && this.prefs.getInt("amount", 50) > 0)) {
                z2 = true;
            }
        }
        show(z2);
        if (this.gate.confirmingWake(asLong)) {
            foregroundPollDelay = this.power.isPowerSaveMode() ? 500 : 200;
        } else {
            foregroundPollDelay = PowerPolicy.foregroundPollDelay(z3, this.keyguard.isKeyguardLocked(), this.attached, this.power.isPowerSaveMode());
        }
        if (foregroundPollDelay > 0) {
            this.handler.postDelayed(this.poll, foregroundPollDelay);
        }
    }

    public void show(boolean z) {
        if (this.destroyed || this.effects == null) {
            return;
        }
        if (z == this.attached) {
            if (z && this.resumeFramePending) {
                this.resumeFramePending = false;
                this.effects.start();
                return;
            }
            return;
        }
        if (z) {
            WindowManager.LayoutParams layoutParams = new WindowManager.LayoutParams(-1, -1, 2038, 16777496, -3);
            layoutParams.gravity = 8388659;
            layoutParams.setTitle("WeatherMoodHomeEffects");
            layoutParams.alpha = Build.VERSION.SDK_INT >= 31 ? Math.min(0.7f, ((InputManager) getSystemService("input")).getMaximumObscuringOpacityForTouch() * 0.9f) : 0.7f;
            if (Build.VERSION.SDK_INT >= 28) {
                layoutParams.layoutInDisplayCutoutMode = 1;
            }
            try {
                this.windowManager.addView(this.effects, layoutParams);
                this.attached = true;
                overlayShowing = true;
                this.resumeFramePending = false;
                this.effects.start();
                status("홈 화면 효과 사용 중 · 기존 배경 유지");
                this.handler.post(this.weather);
                return;
            } catch (WindowManager.BadTokenException | IllegalStateException | SecurityException e) {
                status("화면 표시 권한을 다시 확인해 주세요.");
                return;
            }
        }
        this.effects.stop();
        try {
            this.windowManager.removeViewImmediate(this.effects);
        } catch (IllegalArgumentException e2) {
        }
        this.attached = false;
        overlayShowing = false;
        this.handler.removeCallbacks(this.weather);
        WeatherRepository.stopBackgroundLocation();
        status("다른 화면·잠금 중에는 효과를 숨깁니다.");
    }

    private void status(String str) {
        if (str.equals(this.prefs.getString("homeStatus", ""))) {
            return;
        }
        this.prefs.edit().putString("homeStatus", str).apply();
    }

    @Override // android.app.Service, android.content.ComponentCallbacks
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        refreshHomes();
        this.queryAt = 0L;
        show(false);
        this.handler.post(this.poll);
    }

    @Override // android.app.Service
    public void onTaskRemoved(Intent intent) {
        super.onTaskRemoved(intent);
    }

    @Override // android.app.Service
    public void onDestroy() {
        show(false);
        this.destroyed = true;
        running = false;
        locationActive = false;
        overlayShowing = false;
        this.handler.removeCallbacksAndMessages(null);
        this.worker.shutdownNow();
        this.prefs.unregisterOnSharedPreferenceChangeListener(this.changes);
        try {
            unregisterReceiver(this.state);
        } catch (IllegalArgumentException e) {
        }
        if (this.effects != null) {
            this.effects.close();
        }
        status("홈 화면 효과가 꺼져 있어요.");
        WeatherRepository.stopBackgroundLocation();
        stopForeground(1);
        super.onDestroy();
    }

    @Override // android.app.Service
    public IBinder onBind(Intent intent) {
        return null;
    }
}
