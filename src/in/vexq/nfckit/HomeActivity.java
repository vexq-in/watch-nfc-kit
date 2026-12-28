package in.vexq.nfckit;

import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextClock;

public class HomeActivity extends Screen {
    private boolean opened;

    @Override protected void onResume() {
        super.onResume();
        int at = scroll == null ? 0 : scroll.getScrollY();
        page();
        column.setPadding(dp(12), dp(14), dp(12), dp(52));
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("h:mm");
        clock.setTextSize(13);
        clock.setTextColor(GREY);
        clock.setTypeface(label("", 13, GREY, 500).getTypeface());
        clock.setGravity(Gravity.CENTER);
        column.addView(clock, new LinearLayout.LayoutParams(-1, dp(32)));

        LinearLayout main = roundRow();
        round(main, R.drawable.ic_write, "Write", false, b -> list(ListActivity.WRITE));
        round(main, R.drawable.ic_scan, "Read", true, b -> openFrom(b, new Intent(this, TagActivity.class), Look.accent));
        round(main, R.drawable.ic_waves, "Simulate", false, b -> list(ListActivity.SIMULATE));
        View read = ((ViewGroup) main.getChildAt(1)).getChildAt(0);
        glass.from(read, 6000);
        space(8);

        Store.Item mine = Store.myCard(this);
        if (mine != null) hero(R.drawable.ic_star, "My card", mine.name, b -> startActivity(new Intent(this, SimulateActivity.class).putExtra(ItemActivity.ID, mine.id), still()));
        card(R.drawable.ic_saved, "Saved", null, String.valueOf(Store.all(this).size()), () -> list(ListActivity.BROWSE));
        card(R.drawable.ic_new, "New tag", null, null, () -> startActivity(new Intent(this, MakeActivity.class).putExtra(ListActivity.MODE, ListActivity.BROWSE)));
        card(R.drawable.ic_tools, "Tools", null, null, () -> startActivity(new Intent(this, ToolsActivity.class)));
        card(R.drawable.ic_history, "History", null, null, () -> startActivity(new Intent(this, HistoryActivity.class)));
        card(R.drawable.ic_settings, "Settings", null, null, () -> startActivity(new Intent(this, SettingsActivity.class)));
        if (!opened) scroll.enter(0);
        else scroll.post(() -> scroll.scrollTo(0, at));
        opened = true;
    }

    private void list(String mode) { startActivity(new Intent(this, ListActivity.class).putExtra(ListActivity.MODE, mode)); }
}
