package kr.weathermood.app;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;

/* loaded from: classes.dex */
final class AdaptiveQuality {
    private final Context context;
    private int level;
    private long sampled = -5000;

    AdaptiveQuality(Context context) {
        this.context = context.getApplicationContext();
    }

    static int level(int i, boolean z, int i2, boolean z2) {
        if (i2 >= 3) {
            return 2;
        }
        return (i2 >= 2 || z2 || (!z && i >= 0 && i <= 25)) ? 1 : 0;
    }

    int current() {
        long elapsedRealtime = SystemClock.elapsedRealtime();
        if (elapsedRealtime - this.sampled >= FrostPolicy.HOLD_MS) {
            this.sampled = elapsedRealtime;
            PowerManager powerManager = (PowerManager) this.context.getSystemService("power");
            Intent registerReceiver = this.context.registerReceiver(null, new IntentFilter("android.intent.action.BATTERY_CHANGED"));
            int intExtra = registerReceiver == null ? 0 : registerReceiver.getIntExtra("scale", 100);
            this.level = level(intExtra > 0 ? (registerReceiver.getIntExtra("level", -1) * 100) / intExtra : -1, (registerReceiver == null || registerReceiver.getIntExtra("plugged", 0) == 0) ? false : true, Build.VERSION.SDK_INT >= 29 ? powerManager.getCurrentThermalStatus() : 0, powerManager.isPowerSaveMode());
        }
        if (Settings.get(this.context).getBoolean("adaptiveQuality", true)) {
            return this.level;
        }
        return 0;
    }

    int amount(int i) {
        float f;
        float f2;
        int current = current();
        if (i <= 0) {
            return 0;
        }
        if (current == 2) {
            f = i;
            f2 = 0.45f;
        } else {
            if (current != 1) {
                return i;
            }
            f = i;
            f2 = 0.7f;
        }
        return Math.max(1, Math.round(f * f2));
    }

    int delay(int i) {
        int i2;
        if (i <= 0) {
            return i;
        }
        int current = current();
        if (current == 2) {
            i2 = 150;
        } else {
            if (current != 1) {
                return i;
            }
            i2 = 100;
        }
        return Math.max(i, i2);
    }
}
