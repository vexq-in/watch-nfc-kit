package in.vexq.nfckit;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** One tag: a saved one (ID), or something from the history that is not saved (NDEF and NAME). */
public class ItemActivity extends Screen {
    static final String ID = "id", NDEF = "ndef", NAME = "name";
    private boolean opened, sure;

    /** The tag an intent is about, or null when it has been deleted. */
    static Store.Item from(Context c, Intent i) {
        if (i.hasExtra(ID)) return Store.get(c, i.getStringExtra(ID));
        if (!i.hasExtra(NDEF)) return null;
        Store.Item item = new Store.Item();
        item.ndef = i.getByteArrayExtra(NDEF);
        item.name = i.getStringExtra(NAME);
        return item;
    }

    @Override protected void onResume() {
        super.onResume();
        Store.Item item = from(this, getIntent());
        if (item == null) { finish(); return; }
        boolean saved = getIntent().hasExtra(ID), full = !Records.blank(item.ndef);
        int at = scroll == null ? 0 : scroll.getScrollY();
        sure = false;
        page();
        column.setPadding(dp(12), dp(20), dp(12), dp(52));
        Template kind = item.kind();
        ImageView picture = icon(kind == null ? R.drawable.ic_card : kind.icon, kind == null ? GREY : kind.color);
        LinearLayout.LayoutParams small = new LinearLayout.LayoutParams(dp(24), dp(24));
        small.gravity = Gravity.CENTER_HORIZONTAL;
        column.addView(picture, small);
        TextView name = text("", 17, Color.WHITE, 600);
        fit(name, item.name, 17, 14, Math.round(width() * 0.72f));
        name.setPadding(dp(20), dp(2), dp(20), 0);
        text(!full ? "Nothing on it" : kind == null ? "Other contents" : kind.label, 13, GREY, 400);
        space(8);
        if (full) {
            LinearLayout row = roundRow();
            round(row, R.drawable.ic_write, "Write", false, b -> openFrom(b, job(TagActivity.class).putExtra(TagActivity.JOB, TagActivity.Job.WRITE.name()), CARD));
            round(row, R.drawable.ic_waves, "Simulate", true, b -> openFrom(b, job(SimulateActivity.class), Look.accent));
            round(row, R.drawable.ic_qr, "QR", false, b -> QrActivity.open(this, item.ndef));
            space(4);
            if (!saved) card(R.drawable.ic_saved, "Save", null, null, () -> {
                Store.save(this, item);
                buzz(true);
                startActivity(new Intent(this, ItemActivity.class).putExtra(ID, item.id));
                finish();
            });
            String link = Records.openable(item.ndef);
            if (link != null) {
                card(R.drawable.ic_phone, "Open on phone", null, null, () -> Open.onPhone(this, link));
                card(R.drawable.ic_open, "Open on watch", null, null, () -> Open.onWatch(this, link));
            }
            card(R.drawable.ic_many, "Write many", null, null, () -> startActivity(job(TagActivity.class).putExtra(TagActivity.JOB, TagActivity.Job.WRITE_MANY.name()), still()));
            if (saved) {
                toggle(R.drawable.ic_star, "My card", null, item.id.equals(Prefs.myCard(this)), on -> Prefs.myCard(this, on ? item.id : null));
                if (EditActivity.editable(item) != null) card(R.drawable.ic_edit, "Edit", null, null, () -> startActivity(job(EditActivity.class)));
            }
            section("Contents");
            facts(Records.facts(item.ndef));
        }
        if (saved) card(R.drawable.ic_text, "Rename", null, null, () -> startActivity(job(EditActivity.class).putExtra(EditActivity.RENAME, true)));
        if (!item.details.isEmpty()) { section("Tag"); facts(item.details); }
        if (saved) { space(4); deleteRow(item); }
        if (!opened) scroll.enter(0);
        else scroll.post(() -> scroll.scrollTo(0, at));
        opened = true;
    }

    private void deleteRow(Store.Item item) {
        TextView[] delete = new TextView[1];
        delete[0] = card(R.drawable.ic_trash, RED, "Delete", null, null, () -> {
            if (sure) {
                buzz(true);
                if (item.id.equals(Prefs.myCard(this))) Prefs.myCard(this, null);
                Store.delete(this, item.id);
                finish();
                return;
            }
            sure = true;
            buzz(false);
            delete[0].setText("Tap to confirm");
            ViewGroup row = (ViewGroup) delete[0].getParent().getParent();
            ((ImageView) row.getChildAt(0)).setImageTintList(ColorStateList.valueOf(Color.WHITE));
            GlassBack.Pane pane = (GlassBack.Pane) row.getTag();
            ValueAnimator red = ValueAnimator.ofFloat(0, SOLID).setDuration(220);
            red.addUpdateListener(a -> {
                if (pane != null) glass.tint(pane, RED, (float) a.getAnimatedValue());
                else row.setBackgroundTintList(ColorStateList.valueOf(RED));
            });
            red.start();
        });
    }

    private Intent job(Class<?> next) {
        Intent mine = getIntent(), i = new Intent(this, next);
        if (mine.hasExtra(ID)) return i.putExtra(ID, mine.getStringExtra(ID));
        return i.putExtra(NDEF, mine.getByteArrayExtra(NDEF)).putExtra(NAME, mine.getStringExtra(NAME));
    }
}
