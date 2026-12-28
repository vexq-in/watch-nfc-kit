package in.vexq.nfckit;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** Writes (and reads back single fields of) the protobuf messages that tiles and widgets are described in. */
final class Pb {
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    Pb num(int field, long value) { varint(field << 3); varint(value); return this; }

    Pb real(int field, float value) {
        varint(field << 3 | 5);
        int bits = Float.floatToIntBits(value);
        for (int i = 0; i < 32; i += 8) out.write(bits >>> i);
        return this;
    }

    Pb bytes(int field, byte[] value) {
        varint(field << 3 | 2);
        varint(value.length);
        out.write(value, 0, value.length);
        return this;
    }

    Pb str(int field, String value) { return bytes(field, value.getBytes(StandardCharsets.UTF_8)); }

    Pb msg(int field, Pb value) { return bytes(field, value.done()); }

    byte[] done() { return out.toByteArray(); }

    private void varint(long v) {
        while ((v & ~0x7FL) != 0) { out.write((int) (v & 0x7F | 0x80)); v >>>= 7; }
        out.write((int) v);
    }

    // Reading

    /** Where reading has got to. */
    private static final class At { int i; }

    /** The number in a field, a float as its bits, or the fallback. The last one wins, as the format asks. */
    static long read(byte[] m, int field, long fallback) {
        long found = fallback;
        for (At at = new At(); at.i < m.length; ) {
            int key = (int) next(m, at), type = key & 7;
            long value = 0;
            if (type == 0) value = next(m, at);
            else if (type == 5) { value = (m[at.i] & 255) | (m[at.i + 1] & 255) << 8 | (m[at.i + 2] & 255) << 16 | (long) (m[at.i + 3] & 255) << 24; at.i += 4; }
            else if (type == 1) at.i += 8;
            else { int n = (int) next(m, at); at.i += n; }
            if (key >>> 3 == field && (type == 0 || type == 5)) found = value;
        }
        return found;
    }

    static float readReal(byte[] m, int field, float fallback) { return Float.intBitsToFloat((int) read(m, field, Float.floatToIntBits(fallback) & 0xFFFFFFFFL)); }

    /** A message or text inside this one; empty when it isn't there. */
    static byte[] inside(byte[] m, int field) {
        byte[] found = new byte[0];
        for (At at = new At(); at.i < m.length; ) {
            int key = (int) next(m, at), type = key & 7;
            if (type == 0) next(m, at);
            else if (type == 5) at.i += 4;
            else if (type == 1) at.i += 8;
            else {
                int n = (int) next(m, at);
                if (key >>> 3 == field) found = java.util.Arrays.copyOfRange(m, at.i, at.i + n);
                at.i += n;
            }
        }
        return found;
    }

    private static long next(byte[] m, At at) {
        long v = 0;
        for (int shift = 0; ; shift += 7) {
            int b = m[at.i++];
            v |= (long) (b & 0x7F) << shift;
            if (b >= 0) return v;
        }
    }
}
