package kr.weathermood.app;

/* loaded from: classes.dex */
public final class PowerPolicy {
    private PowerPolicy() {
    }

    public static int frameDelay(boolean z, boolean z2, boolean z3, boolean z4, boolean z5, boolean z6, boolean z7, int i, int i2, int i3) {
        if (!z || !z2 || z3) {
            return 0;
        }
        if ((z4 && !z5) || i2 <= 0 || i3 <= 0) {
            return 0;
        }
        if (z6) {
            return 100;
        }
        return z7 ? 67 : 33;
    }

    public static long foregroundPollDelay(boolean z, boolean z2, boolean z3, boolean z4) {
        if (!z || z2) {
            return 0L;
        }
        return z3 ? z4 ? 500 : 250 : z4 ? 3000 : 1500;
    }

    public static long weatherInterval(boolean z, boolean z2) {
        return 1800000L;
    }
}
