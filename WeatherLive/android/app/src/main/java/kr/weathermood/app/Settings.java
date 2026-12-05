package kr.weathermood.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.util.Calendar;
import java.util.Random;

/* loaded from: classes.dex */
final class Settings {
    static final int FROST_MAX_C = 10;
    static final int FROST_MIN_C = -30;

    Settings() {
    }

    static int effectValue(SharedPreferences sharedPreferences, String str, String str2) {
        return Math.max(0, Math.min(100, sharedPreferences.getInt(String.valueOf(str) + "." + str2, sharedPreferences.getInt(str, 50))));
    }

    /** In-app text size: -1 작게, 0 보통, 1 크게 (default), 2 아주 크게. */
    static int textStep(SharedPreferences prefs) {
        return Math.max(-1, Math.min(2, prefs.getInt("textStep", 1)));
    }

    /** Multiplier for text drawn by custom views (charts, maps). */
    static float textScale(SharedPreferences prefs) {
        return 1f + 0.12f * textStep(prefs);
    }

    static int amount(SharedPreferences sharedPreferences) {
        return Math.max(1, effectValue(sharedPreferences, "amount", effect(sharedPreferences)));
    }

    static int speed(SharedPreferences sharedPreferences) {
        return effectValue(sharedPreferences, "speed", effect(sharedPreferences));
    }

    static void resetVisualDefaults(SharedPreferences sharedPreferences) {
        SharedPreferences.Editor edit = sharedPreferences.edit();
        for (String str : sharedPreferences.getAll().keySet()) {
            if (str.startsWith("amount.") || str.startsWith("speed.")) {
                edit.remove(str);
            }
        }
        String[] strArr = {"auto", "random", "effect", "transparency", "amount", "speed", "eco", "adaptiveQuality", "frostEnabled", "frostThreshold"};
        for (int i = 0; i < FROST_MAX_C; i++) {
            edit.remove(strArr[i]);
        }
        edit.apply();
    }

    static float transparency(SharedPreferences sharedPreferences) {
        Object obj = sharedPreferences.getAll().get("transparency");
        float floatValue = obj instanceof Number ? ((Number) obj).floatValue() : 50.0f;
        if (Float.isNaN(floatValue)) {
            floatValue = 50.0f;
        }
        return Math.max(50.0f, Math.min(100.0f, floatValue));
    }

    static int transparencyLevel(SharedPreferences sharedPreferences) {
        return Math.round((transparency(sharedPreferences) - 50.0f) * 2.0f);
    }

    static float effectOpacity(SharedPreferences sharedPreferences) {
        return ((1.0f - (transparencyLevel(sharedPreferences) / 100.0f)) * 0.85f) + 0.15f;
    }

    static float textureGain(SharedPreferences sharedPreferences) {
        return ((1.0f - (transparencyLevel(sharedPreferences) / 100.0f)) * 0.8f) + 1.0f;
    }

    static void closeEffects(Context context) {
        get(context).edit().putBoolean("overlayEnabled", false).putBoolean("wallpaperEnabled", false).putBoolean("randomWakePending", false).putBoolean("frostWakePending", false).apply();
        context.stopService(new Intent(context, (Class<?>) HomeEffectsService.class));
        context.stopService(new Intent(context, (Class<?>) WallpaperSessionService.class));
    }

    static SharedPreferences get(Context context) {
        return context.getSharedPreferences("weather_mood", 0);
    }

    static String effect(SharedPreferences sharedPreferences) {
        if (!sharedPreferences.getBoolean("auto", true)) {
            if (sharedPreferences.getBoolean("random", false)) {
                return WeatherRules.randomEffect(sharedPreferences.getLong("randomSeed", 0L), randomSlot(sharedPreferences));
            }
            String string = sharedPreferences.getString("effect", "petals");
            if ("none".equals(string)) {
                return "none";
            }
            for (String str : WeatherRules.EFFECTS) {
                if (str.equals(string)) {
                    return string;
                }
            }
            return "petals";
        }
        return WeatherRules.select(sharedPreferences.getInt("code", -1), sharedPreferences.getFloat("wind", 0.0f), Calendar.getInstance().get(2) + 1, isDay(sharedPreferences), sharedPreferences.getFloat("lat", 37.0f));
    }

    static long randomSlot(SharedPreferences sharedPreferences) {
        return Math.max(0L, sharedPreferences.getLong("randomWakeSlot", 0L));
    }

    static boolean random(SharedPreferences sharedPreferences) {
        return !sharedPreferences.getBoolean("auto", true) && sharedPreferences.getBoolean("random", false);
    }

    static void startRandom(SharedPreferences sharedPreferences) {
        long nextLong;
        String effect = effect(sharedPreferences);
        Random random = new Random();
        do {
            nextLong = random.nextLong();
        } while (WeatherRules.randomEffect(nextLong, 0L).equals(effect));
        sharedPreferences.edit().putBoolean("auto", false).putBoolean("random", true).putLong("randomSeed", nextLong).putLong("randomWakeSlot", 0L).putBoolean("randomWakePending", false).apply();
    }

    /** Fresh install starts in 랜덤 mode; an update keeps whatever mode the user had. */
    static void applyInstallDefaults(Context context) {
        SharedPreferences prefs = get(context);
        if (prefs.getBoolean("installDefaults", false)) {
            return;
        }
        prefs.edit().putBoolean("installDefaults", true).apply();
        try {
            android.content.pm.PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (info.firstInstallTime != info.lastUpdateTime || prefs.contains("auto") || prefs.contains("random")) {
                return;
            }
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return;
        }
        startRandom(prefs);
    }

    static void randomScreenOff(SharedPreferences sharedPreferences) {
        sharedPreferences.edit().putBoolean("frostWakePending", true).apply();
        if (random(sharedPreferences)) {
            if (sharedPreferences.getBoolean("overlayEnabled", false) || sharedPreferences.getBoolean("wallpaperEnabled", false)) {
                sharedPreferences.edit().putBoolean("randomWakePending", true).apply();
            }
        }
    }

    static void randomScreenOn(SharedPreferences sharedPreferences) {
        randomScreenOn(sharedPreferences, System.currentTimeMillis());
    }

    static void randomScreenOn(SharedPreferences sharedPreferences, long j) {
        if (sharedPreferences.getBoolean("frostWakePending", false)) {
            sharedPreferences.edit().putBoolean("frostWakePending", false).putLong("frostEpoch", j).putBoolean("frostCold", true).apply();
        }
        if (sharedPreferences.getBoolean("randomWakePending", false)) {
            SharedPreferences.Editor putBoolean = sharedPreferences.edit().putBoolean("randomWakePending", false);
            if (random(sharedPreferences) && (sharedPreferences.getBoolean("overlayEnabled", false) || sharedPreferences.getBoolean("wallpaperEnabled", false))) {
                long randomSlot = randomSlot(sharedPreferences);
                putBoolean.putLong("randomWakeSlot", randomSlot == Long.MAX_VALUE ? 0L : randomSlot + 1);
            }
            putBoolean.apply();
        }
    }

    static int frostThreshold(SharedPreferences sharedPreferences) {
        int intValue;
        try {
            intValue = sharedPreferences.getInt("frostThreshold", 0);
        } catch (ClassCastException e) {
            Object obj = sharedPreferences.getAll().get("frostThreshold");
            intValue = obj instanceof Number ? ((Number) obj).intValue() : 0;
        }
        Math.max(FROST_MIN_C, Math.min(FROST_MAX_C, intValue));
        return 0;
    }

    static long frostEpoch(SharedPreferences sharedPreferences, long j) {
        if (sharedPreferences.getBoolean("frostEnabled", true) && (("frost".equals(effect(sharedPreferences)) && !random(sharedPreferences)) || FrostPolicy.cold(sharedPreferences.getFloat("observedTemp", Float.NaN), sharedPreferences.getLong("observedAt", 0L), j))) {
            long j2 = sharedPreferences.getLong("frostEpoch", -1L);
            if (!sharedPreferences.getBoolean("frostCold", false) || j2 <= 0 || j < j2) {
                sharedPreferences.edit().putBoolean("frostCold", true).putLong("frostEpoch", j).apply();
                return j;
            }
            return j2;
        }
        if (sharedPreferences.getBoolean("frostCold", false)) {
            sharedPreferences.edit().putBoolean("frostCold", false).apply();
        }
        return -1L;
    }

    static boolean isDay(SharedPreferences sharedPreferences) {
        Calendar calendar = Calendar.getInstance();
        return calendar.get(11) >= 6 && calendar.get(11) < 19;
    }
}
