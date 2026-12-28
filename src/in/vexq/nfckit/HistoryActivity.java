package in.vexq.nfckit;

import android.content.Intent;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import java.util.List;

public class HistoryActivity extends Screen {
    private boolean opened, sure;

    @Override protected void onResume() {
        super.onResume();
        int at = scroll == null ? 0 : scroll.getScrollY();
        sure = false;
        page();
        heading("History");
        List<History.Entry> all = History.all(this);
        int read = 0, written = 0, shared = 0;
        for (History.Entry e : all) {
            if (e.what == History.What.READ || e.what == History.What.RECEIVED) read++;
            else if (e.what == History.What.SHARED) shared++;
            else written++;
        }
        if (all.isEmpty()) text("What you read, write and share shows up here.", 14, GREY, 400).setPadding(dp(16), dp(4), dp(16), dp(10));
        else text(read + " read · " + written + " written · " + shared + " shared", 13, GREY, 400);
        String day = "";
        for (History.Entry e : all) {
            String on = day(e.time);
            if (!on.equals(day)) section(day = on);
            Template t = Records.template(e.ndef);
            card(t == null ? R.drawable.ic_card : t.icon, t == null ? GREY : t.color, e.name, e.what.label + " · " + DateFormat.format("h:mm a", e.time), null,
                    () -> startActivity(new Intent(this, ItemActivity.class).putExtra(ItemActivity.NDEF, e.ndef).putExtra(ItemActivity.NAME, e.name)));
        }
        if (!all.isEmpty()) {
            space(8);
            android.widget.TextView[] clear = new android.widget.TextView[1];
            clear[0] = card(R.drawable.ic_trash, RED, "Clear history", null, null, () -> {
                if (sure) { buzz(true); History.clear(this); opened = false; onResumeAgain(); return; }
                sure = true;
                buzz(false);
                clear[0].setText("Tap to confirm");
            });
        }
        if (!opened) scroll.enter(0);
        else scroll.post(() -> scroll.scrollTo(0, at));
        opened = true;
    }

    private void onResumeAgain() { scroll = null; recreate(); }

    private static String day(long time) {
        if (DateUtils.isToday(time)) return "Today";
        return DateUtils.isToday(time + DateUtils.DAY_IN_MILLIS) ? "Yesterday" : DateFormat.format("d MMMM", time).toString();
    }
}
