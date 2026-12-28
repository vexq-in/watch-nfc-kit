package in.vexq.nfckit;

import android.content.Context;

/** Places on the watch face where a tag can be held, and which one worked best. */
enum Spot {
    CENTER("centre", 0, 0), TOP("top edge", 0, -0.76f), RIGHT("right edge", 0.76f, 0), BOTTOM("bottom edge", 0, 0.76f), LEFT("left edge", -0.76f, 0);

    final String label;
    final float x, y; // from the middle, where 1 is the rim

    Spot(String label, float x, float y) { this.label = label; this.x = x; this.y = y; }

    /** The spot found by SpotActivity. Until that has run: the bottom edge, where the Galaxy Watch 7 has its antenna. */
    static Spot best(Context c) {
        String name = c.getSharedPreferences("spot", Context.MODE_PRIVATE).getString("best", null);
        return name == null ? BOTTOM : valueOf(name);
    }

    void setBest(Context c) { c.getSharedPreferences("spot", Context.MODE_PRIVATE).edit().putString("best", name()).apply(); }
}
