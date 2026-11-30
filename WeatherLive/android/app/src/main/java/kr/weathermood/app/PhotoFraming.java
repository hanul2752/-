package kr.weathermood.app;

/* loaded from: classes.dex */
public final class PhotoFraming {
    private PhotoFraming() {
    }

    public static float zoom(float f) {
        if (Float.isFinite(f)) {
            return Math.max(1.0f, Math.min(3.0f, f));
        }
        return 1.0f;
    }

    public static float scale(float f, float f2, float f3, float f4, float f5) {
        return scale(f, f2, f3, f4) * zoom(f5);
    }

    public static float left(float f, float f2, float f3, float f4, float f5, float f6) {
        return (-((f * scale(f, f2, f3, f4, f6)) - f3)) * clamp(f5);
    }

    public static float top(float f, float f2, float f3, float f4, float f5, float f6) {
        return (-((f2 * scale(f, f2, f3, f4, f6)) - f4)) * clamp(f5);
    }

    public static float clamp(float f) {
        if (Float.isFinite(f)) {
            return Math.max(0.0f, Math.min(1.0f, f));
        }
        return 0.5f;
    }

    public static float scale(float f, float f2, float f3, float f4) {
        return Math.max(f3 / f, f4 / f2);
    }

    public static float left(float f, float f2, float f3, float f4, float f5) {
        return (-((f * scale(f, f2, f3, f4)) - f3)) * clamp(f5);
    }

    public static float top(float f, float f2, float f3, float f4, float f5) {
        return (-((f2 * scale(f, f2, f3, f4)) - f4)) * clamp(f5);
    }

    public static float drag(float f, float f2, float f3) {
        if (f3 > 0.5f) {
            f -= f2 / f3;
        }
        return clamp(f);
    }
}
