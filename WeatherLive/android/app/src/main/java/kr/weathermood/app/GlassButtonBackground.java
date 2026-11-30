package kr.weathermood.app;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;

/* loaded from: classes.dex */
final class GlassButtonBackground extends Drawable {
    private final boolean active;
    private final float density;
    private Shader gradient;
    private final Paint paint = new Paint(1);
    private final RectF face = new RectF();
    private final RectF base = new RectF();
    private final Path rimLight = new Path();

    static Drawable create(float f) {
        StateListDrawable stateListDrawable = new StateListDrawable();
        stateListDrawable.addState(new int[]{android.R.attr.state_activated}, new GlassButtonBackground(f, true));
        stateListDrawable.addState(new int[0], new GlassButtonBackground(f, false));
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(-1);
        gradientDrawable.setCornerRadius(f * 16.0f);
        return new RippleDrawable(ColorStateList.valueOf(950462168), stateListDrawable, gradientDrawable);
    }

    private GlassButtonBackground(float f, boolean z) {
        this.density = f;
        this.active = z;
    }

    @Override // android.graphics.drawable.Drawable
    protected void onBoundsChange(Rect rect) {
        super.onBoundsChange(rect);
        if (rect.isEmpty()) {
            return;
        }
        this.face.set(rect.left + (this.density / 2.0f), rect.top + (this.density / 2.0f), rect.right - (this.density / 2.0f), rect.bottom - (this.density * 3.0f));
        this.base.set(this.face);
        this.base.offset(0.0f, this.density * 2.0f);
        this.gradient = new LinearGradient(0.0f, this.face.top, 0.0f, this.face.bottom, this.active ? -13467263 : -13215890, this.active ? -14527404 : -15192769, Shader.TileMode.CLAMP);
        float f = this.face.left;
        float f2 = this.face.top;
        this.rimLight.reset();
        this.rimLight.moveTo((this.density * 5.0f) + f, (this.density * 12.0f) + f2);
        this.rimLight.quadTo((this.density * 9.0f) + f, (this.density * 4.0f) + f2, f + (this.density * 17.0f), (this.density * 4.0f) + f2);
        this.rimLight.lineTo(this.face.right - (this.density * 16.0f), f2 + (this.density * 4.0f));
    }

    @Override // android.graphics.drawable.Drawable
    public void draw(Canvas canvas) {
        if (this.gradient == null) {
            return;
        }
        float f = this.density * 16.0f;
        this.paint.setShader(null);
        this.paint.setStyle(Paint.Style.FILL);
        this.paint.setColor(this.active ? -15320002 : -15721172);
        canvas.drawRoundRect(this.base, f, f, this.paint);
        this.paint.setColor(-1);
        this.paint.setShader(this.gradient);
        canvas.drawRoundRect(this.face, f, f, this.paint);
        this.paint.setShader(null);
        this.paint.setStyle(Paint.Style.STROKE);
        this.paint.setStrokeWidth(this.density);
        this.paint.setColor(this.active ? -10242386 : -11307126);
        canvas.drawRoundRect(this.face, f, f, this.paint);
        this.paint.setStrokeCap(Paint.Cap.ROUND);
        this.paint.setColor(this.active ? -1718363954 : -1720083795);
        canvas.drawPath(this.rimLight, this.paint);
    }

    @Override // android.graphics.drawable.Drawable
    public void setAlpha(int i) {
    }

    @Override // android.graphics.drawable.Drawable
    public void setColorFilter(ColorFilter colorFilter) {
    }

    @Override // android.graphics.drawable.Drawable
    public int getOpacity() {
        return -3;
    }
}
