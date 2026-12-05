package kr.weathermood.app;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TourPreviewTest {
    @Test
    public void tourOpensOnceAndCycles() throws Exception {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        EffectTour.showOnce(a);
        Dialog d = ShadowDialog.getLatestDialog();
        assertNotNull(d);
        assertTrue(d.isShowing());
        String out = System.getenv("TOUR_DIR");
        for (int i = 0; i < 3; i++) {
            ShadowLooper.idleMainLooper(4600, java.util.concurrent.TimeUnit.MILLISECONDS);
            if (out != null) {
                View v = d.getWindow().getDecorView();
                Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
                v.draw(new Canvas(b));
                try (FileOutputStream f = new FileOutputStream(new File(out, "tour" + i + ".png"))) {
                    b.compress(Bitmap.CompressFormat.PNG, 100, f);
                }
            }
        }
        // Shown only once.
        d.dismiss();
        EffectTour.showOnce(a);
        assertTrue(ShadowDialog.getLatestDialog() == d);
    }
}
