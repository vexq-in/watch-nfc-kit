package in.vexq.nfckit;

import java.util.Arrays;

/** An NFC Forum Type 4 tag in software. Plain Java, so it is tested on the Mac (test/Type4TagTest.java). */
final class Type4Tag {
    interface Listener {
        /** The other device has the whole message. */
        void onRead();
        /** The other device moved away; complete is false when it had started but not finished. */
        void onGone(boolean complete);
        void onWritten(byte[] ndef);
    }

    static final String AID = "D2760000850101";
    private static final byte[] AID_BYTES = {(byte) 0xD2, 0x76, 0, 0, (byte) 0x85, 1, 1};
    private static final byte[] OK = {(byte) 0x90, 0};
    static final byte[] NOT_FOUND = {0x6A, (byte) 0x82};
    private static final byte[] NOT_ALLOWED = {0x69, (byte) 0x82};
    private static final byte[] NO_FILE = {0x69, (byte) 0x86};
    private static final byte[] WRONG_LENGTH = {0x67, 0};
    private static final byte[] WRONG_OFFSET = {0x6B, 0};
    private static final byte[] UNKNOWN = {0x6D, 0};
    private static final int CHUNK = 0xF6, MAX_FILE = 0x7FFF, WRITABLE_SIZE = 4096;

    private final byte[] cc, file;
    private final boolean writable;
    private final Listener listener;
    private boolean appSelected, readReported, finished;
    private byte[] selected;
    private int written;

    static boolean fits(int ndefLength) { return ndefLength + 2 <= MAX_FILE; }

    Type4Tag(byte[] ndef, boolean writable, Listener listener) {
        if (!fits(ndef.length)) throw new IllegalArgumentException("Too big to simulate");
        this.writable = writable;
        this.listener = listener;
        int size = Math.max(ndef.length + 2, writable ? WRITABLE_SIZE : 5);
        file = new byte[size];
        file[0] = (byte) (ndef.length >> 8);
        file[1] = (byte) ndef.length;
        System.arraycopy(ndef, 0, file, 2, ndef.length);
        cc = new byte[] {0, 15, 0x20, 0, (byte) CHUNK, 0, (byte) CHUNK, 4, 6, (byte) 0xE1, 4,
                (byte) (size >> 8), (byte) size, 0, (byte) (writable ? 0 : 0xFF)};
    }

    /** Call when the phone moves away. */
    synchronized void gone() {
        if (appSelected) listener.onGone(finished);
        finished = false;
        reset();
    }

    private void reset() {
        appSelected = false;
        readReported = false;
        selected = null;
        written = 0;
    }

    synchronized byte[] process(byte[] apdu) {
        if (apdu == null || apdu.length < 4) return WRONG_LENGTH;
        int ins = apdu[1] & 0xFF, p1 = apdu[2] & 0xFF, p2 = apdu[3] & 0xFF;
        switch (ins) {
            case 0xA4: return select(p1, body(apdu));
            case 0xB0: return read(p1 << 8 | p2, expected(apdu));
            case 0xD6: return update(p1 << 8 | p2, body(apdu));
            default: return UNKNOWN;
        }
    }

    private byte[] select(int p1, byte[] name) {
        if (name == null) return WRONG_LENGTH;
        if (p1 == 4) {
            reset();
            appSelected = Arrays.equals(name, AID_BYTES);
            return appSelected ? OK : NOT_FOUND;
        }
        if (!appSelected || name.length != 2 || (name[0] & 0xFF) != 0xE1) return NOT_FOUND;
        if (name[1] == 3) selected = cc;
        else if (name[1] == 4) selected = file;
        else return NOT_FOUND;
        return OK;
    }

    private byte[] read(int offset, int length) {
        if (selected == null) return NO_FILE;
        if (offset >= selected.length) return WRONG_OFFSET;
        int end = Math.min(selected.length, offset + length);
        byte[] out = Arrays.copyOf(Arrays.copyOfRange(selected, offset, end), end - offset + 2);
        out[out.length - 2] = (byte) 0x90;
        if (selected == file && !readReported && ndefLength() > 0 && end >= ndefLength() + 2) {
            readReported = finished = true;
            listener.onRead();
        }
        return out;
    }

    private byte[] update(int offset, byte[] data) {
        if (selected == null) return NO_FILE;
        if (!writable || selected != file) return NOT_ALLOWED;
        if (data == null) return WRONG_LENGTH;
        if (offset + data.length > file.length) return WRONG_OFFSET;
        System.arraycopy(data, 0, file, offset, data.length);
        written = Math.max(written, offset + data.length);
        int length = ndefLength();
        // Writers set the length to zero, send the data, then set the real length.
        if (length > 0 && length + 2 <= file.length && written >= length + 2) {
            written = 0;
            finished = true;
            listener.onWritten(Arrays.copyOfRange(file, 2, length + 2));
        }
        return OK;
    }

    private int ndefLength() { return (file[0] & 0xFF) << 8 | file[1] & 0xFF; }

    private static boolean extended(byte[] a) { return a.length >= 7 && a[4] == 0; }

    private static byte[] body(byte[] a) {
        if (a.length < 5) return null;
        int start = extended(a) ? 7 : 5;
        int length = extended(a) ? (a[5] & 0xFF) << 8 | a[6] & 0xFF : a[4] & 0xFF;
        return length == 0 || start + length > a.length ? null : Arrays.copyOfRange(a, start, start + length);
    }

    private static int expected(byte[] a) {
        int max = 256;
        if (a.length == 7 && a[4] == 0) { max = 65536; int n = (a[5] & 0xFF) << 8 | a[6] & 0xFF; return n == 0 ? max : n; }
        int n = a.length >= 5 ? a[4] & 0xFF : 0;
        return n == 0 ? max : n;
    }
}
