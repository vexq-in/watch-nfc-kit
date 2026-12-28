package in.vexq.nfckit;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** The second app icon: shares the chosen tag at once, or asks which one it should be. */
public class MyCardActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Store.Item mine = Store.myCard(this);
        startActivity(mine != null ? new Intent(this, SimulateActivity.class).putExtra(ItemActivity.ID, mine.id)
                : new Intent(this, ListActivity.class).putExtra(ListActivity.MODE, ListActivity.MY_CARD));
        finish();
    }
}
