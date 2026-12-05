package kr.weathermood.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * A short look at what 날씨라이브 does: a popup that plays the real live
 * effects one after another over the user's photo, a few seconds each, with
 * the effect's name. Shown once after the first install; it can be opened
 * again from the 날씨라이브 settings.
 */
final class EffectTour {
    private static final String[] EFFECTS = {"rain", "thunder", "snow", "cloud", "petals", "sun", "leaves"};
    private static final String[] NAMES = {"빗방울", "천둥번개", "함박눈", "흐림", "봄꽃", "맑음", "가을"};
    private static final String[] NOTES = {
            "비 오는 날, 창문에 빗방울이 흘러요",
            "번개가 치고 폭우가 쏟아져요",
            "눈 오는 날, 눈송이가 흩날려요",
            "흐린 날, 구름이 천천히 흘러가요",
            "봄날, 꽃잎이 바람에 날려요",
            "맑은 날, 햇살과 빛망울이 비쳐요",
            "가을날, 단풍잎과 은행잎이 떨어져요"};
    private static final long STEP_MS = 4500L;

    private EffectTour() {
    }

    /** Shows the tour once, the first time the app is used. */
    static void showOnce(Activity activity) {
        SharedPreferences prefs = Settings.get(activity);
        if (prefs.getBoolean("tourShown", false) || activity.isFinishing()) {
            return;
        }
        prefs.edit().putBoolean("tourShown", true).apply();
        show(activity);
    }

    static void show(final Activity activity) {
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF161B26);
        bg.setCornerRadius(dp(activity, 22));
        box.setBackground(bg);
        box.setPadding(dp(activity, 16), dp(activity, 18), dp(activity, 16), dp(activity, 12));

        TextView title = new TextView(activity);
        title.setText("날씨라이브 효과");
        title.setTextColor(0xFFF2F4F8);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        box.addView(title);
        TextView sub = new TextView(activity);
        sub.setText("홈·잠금화면 배경 위에서 날씨에 맞춰 움직여요");
        sub.setTextColor(0xFFA9B1C0);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setPadding(0, dp(activity, 2), 0, dp(activity, 12));
        box.addView(sub);

        // The live stage: the user's photo with the real effect over it.
        FrameLayout stage = new FrameLayout(activity);
        GradientDrawable stageBg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF39475E, 0xFF6C7A90, 0xFF9AA3AE});
        stageBg.setCornerRadius(dp(activity, 16));
        stage.setBackground(stageBg);
        stage.setClipToOutline(true);
        int stageH = Math.min(dp(activity, 420), (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.55f));
        box.addView(stage, new LinearLayout.LayoutParams(-1, stageH));
        final SharedPreferences prefs = Settings.get(activity);
        Bitmap photo = null;
        try {
            photo = BitmapFactory.decodeFile(MoodWallpaperService.photoFile(activity).getAbsolutePath());
        } catch (RuntimeException | OutOfMemoryError ignored) {
            photo = null;
        }
        if (photo != null) {
            ImageView image = new ImageView(activity);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setImageBitmap(photo);
            stage.addView(image, new FrameLayout.LayoutParams(-1, -1));
        }
        final EffectsView effects = new EffectsView(activity);
        effects.setForcedEffect(EFFECTS[0]);
        if (photo != null) {
            effects.renderer.setRainBackground(photo, prefs.getFloat("photoAnchorX", 0.5f), prefs.getFloat("photoAnchorY", 0.5f), prefs.getFloat("photoZoom", 1.0f));
        }
        stage.addView(effects, new FrameLayout.LayoutParams(-1, -1));
        // Name and note at the bottom of the stage.
        LinearLayout label = new LinearLayout(activity);
        label.setOrientation(LinearLayout.VERTICAL);
        label.setGravity(Gravity.BOTTOM);
        label.setPadding(dp(activity, 14), 0, dp(activity, 14), dp(activity, 12));
        GradientDrawable shade = new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0x99000000, 0x00000000});
        label.setBackground(shade);
        FrameLayout.LayoutParams labelLp = new FrameLayout.LayoutParams(-1, dp(activity, 96));
        labelLp.gravity = Gravity.BOTTOM;
        stage.addView(label, labelLp);
        final TextView name = new TextView(activity);
        name.setTextColor(Color.WHITE);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        name.setShadowLayer(dp(activity, 3), 0, dp(activity, 1), 0xFF000000);
        label.addView(name);
        final TextView note = new TextView(activity);
        note.setTextColor(0xFFE6E9EF);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        note.setShadowLayer(dp(activity, 3), 0, dp(activity, 1), 0xFF000000);
        label.addView(note);
        // Dots showing which effect of the set is playing.
        final LinearLayout dots = new LinearLayout(activity);
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, dp(activity, 10), 0, dp(activity, 2));
        for (int i = 0; i < EFFECTS.length; i++) {
            View dot = new View(activity);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(activity, 6), dp(activity, 6));
            lp.setMargins(dp(activity, 3), 0, dp(activity, 3), 0);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            dot.setBackground(d);
            dots.addView(dot, lp);
        }
        box.addView(dots);
        Button close = new Button(activity);
        close.setText("확인");
        close.setAllCaps(false);
        close.setTextColor(0xFF161B26);
        close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        GradientDrawable closeBg = new GradientDrawable();
        closeBg.setColor(0xFFF2C14E);
        closeBg.setCornerRadius(dp(activity, 14));
        close.setBackground(closeBg);
        close.setStateListAnimator(null);
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(-1, dp(activity, 46));
        closeLp.setMargins(0, dp(activity, 10), 0, 0);
        box.addView(close, closeLp);
        close.setOnClickListener(v -> dialog.dismiss());

        final Handler handler = new Handler(Looper.getMainLooper());
        final int[] step = {0};
        final Runnable next = new Runnable() {
            @Override
            public void run() {
                int k = step[0] % EFFECTS.length;
                effects.setForcedEffect(EFFECTS[k]);
                // Switch at once, so the picture matches the name shown.
                effects.renderer.settle();
                name.setText(NAMES[k]);
                note.setText(NOTES[k]);
                for (int i = 0; i < dots.getChildCount(); i++) {
                    ((GradientDrawable) dots.getChildAt(i).getBackground()).setColor(i == k ? 0xFFF2C14E : 0x40FFFFFF);
                }
                step[0]++;
                handler.postDelayed(this, STEP_MS);
            }
        };
        // Tapping the stage moves on to the next effect at once.
        stage.setOnClickListener(v -> {
            handler.removeCallbacks(next);
            next.run();
        });
        dialog.setContentView(box);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int w = Math.min(dp(activity, 400), (int) (activity.getResources().getDisplayMetrics().widthPixels * 0.9f));
            window.setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        final Bitmap shown = photo;
        dialog.setOnShowListener(d -> {
            effects.start();
            next.run();
        });
        dialog.setOnDismissListener(d -> {
            handler.removeCallbacks(next);
            effects.stop();
            effects.close();
            if (shown != null) {
                shown.recycle();
            }
        });
        dialog.show();
    }

    private static int dp(Activity a, float v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }
}
