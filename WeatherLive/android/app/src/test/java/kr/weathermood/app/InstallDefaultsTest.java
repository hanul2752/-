package kr.weathermood.app;

import android.app.Application;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class InstallDefaultsTest {
    private Application installed(long first, long last) throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        PackageInfo info = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
        info.firstInstallTime = first;
        info.lastUpdateTime = last;
        shadowOf(app.getPackageManager()).installPackage(info);
        return app;
    }

    @Test
    public void freshInstallStartsRandom() throws Exception {
        Application app = installed(1000L, 1000L);
        Settings.applyInstallDefaults(app);
        SharedPreferences p = Settings.get(app);
        assertTrue(Settings.random(p));
        // Running again (later launches) must not reshuffle a mode the user picked.
        p.edit().putBoolean("auto", true).apply();
        Settings.applyInstallDefaults(app);
        assertFalse(Settings.random(p));
    }

    @Test
    public void updateKeepsUsersMode() throws Exception {
        Application app = installed(1000L, 5000L);
        Settings.applyInstallDefaults(app);
        assertFalse(Settings.random(Settings.get(app)));
    }
}
