package in.vexq.nfckit;

import android.content.Intent;
import android.graphics.Color;
import android.nfc.NfcAdapter;
import android.nfc.Tag;
import android.nfc.tech.NfcA;
import android.nfc.tech.NfcB;
import android.nfc.tech.NfcF;
import android.nfc.tech.NfcV;
import android.nfc.tech.TagTechnology;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import java.io.IOException;

/** Times how long a tag stays in contact at five places, then remembers the best one. */
public class SpotActivity extends NfcScreen implements NfcAdapter.ReaderCallback {
    private static final int MOVE_MS = 3000, MEASURE_MS = 3000;
    private final long[] contact = new long[Spot.values().length];
    private volatile int measuring = -1;
    private int step = -1;
    private boolean finished;

    @Override void begin() {
        if (finished) return;
        Bundle options = new Bundle();
        options.putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, 125);
        try {
            nfc.enableReaderMode(this, this, NfcAdapter.FLAG_READER_NFC_A | NfcAdapter.FLAG_READER_NFC_B | NfcAdapter.FLAG_READER_NFC_F
                    | NfcAdapter.FLAG_READER_NFC_V | NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK | NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS, options);
        } catch (UnsupportedOperationException e) {
            stage(StageView.Mode.FAIL, "Can't read", "This device won't let apps read tags.");
            return;
        }
        step = -1;
        measuring = -1;
        java.util.Arrays.fill(contact, 0);
        stage(StageView.Mode.MEASURE, Spot.BOTTOM, "Best spot", "Follow the dot with a tag. Move when it buzzes.", "Start", this::nextStep);
    }

    @Override protected void onPause() {
        getWindow().getDecorView().removeCallbacks(measure);
        getWindow().getDecorView().removeCallbacks(advance);
        measuring = -1;
        try { if (nfc != null) nfc.disableReaderMode(this); } catch (UnsupportedOperationException ignored) { }
        super.onPause();
    }

    private final Runnable measure = () -> measuring = step;
    private final Runnable advance = this::nextStep;

    private void nextStep() {
        measuring = -1;
        step++;
        buzz(true);
        if (step == contact.length) { result(); return; }
        Spot s = Spot.values()[step];
        stage(StageView.Mode.MEASURE, s, s == Spot.CENTER ? "" : name(s), s == Spot.CENTER ? "" : step + 1 + " of " + contact.length, null, null);
        View window = getWindow().getDecorView();
        window.postDelayed(measure, MOVE_MS);
        window.postDelayed(advance, MOVE_MS + MEASURE_MS);
    }

    @Override public void onTagDiscovered(Tag tag) {
        TagTechnology t = NfcA.get(tag) != null ? NfcA.get(tag) : NfcB.get(tag) != null ? NfcB.get(tag) : NfcF.get(tag) != null ? NfcF.get(tag) : NfcV.get(tag);
        if (t == null) return;
        try {
            t.connect();
            long last = SystemClock.elapsedRealtime();
            int at = measuring;
            while (t.isConnected() && !isFinishing()) {
                long now = SystemClock.elapsedRealtime();
                if (at >= 0 && at == measuring) {
                    contact[at] += now - last;
                    float level = Math.min(1, contact[at] / (float) MEASURE_MS);
                    runOnUiThread(() -> { if (step >= 0 && step < contact.length) openStage().art.setLevel(level); });
                }
                at = measuring;
                last = now;
                SystemClock.sleep(25);
            }
        } catch (IOException | RuntimeException gone) {
            // Losing the tag is what this measures.
        } finally {
            try { t.close(); } catch (IOException | RuntimeException ignored) { }
        }
    }

    private void result() {
        finished = true;
        nfc.disableReaderMode(this);
        int best = 0;
        StringBuilder log = new StringBuilder();
        for (int i = 0; i < contact.length; i++) {
            if (contact[i] > contact[best]) best = i;
            log.append(Spot.values()[i]).append('=').append(contact[i]).append("ms ");
        }
        Log.i("NfcKit", "spots: " + log);
        if (contact[best] == 0) {
            buzz(false);
            stage(StageView.Mode.FAIL, "No contact", "Try again, or use another tag", "Try again", this::again);
            return;
        }
        Spot s = Spot.values()[best];
        s.setBest(this);
        buzzDone();
        resultPage(s, shares());
    }

    void resultPage(Spot s, float[] shares) {
        page();
        SpotMap map = new SpotMap(this, shares);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-1, dp(76));
        at.bottomMargin = dp(6);
        column.addView(map, at);
        text(name(s), 18, Color.WHITE, 600);
        text(Math.round(shares[s.ordinal()] * 100) + "% contact there", 13, GREY, 400);
        space(10);
        LinearLayout row = roundRow();
        round(row, R.drawable.ic_again, "Again", false, b -> again());
        round(row, R.drawable.ic_scan, "Read", true, b -> { openFrom(b, new Intent(this, TagActivity.class), Look.accent); finish(); });
        StringBuilder all = new StringBuilder();
        for (Spot each : Spot.values()) all.append(all.length() > 0 ? "\n" : "").append(name(each)).append(": ").append(Math.round(shares[each.ordinal()] * 100)).append("%");
        facts(all.toString());
        scroll.enter(0);
    }

    private void again() { finished = false; refresh(); }

    private float[] shares() {
        float[] out = new float[contact.length];
        for (int i = 0; i < out.length; i++) out[i] = Math.min(1, contact[i] / (float) MEASURE_MS);
        return out;
    }

    private static String name(Spot s) { return s.label.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + s.label.substring(1); }
}
