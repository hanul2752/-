package kr.weathermood.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/* loaded from: classes.dex */
public final class PhotoPositionView extends View {
    private float anchorX;
    private float anchorY;
    private final RectF bounds;
    private boolean draft;
    private boolean dragging;
    private float lastX;
    private float lastY;
    private final Paint paint;
    private Bitmap photo;
    private float zoom;
    /** Two-finger zoom; the activity's zoom slider follows it through zoomListener. */
    private final android.view.ScaleGestureDetector scaler;
    private final android.view.GestureDetector taps;
    private Runnable zoomListener;

    void setZoomListener(Runnable listener) {
        this.zoomListener = listener;
    }

    void useDraft(float f, float f2, float f3) {
        this.draft = true;
        this.anchorX = f;
        this.anchorY = f2;
        this.zoom = PhotoFraming.zoom(f3);
        invalidate();
    }

    float anchorX() {
        return this.anchorX;
    }

    float anchorY() {
        return this.anchorY;
    }

    float zoom() {
        return this.zoom;
    }

    void setZoom(float f) {
        this.zoom = PhotoFraming.zoom(f);
        invalidate();
    }

    void center() {
        this.anchorY = 0.5f;
        this.anchorX = 0.5f;
        invalidate();
    }

    private float x(SharedPreferences sharedPreferences) {
        return this.draft ? this.anchorX : sharedPreferences.getFloat("photoAnchorX", 0.5f);
    }

    private float y(SharedPreferences sharedPreferences) {
        return this.draft ? this.anchorY : sharedPreferences.getFloat("photoAnchorY", 0.5f);
    }

    private float z(SharedPreferences sharedPreferences) {
        return this.draft ? this.zoom : sharedPreferences.getFloat("photoZoom", 1.0f);
    }

    public PhotoPositionView(Context context) {
        super(context);
        this.anchorX = 0.5f;
        this.anchorY = 0.5f;
        this.zoom = 1.0f;
        this.paint = new Paint(3);
        this.bounds = new RectF();
        setContentDescription("배경사진 위치 조정. 끌어서 위치, 두 손가락으로 확대, 두 번 누르면 원래대로.");
        setClickable(true);
        // Double tap: back to the original size, centred.
        this.taps = new android.view.GestureDetector(context, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                SharedPreferences prefs = Settings.get(getContext());
                if (PhotoPositionView.this.draft) {
                    PhotoPositionView.this.zoom = 1.0f;
                    PhotoPositionView.this.anchorX = 0.5f;
                    PhotoPositionView.this.anchorY = 0.5f;
                } else {
                    prefs.edit().putFloat("photoZoom", 1.0f).putFloat("photoAnchorX", 0.5f).putFloat("photoAnchorY", 0.5f).apply();
                }
                invalidate();
                if (PhotoPositionView.this.zoomListener != null) {
                    PhotoPositionView.this.zoomListener.run();
                }
                return true;
            }
        });
        this.scaler = new android.view.ScaleGestureDetector(context, new android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(android.view.ScaleGestureDetector detector) {
                SharedPreferences prefs = Settings.get(getContext());
                float next = PhotoFraming.zoom(z(prefs) * detector.getScaleFactor());
                if (PhotoPositionView.this.draft) {
                    PhotoPositionView.this.zoom = next;
                } else {
                    prefs.edit().putFloat("photoZoom", next).apply();
                }
                invalidate();
                if (PhotoPositionView.this.zoomListener != null) {
                    PhotoPositionView.this.zoomListener.run();
                }
                return true;
            }
        });
    }

    void setPhoto(Bitmap bitmap) {
        Bitmap bitmap2 = this.photo;
        this.photo = bitmap;
        if (bitmap2 != null && bitmap2 != bitmap) {
            bitmap2.recycle();
        }
        invalidate();
    }

    void close() {
        setPhoto(null);
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(-15260883);
        if (this.photo == null || this.photo.isRecycled()) {
            return;
        }
        SharedPreferences sharedPreferences = Settings.get(getContext());
        float width = this.photo.getWidth();
        float height = this.photo.getHeight();
        float scale = PhotoFraming.scale(width, height, getWidth(), getHeight(), z(sharedPreferences));
        float left = PhotoFraming.left(width, height, getWidth(), getHeight(), x(sharedPreferences), z(sharedPreferences));
        float pVar = PhotoFraming.top(width, height, getWidth(), getHeight(), y(sharedPreferences), z(sharedPreferences));
        this.bounds.set(left, pVar, (width * scale) + left, (height * scale) + pVar);
        canvas.drawBitmap(this.photo, (Rect) null, this.bounds, this.paint);
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent motionEvent) {
        if (this.photo == null || this.photo.isRecycled()) {
            return false;
        }
        this.taps.onTouchEvent(motionEvent);
        this.scaler.onTouchEvent(motionEvent);
        if (motionEvent.getPointerCount() > 1 || this.scaler.isInProgress()) {
            // Pinching: no dragging until a single finger moves again from a fresh point.
            this.dragging = false;
            getParent().requestDisallowInterceptTouchEvent(true);
            return true;
        }
        if (motionEvent.getActionMasked() == MotionEvent.ACTION_MOVE && !this.dragging) {
            this.dragging = true;
            this.lastX = motionEvent.getX();
            this.lastY = motionEvent.getY();
            return true;
        }
        switch (motionEvent.getActionMasked()) {
            case LeafMix.MAPLE /* 0 */:
                this.dragging = true;
                this.lastX = motionEvent.getX();
                this.lastY = motionEvent.getY();
                getParent().requestDisallowInterceptTouchEvent(true);
                break;
            case LeafMix.GINKGO /* 1 */:
                this.dragging = false;
                getParent().requestDisallowInterceptTouchEvent(false);
                performClick();
                break;
            case LeafMix.OVAL /* 2 */:
                if (this.dragging) {
                    SharedPreferences sharedPreferences = Settings.get(getContext());
                    float scale = PhotoFraming.scale(this.photo.getWidth(), this.photo.getHeight(), getWidth(), getHeight(), z(sharedPreferences));
                    float drag = PhotoFraming.drag(x(sharedPreferences), motionEvent.getX() - this.lastX, (this.photo.getWidth() * scale) - getWidth());
                    float drag2 = PhotoFraming.drag(y(sharedPreferences), motionEvent.getY() - this.lastY, (this.photo.getHeight() * scale) - getHeight());
                    if (this.draft) {
                        this.anchorX = drag;
                        this.anchorY = drag2;
                    } else {
                        sharedPreferences.edit().putFloat("photoAnchorX", drag).putFloat("photoAnchorY", drag2).apply();
                    }
                    this.lastX = motionEvent.getX();
                    this.lastY = motionEvent.getY();
                    invalidate();
                    break;
                }
                break;
            case 3:
                this.dragging = false;
                getParent().requestDisallowInterceptTouchEvent(false);
                break;
        }
        return true;
    }

    @Override // android.view.View
    public boolean performClick() {
        super.performClick();
        return true;
    }
}
