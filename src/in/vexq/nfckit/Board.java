package in.vexq.nfckit;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/** What a tile or a widget shows: glass buttons over waves, for one size. The picture is drawn here; the watch only shows it. */
final class Board {
    static final class Button {
        final Glass.Pane pane;
        final String go, says;

        Button(Glass.Pane pane, String go, String says) { this.pane = pane; this.go = go; this.says = says; }
    }

    private static final class Ink {
        final int icon, color;
        final String words;
        final float x, y, size;
        final int weight;
        final float room;

        Ink(int icon, String words, float x, float y, float size, int color, int weight, float room) {
            this.icon = icon; this.words = words; this.x = x; this.y = y; this.size = size; this.color = color; this.weight = weight; this.room = room;
        }
    }

    final int width, height;
    final List<Button> buttons = new ArrayList<>();
    private final List<Ink> inks = new ArrayList<>();
    private final Context context;
    private final Glass glass;
    private final int near, far;
    final String cardName;

    private Board(Context c, int width, int height) {
        context = c;
        this.width = width;
        this.height = height;
        Look look = Prefs.look(c);
        near = look.first;
        far = look.other;
        glass = new Glass(width, height, near, far);
        Store.Item mine = Store.myCard(c);
        cardName = mine == null ? null : mine.name;
    }

    /** Changes whenever the picture would. */
    static String version(Context c) {
        Store.Item mine = Store.myCard(c);
        return "8-" + Prefs.look(c).name() + "-" + (mine == null ? "none" : mine.id + "-" + mine.name.hashCode());
    }

    // The layouts

    /** The whole round screen. */
    static Board full(Context c, int size) {
        Board b = new Board(c, size, size);
        float s = size / 480f;
        b.waves(240 * s, 190 * s, 120 * s, 42 * s);
        b.main(Glass.Pane.circle(240 * s, 190 * s, 82 * s), Go.READ, "Read a tag");
        b.icon(R.drawable.ic_scan, 240 * s, 174 * s, 62 * s, Color.BLACK);
        b.words("Read", 240 * s, 224 * s, 27 * s, Color.BLACK, 700, 140 * s);
        b.side(Glass.Pane.circle(86 * s, 190 * s, 52 * s), Go.WRITE, "Write a tag", R.drawable.ic_write, "Write", 86 * s, 268 * s, s);
        b.side(Glass.Pane.circle(394 * s, 190 * s, 52 * s), Go.SHARE, "Simulate a tag", R.drawable.ic_waves, "Simulate", 394 * s, 268 * s, s);
        b.card(Glass.Pane.clear(102 * s, 312 * s, 378 * s, 414 * s, 51 * s), s);
        return b;
    }

    /** A wide block: one big button, and two at its end. */
    static Board large(Context c, int w, int h, float round) {
        Board b = new Board(c, w, h);
        float s = h / 333f, r = 122 * s, x = h / 2f, right = w - h / 2f + 66 * s;
        b.slab(round);
        b.waves(x, h / 2f, r + 40 * s, 42 * s);
        b.main(Glass.Pane.circle(x, h / 2f, r), Go.READ, "Read a tag");
        b.icon(R.drawable.ic_scan, x, h / 2f - 24 * s, 88 * s, Color.BLACK);
        b.words("Read", x, h / 2f + 52 * s, 34 * s, Color.BLACK, 700, r * 1.6f);
        b.pane(Glass.Pane.circle(right, h / 2f - 62 * s, 57 * s), Go.CARD, "My card");
        b.icon(R.drawable.ic_star, right, h / 2f - 62 * s, 48 * s, near(c));
        b.pane(Glass.Pane.circle(right, h / 2f + 62 * s, 57 * s), Go.WRITE, "Write a tag");
        b.icon(R.drawable.ic_write, right, h / 2f + 62 * s, 48 * s, Color.WHITE);
        return b;
    }

    /** A low strip: Read, and My card with its name. */
    static Board small(Context c, int w, int h, float round) {
        Board b = new Board(c, w, h);
        float s = h / 159f, r = 61 * s, x = Math.max(h / 2f, r + 10 * s);
        b.slab(round);
        b.waves(x, h / 2f, r + 34 * s, 40 * s);
        b.main(Glass.Pane.circle(x, h / 2f, r), Go.READ, "Read a tag");
        b.icon(R.drawable.ic_scan, x, h / 2f, 62 * s, Color.BLACK);
        b.card(Glass.Pane.clear(x + r + 16 * s, h / 2f - r, w - (h / 2f - r), h / 2f + r, r), s * 1.08f);
        return b;
    }

    /** The widget's strip: the tag shared most likely, one tap from being simulated. */
    static Board tag(Context c, int w, int h, float round, List<Store.Item> tags) {
        Board b = new Board(c, w, h);
        float s = h / 159f, r = 61 * s, x = Math.max(h / 2f, r + 10 * s);
        b.slab(round);
        b.waves(x, h / 2f, r + 34 * s, 40 * s);
        b.main(Glass.Pane.circle(x, h / 2f, r), Go.SHARE, "Simulate a tag");
        b.icon(R.drawable.ic_waves, x, h / 2f, 64 * s, Color.BLACK);
        b.tag(Glass.Pane.clear(x + r + 16 * s, h / 2f - r, w - (h / 2f - r), h / 2f + r, r), tags.isEmpty() ? null : tags.get(0), true, s * 1.08f);
        return b;
    }

    /** The widget's block: up to three saved tags to simulate, and Read where there is room left. */
    static Board tags(Context c, int w, int h, float round, List<Store.Item> tags) {
        Board b = new Board(c, w, h);
        float s = h / 333f, row = 88 * s, gap = (h - 3 * row) / 4;
        b.slab(round);
        b.waves(w / 2f, -30 * s, 70 * s, 46 * s);
        for (int i = 0; i < 3; i++) {
            float top = gap + i * (row + gap), in = (i == 1 ? 20 : 56) * s;
            Glass.Pane p = Glass.Pane.clear(in, top, w - in, top + row, row / 2);
            if (i < tags.size()) b.tag(p, tags.get(i), false, s);
            else if (i == tags.size()) {
                b.main(p, Go.READ, "Read a tag");
                b.icon(R.drawable.ic_scan, p.left + 48 * s, top + row / 2, 40 * s, Color.BLACK);
                b.words("Read a tag", -(p.left + 84 * s), top + row / 2, 28 * s, Color.BLACK, 700, p.right - p.left - 110 * s);
            } else {
                b.pane(p, Go.NEW, "New tag");
                b.icon(R.drawable.ic_new, p.left + 48 * s, top + row / 2, 40 * s, b.near);
                b.words("New tag", -(p.left + 84 * s), top + row / 2, 28 * s, Color.WHITE, 600, p.right - p.left - 110 * s);
            }
        }
        return b;
    }

    /** My card first, then the newest. Empty tags have nothing to simulate. */
    static List<Store.Item> saved(Context c) {
        List<Store.Item> out = new ArrayList<>();
        String mine = Prefs.myCard(c);
        for (Store.Item i : Store.all(c)) if (!Records.blank(i.ndef)) out.add(i.id.equals(mine) ? 0 : out.size(), i);
        return out;
    }

    /** One saved tag: its kind's picture and its name. */
    private void tag(Glass.Pane pane, Store.Item item, boolean twoLines, float s) {
        if (item == null) {
            pane(pane, Go.NEW, "New tag");
            icon(R.drawable.ic_new, pane.left + 42 * s, (pane.top + pane.bottom) / 2, 36 * s, near);
            words("New tag", -(pane.left + 70 * s), (pane.top + pane.bottom) / 2, 25 * s, Color.WHITE, 600, pane.right - pane.left - 90 * s);
            return;
        }
        Template kind = item.kind();
        float middle = (pane.top + pane.bottom) / 2, x = pane.left + (twoLines ? 40 : 48) * s, from = pane.left + (twoLines ? 66 : 84) * s, room = pane.right - 22 * s - from;
        pane(pane, Go.TAG + item.id, "Simulate " + item.name);
        boolean tight = twoLines && item.name.length() > 14; // the name needs the picture's place
        if (tight) { from = pane.left + 32 * s; room = pane.right - 22 * s - from; }
        else icon(kind == null ? R.drawable.ic_card : kind.icon, x, middle, (twoLines ? 36 : 40) * s, kind == null ? 0xFFC8C8CE : kind.color);
        if (twoLines) {
            // A long name goes on in the second line; under a short one there is room for its kind.
            String first = item.name, second = kind == null ? "Tag" : kind.label;
            int cut = Math.max(first.lastIndexOf('.'), first.lastIndexOf(' '));
            if (tight && cut > 3) { second = first.substring(cut).trim(); first = first.substring(0, cut); }
            words(first, -from, middle - 16 * s, 25 * s, Color.WHITE, 600, room);
            words(second, -from, middle + 16 * s, 21 * s, 0xFFC8C8CE, 500, room);
        } else words(item.name, -from, middle, 27 * s, Color.WHITE, 600, room);
    }

    private static int near(Context c) { return Prefs.look(c).first; }

    // Parts

    private void slab(float round) { glass.base = 0.065f; glass.round = Math.max(1, round); }

    private void waves(float x, float y, float first, float gap) { glass.x = x; glass.y = y; glass.first = first; glass.gap = gap; }

    private void pane(Glass.Pane pane, String go, String says) { buttons.add(new Button(pane, go, says)); }

    private void main(Glass.Pane pane, String go, String says) { pane(pane.tinted(near, far, 0.86f), go, says); }

    private void side(Glass.Pane pane, String go, String says, int icon, String name, float x, float y, float s) {
        pane(pane, go, says);
        icon(icon, (pane.left + pane.right) / 2, (pane.top + pane.bottom) / 2, 44 * s, Color.WHITE);
        words(name, x, y, 22 * s, 0xFFC8C8CE, 500, 130 * s);
    }

    private void card(Glass.Pane pane, float s) {
        pane(pane, Go.CARD, cardName == null ? "Choose My card" : "My card, " + cardName);
        float middle = (pane.top + pane.bottom) / 2, x = pane.left + 40 * s, from = pane.left + 66 * s, room = pane.right - 20 * s - from;
        icon(R.drawable.ic_star, x, middle, 36 * s, near);
        words("My card", -from, middle - 16 * s, 25 * s, Color.WHITE, 600, room);
        words(cardName == null ? "Tap to choose" : cardName, -from, middle + 16 * s, 21 * s, 0xFFC8C8CE, 500, room);
    }

    private void icon(int icon, float x, float y, float size, int color) { inks.add(new Ink(icon, null, x, y, size, color, 0, 0)); }

    /** Centred on x, or starting there when x is negative. */
    private void words(String words, float x, float y, float size, int color, int weight, float room) { inks.add(new Ink(0, words, x, y, size, color, weight, room)); }

    /** How far a wave gets before it has faded. */
    float reach() { return glass.first + glass.gap * 4.2f; }

    // Drawing

    byte[] picture(Glass.Layer layer) {
        Glass.Pane[] panes = new Glass.Pane[buttons.size()];
        for (int i = 0; i < panes.length; i++) panes[i] = buttons.get(i).pane;
        Bitmap b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        b.setPixels(glass.draw(layer, panes), 0, width, 0, 0, width, height);
        if (layer != Glass.Layer.BACK) {
            Canvas canvas = new Canvas(b);
            for (Ink i : inks) draw(canvas, i);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.WEBP_LOSSY, 94, out);
        b.recycle();
        return out.toByteArray();
    }

    private void draw(Canvas canvas, Ink i) {
        if (i.words == null) {
            Drawable d = context.getDrawable(i.icon).mutate();
            d.setTintList(ColorStateList.valueOf(i.color));
            d.setBounds(Math.round(i.x - i.size / 2), Math.round(i.y - i.size / 2), Math.round(i.x + i.size / 2), Math.round(i.y + i.size / 2));
            d.draw(canvas);
            return;
        }
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTypeface(Typeface.create(Typeface.create("sec", Typeface.NORMAL), i.weight, false));
        p.setColor(i.color);
        p.setTextSize(i.size);
        String s = i.words;
        while (p.measureText(s) > i.room && p.getTextSize() > i.size * 0.78f) p.setTextSize(p.getTextSize() - 0.5f);
        if (p.measureText(s) > i.room) {
            int n = s.length();
            while (n > 1 && p.measureText(s.substring(0, n).trim() + "…") > i.room) n--;
            s = s.substring(0, n).trim() + "…";
        }
        p.setTextAlign(i.x < 0 ? Paint.Align.LEFT : Paint.Align.CENTER);
        Paint.FontMetrics m = p.getFontMetrics();
        canvas.drawText(s, Math.abs(i.x), i.y - (m.ascent + m.descent) / 2, p);
    }
}
