package in.vexq.nfckit;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

/** Where tiles, widgets and watch-face shortcuts lead: opens the right screen and is gone. */
public class Go extends Activity {
    static final String WHERE = "go", READ = "read", WRITE = "write", SHARE = "share", CARD = "card", NEW = "new", TAG = "tag ";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        // One visit at a time: what an earlier tap opened is not left lying underneath.
        for (ActivityManager.AppTask t : getSystemService(ActivityManager.class).getAppTasks()) {
            ActivityManager.RecentTaskInfo i = t.getTaskInfo();
            if (i.taskId != getTaskId() && i.baseIntent.getComponent() != null && Go.class.getName().equals(i.baseIntent.getComponent().getClassName())) t.finishAndRemoveTask();
        }
        startActivity(next(this, String.valueOf(getIntent().getStringExtra(WHERE))));
        finish();
    }

    private static Intent next(Context c, String where) {
        if (where.startsWith(TAG)) {
            String id = where.substring(TAG.length());
            return Store.get(c, id) == null ? next(c, SHARE) : new Intent(c, SimulateActivity.class).putExtra(ItemActivity.ID, id);
        }
        switch (where) {
            case READ: return new Intent(c, TagActivity.class);
            case WRITE: return new Intent(c, ListActivity.class).putExtra(ListActivity.MODE, ListActivity.WRITE);
            case SHARE: return new Intent(c, ListActivity.class).putExtra(ListActivity.MODE, ListActivity.SIMULATE);
            case NEW: return new Intent(c, MakeActivity.class).putExtra(ListActivity.MODE, ListActivity.BROWSE);
            case CARD: return new Intent(c, MyCardActivity.class);
            default: return new Intent(c, HomeActivity.class);
        }
    }

    static PendingIntent tap(Context c, String where) {
        return PendingIntent.getActivity(c, where.hashCode(), new Intent(c, Go.class).putExtra(WHERE, where).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
