package kr.weathermood.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Morning umbrella alert: the first time the screen shows the wallpaper in the
 * morning (05~11시), once a day, if rain or snow is coming today or the chance
 * of precipitation reaches the threshold. The forecast is fetched before dawn
 * so the alert is ready when the screen turns on.
 */
final class UmbrellaAlert {
    static final String CHANNEL = "umbrella";
    static final int[] THRESHOLDS = {30, 40, 50, 60};

    private UmbrellaAlert() {
    }

    static boolean enabled(SharedPreferences prefs) {
        return prefs.getBoolean("umbrellaOn", true);
    }

    static int threshold(SharedPreferences prefs) {
        return prefs.getInt("umbrellaPop", 40);
    }

    private static boolean wet(JSONObject h) {
        return h.optInt("PTY", 0) != 0;
    }

    private static boolean snow(JSONObject h) {
        int pty = h.optInt("PTY", 0);
        return pty == 3 || pty == 7;
    }

    /**
     * "오늘 오후 3시쯤 비 소식(70%) ☔ 우산 챙기세요", or null when today's remaining
     * hours have no rain and no chance at or above the threshold.
     */
    static String message(JSONArray hours, String nowStamp, int threshold) {
        String today = nowStamp.substring(0, 8);
        String hourNow = nowStamp.substring(0, 10);
        JSONObject first = null;
        int maxPop = 0;
        for (int i = 0; hours != null && i < hours.length(); i++) {
            JSONObject h = hours.optJSONObject(i);
            if (h == null) {
                continue;
            }
            String t = h.optString("t");
            if (!t.startsWith(today) || t.substring(0, 10).compareTo(hourNow) < 0) {
                continue;
            }
            int pop = h.optInt("POP", 0);
            if (wet(h) || pop >= threshold) {
                maxPop = Math.max(maxPop, pop);
                if (first == null) {
                    first = h;
                }
            }
        }
        if (first == null) {
            return null;
        }
        String what = snow(first) ? "눈" : "비";
        String pop = maxPop > 0 ? "(" + maxPop + "%)" : "";
        String t = first.optString("t");
        if (t.startsWith(hourNow) && wet(first)) {
            return "지금 " + what + (what.equals("눈") ? "이" : "가") + " 와요" + pop + " ☔ 우산 챙기세요";
        }
        int hour = Integer.parseInt(t.substring(8, 10));
        String when = (hour < 12 ? "오전 " : "오후 ") + (hour % 12 == 0 ? 12 : hour % 12) + "시";
        return "오늘 " + when + "쯤 " + what + " 소식" + pop + " ☔ 우산 챙기세요";
    }

    /** Called when the wallpaper becomes visible or a forecast arrives. Cheap when there is nothing to do. */
    static void maybeNotify(Context context) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = Settings.get(app);
        if (!enabled(prefs)) {
            return;
        }
        ZonedDateTime n = Instant.now().atZone(KmaLogic.KST);
        if (n.getHour() < 5 || n.getHour() >= 11) {
            return;
        }
        String today = KmaLogic.date(n);
        if (today.equals(prefs.getString("umbrellaDay", ""))) {
            return;
        }
        JSONObject forecast = ForecastRepository.load(app);
        if (forecast == null || !forecast.optString("base").startsWith(today)) {
            // Yesterday's forecast: fetch today's; its arrival calls this again.
            ForecastRepository.refresh(app, false);
            return;
        }
        String nowStamp = today + n.format(DateTimeFormatter.ofPattern("HH")) + "00";
        String text = message(forecast.optJSONArray("hours"), nowStamp, threshold(prefs));
        prefs.edit().putString("umbrellaDay", today).apply();
        if (text != null) {
            show(app, text);
        }
    }

    private static void show(Context app, String text) {
        if (Build.VERSION.SDK_INT >= 33 && app.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManager nm = app.getSystemService(NotificationManager.class);
        if (nm == null) {
            return;
        }
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "아침 우산 알림", NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent open = PendingIntent.getActivity(app, 31, new Intent(app, ForecastActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String place = PlaceName.cached(Settings.get(app));
        Notification n = new Notification.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(place.isEmpty() ? "오늘 날씨" : place + " · 오늘 날씨")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        nm.notify(31, n);
    }

    /** Fetches the forecast before dawn (about 04:40) so the morning alert is ready. */
    static void schedule(Context context) {
        Context app = context.getApplicationContext();
        AlarmManager am = app.getSystemService(AlarmManager.class);
        if (am == null) {
            return;
        }
        ZonedDateTime n = Instant.now().atZone(KmaLogic.KST);
        ZonedDateTime next = n.withHour(4).withMinute(40).withSecond(0).withNano(0);
        if (!next.isAfter(n)) {
            next = next.plusDays(1);
        }
        PendingIntent pi = PendingIntent.getBroadcast(app, 32, new Intent(app, UmbrellaReceiver.class).setAction(UmbrellaReceiver.ACTION_PREFETCH),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pi);
    }
}
