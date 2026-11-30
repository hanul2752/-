package kr.weathermood.app;

/* loaded from: classes.dex */
public final class LeafMix {
    public static final int GINKGO = 1;
    public static final int MAPLE = 0;
    public static final int OVAL = 2;

    private LeafMix() {
    }

    public static int family(int i, int i2) {
        return Math.floorMod(i + i2, 3);
    }

    public static int variant(int i, int i2) {
        return Math.floorMod((i / 3) + i2, 2);
    }
}
