package in.vexq.nfckit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** The watch face from above: a bigger, greener dot means better contact. */
class SpotMap extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] contact;

    SpotMap(Context context, float[] contact) {
        super(context);
        this.contact = contact;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f, r = cy * 0.96f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(r * 0.035f);
        paint.setColor(Screen.LINE);
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.FILL);
        for (Spot s : Spot.values()) {
            float c = contact[s.ordinal()];
            paint.setColor(c > 0.02f ? Look.accent : Screen.LINE);
            canvas.drawCircle(cx + s.x * r * 0.9f, cy + s.y * r * 0.9f, r * (0.055f + 0.13f * c), paint);
        }
    }
}
