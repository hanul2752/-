package kr.weathermood.app;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Drawable;

/* loaded from: classes.dex */
public final class EffectIcon extends Drawable {
    private final String effect;
    private final Paint p = new Paint(3);
    private final Path path = new Path();
    private final int size;
    private int tint;

    public EffectIcon(String str, int i, int i2) {
        this.effect = str;
        this.tint = i;
        this.size = i2;
    }

    @Override // android.graphics.drawable.Drawable
    public void draw(Canvas canvas) {
        canvas.save();
        canvas.translate(getBounds().left, getBounds().top);
        canvas.scale(getBounds().width() / 32.0f, getBounds().height() / 32.0f);
        this.p.setColor(this.tint);
        this.p.setStyle(Paint.Style.STROKE);
        this.p.setStrokeWidth(1.7f);
        this.p.setStrokeCap(Paint.Cap.ROUND);
        this.p.setStrokeJoin(Paint.Join.ROUND);
        this.path.reset();
        String str = this.effect;
        switch (str) {
            case "cloud":
            case "rain":
            case "thunder":
                this.path.moveTo(7.0f, 21.0f);
                this.path.cubicTo(0.0f, 20.0f, 3.0f, 12.0f, 9.0f, 13.0f);
                this.path.cubicTo(9.0f, 3.0f, 23.0f, 3.0f, 24.0f, 13.0f);
                this.path.cubicTo(32.0f, 12.0f, 33.0f, 22.0f, 25.0f, 22.0f);
                this.path.lineTo(7.0f, 22.0f);
                canvas.drawPath(this.path, this.p);
                if (this.effect.equals("rain")) {
                    for (int i = 0; i < 3; i++) {
                        int x = i * 6;
                        canvas.drawLine(x + 10, 25.0f, x + 8, 29.0f, this.p);
                    }
                }
                if (this.effect.equals("thunder")) {
                    this.path.reset();
                    this.path.moveTo(18.0f, 19.0f);
                    this.path.lineTo(13.0f, 25.0f);
                    this.path.lineTo(18.0f, 25.0f);
                    this.path.lineTo(15.0f, 31.0f);
                    canvas.drawPath(this.path, this.p);
                }
                break;
            case "snow":
            case "frost":
                for (int i3 = 0; i3 < 6; i3++) {
                    canvas.save();
                    canvas.rotate(i3 * 60, 16.0f, 16.0f);
                    canvas.drawLine(16.0f, 16.0f, 16.0f, 4.0f, this.p);
                    canvas.drawLine(16.0f, 8.0f, 12.0f, 5.0f, this.p);
                    canvas.drawLine(16.0f, 8.0f, 20.0f, 5.0f, this.p);
                    canvas.restore();
                }
                break;
            case "sun":
                canvas.drawCircle(16.0f, 16.0f, 5.4f, this.p);
                for (int i2 = 0; i2 < 8; i2++) {
                    double d = (i2 * 3.141592653589793d) / 4.0d;
                    canvas.drawLine((((float) Math.cos(d)) * 9.0f) + 16.0f, (((float) Math.sin(d)) * 9.0f) + 16.0f, (((float) Math.cos(d)) * 12.0f) + 16.0f, (((float) Math.sin(d)) * 12.0f) + 16.0f, this.p);
                }
                break;
            case "petals":
                for (int i = 0; i < 5; i++) {
                    canvas.save();
                    canvas.rotate(i * 72, 16.0f, 16.0f);
                    canvas.drawOval(12.0f, 3.0f, 20.0f, 16.0f, this.p);
                    canvas.restore();
                }
                canvas.drawCircle(16.0f, 16.0f, 2.0f, this.p);
                break;
            case "leaves":
                this.path.moveTo(16.0f, 3.0f);
                this.path.lineTo(20.0f, 11.0f);
                this.path.lineTo(25.0f, 8.0f);
                this.path.lineTo(24.0f, 15.0f);
                this.path.lineTo(30.0f, 15.0f);
                this.path.lineTo(24.0f, 22.0f);
                this.path.lineTo(26.0f, 24.0f);
                this.path.lineTo(16.0f, 23.0f);
                this.path.lineTo(6.0f, 24.0f);
                this.path.lineTo(8.0f, 22.0f);
                this.path.lineTo(2.0f, 15.0f);
                this.path.lineTo(8.0f, 15.0f);
                this.path.lineTo(7.0f, 8.0f);
                this.path.lineTo(12.0f, 11.0f);
                this.path.close();
                this.path.moveTo(16.0f, 29.0f);
                this.path.lineTo(16.0f, 23.0f);
                this.path.lineTo(16.0f, 12.0f);
                canvas.drawPath(this.path, this.p);
                break;
            default:
                break;
        }
        canvas.restore();
    }

    @Override // android.graphics.drawable.Drawable
    public int getIntrinsicHeight() {
        return this.size;
    }

    @Override // android.graphics.drawable.Drawable
    public int getIntrinsicWidth() {
        return this.size;
    }

    @Override // android.graphics.drawable.Drawable
    public int getOpacity() {
        return -3;
    }

    @Override // android.graphics.drawable.Drawable
    public void setAlpha(int i) {
        this.p.setAlpha(i);
    }

    @Override // android.graphics.drawable.Drawable
    public void setColorFilter(ColorFilter colorFilter) {
        this.p.setColorFilter(colorFilter);
    }
}
