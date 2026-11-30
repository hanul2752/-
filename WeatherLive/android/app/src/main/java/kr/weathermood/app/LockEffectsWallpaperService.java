package kr.weathermood.app;

import android.content.Context;
import java.io.File;

/* loaded from: classes.dex */
public final class LockEffectsWallpaperService extends MoodWallpaperService {
    static File lockPhoto(Context context) {
        return new File(context.getFilesDir(), "lock-background.jpg");
    }

    @Override // kr.weathermood.app.MoodWallpaperService
    protected File backgroundFile() {
        return lockPhoto(this);
    }
}
