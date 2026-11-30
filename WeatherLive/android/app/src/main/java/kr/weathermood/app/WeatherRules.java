package kr.weathermood.app;

import java.util.Random;

/* loaded from: classes.dex */
public final class WeatherRules {
    public static final String[] EFFECTS = {"petals", "sun", "leaves", "snow", "rain", "thunder", "frost", "cloud"};
    public static final String[] NAMES = {"꽃잎", "태양 눈부심", "가을 낙엽", "눈송이", "비", "번개", "성에", "구름"};

    private WeatherRules() {
    }

    public static String name(String str) {
        if ("none".equals(str)) {
            return "잔잔한 밤";
        }
        for (int i = 0; i < EFFECTS.length; i++) {
            if (EFFECTS[i].equals(str)) {
                return NAMES[i];
            }
        }
        return "꽃잎";
    }

    public static String select(int i, double d, int i2, boolean z, double d2) {
        if (i == 95 || i == 96 || i == 99) {
            return "thunder";
        }
        if ((i >= 71 && i <= 77) || i == 85 || i == 86) {
            return "snow";
        }
        if (i >= 51 && i <= 67) {
            return "rain";
        }
        if (i >= 80 && i <= 82) {
            return "rain";
        }
        if (i == 45 || i == 48) {
            return "cloud";
        }
        if (i >= 1 && i <= 3) {
            return "cloud";
        }
        if (!z) {
            return "none";
        }
        if (d2 < 0.0d) {
            i2 = ((i2 + 5) % 12) + 1;
        }
        return (i2 < 3 || i2 > 5) ? (i2 < 9 || i2 > 11) ? "sun" : "leaves" : "petals";
    }

    private static int[] shuffled(long j, long j2) {
        int length = EFFECTS.length;
        int[] iArr = new int[length];
        for (int i = 0; i < length; i++) {
            iArr[i] = i;
        }
        Random random = new Random(j + (j2 * (-7046029254386353131L)));
        for (int i2 = length - 1; i2 > 0; i2--) {
            int nextInt = random.nextInt(i2 + 1);
            int i3 = iArr[i2];
            iArr[i2] = iArr[nextInt];
            iArr[nextInt] = i3;
        }
        return iArr;
    }

    public static String randomEffect(long j, long j2) {
        long max = Math.max(0L, j2);
        long length = max / EFFECTS.length;
        int[] shuffled = shuffled(j, length);
        if (length > 0 && shuffled[0] == shuffled(j, length - 1)[EFFECTS.length - 1]) {
            int i = shuffled[0];
            shuffled[0] = shuffled[1];
            shuffled[1] = i;
        }
        return EFFECTS[shuffled[(int) (max % EFFECTS.length)]];
    }

    public static String description(int i) {
        if (i < 0) {
            return "날씨 연결 전";
        }
        if (i == 95 || i == 96 || i == 99) {
            return "뇌우";
        }
        if ((i >= 71 && i <= 77) || i == 85 || i == 86) {
            return "눈";
        }
        if (i >= 51 && i <= 67) {
            return "비";
        }
        if (i >= 80 && i <= 82) {
            return "비";
        }
        if (i == 45 || i == 48) {
            return "안개";
        }
        return (i < 1 || i > 3) ? "맑음" : "구름";
    }
}
