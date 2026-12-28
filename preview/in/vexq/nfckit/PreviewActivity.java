package in.vexq.nfckit;

import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

/** Plays every stage state without a tag. Only in "./build.sh preview" builds. */
public class PreviewActivity extends TagActivity {
    private final Handler h = new Handler(Looper.getMainLooper());

    private void at(int ms, Runnable run) { h.postDelayed(run, ms); }

    @Override void begin() {
        String what = getIntent().getStringExtra("show");
        String site = "https://example.com";
        if (what == null || what.equals("read")) {
            float half = width() / 2f;
            openStage().art.startFrom(0, 178 - half, dp(29), Look.accent);
            stage(StageView.Mode.IN, "Read", "Hold a tag to the dot");
            at(3600, () -> stage(StageView.Mode.WORK, "Reading", "Keep still"));
            at(5000, () -> readPage(Records.link(site), "MIFARE Classic 1K", this::finish));
        } else if (what.equals("wifi")) {
            stage(StageView.Mode.IN, "Read", "Hold a tag to the dot");
            at(300, () -> readPage(Template.WIFI.build(new String[] {"Studio 5G", "sample-pass"}), "NTAG215", this::finish));
        } else if (what.equals("write")) {
            openStage().mark(R.drawable.ic_link, Template.LINK.color);
            stage(StageView.Mode.OUT, "example.com", "Hold a tag to the dot. This replaces what's on it.");
            at(2600, () -> stage(StageView.Mode.SEND, "Writing", "Keep still"));
            at(4200, () -> stage(StageView.Mode.WORK, "Checking", "Keep still"));
            at(5400, () -> writtenPage("Written", Records.link(site)));
        } else if (what.equals("simulate")) {
            openStage().mark(R.drawable.ic_link, Template.LINK.color);
            openStage().art.setDeck(5, 1);
            stage(StageView.Mode.OUT, "example.com", "Hold a phone to the dot", "QR", () -> { });
            at(2600, () -> { openStage().art.setDeck(5, 2); openStage().mark(R.drawable.ic_wifi, Template.WIFI.color); stage(StageView.Mode.OUT, "Studio 5G", "Hold a phone to the dot", "QR", () -> { }); });
            at(4200, () -> stage(StageView.Mode.DONE, "Scanned", "Studio 5G"));
            at(6800, () -> stage(StageView.Mode.OUT, "Studio 5G", "Scanned once", "QR", () -> { }));
            at(8400, () -> stage(StageView.Mode.FAIL, "Too soon", "Hold the phone there a little longer"));
        } else if (what.equals("many")) {
            stage(StageView.Mode.IN, "Scan many", "Hold tags to the dot");
            String[] names = {"google.com", "example.com", "wikipedia.org"};
            for (int i = 0; i < 3; i++) { int n = i; at(2000 + 1600 * i, () -> { stage(StageView.Mode.IN, n + 1 + (n == 0 ? " tag" : " tags"), names[n], "Done", this::finish); openStage().art.blip(); }); }
        } else if (what.equals("seek")) {
            openStage().mark(R.drawable.ic_finder, Look.accent);
            stage(StageView.Mode.SEEK, "Finder", "Move the dot over things to find hidden tags");
            at(3000, () -> { stage(StageView.Mode.SEEK, "Tag here", "NTAG or Ultralight\n04:A2:3B:11:9C:62:80"); openStage().art.setLevel(1); openStage().art.blip(); });
            at(5500, () -> stage(StageView.Mode.SEEK, "Finder", "Found 1 so far. Keep moving"));
        } else if (what.equals("spot")) {
            stage(StageView.Mode.MEASURE, Spot.BOTTOM, "Best spot", "Follow the dot with a tag. Move when it buzzes.", "Start", () -> { });
            Spot[] all = Spot.values();
            for (int i = 0; i < all.length; i++) { Spot s = all[i]; int t = 2000 + 1500 * i;
                at(t, () -> stage(StageView.Mode.MEASURE, s, s == Spot.CENTER ? "" : s.label, s == Spot.CENTER ? "" : s.ordinal() + 1 + " of 5", null, null));
                if (s == Spot.BOTTOM) for (int k = 1; k <= 10; k++) { float l = k / 10f; at(t + 300 + 100 * k, () -> openStage().art.setLevel(l)); } }
        } else if (what.equals("compare")) {
            stage(StageView.Mode.IN, "Compare", "");
            at(300, () -> comparedPage("MIFARE Classic 1K", "1A:2B:3C:4D", Records.link(site), "NTAG213", "04:A2:3B:11", Records.link("https://google.com")));
        }
    }

    @Override protected void onPause() { h.removeCallbacksAndMessages(null); super.onPause(); }
}
