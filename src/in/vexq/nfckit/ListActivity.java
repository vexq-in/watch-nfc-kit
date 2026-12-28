package in.vexq.nfckit;

import android.content.Intent;
import java.util.List;

/** Saved tags. Opened from Write or Simulate, a tap goes straight to that job. */
public class ListActivity extends Screen {
    static final String MODE = "mode", WRITE = "write", SIMULATE = "simulate", BROWSE = "browse", MY_CARD = "my card";
    private int before = -1;

    @Override protected void onResume() {
        super.onResume();
        String mode = getIntent().getStringExtra(MODE), star = Prefs.myCard(this);
        int at = scroll == null ? 0 : scroll.getScrollY();
        page();
        heading(WRITE.equals(mode) ? "Write" : SIMULATE.equals(mode) ? "Simulate" : MY_CARD.equals(mode) ? "My card" : "Saved");
        if (MY_CARD.equals(mode)) text("Pick the tag to share with one tap.", 13, GREY, 400).setPadding(dp(16), 0, dp(16), dp(4));
        int shown = 0;
        List<Store.Item> items = Store.all(this);
        for (Store.Item i : items) {
            if (!BROWSE.equals(mode) && Records.blank(i.ndef)) continue; // nothing on it to write or simulate
            Template t = i.kind();
            card(t == null ? R.drawable.ic_card : t.icon, t == null ? GREY : t.color, i.name, about(i), i.id.equals(star) ? "★" : null, () -> open(this, mode, i.id));
            shown++;
        }
        if (shown == 0) text(BROWSE.equals(mode) ? "Tags you read or make are kept here." : "Make a tag first.", 14, GREY, 400).setPadding(dp(16), dp(4), dp(16), dp(10));
        card(R.drawable.ic_new, "New tag", null, null, () -> startActivity(new Intent(this, MakeActivity.class).putExtra(MODE, mode)));
        if (shown != before) scroll.enter(0); // first time here, or something was added or deleted
        else scroll.post(() -> scroll.scrollTo(0, at));
        before = shown;
    }

    private static String about(Store.Item i) {
        Template t = i.kind();
        String chip = i.details.startsWith("Type: ") ? i.details.substring(6).split("\n", 2)[0] : null;
        return t == null ? chip != null ? chip : "Other" : chip != null ? t.label + " · " + chip : t.label;
    }

    static void open(Screen from, String mode, String id) {
        boolean mine = MY_CARD.equals(mode), stage = mine || WRITE.equals(mode) || SIMULATE.equals(mode);
        if (mine) Prefs.myCard(from, id);
        Class<?> next = WRITE.equals(mode) ? TagActivity.class : stage ? SimulateActivity.class : ItemActivity.class;
        Intent i = new Intent(from, next).putExtra(ItemActivity.ID, id);
        if (WRITE.equals(mode)) i.putExtra(TagActivity.JOB, TagActivity.Job.WRITE.name());
        if (stage) from.startActivity(i, from.still());
        else from.startActivity(i);
    }
}
