package in.vexq.nfckit;

import android.graphics.Color;
import android.os.Bundle;
import android.widget.TextView;

public class SettingsActivity extends Screen {
    private static final String[] BUZZ = {"Off", "Soft", "Strong"};

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        show(0, true);
    }

    private void show(int at, boolean enter) {
        page();
        heading("Settings");
        Look now = Prefs.look(this);
        android.widget.LinearLayout row = null;
        for (Look l : Look.values()) {
            if (row == null || row.getChildCount() == 3) {
                row = roundRow();
                ((android.widget.LinearLayout.LayoutParams) row.getLayoutParams()).topMargin = dp(6);
            }
            round(row, l == now ? R.drawable.ic_check : R.drawable.ic_waves, l.label, l.first, l.other, 0.92f, l == now ? Color.BLACK : Color.argb(90, 0, 0, 0), l == now ? Color.WHITE : GREY, b -> {
                buzz(true);
                Prefs.look(this, l);
                show(scroll.getScrollY(), false);
            });
        }
        space(6);
        TextView[] strength = new TextView[1];
        strength[0] = card(R.drawable.ic_buzz, "Vibration: " + BUZZ[Prefs.buzz(this)], null, null, () -> {
            Prefs.buzz(this, (Prefs.buzz(this) + 2) % 3);
            strength[0].setText("Vibration: " + BUZZ[Prefs.buzz(this)]);
            buzzDone();
        });
        strength[0].setTextSize(14);
        toggle(R.drawable.ic_saved, "Auto-save", null, Prefs.autoSave(this), on -> Prefs.autoSave(this, on));
        toggle(R.drawable.ic_phone, "Links to phone", null, Prefs.autoPhone(this), on -> Prefs.autoPhone(this, on));
        text("Auto-save keeps every tag you read. Links to phone opens each link on your phone straight away.", 12, GREY, 400).setPadding(dp(16), dp(5), dp(16), 0);
        if (enter) scroll.enter(0);
        else scroll.post(() -> scroll.scrollTo(0, at));
    }
}
