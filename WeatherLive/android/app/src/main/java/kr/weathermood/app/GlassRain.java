package kr.weathermood.app;

/* loaded from: classes.dex */
final class GlassRain {

    static final class Drop {
        float length;
        float radius;
        float x;
        float y;

        Drop() {
        }
    }

    GlassRain() {
    }

    static void sample(float f, float f2, int i, Drop drop) {
        float max = Math.max(30.0f, 0.82f * f2);
        drop.y = (f2 * 0.09f) + ((((((((i * 17) % 23) + 12) * f) + ((i * max) * 0.271f)) % max) + max) % max);
        drop.x = ((i * 83) % 315) + 42 + (((float) Math.sin((f * 0.43f) + (((float) i) * 1.8f))) * 4.0f);
        drop.radius = ((i % 3) * 0.8f) + 2.5f;
        drop.length = ((i * 19) % 43) + 28;
    }

    static float trailX(float f, float f2, int i) {
        return (((float) Math.sin((0.038f * f) + (i * 1.7f))) * 2.2f) + (((float) Math.sin((f * 0.09f) + (f2 * 0.2f))) * 1.1f);
    }
}
