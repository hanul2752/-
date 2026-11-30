package kr.weathermood.app;

import android.graphics.Canvas;
import android.view.Surface;
import android.view.SurfaceHolder;

/* loaded from: classes.dex */
final class WallpaperCanvas {
    private boolean hardwareUsed;
    private boolean software;

    WallpaperCanvas() {
    }

    void reset() {
        this.hardwareUsed = false;
        this.software = false;
    }

    Canvas lock(SurfaceHolder surfaceHolder) {
        if (!this.software) {
            try {
                Canvas lockHardwareCanvas = surfaceHolder.lockHardwareCanvas();
                if (lockHardwareCanvas != null) {
                    this.hardwareUsed = true;
                }
                return lockHardwareCanvas;
            } catch (Surface.OutOfResourcesException | IllegalStateException | UnsupportedOperationException e) {
                if (this.hardwareUsed) {
                    return null;
                }
                this.software = true;
            }
        }
        return surfaceHolder.lockCanvas();
    }
}
