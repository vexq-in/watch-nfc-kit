package in.vexq.nfckit;

import android.app.Application;
import android.content.pm.PackageManager;
import android.nfc.NfcAdapter;

/**
 * The Galaxy Watch does not declare android.hardware.nfc, so Android's NfcAdapter refuses every tag call,
 * although the NFC service itself accepts them. NfcAdapter looks for that feature once, through the
 * application's PackageManager, so this answers yes for that one lookup and then steps out of the way.
 */
public class App extends Application {
    private PackageManager shim;

    @Override public void onCreate() {
        super.onCreate();
        Prefs.look(this).use();
        GlassBack.prepare();
        shim = new NfcFeaturePackageManager(super.getPackageManager());
        try {
            NfcAdapter.getDefaultAdapter(this);
        } catch (RuntimeException ignored) {
            // No NFC at all: the screens say so.
        } finally {
            shim = null;
        }
    }

    @Override public PackageManager getPackageManager() {
        return shim != null ? shim : super.getPackageManager();
    }
}
