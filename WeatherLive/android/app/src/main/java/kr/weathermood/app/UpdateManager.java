package kr.weathermood.app;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * In-app updates from the GitHub repository: latest.json names the newest APK
 * and its SHA-256. The APK is downloaded, checked and handed to the system
 * installer, which asks the user to confirm. The installer also refuses an APK
 * not signed with the installed app's key.
 */
final class UpdateManager {
    static final String BASE = "https://raw.githubusercontent.com/hanul2752/WeatherLive/claude/nice-newton-mst700/WeatherLive/releases/";
    static final String ACTION_STATUS = "kr.weathermood.app.UPDATE_STATUS";
    private static final long CHECK_MS = 3 * 60 * 60 * 1000L;
    private static final AtomicBoolean checking = new AtomicBoolean();
    private static final AtomicBoolean downloading = new AtomicBoolean();

    private UpdateManager() {
    }

    static boolean available(SharedPreferences prefs) {
        // The Play Store build updates through the store only.
        return BuildConfig.SELF_UPDATE && prefs.getInt("updateVersionCode", 0) > BuildConfig.VERSION_CODE;
    }

    static String newVersion(SharedPreferences prefs) {
        return prefs.getString("updateVersionName", "");
    }

    static boolean busy() {
        return downloading.get();
    }

    /** Reads latest.json in the background, at most every few hours unless forced. */
    static void check(Context context, boolean force) {
        if (!BuildConfig.SELF_UPDATE) {
            return;
        }
        Context app = context.getApplicationContext();
        SharedPreferences prefs = Settings.get(app);
        if (!force && System.currentTimeMillis() - prefs.getLong("updateCheckedAt", 0L) < CHECK_MS) {
            return;
        }
        if (!checking.compareAndSet(false, true)) {
            return;
        }
        new Thread(() -> {
            try {
                JSONObject latest = new JSONObject(new String(read(BASE + "latest.json"), "UTF-8"));
                prefs.edit()
                        .putInt("updateVersionCode", latest.getInt("versionCode"))
                        .putString("updateVersionName", latest.getString("versionName"))
                        .putString("updateApk", latest.getString("apk"))
                        .putString("updateSha256", latest.getString("sha256").toLowerCase(Locale.ROOT))
                        .putString("updateNotes", latest.optString("notes", ""))
                        .putLong("updateCheckedAt", System.currentTimeMillis())
                        .remove("updateCheckError")
                        .apply();
            } catch (IOException | JSONException e) {
                prefs.edit().putLong("updateCheckedAt", System.currentTimeMillis())
                        .putString("updateCheckError", "업데이트 정보를 확인하지 못했습니다").apply();
            } finally {
                checking.set(false);
            }
        }, "update-check").start();
    }

    /**
     * Downloads, verifies and installs the newest version. Progress and errors
     * go to the preferences ("updateProgress", "updateError").
     */
    static void install(Activity activity) {
        Context app = activity.getApplicationContext();
        SharedPreferences prefs = Settings.get(app);
        if (!available(prefs) || !downloading.compareAndSet(false, true)) {
            return;
        }
        if (!app.getPackageManager().canRequestPackageInstalls()) {
            downloading.set(false);
            prefs.edit().putString("updateError", "‘이 출처의 앱 설치 허용’을 켠 뒤 다시 눌러 주세요").apply();
            try {
                activity.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + app.getPackageName())));
            } catch (RuntimeException e) {
                // The message above tells the user where the setting is.
            }
            return;
        }
        prefs.edit().remove("updateError").putInt("updateProgress", 0).apply();
        new Thread(() -> {
            File dir = new File(app.getCacheDir(), "updates");
            File apk = new File(dir, "update.apk");
            try {
                if (!dir.isDirectory() && !dir.mkdirs()) {
                    throw new IOException("저장 공간을 확인해 주세요");
                }
                download(BASE + Uri.encode(prefs.getString("updateApk", ""), "/"), apk, prefs);
                String expected = prefs.getString("updateSha256", "");
                if (expected.isEmpty() || !expected.equals(sha256(apk))) {
                    throw new IOException("내려받은 파일이 손상되었습니다. 다시 시도해 주세요");
                }
                prefs.edit().putInt("updateProgress", 100).apply();
                commit(app, apk);
            } catch (IOException e) {
                prefs.edit().putString("updateError", e.getMessage() == null ? "업데이트에 실패했습니다" : e.getMessage())
                        .remove("updateProgress").apply();
            } finally {
                downloading.set(false);
            }
        }, "update-download").start();
    }

    private static void download(String url, File out, SharedPreferences prefs) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            if (c.getResponseCode() != 200) {
                throw new IOException("업데이트 파일을 받지 못했습니다 (HTTP " + c.getResponseCode() + ")");
            }
            long total = c.getContentLengthLong();
            long done = 0;
            int last = -1;
            try (InputStream in = c.getInputStream(); OutputStream os = new FileOutputStream(out)) {
                byte[] buffer = new byte[65536];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    os.write(buffer, 0, read);
                    done += read;
                    int pct = total > 0 ? (int) (done * 99 / total) : 0;
                    if (pct != last) {
                        last = pct;
                        prefs.edit().putInt("updateProgress", pct).apply();
                    }
                }
            }
        } finally {
            c.disconnect();
        }
    }

    static String sha256(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[65536];
            int read;
            while ((read = in.read(buffer)) != -1) {
                md.update(buffer, 0, read);
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) {
                sb.append(String.format(Locale.ROOT, "%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("파일 검사를 할 수 없습니다");
        }
    }

    private static void commit(Context app, File apk) throws IOException {
        PackageInstaller installer = app.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(app.getPackageName());
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (InputStream in = new FileInputStream(apk); OutputStream out = session.openWrite("update.apk", 0, apk.length())) {
                byte[] buffer = new byte[65536];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                session.fsync(out);
            }
            Intent status = new Intent(app, UpdateReceiver.class).setAction(ACTION_STATUS);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            PendingIntent pi = PendingIntent.getBroadcast(app, id, status, flags);
            session.commit(pi.getIntentSender());
        }
    }

    private static byte[] read(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(12000);
            c.setReadTimeout(15000);
            c.setUseCaches(false);
            if (c.getResponseCode() != 200) {
                throw new IOException("HTTP " + c.getResponseCode());
            }
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1 && out.size() < 65536) {
                    out.write(buffer, 0, read);
                }
                return out.toByteArray();
            }
        } finally {
            c.disconnect();
        }
    }
}
