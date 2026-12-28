package in.vexq.nfckit;

import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The still screen for holding the watch to something: the moving dot, with words that change over it. */
class Stage extends FrameLayout {
    final StageView art;
    private final Screen screen;
    private final LinearLayout words;
    private final TextView title, message;
    private TextView action;
    private final ImageView mark;
    private int markIcon, markColor;
    private String shown = "";
    private boolean ended;

    Stage(Screen screen) {
        super(screen);
        this.screen = screen;
        art = new StageView(screen);
        addView(art, new LayoutParams(-1, -1));
        words = new LinearLayout(screen);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setGravity(Gravity.CENTER_HORIZONTAL);
        mark = screen.icon(R.drawable.ic_link, Color.WHITE);
        LinearLayout.LayoutParams small = new LinearLayout.LayoutParams(screen.dp(24), screen.dp(24));
        small.bottomMargin = screen.dp(4);
        words.addView(mark, small);
        mark.setVisibility(GONE);
        title = screen.label("", 20, Color.WHITE, 600);
        message = screen.label("", 14, Screen.GREY, 400);
        message.setPadding(0, screen.dp(3), 0, 0);
        words.addView(title, new LinearLayout.LayoutParams(-1, -2));
        words.addView(message, new LinearLayout.LayoutParams(-1, -2));
        addView(words);
        words.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
    }

    /** A small picture above the words, from the next change on. 0 for none. */
    void mark(int drawable, int color) { markIcon = drawable; markColor = color; }

    void show(StageView.Mode mode, Spot spot, String heading, String text, String button, Runnable run) {
        art.set(mode, spot);
        say(mode, heading, text, button, run);
    }

    /** Changes the words only. */
    void say(StageView.Mode mode, String heading, String text, String button, Runnable run) {
        String next = mode + heading + text + button + markIcon;
        if (next.equals(shown)) return;
        boolean first = shown.isEmpty();
        shown = next;
        words.animate().cancel();
        boolean ending = mode == StageView.Mode.DONE || mode == StageView.Mode.FAIL, passing = ending != ended; // the dot is about to pass through the words
        ended = ending;
        Runnable change = () -> {
            boolean ends = mode == StageView.Mode.DONE || mode == StageView.Mode.FAIL;
            int width = getResources().getDisplayMetrics().widthPixels;
            LayoutParams place = new LayoutParams(Math.round(width * 0.74f), -2, Gravity.CENTER_HORIZONTAL | (ends ? Gravity.TOP : Gravity.CENTER_VERTICAL));
            if (ends) place.topMargin = Math.round(width * (0.5f + (Badge.Y + Badge.R) / 2) + screen.dp(8));
            else place.bottomMargin = screen.dp(mode == StageView.Mode.SEEK ? 32 : 14);
            words.setLayoutParams(place);
            mark.setVisibility(ends || markIcon == 0 ? GONE : VISIBLE);
            if (markIcon != 0) { mark.setImageResource(markIcon); mark.setImageTintList(android.content.res.ColorStateList.valueOf(markColor)); }
            screen.fit(title, heading, 20, 15, place.width);
            message.setText(text);
            message.setVisibility(text.isEmpty() ? GONE : VISIBLE);
            if (action != null) words.removeView(action);
            action = button == null ? null : screen.pill(button, mode == StageView.Mode.FAIL || mode == StageView.Mode.MEASURE, run);
            if (action != null) {
                LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-2, screen.dp(44));
                at.topMargin = screen.dp(8);
                words.addView(action, at);
            }
            words.setTranslationY(screen.dp(8));
            words.animate().alpha(1).translationY(0).setStartDelay(passing && !first ? 230 : 40).setDuration(240).setInterpolator(Screen.EASE);
        };
        if (first || passing) { words.setAlpha(0); change.run(); }
        else words.animate().alpha(0).translationY(-screen.dp(6)).setStartDelay(0).setDuration(90).withEndAction(change);
    }
}
