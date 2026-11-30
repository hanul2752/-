package kr.weathermood.app;

/* loaded from: classes.dex */
final class ViewportGeometry {
    int height;
    int left;
    int top;
    int width;

    ViewportGeometry() {
    }

    void update(int i, int i2, int i3, int i4, boolean z, int i5, int i6, float f, float f2) {
        this.width = i3 > 0 ? Math.min(i, i3) : i;
        this.height = i4 > 0 ? Math.min(i2, i4) : i2;
        this.left = origin(i - this.width, z, i5, f);
        this.top = origin(i2 - this.height, z, i6, f2);
    }

    private static int origin(int i, boolean z, int i2, float f) {
        return !z ? i / 2 : (f < 0.0f || f > 1.0f) ? (int) Math.max(0L, Math.min(i, -i2)) : Math.round(i * f);
    }
}
