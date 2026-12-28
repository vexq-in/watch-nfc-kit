package in.vexq.nfckit;

import android.content.Intent;
import android.os.Bundle;

public class ToolsActivity extends Screen {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        page();
        heading("Tools");
        new Grid().add(R.drawable.ic_many, 0xFF30D158, "Scan many", b -> job(TagActivity.Job.MANY))
                .add(R.drawable.ic_copy, 0xFF4AA3FF, "Copy", b -> job(TagActivity.Job.COPY))
                .add(R.drawable.ic_compare, 0xFFFFA62B, "Compare", b -> job(TagActivity.Job.COMPARE))
                .add(R.drawable.ic_phone, 0xFFC27BFF, "Receive", b -> startActivity(new Intent(this, SimulateActivity.class), still()))
                .add(R.drawable.ic_finder, 0xFF5AC8FA, "Finder", b -> startActivity(new Intent(this, FinderActivity.class), still()))
                .add(R.drawable.ic_spot, 0xFFFFD60A, "Best spot", b -> startActivity(new Intent(this, SpotActivity.class), still()))
                .add(R.drawable.ic_erase, 0xFFFF6482, "Erase", b -> job(TagActivity.Job.ERASE));
        scroll.enter(0);
    }

    private void job(TagActivity.Job job) { startActivity(new Intent(this, TagActivity.class).putExtra(TagActivity.JOB, job.name()), still()); }
}
