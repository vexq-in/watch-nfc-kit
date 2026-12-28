package in.vexq.nfckit;

import android.nfc.cardemulation.HostApduService;
import android.os.Bundle;

/** Answers a phone that touches the watch, but only while SimulateActivity has put a tag here. */
public class TagService extends HostApduService {
    static volatile Type4Tag active;
    /** When a phone last asked for something. */
    static volatile long lastAsked = -1000000;

    @Override public byte[] processCommandApdu(byte[] apdu, Bundle extras) {
        lastAsked = android.os.SystemClock.elapsedRealtime();
        Type4Tag tag = active;
        return tag == null ? Type4Tag.NOT_FOUND : tag.process(apdu);
    }

    @Override public void onDeactivated(int reason) {
        Type4Tag tag = active;
        if (tag != null) tag.gone();
    }
}
