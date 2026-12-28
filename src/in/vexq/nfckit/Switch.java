package in.vexq.nfckit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

/** A small on/off switch. The row it sits in is what gets tapped. */
class Switch extends View {
    boolean on;
    private float at;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    Switch(Context c, boolean on) { super(c); this.on = on; at = on ? 1 : 0; describe(); }

    void flip() {
        on = !on;
        describe();
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(at, on ? 1 : 0).setDuration(200);
        a.setInterpolator(Screen.EASE);
        a.addUpdateListener(v -> { at = (float) v.getAnimatedValue(); invalidate(); });
        a.start();
    }

    private void describe() { setContentDescription(on ? "on" : "off"); }

    @Override protected void onDraw(Canvas canvas) {
        float h = getHeight(), w = getWidth(), r = h / 2f;
        paint.setColor(Look.blend(Color.rgb(72, 72, 76), Look.accent, at));
        canvas.drawRoundRect(0, 0, w, h, r, r, paint);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(r + (w - h) * at, r, r * 0.8f, paint);
    }
}
