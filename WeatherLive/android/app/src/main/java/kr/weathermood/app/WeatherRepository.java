package kr.weathermood.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.Iterator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import kr.weathermood.app.KmaRequest;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
final class WeatherRepository {
    private static Runnable backgroundCancel;
    private static Runnable foregroundCancel;
    private static final AtomicBoolean busy = new AtomicBoolean();
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());

    WeatherRepository() {
    }

    static boolean usesRelay() {
        return !"".trim().isEmpty();
    }

    static boolean configured(SharedPreferences sharedPreferences) {
        return usesRelay() || !sharedPreferences.getString("apiKey", "").trim().isEmpty();
    }

    static void stopForegroundLocation() {
        if (foregroundCancel != null) {
            foregroundCancel.run();
            foregroundCancel = null;
        }
    }

    static void stopBackgroundLocation() {
        if (backgroundCancel != null) {
            backgroundCancel.run();
            backgroundCancel = null;
        }
    }

    static boolean hasLocation(Context context) {
        return context.checkSelfPermission("android.permission.ACCESS_COARSE_LOCATION") == 0 || context.checkSelfPermission("android.permission.ACCESS_FINE_LOCATION") == 0;
    }

    static boolean hasBackground(Context context) {
        if (hasLocation(context)) {
            return Build.VERSION.SDK_INT < 29 || context.checkSelfPermission("android.permission.ACCESS_BACKGROUND_LOCATION") == 0;
        }
        return false;
    }

    static void status(Context context, String str) {
        Settings.get(context).edit().putString("status", str).apply();
    }

    static void refresh(Context context, boolean z) {
        boolean z2;
        final Context applicationContext = context.getApplicationContext();
        final SharedPreferences sharedPreferences = Settings.get(applicationContext);
        if (sharedPreferences.getBoolean("auto", true) || sharedPreferences.getBoolean("frostEnabled", true) || z) {
            PowerManager powerManager = (PowerManager) applicationContext.getSystemService("power");
            boolean z3 = sharedPreferences.getBoolean("eco", true);
            if (z || System.currentTimeMillis() - sharedPreferences.getLong("attemptAt", 0L) >= PowerPolicy.weatherInterval(z3, powerManager.isPowerSaveMode())) {
                if (!configured(sharedPreferences)) {
                    status(applicationContext, "기상청 인증키를 등록하면 날씨 자동 모드를 사용할 수 있어요.");
                    return;
                }
                if (busy.compareAndSet(false, true)) {
                    boolean z4 = context instanceof Activity;
                    if (!hasLocation(applicationContext)) {
                        status(applicationContext, "위치 권한을 허용하면 현재 지역 날씨를 연결합니다.");
                        busy.set(false);
                        return;
                    }
                    sharedPreferences.edit().putLong("attemptAt", System.currentTimeMillis()).apply();
                    if (!z4 && !hasBackground(applicationContext) && !HomeEffectsService.locationActive && !WallpaperSessionService.locationActive) {
                        if (sharedPreferences.contains("lat")) {
                            fetch(applicationContext, sharedPreferences.getFloat("lat", 0.0f), sharedPreferences.getFloat("lon", 0.0f), "저장된 위치 · 이동 반영은 앱 열기 또는 위치 항상 허용");
                            return;
                        } else {
                            status(applicationContext, "앱을 열어 현재 위치를 연결해 주세요.");
                            busy.set(false);
                            return;
                        }
                    }
                    final LocationManager locationManager = (LocationManager) applicationContext.getSystemService("location");
                    status(applicationContext, "현재 위치를 확인하고 있어요…");
                    final Location[] locationArr = new Location[1];
                    try {
                        Iterator<String> it = locationManager.getProviders(true).iterator();
                        while (it.hasNext()) {
                            Location lastKnownLocation = locationManager.getLastKnownLocation(it.next());
                            if (lastKnownLocation != null && (locationArr[0] == null || lastKnownLocation.getTime() > locationArr[0].getTime())) {
                                locationArr[0] = lastKnownLocation;
                            }
                        }
                        if (!z && locationArr[0] != null) {
                            if (System.currentTimeMillis() - locationArr[0].getTime() < (z3 ? 30 : 10) * 60 * 1000) {
                                fetchLocation(applicationContext, locationArr[0], "최근 확인 위치");
                                return;
                            }
                        }
                    } catch (SecurityException e) {
                    }
                    boolean z5 = z && (z4 || WallpaperSessionService.locationActive) && applicationContext.checkSelfPermission("android.permission.ACCESS_FINE_LOCATION") == 0;
                    final boolean[] zArr = new boolean[1];
                    final boolean z6 = z5;
                    final Runnable[] runnableArr = new Runnable[1];
                    final LocationListener[] locationListenerArr = {new LocationListener() { // from class: kr.weathermood.app.WeatherRepository.1
                        @Override // android.location.LocationListener
                        public void onLocationChanged(Location location) {
                            if (zArr[0]) {
                                return;
                            }
                            if (locationArr[0] == null || location.getTime() >= locationArr[0].getTime()) {
                                locationArr[0] = location;
                            }
                            if (!z6 || "gps".equals(location.getProvider()) || (location.hasAccuracy() && location.getAccuracy() <= 100.0f)) {
                                zArr[0] = true;
                                locationManager.removeUpdates(this);
                                WeatherRepository.main.removeCallbacks(runnableArr[0]);
                                WeatherRepository.fetchLocation(applicationContext, location, "");
                            }
                        }

                        @Override // android.location.LocationListener
                        public void onProviderEnabled(String str) {
                        }

                        @Override // android.location.LocationListener
                        public void onProviderDisabled(String str) {
                        }

                        @Override // android.location.LocationListener
                        public void onStatusChanged(String str, int i, Bundle bundle) {
                        }
                    }};
                    runnableArr[0] = () -> WeatherRepository.lambda$0(zArr, locationManager, locationListenerArr, locationArr, applicationContext, sharedPreferences);
                    Runnable runnable = new Runnable() { // from class: kr.weathermood.app.WeatherRepository$$ExternalSyntheticLambda1
                        @Override // java.lang.Runnable
                        public final void run() {
                            WeatherRepository.lambda$1(zArr, locationManager, locationListenerArr, runnableArr);
                        }
                    };
                    if (z4) {
                        foregroundCancel = runnable;
                    } else {
                        backgroundCancel = runnable;
                    }
                    try {
                        z2 = false;
                        for (String str : z5 ? new String[]{"network", "gps"} : new String[]{"network"}) {
                            try {
                                if (locationManager.isProviderEnabled(str)) {
                                    locationManager.requestLocationUpdates(str, 1000L, 0.0f, locationListenerArr[0], Looper.getMainLooper());
                                    z2 = true;
                                }
                            } catch (IllegalArgumentException e2) {
                            } catch (SecurityException e3) {
                            }
                        }
                    } catch (IllegalArgumentException | SecurityException e4) {
                        z2 = false;
                    }
                    if (z2) {
                        Handler handler = main;
                        Runnable runnable2 = runnableArr[0];
                        int i = 15000;
                        if (!z && z3) {
                            i = 8000;
                        }
                        handler.postDelayed(runnable2, i);
                        return;
                    }
                    runnableArr[0].run();
                }
            }
        }
    }

    static /* synthetic */ void lambda$0(boolean[] zArr, LocationManager locationManager, LocationListener[] locationListenerArr, Location[] locationArr, Context context, SharedPreferences sharedPreferences) {
        if (zArr[0]) {
            return;
        }
        zArr[0] = true;
        locationManager.removeUpdates(locationListenerArr[0]);
        if (locationArr[0] != null) {
            fetchLocation(context, locationArr[0], "마지막 확인 위치 · 새 GPS 위치를 받지 못했습니다");
        } else if (sharedPreferences.contains("lat")) {
            fetch(context, sharedPreferences.getFloat("lat", 0.0f), sharedPreferences.getFloat("lon", 0.0f), "저장된 위치 · 위치 신호를 확인해 주세요");
        } else {
            status(context, "위치를 찾지 못했어요. 휴대폰 위치 기능을 켜고 다시 연결해 주세요.");
            busy.set(false);
        }
    }

    static /* synthetic */ void lambda$1(boolean[] zArr, LocationManager locationManager, LocationListener[] locationListenerArr, Runnable[] runnableArr) {
        if (zArr[0]) {
            return;
        }
        zArr[0] = true;
        locationManager.removeUpdates(locationListenerArr[0]);
        main.removeCallbacks(runnableArr[0]);
        busy.set(false);
    }

    static JSONArray request(String str, String str2, ZonedDateTime zonedDateTime, int[] iArr) throws Exception {
        String str3 = "";
        HttpURLConnection httpURLConnection = (HttpURLConnection) new URL(KmaRequest.endpoint(str, "", str2, zonedDateTime, iArr)).openConnection();
        try {
            httpURLConnection.setConnectTimeout(12000);
            httpURLConnection.setReadTimeout(12000);
            httpURLConnection.setInstanceFollowRedirects(false);
            int responseCode = httpURLConnection.getResponseCode();
            InputStream stream = responseCode >= 400 ? httpURLConnection.getErrorStream() : (responseCode < 200 || responseCode >= 300) ? null : httpURLConnection.getInputStream();
            if (stream != null) {
                try (InputStream errorStream = stream; ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream()) {
                    byte[] bArr = new byte[8192];
                    while (true) {
                        int read = errorStream.read(bArr);
                        if (read == -1) {
                            break;
                        }
                        if (byteArrayOutputStream.size() + read > 1048576) {
                            throw new IOException("날씨 응답이 너무 큽니다");
                        }
                        byteArrayOutputStream.write(bArr, 0, read);
                    }
                    str3 = byteArrayOutputStream.toString("UTF-8");
                }
            }
            return KmaResponse.parse(str3, responseCode, str2, zonedDateTime, iArr);
        } finally {
            httpURLConnection.disconnect();
        }
    }

    public static void fetchLocation(Context context, Location location, String str) {
        Settings.get(context).edit().putLong("locationAt", location.getTime()).putFloat("locationAccuracy", location.hasAccuracy() ? location.getAccuracy() : -1.0f).putString("locationProvider", location.getProvider() == null ? "위치" : location.getProvider()).apply();
        fetch(context, location.getLatitude(), location.getLongitude(), str);
    }

    private static void fetch(final Context context, double d, double d2, final String str) {
        final double round = Math.round(d * 10000.0d) / 10000.0d;
        final double round2 = Math.round(d2 * 10000.0d) / 10000.0d;
        int[] grid = KmaLogic.grid(round, round2);
        Settings.get(context).edit().putFloat("queryLat", (float) round).putFloat("queryLon", (float) round2).putInt("queryNx", grid[0]).putInt("queryNy", grid[1]).putString("locationNote", str).apply();
        worker.execute(new Runnable() { // from class: kr.weathermood.app.WeatherRepository$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                WeatherRepository.lambda$2(context, round, round2, str);
            }
        });
    }

    static /* synthetic */ void lambda$2(Context context, double d, double d2, String str) {
        SharedPreferences prefs = Settings.get(context);
        try {
            if (d < 32.0d || d > 39.5d || d2 < 123.0d || d2 > 133.0d) {
                throw new IOException("기상청 국내 예보 범위 밖입니다. 수동 모드를 이용해 주세요");
            }
            int[] grid = KmaLogic.grid(d, d2);
            Instant now = Instant.now();
            ZonedDateTime base = KmaLogic.base(now, false);
            String key = prefs.getString("apiKey", "").trim();
            JSONArray observations;
            try {
                observations = request(key, "getUltraSrtNcst", base, grid);
            } catch (IOException e) {
                if (!(e instanceof KmaRequest.Failure) || !"03".equals(((KmaRequest.Failure) e).code)) {
                    throw e;
                }
                base = base.minusHours(1L);
                observations = request(key, "getUltraSrtNcst", base, grid);
            }
            HashMap<String, Double> observed = new HashMap<>();
            for (int i = 0; i < observations.length(); i++) {
                JSONObject item = observations.getJSONObject(i);
                observed.put(item.getString("category"), Double.valueOf(item.getDouble("obsrValue")));
            }
            if (!observed.containsKey("T1H") || !observed.containsKey("PTY") || !observed.containsKey("WSD")) {
                throw new IOException("기상청 실황 자료가 불완전합니다");
            }
            // Forecast mode is always on since 0.70.0.
            boolean forecastMode = true;
            HashMap<String, Double> forecast = new HashMap<>();
            String forecastTime = "";
            String forecastBase = "";
            String forecastError;
            boolean forecastValid;
            try {
                ZonedDateTime forecastBaseTime = KmaLogic.base(now, true);
                JSONArray items;
                try {
                    items = request(key, "getUltraSrtFcst", forecastBaseTime, grid);
                } catch (IOException e) {
                    if (!(e instanceof KmaRequest.Failure) || !"03".equals(((KmaRequest.Failure) e).code)) {
                        throw e;
                    }
                    items = request(key, "getUltraSrtFcst", forecastBaseTime.minusHours(1L), grid);
                }
                String nowStamp = KmaLogic.date(now.atZone(KmaLogic.KST)) + KmaLogic.time(now.atZone(KmaLogic.KST));
                String target = "";
                for (int i = 0; i < items.length(); i++) {
                    JSONObject item = items.getJSONObject(i);
                    String stamp = item.getString("fcstDate") + item.getString("fcstTime");
                    if (stamp.compareTo(nowStamp) >= 0 && (target.isEmpty() || stamp.compareTo(target) < 0)) {
                        target = stamp;
                    }
                }
                for (int i = 0; i < items.length(); i++) {
                    JSONObject item = items.getJSONObject(i);
                    if ((item.getString("fcstDate") + item.getString("fcstTime")).equals(target)) {
                        try {
                            forecast.put(item.getString("category"), Double.valueOf(Double.parseDouble(item.getString("fcstValue"))));
                        } catch (NumberFormatException e) {
                            // Skip values that are not numbers.
                        }
                    }
                }
                forecastValid = KmaLogic.validWeather(forecast, true);
                forecastError = forecastValid ? "" : "현재 이후의 예보 항목이 충분하지 않습니다";
                if (forecastValid) {
                    forecastBase = items.getJSONObject(0).getString("baseDate") + " " + items.getJSONObject(0).getString("baseTime");
                    forecastTime = target;
                }
            } catch (Exception e) {
                forecastValid = false;
                forecastTime = "";
                forecastBase = "";
                forecastError = e instanceof IOException ? e.getMessage() : "예보 응답 형식을 확인해 주세요";
            }
            boolean useForecast = forecastMode && forecastValid;
            HashMap<String, Double> values = useForecast ? forecast : observed;
            int pty = values.getOrDefault("PTY", Double.valueOf(0.0d)).intValue();
            int sky = forecast.getOrDefault("SKY", Double.valueOf(1.0d)).intValue();
            int lightning = useForecast ? forecast.getOrDefault("LGT", Double.valueOf(0.0d)).intValue() : 0;
            int hour = now.atZone(KmaLogic.KST).getHour();
            String sourceLabel = useForecast
                    ? "초단기예보 " + forecastTime.substring(8, 10) + ":" + forecastTime.substring(10)
                    : "초단기실황 " + KmaLogic.time(base).substring(0, 2) + ":00";
            StringBuilder status = new StringBuilder("기상청 연결됨");
            if (forecastValid) {
                status.append(" · 초단기예보 적용 · 예보 시각 ");
                status.append(sourceLabel.substring(6));
            } else {
                status.append(" · 초단기예보 연결 실패");
                if (forecastError != null && !forecastError.isEmpty()) {
                    status.append(" · ");
                    status.append(forecastError);
                }
            }
            prefs.edit()
                    .putFloat("lat", (float) d)
                    .putFloat("lon", (float) d2)
                    .putInt("nx", grid[0])
                    .putInt("ny", grid[1])
                    .putInt("code", KmaLogic.code(pty, sky, lightning))
                    .putFloat("temp", values.getOrDefault("T1H", observed.get("T1H")).floatValue())
                    .putFloat("observedTemp", observed.get("T1H").floatValue())
                    .putLong("observedAt", base.toInstant().toEpochMilli())
                    .putFloat("wind", values.getOrDefault("WSD", observed.get("WSD")).floatValue())
                    .putFloat("windDirection", values.getOrDefault("VEC", Double.valueOf(0.0d)).floatValue())
                    .putBoolean("day", hour >= 6 && hour < 19)
                    .putLong("weatherAt", System.currentTimeMillis())
                    .putString("weatherError", forecastValid ? "" : forecastError)
                    .putString("modelTime", KmaLogic.date(base) + " " + KmaLogic.time(base))
                    .putString("forecastTime", forecastTime)
                    .putString("forecastBase", forecastBase)
                    .putString("sourceLabel", sourceLabel)
                    .putString("status", status.toString())
                    .apply();
            WidgetProvider.updateAll(context);
        } catch (Exception e) {
            String message = e instanceof IOException ? e.getMessage() : "인터넷 연결 또는 응답 자료를 확인해 주세요";
            prefs.edit().putString("weatherError", message).apply();
            status(context, "연결 실패 · " + message + (prefs.contains("weatherAt") ? " · 마지막 자료 유지" : ""));
        } finally {
            busy.set(false);
        }
    }
}
