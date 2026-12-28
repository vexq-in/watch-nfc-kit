package in.vexq.nfckit;

import java.util.Arrays;

/** Finds the NDEF message in a tag's raw memory. Plain Java, tested in test/Type4TagTest.java. */
final class Tlv {
    private Tlv() {}

    /** A message with its header and end mark, ready for a tag's memory. */
    static byte[] wrap(byte[] ndef) {
        int head = ndef.length < 0xFF ? 2 : 4;
        byte[] out = new byte[head + ndef.length + 1];
        out[0] = 3;
        out[1] = (byte) (head == 2 ? ndef.length : 0xFF);
        if (head == 4) { out[2] = (byte) (ndef.length >> 8); out[3] = (byte) ndef.length; }
        System.arraycopy(ndef, 0, out, head, ndef.length);
        out[out.length - 1] = (byte) 0xFE;
        return out;
    }

    /** Where the message begins, or -1 when the memory holds none. */
    static int start(byte[] b) {
        for (int i = 0; i < b.length; ) {
            int type = b[i] & 0xFF;
            if (type == 3) return i;
            if (type == 0) { i++; continue; }
            if (type == 0xFE || i + 1 >= b.length || (b[i + 1] & 0xFF) == 0xFF) return -1;
            i += 2 + (b[i + 1] & 0xFF);
        }
        return -1;
    }

    /** The message, an empty array for a blank formatted tag, or null when there is none or it is cut off. */
    static byte[] ndef(byte[] b) {
        for (int i = 0; i < b.length; ) {
            int type = b[i] & 0xFF;
            if (type == 0) { i++; continue; }
            if (type == 0xFE || i + 1 >= b.length) return null;
            int length = b[i + 1] & 0xFF, head = 2;
            if (length == 0xFF) {
                if (i + 3 >= b.length) return null;
                length = (b[i + 2] & 0xFF) << 8 | b[i + 3] & 0xFF;
                head = 4;
            }
            if (type == 3) return i + head + length > b.length ? null : Arrays.copyOfRange(b, i + head, i + head + length);
            i += head + length;
        }
        return null;
    }
}
