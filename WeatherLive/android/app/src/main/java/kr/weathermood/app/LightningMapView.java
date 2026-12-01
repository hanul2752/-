package kr.weathermood.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Lightning strikes of the last hour on the map, newer ones brighter. */
final class LightningMapView extends View {
    private final float d;
    private final List<double[][]> outline;
    private final Paint land = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private JSONArray strikes = new JSONArray();
    private long now = System.currentTimeMillis();

    LightningMapView(Context context) {
        super(context);
        d = context.getResources().getDisplayMetrics().density;
        outline = KoreaMap.outline(context);
        land.setColor(0x40FFFFFF);
        mark.setStrokeWidth(2 * d);
        mark.setStrokeCap(Paint.Cap.ROUND);
    }

    void setStrikes(JSONArray list, long at) {
        strikes = list == null ? new JSONArray() : list;
        now = at;
        invalidate();
    }

    /** Colour by age: under 10 minutes white-yellow, under 30 orange, older red. */
    static int color(long ageMs) {
        long min = ageMs / 60000;
        return min < 10 ? 0xFFFFF59A : min < 30 ? 0xFFFFB347 : 0xC0F0545A;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        KoreaMap map = new KoreaMap(getWidth(), getHeight());
        map.drawOutline(canvas, outline, land, path);
        float r = 4 * d;
        for (int i = 0; i < strikes.length(); i++) {
            JSONObject s = strikes.optJSONObject(i);
            if (s == null) {
                continue;
            }
            float[] xy = map.xy(s.optDouble("lon"), s.optDouble("lat"));
            float x = xy[0];
            float y = xy[1];
            if (x < 0 || y < 0 || x > getWidth() || y > getHeight()) {
                continue;
            }
            mark.setColor(color(now - s.optLong("t", now)));
            canvas.drawLine(x - r, y, x + r, y, mark);
            canvas.drawLine(x, y - r, x, y + r, mark);
        }
    }
}
