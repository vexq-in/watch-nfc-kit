package in.vexq.nfckit;

import android.graphics.Color;
import android.nfc.NfcAdapter;
import android.nfc.Tag;
import android.nfc.tech.IsoDep;
import android.nfc.tech.MifareClassic;
import android.nfc.tech.MifareUltralight;
import android.nfc.tech.NfcA;
import android.nfc.tech.NfcB;
import android.nfc.tech.NfcF;
import android.nfc.tech.NfcV;
import android.nfc.tech.TagTechnology;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.IOException;

/** Finds tags hidden in things: move the watch over a surface, and it buzzes for as long as one is in reach. */
public class FinderActivity extends NfcScreen implements NfcAdapter.ReaderCallback {
    private static final int BEAT_MS = 420;
    private volatile boolean front;
    private int found;

    @Override void begin() {
        front = true;
        openStage().mark(R.drawable.ic_finder, Look.accent);
        look();
        Bundle options = new Bundle();
        options.putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, 125);
        try {
            nfc.enableReaderMode(this, this, NfcAdapter.FLAG_READER_NFC_A | NfcAdapter.FLAG_READER_NFC_B | NfcAdapter.FLAG_READER_NFC_F
                    | NfcAdapter.FLAG_READER_NFC_V | NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK | NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS, options);
        } catch (UnsupportedOperationException e) {
            stage(StageView.Mode.FAIL, "Can't read", "This device won't let apps read tags.");
        }
    }

    private void look() { stage(StageView.Mode.SEEK, "Finder", found == 0 ? "Move the dot over things to find hidden tags" : "Found " + found + " so far. Keep moving"); }

    @Override protected void onPause() {
        front = false;
        try { if (nfc != null) nfc.disableReaderMode(this); } catch (UnsupportedOperationException ignored) { }
        super.onPause();
    }

    static String kind(Tag tag) {
        return MifareClassic.get(tag) != null ? "MIFARE Classic" : MifareUltralight.get(tag) != null ? "NTAG or Ultralight" : IsoDep.get(tag) != null ? "Smart card or phone"
                : NfcV.get(tag) != null ? "ISO 15693 tag" : NfcF.get(tag) != null ? "FeliCa card" : "NFC tag";
    }

    @Override public void onTagDiscovered(Tag tag) {
        TagTechnology t = NfcA.get(tag) != null ? NfcA.get(tag) : NfcB.get(tag) != null ? NfcB.get(tag) : NfcF.get(tag) != null ? NfcF.get(tag) : NfcV.get(tag);
        if (t == null) return;
        String kind = kind(tag), id = Hex.of(tag.getId(), ":");
        runOnUiThread(() -> {
            if (!front) return;
            found++;
            stage(StageView.Mode.SEEK, "Tag here", kind + "\n" + id);
            openStage().art.setLevel(1);
            openStage().art.blip();
            stayAwake();
        });
        try {
            t.connect();
            while (front && t.isConnected()) {
                buzz(true);
                SystemClock.sleep(BEAT_MS);
            }
        } catch (IOException | RuntimeException gone) {
            // Out of reach again.
        } finally {
            try { t.close(); } catch (IOException | RuntimeException ignored) { }
        }
        runOnUiThread(() -> { if (front) look(); });
    }
}
