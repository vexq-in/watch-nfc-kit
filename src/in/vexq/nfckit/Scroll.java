package in.vexq.nfckit;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** A page for a round face: rows ease in one after another, and shrink a little towards the top and bottom. */
class Scroll extends ScrollView {
    private static final int RISE_MS = 320, STAGGER_MS = 38;
    final LinearLayout column;
    GlassBack glass;
    private float time = 1e6f;
    private ValueAnimator rise;

    Scroll(Context context) {
        super(context);
        column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setClipChildren(false);
        column.setClipToPadding(false);
        addView(column);
        setClipToPadding(false);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setVerticalScrollBarEnabled(false); // until the page is moved
    }

    /** Rows from this one on ease in; rows before it are simply there. */
    void enter(int first) { enter(first, 0); }

    void enter(int first, int wait) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        if (rise != null) rise.cancel();
        time = 0;
        int length = RISE_MS + STAGGER_MS * 8;
        rise = ValueAnimator.ofFloat(0, length).setDuration(length);
        rise.setStartDelay(wait);
        rise.setInterpolator(null);
        rise.addUpdateListener(a -> { time = (float) a.getAnimatedValue(); shape(first); });
        rise.start();
        shape(first);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        shape(0);
    }

    @Override protected void onScrollChanged(int l, int t, int oldl, int oldt) {
        super.onScrollChanged(l, t, oldl, oldt);
        if (glass != null) glass.scrolled(t);
        if (!isVerticalScrollBarEnabled()) setVerticalScrollBarEnabled(true);
        shape(0);
    }

    private int firstRising;

    private void shape(int first) {
        if (first > 0) firstRising = first;
        float half = getHeight() / 2f, density = getResources().getDisplayMetrics().density;
        if (half == 0) return;
        for (int i = 0; i < column.getChildCount(); i++) {
            View c = column.getChildAt(i);
            float edge = Math.abs(c.getTop() + c.getHeight() / 2f - getScrollY() - half) / half;
            float away = c.getHeight() > half ? 0 : Math.max(0, Math.min(1, (edge - 0.62f) / 0.5f));
            float up = i < firstRising ? 1 : Math.max(0, Math.min(1, (time - (i - firstRising) * STAGGER_MS) / RISE_MS));
            up = Screen.EASE.getInterpolation(up);
            c.setScaleX(1 - 0.14f * away);
            c.setScaleY(1 - 0.14f * away);
            c.setAlpha((1 - 0.55f * away) * up);
            c.setTranslationY((1 - up) * 16 * density);
        }
    }
}
