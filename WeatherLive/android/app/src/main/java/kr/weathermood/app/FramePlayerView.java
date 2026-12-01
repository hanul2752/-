package kr.weathermood.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Plays a list of image frames ({"url","time"}) like a short animation, with
 * play/pause and a slider. Images are cached on disk so a refresh only
 * downloads the new frames.
 */
final class FramePlayerView extends LinearLayout {
    private static final long STEP_MS = 600;
    private static final long HOLD_MS = 1800;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ImageView image;
    private final TextView label;
    private final SeekBar seek;
    private final Button play;
    private final String[] urls;
    private final String[] times;
    private final Bitmap[] bitmaps;
    private final File dir;
    private int index;
    private int loaded;
    private int failed;
    private boolean playing = true;
    /** Zoom (1 = fit) and pan in view pixels, kept while frames change. */
    private float zoom = 1f;
    private float panX;
    private float panY;
    private final Matrix matrix = new Matrix();
    private volatile boolean closed;
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!playing || closed) {
                return;
            }
            int next = nextLoaded(index);
            if (next >= 0) {
                show(next);
            }
            handler.postDelayed(this, index == urls.length - 1 ? HOLD_MS : STEP_MS);
        }
    };

    FramePlayerView(Context context, JSONArray frames, int textColor, int mutedColor) {
        super(context);
        setOrientation(VERTICAL);
        float d = context.getResources().getDisplayMetrics().density;
        int n = frames == null ? 0 : frames.length();
        urls = new String[n];
        times = new String[n];
        bitmaps = new Bitmap[n];
        for (int i = 0; i < n; i++) {
            JSONObject f = frames.optJSONObject(i);
            urls[i] = f == null ? "" : f.optString("url");
            times[i] = f == null ? "" : f.optString("time");
        }
        index = n - 1;
        dir = new File(context.getCacheDir(), "frames");

        image = new ImageView(context);
        image.setScaleType(ImageView.ScaleType.MATRIX);
        image.setAdjustViewBounds(false);
        image.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> applyMatrix());
        ScaleGestureDetector scaler = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector g) {
                zoomAt(g.getScaleFactor(), g.getFocusX(), g.getFocusY());
                return true;
            }
        });
        GestureDetector gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                if (zoom > 1f) {
                    panX -= dx;
                    panY -= dy;
                    applyMatrix();
                }
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (zoom > 1f) {
                    zoom = 1f;
                    panX = 0;
                    panY = 0;
                    applyMatrix();
                } else {
                    zoomAt(2.5f, e.getX(), e.getY());
                }
                return true;
            }
        });
        image.setOnTouchListener((v, e) -> {
            scaler.onTouchEvent(e);
            gestures.onTouchEvent(e);
            // Keep the page and tabs from taking the gesture while zoomed.
            v.getParent().requestDisallowInterceptTouchEvent(zoom > 1f || e.getPointerCount() > 1);
            return true;
        });
        addView(image, new LayoutParams(-1, 0, 1.0f));

        LinearLayout controls = new LinearLayout(context);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        play = new Button(context);
        play.setAllCaps(false);
        play.setTextColor(textColor);
        play.setTextSize(16);
        play.setBackgroundColor(0x00000000);
        play.setText("❚❚");
        play.setContentDescription("재생/일시정지");
        play.setOnClickListener(v -> setPlaying(!playing));
        controls.addView(play, new LayoutParams(Math.round(48 * d), Math.round(44 * d)));
        seek = new SeekBar(context);
        seek.setMax(Math.max(0, n - 1));
        seek.setProgress(Math.max(0, n - 1));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) {
                    setPlaying(false);
                    show(progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
            }
        });
        controls.addView(seek, new LayoutParams(0, -2, 1.0f));
        label = new TextView(context);
        label.setTextColor(mutedColor);
        label.setTextSize(13);
        label.setPadding(Math.round(6 * d), 0, Math.round(6 * d), 0);
        controls.addView(label, new LayoutParams(-2, -2));
        addView(controls, new LayoutParams(-1, -2));
        updateLabel();
        if (n > 0) {
            load();
        }
    }

    /** Scales by {@code factor} around a point of the view, between fit and 6x. */
    private void zoomAt(float factor, float fx, float fy) {
        float next = Math.max(1f, Math.min(6f, zoom * factor));
        float f = next / zoom;
        float cx = image.getWidth() / 2f;
        float cy = image.getHeight() / 2f;
        // Point under the finger stays put: centre-relative pan scales with the zoom.
        panX = (panX - (fx - cx)) * f + (fx - cx);
        panY = (panY - (fy - cy)) * f + (fy - cy);
        zoom = next;
        applyMatrix();
    }

    /** Fit-centre times the zoom, panned and clamped so the image stays on screen. */
    private void applyMatrix() {
        android.graphics.drawable.Drawable dr = image.getDrawable();
        int vw = image.getWidth();
        int vh = image.getHeight();
        if (dr == null || vw == 0 || vh == 0 || dr.getIntrinsicWidth() <= 0) {
            return;
        }
        float iw = dr.getIntrinsicWidth();
        float ih = dr.getIntrinsicHeight();
        float scale = Math.min(vw / iw, vh / ih) * zoom;
        float w = iw * scale;
        float h = ih * scale;
        float maxX = Math.max(0, (w - vw) / 2);
        float maxY = Math.max(0, (h - vh) / 2);
        panX = Math.max(-maxX, Math.min(maxX, panX));
        panY = Math.max(-maxY, Math.min(maxY, panY));
        matrix.setScale(scale, scale);
        matrix.postTranslate((vw - w) / 2 + panX, (vh - h) / 2 + panY);
        image.setImageMatrix(matrix);
    }

    private void setPlaying(boolean on) {
        playing = on;
        play.setText(on ? "❚❚" : "▶");
        handler.removeCallbacks(tick);
        if (on && isAttachedToWindow()) {
            handler.postDelayed(tick, STEP_MS);
        }
    }

    private int nextLoaded(int from) {
        for (int k = 1; k <= urls.length; k++) {
            int i = (from + k) % urls.length;
            if (bitmaps[i] != null) {
                return i;
            }
        }
        return -1;
    }

    private void show(int i) {
        index = i;
        seek.setProgress(i);
        if (bitmaps[i] != null) {
            image.setImageBitmap(bitmaps[i]);
            applyMatrix();
        }
        updateLabel();
    }

    private void updateLabel() {
        if (urls.length == 0) {
            label.setText("");
        } else if (loaded + failed < urls.length) {
            label.setText(times[index] + "  ·  불러오는 중 " + loaded + "/" + urls.length);
        } else {
            label.setText(times[index] + (failed > 0 ? "  ·  " + failed + "장 실패" : ""));
        }
    }

    /** Newest frame first so the latest image appears right away, then the rest in order. */
    private void load() {
        new Thread(() -> {
            Set<String> keep = new HashSet<>();
            for (String u : urls) {
                keep.add(name(u));
            }
            for (int k = 0; k < urls.length && !closed; k++) {
                int i = k == 0 ? urls.length - 1 : k - 1;
                Bitmap b = null;
                try {
                    b = decode(fetch(urls[i]));
                } catch (IOException | RuntimeException e) {
                    b = null;
                }
                final Bitmap bitmap = b;
                final int at = i;
                handler.post(() -> {
                    if (bitmap == null) {
                        failed++;
                    } else {
                        bitmaps[at] = bitmap;
                        loaded++;
                        if (at == index) {
                            image.setImageBitmap(bitmap);
                            applyMatrix();
                        }
                    }
                    updateLabel();
                });
            }
            prune(keep);
        }, "frames").start();
    }

    private static String name(String url) {
        return url.substring(url.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private File fetch(String url) throws IOException {
        File f = new File(dir, name(url));
        if (f.isFile() && f.length() > 0) {
            return f;
        }
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("cache");
        }
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        File tmp = new File(dir, f.getName() + ".part");
        try {
            c.setConnectTimeout(12000);
            c.setReadTimeout(30000);
            if (c.getResponseCode() != 200) {
                throw new IOException("HTTP " + c.getResponseCode());
            }
            try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buffer = new byte[65536];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
            }
            if (!tmp.renameTo(f)) {
                throw new IOException("cache");
            }
            return f;
        } finally {
            c.disconnect();
            tmp.delete();
        }
    }

    private Bitmap decode(File f) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inPreferredConfig = Bitmap.Config.RGB_565;
        Bitmap b = BitmapFactory.decodeFile(f.getPath(), o);
        if (b == null) {
            f.delete();
            throw new IOException("image");
        }
        return b;
    }

    /** Drops cached frames of this kind that are no longer in the list. */
    private void prune(Set<String> keep) {
        File[] files = dir.listFiles();
        if (files == null || urls.length == 0) {
            return;
        }
        String prefix = name(urls[0]).replaceAll("\\d{12}.*$", "");
        for (File f : files) {
            if (f.getName().startsWith(prefix) && !keep.contains(f.getName())) {
                f.delete();
            }
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        setPlaying(playing);
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    /** Stops loading; the bitmaps are released with the view. */
    void close() {
        closed = true;
        handler.removeCallbacks(tick);
    }
}
