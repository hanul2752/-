package kr.weathermood.app;

/* loaded from: classes.dex */
public final class GroundPerspective {
    public static final float HORIZON = 0.7f;

    private GroundPerspective() {
    }

    public static float projected(float f) {
        float max = Math.max(0.0f, Math.min(1.0f, f));
        return max / (2.4f - (1.4f * max));
    }

    public static float height(float f, float f2) {
        return f * ((projected(f2) * 0.285f) + 0.7f);
    }

    public static float scale(float f) {
        return (projected(f) * 0.8f) + 0.55f;
    }

    public static float opacity(float f) {
        return (projected(f) * 0.35f) + 0.65f;
    }

    public static float velocity(float f) {
        return (projected(f) * 0.6f) + 0.8f;
    }

    public static float ellipse(float f) {
        return (projected(f) * 0.18f) + 0.12f;
    }

    public static float spread(float f) {
        return (projected(f) * 0.36f) + 0.64f;
    }
}
