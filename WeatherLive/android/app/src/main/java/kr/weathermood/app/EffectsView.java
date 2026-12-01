package kr.weathermood.app;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.PowerManager;
import android.view.View;

/* loaded from: classes.dex */
final class EffectsView extends View {
    private boolean active;
    private final SharedPreferences.OnSharedPreferenceChangeListener changes;
    private boolean charging;
    private final KeyguardManager keyguard;
    private boolean lowBattery;
    private final PowerManager power;
    private final SharedPreferences prefs;
    final MoodRenderer renderer;

    /** In-app background only: show this effect instead of the current location's (null = current location). */
    void setForcedEffect(String effect) {
        renderer.setForced(effect);
    }
    private final Runnable tick;

    /* renamed from: lambda$1$kr-weathermood-app-EffectsView, reason: not valid java name */
    /* synthetic */ void m0lambda$1$krweathermoodappEffectsView(SharedPreferences sharedPreferences, String str) {
        if (this.active) {
            invalidate();
        }
    }

    EffectsView(Context context) {
        super(context);
        this.tick = new Runnable() { // from class: kr.weathermood.app.EffectsView$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                EffectsView.this.invalidate();
            }
        };
        this.changes = new SharedPreferences.OnSharedPreferenceChangeListener() { // from class: kr.weathermood.app.EffectsView$$ExternalSyntheticLambda1
            @Override // android.content.SharedPreferences.OnSharedPreferenceChangeListener
            public final void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String str) {
                EffectsView.this.m0lambda$1$krweathermoodappEffectsView(sharedPreferences, str);
            }
        };
        this.renderer = new MoodRenderer(context);
        this.prefs = Settings.get(context);
        this.power = (PowerManager) context.getSystemService("power");
        this.keyguard = (KeyguardManager) context.getSystemService("keyguard");
        setBackgroundColor(0);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(2);
        this.prefs.registerOnSharedPreferenceChangeListener(this.changes);
        Intent registerReceiver = context.registerReceiver(null, new IntentFilter("android.intent.action.BATTERY_CHANGED"));
        if (registerReceiver != null) {
            battery(registerReceiver);
        }
    }

    void battery(Intent intent) {
        int intExtra = intent.getIntExtra("scale", 100);
        this.lowBattery = intExtra > 0 && (intent.getIntExtra("level", 100) * 100) / intExtra <= 15;
        this.charging = intent.getIntExtra("plugged", 0) != 0;
        if (this.active) {
            invalidate();
        }
    }

    void start() {
        this.active = true;
        this.renderer.pause();
        invalidate();
    }

    void stop() {
        this.active = false;
        removeCallbacks(this.tick);
        this.renderer.pause();
    }

    void close() {
        stop();
        this.prefs.unregisterOnSharedPreferenceChangeListener(this.changes);
        this.renderer.close();
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        removeCallbacks(this.tick);
        boolean z = this.active && this.power.isInteractive() && !this.keyguard.isKeyguardLocked() && (!this.lowBattery || this.charging);
        int frameDelay = this.renderer.frameDelay(PowerPolicy.frameDelay(z, this.power.isInteractive(), this.keyguard.isKeyguardLocked(), this.lowBattery, this.charging, this.power.isPowerSaveMode(), this.prefs.getBoolean("eco", true), 50, Settings.amount(this.prefs), Settings.speed(this.prefs)));
        if (frameDelay == 0) {
            this.renderer.settle();
        }
        this.renderer.draw(canvas, getWidth(), getHeight(), z);
        int i = this.renderer.needsParticleFrames() ? frameDelay : 0;
        if (z) {
            if (i == 0 && this.renderer.frostActive()) {
                i = this.power.isPowerSaveMode() ? 100 : 67;
            }
            if (i > 0) {
                postDelayed(this.tick, i);
            } else {
                if (Settings.amount(this.prefs) <= 0) {
                    return;
                }
                long nextFrostChange = this.renderer.nextFrostChange();
                if (nextFrostChange < Long.MAX_VALUE) {
                    postDelayed(this.tick, Math.max(1L, nextFrostChange));
                }
            }
        }
    }
}
