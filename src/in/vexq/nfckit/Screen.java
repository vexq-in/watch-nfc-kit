package in.vexq.nfckit;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The shared look: liquid glass over radio waves, the watch's own typeface, and short movements that explain something. */
abstract class Screen extends Activity {
    static final int RED = Color.rgb(255, 69, 58), GREY = Color.rgb(152, 152, 159),
            CARD = Color.rgb(28, 28, 30), LINE = Color.rgb(44, 44, 46);
    /** How much of a coloured button is its own colour; the rest is what shines through. */
    static final float SOLID = 0.86f;
    static final Interpolator EASE = new PathInterpolator(0.2f, 0, 0, 1);
    private static final String FROM_X = "fromX", FROM_Y = "fromY", FROM_R = "fromR", FROM_COLOR = "fromColor";
    private static final Typeface FACE = Typeface.create("sec", Typeface.NORMAL);

    LinearLayout column;
    Scroll scroll;
    GlassBack glass;
    private FrameLayout root;
    private Stage stage;
    private FrameLayout leaving;

    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    int width() { return getResources().getDisplayMetrics().widthPixels; }

    FrameLayout root() {
        if (root == null) { root = new FrameLayout(this); setContentView(root); }
        return root;
    }

    // Pages

    /** A scrolling page. The bezel scrolls it. */
    void page() {
        dropStage();
        root().removeAllViews();
        addPage();
    }

    private void addPage() {
        glass = new GlassBack(this);
        scroll = new Scroll(this);
        scroll.glass = glass;
        column = scroll.column;
        column.setPadding(dp(12), dp(30), dp(12), dp(52));
        root().addView(glass, new FrameLayout.LayoutParams(-1, -1));
        root().addView(scroll);
        scroll.requestFocus();
    }

    TextView label(String value, float sp, int color, int weight) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(FACE, weight, false));
        t.setGravity(Gravity.CENTER);
        return t;
    }

    TextView text(String value, float sp, int color, int weight) {
        TextView t = label(value, sp, color, weight);
        t.setPadding(dp(12), 0, dp(12), 0);
        column.addView(t, new LinearLayout.LayoutParams(-1, -2));
        return t;
    }

    void heading(String value) {
        TextView t = text(value, 15, Color.WHITE, 600);
        t.setPadding(dp(24), 0, dp(24), dp(8));
        t.setAccessibilityHeading(true);
    }

    /** One line if it can be, a little smaller if it must be, two lines at the most. */
    void fit(TextView t, String value, float largest, float smallest, int room) {
        float sp = largest;
        for (; sp > smallest; sp -= 0.5f) {
            t.setTextSize(sp);
            if (t.getPaint().measureText(value) <= room) break;
        }
        t.setTextSize(sp);
        t.setMaxLines(3);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setText(value);
    }

    private GradientDrawable shape(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    /** Glass under a view: clear, or coloured from one side to the other. Null where the page has none; the view then gets a plain background. */
    GlassBack.Pane glass(View v, float radius, int from, int to, float tint) {
        if (GlassBack.LIVE && scroll != null) return glass.add(v, radius, from, to, tint);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, tint > 0 ? new int[] {from, to} : new int[] {Color.argb(46, 255, 255, 255), Color.argb(24, 255, 255, 255)});
        g.setCornerRadius(radius);
        g.setStroke(Math.max(1, dp(0.7f)), Color.argb(tint > 0 ? 110 : 80, 255, 255, 255));
        v.setBackground(g);
        return null;
    }

    /** Presses in under the finger, the way the watch's own buttons do. */
    private GlassBack.Pane pressable(View v, float radius, int from, int to, float tint, Runnable run) {
        GlassBack.Pane pane = glass(v, radius, from, to, tint);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(Color.argb(40, 255, 255, 255)), v.getBackground(), shape(Color.WHITE, radius)));
        v.setOnTouchListener((view, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) view.animate().scaleX(0.94f).scaleY(0.94f).setDuration(90);
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) view.animate().scaleX(1).scaleY(1).setDuration(220).setInterpolator(EASE);
            return false;
        });
        v.setOnClickListener(view -> run.run());
        return pane;
    }

    TextView pill(String value, boolean main, Runnable run) {
        TextView b = label(value, 15, main ? Color.BLACK : Color.WHITE, 600);
        b.setPadding(dp(22), 0, dp(22), 0);
        b.setMinimumWidth(dp(96));
        pressable(b, dp(24), Look.accent, Look.second, main ? SOLID : 0, run);
        return b;
    }

    ImageView icon(int drawable, int color) {
        ImageView i = new ImageView(this);
        i.setImageResource(drawable);
        i.setImageTintList(ColorStateList.valueOf(color));
        return i;
    }

    /** A full-width row: icon, name, and a second line or a number when there is one. */
    TextView card(int drawable, String name, String detail, String number, Runnable run) { return card(drawable, Look.accent, name, detail, number, run); }

    TextView card(int drawable, int color, String name, String detail, String number, Runnable run) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(6), dp(16), dp(6));
        row.setMinimumHeight(dp(52));
        row.addView(icon(drawable, color), new LinearLayout.LayoutParams(dp(22), dp(22)));
        LinearLayout lines = new LinearLayout(this);
        lines.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(0, -2, 1);
        middle.leftMargin = dp(12);
        TextView top = label(name, 15, Color.WHITE, 500);
        fit(top, name, 15, 12.5f, width() - dp(number == null ? 92 : 116));
        top.setGravity(Gravity.START);
        top.setSingleLine(true);
        top.setEllipsize(TextUtils.TruncateAt.END);
        lines.addView(top);
        if (detail != null) {
            TextView under = label(detail, 12, GREY, 400);
            under.setGravity(Gravity.START);
            under.setSingleLine(true);
            under.setEllipsize(TextUtils.TruncateAt.END);
            lines.addView(under);
        }
        row.addView(lines, middle);
        if (number != null) row.addView(label(number, 15, GREY, 500));
        row.setTag(pressable(row, dp(26), 0, 0, 0, run));
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-1, -2);
        at.topMargin = dp(5);
        column.addView(row, at);
        return top;
    }

    LinearLayout roundRow() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        row.setClipChildren(false);
        column.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    void space(int dp) { column.addView(new View(this), new LinearLayout.LayoutParams(1, dp(dp))); }

    /** A row with a switch at its end. */
    void toggle(int drawable, String name, String detail, boolean on, java.util.function.Consumer<Boolean> changed) {
        Switch knob = new Switch(this, on);
        TextView top = card(drawable, name, detail, null, () -> { knob.flip(); buzz(true); changed.accept(knob.on); });
        ((ViewGroup) top.getParent().getParent()).addView(knob, new LinearLayout.LayoutParams(dp(34), dp(20)));
        top.setTextSize(14);
    }

    /** A small heading above a group of rows. */
    void section(String name) {
        TextView t = text(name, 12, GREY, 500);
        t.setGravity(Gravity.START);
        t.setPadding(dp(20), dp(14), dp(20), dp(1));
    }

    /** The row that stands out: the app's two colours, running into each other. */
    void hero(int drawable, String name, String detail, Tapped tapped) {
        View[] row = new View[1];
        TextView top = card(drawable, Color.BLACK, name, detail, null, () -> tapped.on(row[0]));
        row[0] = (View) top.getParent().getParent();
        GlassBack.Pane pane = (GlassBack.Pane) row[0].getTag();
        if (pane == null) glass(row[0], dp(26), Look.accent, Look.second, SOLID);
        else { pane.from = Look.accent; pane.to = Look.second; pane.tint = SOLID; }
        LinearLayout lines = (LinearLayout) top.getParent();
        for (int i = 0; i < lines.getChildCount(); i++) ((TextView) lines.getChildAt(i)).setTextColor(i == 0 ? Color.BLACK : Color.argb(170, 0, 0, 0));
    }

    /** Round buttons, three in a row, each in its own colour. */
    final class Grid {
        private LinearLayout row;

        Grid add(int drawable, int color, String name, Tapped tapped) {
            if (row == null || row.getChildCount() == 3) {
                row = roundRow();
                ((LinearLayout.LayoutParams) row.getLayoutParams()).topMargin = dp(6);
            }
            round(row, drawable, name, color, color, 0.24f, color, Color.rgb(200, 200, 206), tapped);
            return this;
        }
    }

    /** A short message that comes up over the page and leaves by itself. */
    void note(String words) {
        if (isFinishing() || isDestroyed()) return;
        TextView t = label(words, 13, Color.WHITE, 500);
        t.setBackground(shape(Color.rgb(58, 58, 60), dp(18)));
        t.setPadding(dp(16), dp(8), dp(16), dp(8));
        FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        at.bottomMargin = dp(34);
        root().addView(t, at);
        t.setAlpha(0);
        t.setTranslationY(dp(24));
        t.animate().alpha(1).translationY(0).setDuration(260).setInterpolator(EASE);
        t.postDelayed(() -> t.animate().alpha(0).translationY(dp(16)).setStartDelay(0).setDuration(200).withEndAction(() -> root().removeView(t)), 2200);
    }

    interface Tapped { void on(View button); }

    /** A round button with its name underneath. */
    void round(LinearLayout row, int drawable, String name, boolean main, Tapped tapped) {
        round(row, drawable, name, Look.accent, Look.second, main ? SOLID : 0, main ? Color.BLACK : Color.WHITE, main ? Color.WHITE : GREY, tapped);
    }

    void round(LinearLayout row, int drawable, String name, int from, int to, float tint, int front, int words, Tapped tapped) {
        LinearLayout both = new LinearLayout(this);
        both.setOrientation(LinearLayout.VERTICAL);
        both.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView b = icon(drawable, front);
        b.setPadding(dp(16), dp(16), dp(16), dp(16));
        b.setContentDescription(name);
        pressable(b, dp(30), from, to, tint, () -> tapped.on(b));
        both.addView(b, new LinearLayout.LayoutParams(dp(58), dp(58)));
        TextView t = label(name, 12, words, 500);
        t.setSingleLine(true);
        t.setPadding(0, dp(4), 0, 0);
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        both.addView(t);
        row.addView(both, new LinearLayout.LayoutParams(dp(66), -2));
    }

    /** Facts in one card, each with its name above it; raw memory below in a fixed-width face. */
    void facts(String details) {
        String[] parts = details.split("\n\nMemory\n", 2);
        if (parts[0].isEmpty()) return;
        LinearLayout box = box();
        for (String line : parts[0].split("\n")) {
            int colon = line.indexOf(": ");
            if (colon <= 0) continue;
            TextView name = label(line.substring(0, colon), 11, GREY, 400), value = label(line.substring(colon + 2), 14, Color.WHITE, 400);
            name.setGravity(Gravity.START);
            value.setGravity(Gravity.START);
            value.setPadding(0, 0, 0, dp(7));
            box.addView(name);
            box.addView(value);
        }
        if (parts.length > 1) memory(parts[1]);
    }

    /** Hundreds of numbers, so they stay folded away until the row is tapped. */
    private void memory(String lines) {
        LinearLayout mine = column, holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.VERTICAL);
        card(R.drawable.ic_many, "Memory", null, String.valueOf(lines.split("\n").length), () -> {
            if (holder.getChildCount() > 0) { holder.removeAllViews(); return; }
            LinearLayout back = column;
            column = holder;
            TextView raw = label(rows(lines), 10, Color.rgb(209, 209, 214), 400);
            raw.setTypeface(Typeface.MONOSPACE);
            raw.setGravity(Gravity.START);
            raw.setLineSpacing(0, 1.2f);
            LinearLayout box = box();
            box.addView(raw);
            column = back;
            box.setAlpha(0);
            box.setTranslationY(-dp(10));
            box.animate().alpha(1).translationY(0).setDuration(260).setInterpolator(EASE);
        });
        mine.addView(holder, new LinearLayout.LayoutParams(-1, -2));
    }

    /** At most eight bytes on a line, lined up under each other. */
    private static String rows(String lines) {
        StringBuilder out = new StringBuilder();
        for (String line : lines.split("\n")) {
            String name = line.substring(0, Math.min(4, line.length())), bytes = line.substring(name.length());
            for (int i = 0; i < bytes.length(); i += 24) {
                out.append(out.length() > 0 ? "\n" : "").append(i == 0 ? name : "    ").append(bytes.substring(i, Math.min(bytes.length(), i + 24)).trim());
            }
        }
        return out.toString();
    }

    private LinearLayout box() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(6));
        glass(box, dp(22), 0, 0, 0);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-1, -2);
        at.topMargin = dp(8);
        column.addView(box, at);
        return box;
    }

    // The stage

    void stage(StageView.Mode mode, String title, String message) { stage(mode, title, message, null, null); }

    void stage(StageView.Mode mode, String title, String message, String button, Runnable run) { stage(mode, Spot.best(this), title, message, button, run); }

    void stage(StageView.Mode mode, Spot spot, String title, String message, String button, Runnable run) {
        openStage().show(mode, spot, title, message, button, run);
    }

    Stage openStage() {
        if (stage == null) {
            root().removeAllViews();
            scroll = null;
            stage = new Stage(this);
            Intent i = getIntent();
            if (i.hasExtra(FROM_R)) {
                float half = width() / 2f;
                stage.art.startFrom(i.getFloatExtra(FROM_X, half) - half, i.getFloatExtra(FROM_Y, half) - half, i.getFloatExtra(FROM_R, 0), i.getIntExtra(FROM_COLOR, Look.accent));
                i.removeExtra(FROM_R);
            }
            root().addView(stage);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        return stage;
    }

    private void dropStage() {
        if (stage != null) root().removeView(stage);
        stage = null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    /**
     * The dot becomes a tick, and the page grows underneath it. The page starts with the same tick in the same
     * place, so taking the stage away afterwards can't be seen. Fill the page after calling this.
     */
    void tickThenPage() {
        openStage().show(StageView.Mode.DONE, Spot.best(this), "", "", null, null);
        Stage old = stage;
        addPage();
        int size = Math.round(width() * Badge.R), top = Math.round(width() * (0.5f + (Badge.Y - Badge.R) / 2));
        column.setPadding(dp(12), top, dp(12), dp(52));
        Badge mark = new Badge(this);
        mark.setVisibility(View.INVISIBLE);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(size, size);
        at.gravity = Gravity.CENTER_HORIZONTAL;
        at.bottomMargin = dp(8);
        column.addView(mark, at);
        glass.reveal(900); // the stage underneath goes on until then
        Scroll mine = scroll;
        mine.enter(1, 200);
        mine.postDelayed(() -> {
            mark.setVisibility(View.VISIBLE);
            mine.postDelayed(() -> { if (stage == old && scroll == mine) dropStage(); }, 60);
        }, 850);
    }

    // Moving between screens

    /** The tapped button turns into the stage's dot, so the next screen starts exactly where the finger was. */
    void openFrom(View button, Intent next, int color) {
        int[] at = new int[2];
        button.getLocationInWindow(at);
        float w = button.getWidth() * button.getScaleX();
        // Opening a screen takes the watch a moment, so the answer to the tap starts here: all but the button fades.
        View cover = new View(this), dot = new View(this);
        cover.setBackgroundColor(Color.BLACK);
        cover.setAlpha(0);
        cover.animate().alpha(1).setDuration(150);
        dot.setBackground(shape(color, w / 2));
        dot.setAlpha(0);
        dot.animate().alpha(1).setDuration(110);
        leaving = new FrameLayout(this);
        leaving.addView(cover, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams place = new FrameLayout.LayoutParams(Math.round(w), Math.round(w));
        place.leftMargin = at[0];
        place.topMargin = at[1];
        leaving.addView(dot, place);
        leaving.setClickable(true); // one tap is enough
        root().addView(leaving, new FrameLayout.LayoutParams(-1, -1));
        next.putExtra(FROM_X, at[0] + w / 2).putExtra(FROM_Y, at[1] + w / 2).putExtra(FROM_R, w / 2).putExtra(FROM_COLOR, color);
        startActivity(next, still());
    }

    /** Out of sight now, so put this screen back for when it is swiped back to. */
    @Override protected void onStop() {
        if (leaving != null) root().removeView(leaving);
        leaving = null;
        super.onStop();
    }

    Bundle still() { return ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle(); }

    void buzz(boolean good) {
        boolean soft = Prefs.buzz(this) == Prefs.BUZZ_SOFT;
        play(VibrationEffect.createPredefined(!good ? VibrationEffect.EFFECT_DOUBLE_CLICK : soft ? VibrationEffect.EFFECT_TICK : VibrationEffect.EFFECT_HEAVY_CLICK));
    }

    /** The lightest touch, for turning through a list. */
    void tick() { play(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)); }

    /** Strong enough to feel while the watch faces away. */
    void buzzDone() {
        boolean soft = Prefs.buzz(this) == Prefs.BUZZ_SOFT;
        play(VibrationEffect.createWaveform(new long[] {0, 70, 80, 160}, new int[] {0, soft ? 60 : 180, 0, soft ? 100 : 255}, -1));
    }

    private void play(VibrationEffect effect) {
        Vibrator v = getSystemService(Vibrator.class);
        if (v != null && Prefs.buzz(this) != Prefs.BUZZ_OFF) v.vibrate(effect);
    }
}
