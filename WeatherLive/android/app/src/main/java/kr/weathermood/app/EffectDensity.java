package kr.weathermood.app;

/* loaded from: classes.dex */
final class EffectDensity {
    EffectDensity() {
    }

    static int clamp(int i) {
        return Math.max(0, Math.min(100, i));
    }

    static int botanicals(int i) {
        return Math.round(clamp(i) * 0.07f) + 3;
    }

    static int glass(int i) {
        return Math.round(clamp(i) * 0.14f) + 6;
    }

    static int strength(int i) {
        return Math.max(15, clamp(i));
    }
}
