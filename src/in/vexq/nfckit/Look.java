package in.vexq.nfckit;

import android.graphics.Color;

/** The colour pair the whole app is drawn in: the first for buttons and the dot, the second where waves fade out. */
enum Look {
    GREEN("Green", 0xFF30D158, 0xFF2FD5C8), BLUE("Blue", 0xFF4AA3FF, 0xFF7C6CFF), PURPLE("Purple", 0xFFC27BFF, 0xFF5E8BFF),
    PINK("Pink", 0xFFFF7AB6, 0xFFB46BFF), ORANGE("Orange", 0xFFFFA62B, 0xFFFF6B4A), WHITE("White", 0xFFF2F2F7, 0xFF8E9BB3);

    /** The chosen pair. Set when the app starts and in Settings. */
    static volatile int accent = 0xFF30D158, second = 0xFF2FD5C8;

    final String label;
    final int first, other;

    Look(String label, int first, int other) { this.label = label; this.first = first; this.other = other; }

    void use() { accent = first; second = other; }

    static int alpha(int color, float a) { return Color.argb(Math.round(255 * Math.max(0, Math.min(1, a))), Color.red(color), Color.green(color), Color.blue(color)); }

    static int blend(int a, int b, float p) {
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * p), Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * p),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * p));
    }
}
