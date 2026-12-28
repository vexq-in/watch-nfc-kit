package in.vexq.nfckit;

import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.nfc.NfcAdapter;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;

/** A screen that needs NFC: starts when NFC is on, explains when it is off, restarts when it changes. */
abstract class NfcScreen extends Screen {
    private static final long IDLE_MS = 3 * 60 * 1000;
    NfcAdapter nfc;
    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            int state = i.getIntExtra(NfcAdapter.EXTRA_ADAPTER_STATE, 0);
            if (state == NfcAdapter.STATE_ON || state == NfcAdapter.STATE_OFF) refresh();
        }
    };
    private final Runnable sleep = () -> getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

    /** NFC is on and this screen is in front. */
    abstract void begin();

    @Override protected void onResume() {
        super.onResume();
        registerReceiver(changes, new IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED));
        refresh();
    }

    @Override protected void onPause() {
        unregisterReceiver(changes);
        getWindow().getDecorView().removeCallbacks(sleep);
        super.onPause();
    }

    /** The screen stays on while waiting, but not for ever. */
    void stayAwake() {
        View window = getWindow().getDecorView();
        window.removeCallbacks(sleep);
        window.postDelayed(sleep, IDLE_MS);
    }

    void refresh() {
        try { nfc = NfcAdapter.getDefaultAdapter(this); } catch (RuntimeException e) { nfc = null; }
        if (nfc == null) { stage(StageView.Mode.FAIL, "No NFC", "This device doesn't have it."); return; }
        if (nfc.isEnabled()) { stayAwake(); begin(); return; }
        openStage().mark(0, 0);
        stage(StageView.Mode.FAIL, "NFC is off", "It switches off on the charger.", "Settings", () -> {
            try { startActivity(new Intent(Settings.ACTION_NFC_SETTINGS)); }
            catch (ActivityNotFoundException e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        });
    }
}
