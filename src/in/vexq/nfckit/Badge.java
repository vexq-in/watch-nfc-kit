package in.vexq.nfckit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.view.View;

/** The round mark that ends a job: a tick, or an exclamation mark. Drawn the same on the stage and on a page. */
class Badge extends View {
    /** Where the stage leaves it, measured from the middle in half screen widths. */
    static final float Y = -0.5f, R = 0.17f;

    private final Painter painter = new Painter();

    Badge(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        float r = Math.min(getWidth(), getHeight()) / 2f;
        painter.draw(canvas, getWidth() / 2f, getHeight() / 2f, r, Look.accent, true, 1);
    }

    static final class Painter {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path whole = new Path(), part = new Path();
        private final PathMeasure measure = new PathMeasure();

        void draw(Canvas canvas, float x, float y, float r, int color, boolean good, float drawn) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            canvas.drawCircle(x, y, r, paint);
            if (drawn <= 0) return;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(r * 0.17f);
            paint.setColor(good ? Color.BLACK : Color.WHITE);
            whole.rewind();
            if (good) {
                whole.moveTo(x - r * 0.40f, y + r * 0.03f);
                whole.lineTo(x - r * 0.11f, y + r * 0.32f);
                whole.lineTo(x + r * 0.42f, y - r * 0.27f);
            } else {
                whole.moveTo(x, y - r * 0.42f);
                whole.lineTo(x, y + r * 0.10f);
            }
            measure.setPath(whole, false);
            part.rewind();
            measure.getSegment(0, measure.getLength() * drawn, part, true);
            canvas.drawPath(part, paint);
            if (!good && drawn >= 1) canvas.drawPoint(x, y + r * 0.42f, paint);
        }
    }
}
