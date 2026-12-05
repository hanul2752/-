package com.sw.ledger;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Color;
import android.graphics.drawable.Icon;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.provider.Telephony;
import android.database.Cursor;
import android.util.Base64;
import android.view.View;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import android.graphics.Rect;
import android.provider.OpenableColumns;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions;

import java.util.ArrayList;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 가계부 메인 화면. 화면은 assets의 HTML/JS로 그리고, 휴대폰 기능(저장, 문자·알림, 지문,
 * 파일, 알림, 위젯, 바로가기, 증권 API 통신)은 이 클래스의 Bridge로 제공한다.
 */
public class MainActivity extends Activity {
    static final String ACTION_QUICK = "com.sw.ledger.QUICK_ADD";
    private static final String HOST = "appassets.androidplatform.net";
    private static final String START_URL = "https://" + HOST + "/index.html";
    private static final int REQ_SAVE = 11, REQ_OPEN = 12, REQ_PERM_SMS = 21, REQ_PERM_NOTI = 22, REQ_PERM_READ = 23, REQ_OPEN_BYTES = 13, REQ_IMAGES = 14;
    private static final String CH_BUDGET = "budget";

    private static WeakReference<MainActivity> current = new WeakReference<>(null);

    private WebView web;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private long pausedAt = 0;
    private String launchAction = "";
    private String saveCb, saveB64, openCb;
    private boolean pageReady = false;
    private String readCb, bytesCb, imagesCb;
    private TextRecognizer recognizer;
    private long readFrom, readTo;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        current = new WeakReference<>(this);
        if (getIntent() != null && ACTION_QUICK.equals(getIntent().getAction())) launchAction = "quick";

        web = new WebView(this);
        web.setBackgroundColor(Color.TRANSPARENT);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        s.setSupportZoom(false);
        web.addJavascriptInterface(new Bridge(), "Native");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            // assets를 https 주소로 제공해 글꼴·저장소가 일반 웹페이지처럼 동작하게 한다 (외부 통신 없음)
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (!HOST.equals(u.getHost())) return null;
                String path = u.getPath() == null || u.getPath().equals("/") ? "index.html" : u.getPath().substring(1);
                try {
                    InputStream in = getAssets().open(path);
                    WebResourceResponse r = new WebResourceResponse(mime(path), "UTF-8", in);
                    Map<String, String> h = new HashMap<>();
                    h.put("Access-Control-Allow-Origin", "*");
                    h.put("Cache-Control", "no-cache");
                    r.setResponseHeaders(h);
                    return r;
                } catch (Exception e) {
                    return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, null);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (HOST.equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) { pageReady = true; main.postDelayed(MainActivity.this::checkClip, 1200); }
        });
        createChannel();
        // 앱 화면 파일은 설치 파일 안에서 바로 읽음: 업데이트 후 예전 화면이 캐시로 남지 않게 캐시를 쓰지 않고, 버전이 바뀌면 비움
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        try {
            long vc = Build.VERSION.SDK_INT >= 28 ? getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode() : getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
            SharedPreferences vp = getSharedPreferences("ver", Context.MODE_PRIVATE);
            if (vp.getLong("vc", -1) != vc) { web.clearCache(true); vp.edit().putLong("vc", vc).apply(); }
        } catch (Exception ignored) { }
        web.loadUrl(START_URL);
    }

    private static String mime(String p) {
        if (p.endsWith(".html")) return "text/html";
        if (p.endsWith(".js")) return "application/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".woff2")) return "font/woff2";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".json")) return "application/json";
        return "application/octet-stream";
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && ACTION_QUICK.equals(intent.getAction())) js("App.quickAdd()");
    }

    @Override
    protected void onPause() {
        super.onPause();
        pausedAt = System.currentTimeMillis();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // Android 10+는 앱이 화면 초점을 가진 동안에만 클립보드를 읽을 수 있음
        if (hasFocus) main.postDelayed(this::checkClip, 400);
    }

    /** 새로 복사된 글(이전에 확인한 것과 시각이 다를 때만)을 화면(JS)에 넘김. 결제 문자인지는 JS가 판단하고, 아니면 무시. */
    private void checkClip() {
        try {
            if (!pageReady || !hasWindowFocus()) return;
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) return;
            ClipDescription d = cm.getPrimaryClipDescription();
            if (d == null || !(d.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) || d.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML))) return;
            long ts = d.getTimestamp();
            SharedPreferences sp = getSharedPreferences("clip", Context.MODE_PRIVATE);
            if (ts == sp.getLong("ts", -1)) return; // 이미 확인한 복사 (내용을 다시 읽지 않아 '붙여넣음' 안내도 반복되지 않음)
            sp.edit().putLong("ts", ts).apply();
            ClipData cd = cm.getPrimaryClip();
            if (cd == null || cd.getItemCount() == 0) return;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < cd.getItemCount(); i++) {
                CharSequence t = cd.getItemAt(i).coerceToText(this);
                if (t != null) { if (sb.length() > 0) sb.append('\n'); sb.append(t); }
            }
            String text = sb.toString();
            if (text.length() < 8 || text.length() > 8000) return;
            js("App.onClip(" + JSONObject.quote(text) + ")");
        } catch (Exception ignored) { }
    }

    @Override
    protected void onResume() {
        super.onResume();
        current = new WeakReference<>(this);
        if (pageReady && pausedAt > 0) js("App.onResume(" + (System.currentTimeMillis() - pausedAt) + ")");
    }

    @Override
    protected void onDestroy() {
        io.shutdown();
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (!pageReady) { super.onBackPressed(); return; }
        web.evaluateJavascript("(window.App&&App.back())?'1':'0'", v -> {
            if (v == null || !v.contains("1")) MainActivity.super.onBackPressed();
        });
    }

    /** 문자·알림이 도착했을 때 앱이 열려 있으면 바로 반영한다. */
    static void notifyPending() {
        MainActivity a = current.get();
        if (a != null && a.pageReady && !a.isFinishing()) a.js("App.onPending()");
    }

    private void js(String code) {
        main.post(() -> { if (web != null) web.evaluateJavascript(code, null); });
    }

    private void callback(String id, JSONObject r) {
        js("App.cb(" + JSONObject.quote(id) + "," + JSONObject.quote(r.toString()) + ")");
    }

    private static JSONObject res(boolean ok, String key, Object val) {
        JSONObject o = new JSONObject();
        try {
            o.put("ok", ok);
            if (key != null) o.put(key, val);
        } catch (Exception ignored) { }
        return o;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH_BUDGET, "예산 알림", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("월 예산·항목 예산 사용률 알림");
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
    }

    private boolean notiListenerEnabled() {
        String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return flat != null && flat.contains(new ComponentName(this, NotiListener.class).flattenToString());
    }

    private Boolean biometricAvailable() {
        if (Build.VERSION.SDK_INT >= 29) {
            BiometricManager bm = getSystemService(BiometricManager.class);
            return bm != null && bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS;
        }
        if (Build.VERSION.SDK_INT >= 28) return getPackageManager().hasSystemFeature(PackageManager.FEATURE_FINGERPRINT);
        return false;
    }

    /** 문자함에서 기간 안의 결제·입출금 문자만 읽는다 (개인 문자는 걸러냄). */
    private void readInbox(String cb, long from, long to) {
        io.execute(() -> {
            JSONArray arr = new JSONArray();
            String[] cols = {Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.ADDRESS};
            try (Cursor c = getContentResolver().query(Telephony.Sms.Inbox.CONTENT_URI, cols,
                    Telephony.Sms.DATE + ">=? AND " + Telephony.Sms.DATE + "<=?",
                    new String[]{String.valueOf(from), String.valueOf(to)}, Telephony.Sms.DATE + " ASC")) {
                int scanned = 0;
                while (c != null && c.moveToNext() && arr.length() < 3000) {
                    scanned++;
                    String body = c.getString(0);
                    if (!Store.looksFinancial(body)) continue;
                    JSONObject o = new JSONObject();
                    o.put("text", body);
                    o.put("ts", c.getLong(1));
                    o.put("from", c.getString(2) == null ? "" : c.getString(2));
                    arr.put(o);
                }
                scanned += readMmsInbox(arr, from, to);
                JSONObject r = res(true, "msgs", arr);
                r.put("scanned", scanned);
                callback(cb, r);
            } catch (Exception e) {
                callback(cb, res(false, "error", String.valueOf(e.getMessage())));
            }
        });
    }

    /** 긴 문자(LMS)·MMS 받은편지함. 여러 줄짜리 카드 결제 문자([Web발신])는 SMS가 아니라 이쪽에 저장된다. 날짜는 초 단위. */
    private int readMmsInbox(JSONArray arr, long from, long to) {
        int scanned = 0;
        Uri inbox = Uri.parse("content://mms/inbox");
        try (Cursor m = getContentResolver().query(inbox, new String[]{"_id", "date"}, "date>=? AND date<=?",
                new String[]{String.valueOf(from / 1000), String.valueOf(to / 1000 + 1)}, "date ASC")) {
            while (m != null && m.moveToNext() && arr.length() < 3000) {
                scanned++;
                String body = mmsText(m.getString(0));
                if (!Store.looksFinancial(body)) continue;
                JSONObject o = new JSONObject();
                o.put("text", body);
                o.put("ts", m.getLong(1) * 1000L);
                o.put("from", "");
                o.put("mms", true);
                arr.put(o);
            }
        } catch (Exception ignored) {
            // MMS 저장소가 없거나 막힌 기기: SMS 결과만 사용
        }
        return scanned;
    }

    private String mmsText(String mid) {
        StringBuilder sb = new StringBuilder();
        try (Cursor p = getContentResolver().query(Uri.parse("content://mms/part"), new String[]{"_id", "ct", "text", "_data"},
                "mid=?", new String[]{mid}, null)) {
            while (p != null && p.moveToNext()) {
                if (!"text/plain".equals(p.getString(1))) continue;
                String t = p.getString(2);
                if (t == null && p.getString(3) != null) {
                    try (InputStream in = getContentResolver().openInputStream(Uri.parse("content://mms/part/" + p.getString(0)))) {
                        if (in != null) {
                            ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] buf = new byte[4096]; int n;
                            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                            t = bo.toString("UTF-8");
                        }
                    }
                }
                if (t != null) { if (sb.length() > 0) sb.append('\n'); sb.append(t); }
            }
        } catch (Exception ignored) { }
        return sb.toString();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        super.onRequestPermissionsResult(req, perms, results);
        if (req == REQ_PERM_SMS) {
            boolean ok = checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED;
            boolean blocked = !ok && !shouldShowRequestPermissionRationale(Manifest.permission.RECEIVE_SMS);
            js("App.onPerm('sms'," + ok + "," + blocked + ")");
            return;
        }
        if (req == REQ_PERM_READ && readCb != null) {
            String cb = readCb;
            readCb = null;
            boolean ok = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
            if (ok) readInbox(cb, readFrom, readTo);
            else callback(cb, res(false, "error", shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS) ? "denied" : "blocked"));
        }
    }

    private String displayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) { }
        return "";
    }

    /** 캡처 이미지들의 글자를 기기 안에서 인식 (ML Kit 한국어, 인터넷 불필요). 줄 단위 글자와 위치를 돌려준다. */
    private void recognize(String cb, List<Uri> uris) {
        if (recognizer == null) recognizer = TextRecognition.getClient(new KoreanTextRecognizerOptions.Builder().build());
        JSONArray images = new JSONArray();
        recognizeNext(cb, uris, 0, images);
    }

    private void recognizeNext(String cb, List<Uri> uris, int i, JSONArray images) {
        if (i >= uris.size()) { callback(cb, res(true, "images", images)); return; }
        InputImage img;
        try { img = InputImage.fromFilePath(this, uris.get(i)); }
        catch (Exception e) { recognizeNext(cb, uris, i + 1, images); return; }
        final InputImage image = img;
        recognizer.process(image).addOnSuccessListener(text -> {
            JSONArray lines = new JSONArray();
            try {
                for (Text.TextBlock b : text.getTextBlocks()) {
                    for (Text.Line l : b.getLines()) {
                        Rect r = l.getBoundingBox();
                        if (r == null) continue;
                        JSONObject o = new JSONObject();
                        o.put("text", l.getText());
                        o.put("x", r.left); o.put("y", r.top); o.put("w", r.width()); o.put("h", r.height());
                        lines.put(o);
                    }
                }
                JSONObject im = new JSONObject();
                im.put("lines", lines);
                im.put("width", image.getWidth());
                images.put(im);
            } catch (Exception ignored) { }
            recognizeNext(cb, uris, i + 1, images);
        }).addOnFailureListener(e -> recognizeNext(cb, uris, i + 1, images));
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req == REQ_IMAGES && imagesCb != null) {
            String cb = imagesCb; imagesCb = null;
            if (result != RESULT_OK || data == null) { callback(cb, res(false, "error", "cancel")); return; }
            List<Uri> uris = new ArrayList<>();
            if (data.getClipData() != null) for (int k = 0; k < data.getClipData().getItemCount(); k++) uris.add(data.getClipData().getItemAt(k).getUri());
            else if (data.getData() != null) uris.add(data.getData());
            if (uris.isEmpty()) { callback(cb, res(false, "error", "cancel")); return; }
            recognize(cb, uris.subList(0, Math.min(uris.size(), 20)));
            return;
        }
        if (req == REQ_OPEN_BYTES && bytesCb != null) {
            String cb = bytesCb; bytesCb = null;
            if (result != RESULT_OK || data == null || data.getData() == null) { callback(cb, res(false, "error", "cancel")); return; }
            final Uri uri = data.getData();
            io.execute(() -> {
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192]; int n;
                    while ((n = in.read(buf)) > 0) { bo.write(buf, 0, n); if (bo.size() > 20 * 1024 * 1024) throw new Exception("too large"); }
                    JSONObject r = res(true, "b64", Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP));
                    r.put("name", displayName(uri));
                    callback(cb, r);
                } catch (Exception e) { callback(cb, res(false, "error", String.valueOf(e.getMessage()))); }
            });
            return;
        }
        if (req == REQ_SAVE && saveCb != null) {
            final String cb = saveCb, b64 = saveB64;
            saveCb = null; saveB64 = null;
            if (result != RESULT_OK || data == null || data.getData() == null) { callback(cb, res(false, "error", "cancel")); return; }
            final Uri uri = data.getData();
            io.execute(() -> {
                try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                    out.write(Base64.decode(b64, Base64.DEFAULT));
                    callback(cb, res(true, null, null));
                } catch (Exception e) {
                    callback(cb, res(false, "error", String.valueOf(e.getMessage())));
                }
            });
        } else if (req == REQ_OPEN && openCb != null) {
            final String cb = openCb;
            openCb = null;
            if (result != RESULT_OK || data == null || data.getData() == null) { callback(cb, res(false, "error", "cancel")); return; }
            final Uri uri = data.getData();
            io.execute(() -> {
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        bo.write(buf, 0, n);
                        if (bo.size() > 30 * 1024 * 1024) throw new Exception("too large");
                    }
                    callback(cb, res(true, "text", bo.toString("UTF-8")));
                } catch (Exception e) {
                    callback(cb, res(false, "error", String.valueOf(e.getMessage())));
                }
            });
        }
    }

    /** JS에서 window.Native 로 호출하는 기능. */
    class Bridge {
        @JavascriptInterface
        public String load() { return Store.read(MainActivity.this, Store.DATA); }

        @JavascriptInterface
        public boolean save(String json) { return Store.write(MainActivity.this, Store.DATA, json); }

        @JavascriptInterface
        public String pullPending() { return Store.pullPending(MainActivity.this); }

        @JavascriptInterface
        public String launchAction() { String a = launchAction; launchAction = ""; return a; }

        @JavascriptInterface
        public void setDark(boolean dark) {
            main.post(() -> {
                Window w = getWindow();
                int bg = dark ? Color.parseColor("#141A16") : Color.parseColor("#EEF3EE");
                w.setStatusBarColor(bg);
                w.setNavigationBarColor(bg);
                View d = w.getDecorView();
                int f = d.getSystemUiVisibility();
                if (dark) f &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
                else f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                d.setSystemUiVisibility(f);
            });
        }

        @JavascriptInterface
        public String permStatus() {
            JSONObject o = new JSONObject();
            try {
                o.put("sms", checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED);
                o.put("read", checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED);
                o.put("noti", notiListenerEnabled());
                o.put("post", Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED);
                o.put("bio", biometricAvailable());
            } catch (Exception ignored) { }
            return o.toString();
        }

        @JavascriptInterface
        public void readSms(String cb, String from, String to) {
            main.post(() -> {
                long f = Long.parseLong(from), t = Long.parseLong(to);
                if (checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) { readInbox(cb, f, t); return; }
                readCb = cb; readFrom = f; readTo = t;
                requestPermissions(new String[]{Manifest.permission.READ_SMS}, REQ_PERM_READ);
            });
        }

        /** 내보내기 파일(CSV·엑셀)을 바이트 그대로 읽기. */
        @JavascriptInterface
        public void openFileBytes(String cb) {
            main.post(() -> {
                bytesCb = cb;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                try { startActivityForResult(i, REQ_OPEN_BYTES); }
                catch (Exception e) { bytesCb = null; callback(cb, res(false, "error", "no-picker")); }
            });
        }

        /** 캡처 이미지 선택(여러 장) 후 글자 인식. */
        @JavascriptInterface
        public void pickImagesOcr(String cb) {
            main.post(() -> {
                imagesCb = cb;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try { startActivityForResult(i, REQ_IMAGES); }
                catch (Exception e) { imagesCb = null; callback(cb, res(false, "error", "no-picker")); }
            });
        }

        @JavascriptInterface
        public void openAppSettings() {
            main.post(() -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
        }

        @JavascriptInterface
        public void requestSms() {
            // 받기·읽기를 한 번에 (같은 SMS 권한 그룹이라 대화상자 한 번)
            main.post(() -> requestPermissions(new String[]{Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS}, REQ_PERM_SMS));
        }

        @JavascriptInterface
        public void openNotiSettings() {
            main.post(() -> {
                try { startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); }
                catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            });
        }

        @JavascriptInterface
        public void notify(String title, String body) {
            main.post(() -> {
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_PERM_NOTI);
                    return;
                }
                Intent open = new Intent(MainActivity.this, MainActivity.class);
                PendingIntent pi = PendingIntent.getActivity(MainActivity.this, 3, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                Notification n = new Notification.Builder(MainActivity.this, CH_BUDGET)
                        .setSmallIcon(R.drawable.ic_launcher_fg)
                        .setContentTitle(title).setContentText(body)
                        .setStyle(new Notification.BigTextStyle().bigText(body))
                        .setAutoCancel(true).setContentIntent(pi).build();
                getSystemService(NotificationManager.class).notify((int) (System.currentTimeMillis() % 100000), n);
            });
        }

        @JavascriptInterface
        public String shortcut(String name) {
            ShortcutManager sm = getSystemService(ShortcutManager.class);
            if (sm == null || !sm.isRequestPinShortcutSupported()) return "unsupported";
            Intent i = new Intent(MainActivity.this, MainActivity.class).setAction(Intent.ACTION_MAIN);
            ShortcutInfo s = new ShortcutInfo.Builder(MainActivity.this, "custom-ledger-" + System.currentTimeMillis())
                    .setShortLabel(name).setLongLabel(name)
                    .setIcon(Icon.createWithResource(MainActivity.this, R.mipmap.ic_launcher))
                    .setIntent(i).build();
            return sm.requestPinShortcut(s, null) ? "ok" : "unsupported";
        }

        @JavascriptInterface
        public void widget(String json) {
            try {
                JSONObject o = new JSONObject(json);
                SharedPreferences.Editor e = getSharedPreferences(LedgerWidget.PREF, Context.MODE_PRIVATE).edit();
                Iterator<String> it = o.keys();
                while (it.hasNext()) { String k = it.next(); e.putString(k, o.optString(k)); }
                e.apply();
                LedgerWidget.refresh(MainActivity.this);
            } catch (Exception ignored) { }
        }

        @JavascriptInterface
        public void biometric(String cb, String title) {
            main.post(() -> {
                if (Build.VERSION.SDK_INT < 28 || !Boolean.TRUE.equals(biometricAvailable())) { callback(cb, res(false, "error", "unsupported")); return; }
                BiometricPrompt p = new BiometricPrompt.Builder(MainActivity.this)
                        .setTitle(title == null ? "가계부" : title)
                        .setNegativeButton("비밀번호 입력", getMainExecutor(), (d, w) -> callback(cb, res(false, "error", "cancel")))
                        .build();
                p.authenticate(new CancellationSignal(), getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) { callback(cb, res(true, null, null)); }
                    @Override public void onAuthenticationError(int code, CharSequence msg) { callback(cb, res(false, "error", String.valueOf(msg))); }
                });
            });
        }

        @JavascriptInterface
        public void saveFile(String cb, String name, String mimeType, String b64) {
            main.post(() -> {
                saveCb = cb; saveB64 = b64;
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(mimeType).putExtra(Intent.EXTRA_TITLE, name);
                try { startActivityForResult(i, REQ_SAVE); }
                catch (Exception e) { saveCb = null; callback(cb, res(false, "error", "no-picker")); }
            });
        }

        @JavascriptInterface
        public void openFile(String cb, String mimeType) {
            main.post(() -> {
                openCb = cb;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[]{mimeType, "text/plain", "application/octet-stream"});
                try { startActivityForResult(i, REQ_OPEN); }
                catch (Exception e) { openCb = null; callback(cb, res(false, "error", "no-picker")); }
            });
        }

        /** 증권사 조회 API 통신 (HTTPS만 허용). */
        @JavascriptInterface
        public void http(String cb, String method, String url, String headersJson, String body) {
            io.execute(() -> {
                HttpURLConnection c = null;
                try {
                    if (!url.startsWith("https://")) throw new Exception("https only");
                    c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(20000);
                    c.setRequestMethod(method);
                    JSONObject h = new JSONObject(headersJson == null ? "{}" : headersJson);
                    Iterator<String> it = h.keys();
                    while (it.hasNext()) { String k = it.next(); c.setRequestProperty(k, h.optString(k)); }
                    if (body != null && !body.isEmpty()) {
                        c.setDoOutput(true);
                        try (OutputStream out = c.getOutputStream()) { out.write(body.getBytes(StandardCharsets.UTF_8)); }
                    }
                    int code = c.getResponseCode();
                    InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    if (in != null) {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                        in.close();
                    }
                    JSONObject r = res(true, "status", code);
                    r.put("body", bo.toString("UTF-8"));
                    callback(cb, r);
                } catch (Exception e) {
                    callback(cb, res(false, "error", String.valueOf(e.getMessage())));
                } finally {
                    if (c != null) c.disconnect();
                }
            });
        }
    }
}
