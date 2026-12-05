package kr.weathermood.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Line icons of the bottom menu and the top bar, drawn on a 24-unit grid. */
final class NavIconView extends View {
    static final int TODAY = 0, WEEK = 1, MAP = 2, AIR = 3, MEDIA = 4, MENU = 5, PLUS = 6, PIN = 7, REFRESH = 8;
    private final int kind;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF oval = new RectF();

    NavIconView(Context context, int kind, int color) {
        super(context);
        this.kind = kind;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setColor(int color) {
        paint.setColor(color);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float s = Math.min(getWidth(), getHeight()) / 24f;
        canvas.save();
        canvas.translate((getWidth() - 24 * s) / 2, (getHeight() - 24 * s) / 2);
        canvas.scale(s, s);
        paint.setStrokeWidth(kind == PLUS ? 2.2f : 1.8f);
        path.reset();
        switch (kind) {
            case TODAY:
                canvas.drawCircle(12, 12, 8, paint);
                path.moveTo(12, 8);
                path.lineTo(12, 12);
                path.lineTo(15, 14);
                break;
            case WEEK:
                oval.set(4, 5, 20, 20);
                canvas.drawRoundRect(oval, 3, 3, paint);
                path.moveTo(4, 10);
                path.lineTo(20, 10);
                break;
            case MAP:
                path.moveTo(9, 4);
                path.lineTo(4, 6);
                path.lineTo(4, 20);
                path.lineTo(9, 18);
                path.lineTo(15, 20);
                path.lineTo(20, 18);
                path.lineTo(20, 4);
                path.lineTo(15, 6);
                path.close();
                path.moveTo(9, 4);
                path.lineTo(9, 18);
                path.moveTo(15, 6);
                path.lineTo(15, 20);
                break;
            case AIR:
                path.moveTo(4, 9);
                path.lineTo(15, 9);
                oval.set(12, 3, 18, 9);
                path.arcTo(oval, 90, -270);
                path.moveTo(4, 14);
                path.lineTo(19, 14);
                oval.set(16, 14, 22, 20);
                path.arcTo(oval, -90, 270);
                break;
            case MEDIA:
                canvas.drawCircle(12, 12, 8, paint);
                canvas.drawCircle(12, 12, 3, paint);
                path.moveTo(12, 12);
                path.lineTo(18, 7);
                break;
            case MENU:
                path.moveTo(4, 7);
                path.lineTo(20, 7);
                path.moveTo(4, 12);
                path.lineTo(20, 12);
                path.moveTo(4, 17);
                path.lineTo(14, 17);
                break;
            case PLUS:
                path.moveTo(12, 5);
                path.lineTo(12, 19);
                path.moveTo(5, 12);
                path.lineTo(19, 12);
                break;
            case PIN:
                paint.setStrokeWidth(2f);
                path.moveTo(12, 21);
                path.cubicTo(12, 21, 5, 14.8f, 5, 9.5f);
                oval.set(5, 2.5f, 19, 16.5f);
                path.arcTo(oval, 180, 180);
                path.cubicTo(19, 14.8f, 12, 21, 12, 21);
                canvas.drawCircle(12, 9.5f, 2.4f, paint);
                break;
            case REFRESH:
                // Circular arrow: an open ring with the arrowhead at its top-right end.
                paint.setStrokeWidth(2f);
                oval.set(4.5f, 4.5f, 19.5f, 19.5f);
                path.arcTo(oval, -75, -270, true);
                canvas.drawPath(path, paint);
                // Solid arrowhead at the ring's top-right end, pointing clockwise.
                path.reset();
                path.moveTo(19.0f, 7.4f);
                path.lineTo(13.4f, 7.6f);
                path.lineTo(16.6f, 2.4f);
                path.close();
                paint.setStyle(Paint.Style.FILL_AND_STROKE);
                paint.setStrokeWidth(1f);
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.STROKE);
                path.reset();
                break;
            default:
                break;
        }
        canvas.drawPath(path, paint);
        canvas.restore();
    }
}
