package in.vexq.nfckit;

import java.io.IOException;
import java.util.Arrays;

/**
 * Puts a message into a tag's memory so that a lost contact never leaves a broken link: the length is set to
 * zero first and to its real value last. Running it again carries on. Plain Java, tested with random drops.
 */
final class AreaWriter {
    interface Memory {
        byte[] read(int unit) throws IOException;
        void write(int unit, byte[] data) throws IOException;
    }

    private AreaWriter() {}

    /** The bytes before the message are kept: some tags hold lock settings there. */
    static byte[] plan(byte[] before, byte[] ndef, int unitSize) {
        byte[] body = Tlv.wrap(ndef);
        byte[] out = Arrays.copyOf(before, (before.length + body.length + unitSize - 1) / unitSize * unitSize);
        System.arraycopy(body, 0, out, before.length, body.length);
        return out;
    }

    /** @param start where the message begins in the plan */
    static void write(Memory tag, byte[] plan, int start, int unitSize) throws IOException {
        int units = plan.length / unitSize, head = (start + 1) / unitSize; // the unit that holds the length
        boolean bodySame = true;
        boolean[] same = new boolean[units];
        byte[] headNow = null;
        for (int u = 0; u < units; u++) {
            byte[] now = Arrays.copyOf(tag.read(u), unitSize);
            same[u] = Arrays.equals(now, unit(plan, u, unitSize));
            if (u == head) headNow = now;
            else bodySame &= same[u];
        }
        if (!bodySame) {
            byte[] blank = headNow.clone();
            blank[(start + 1) % unitSize] = 0;
            if (start / unitSize == head) blank[start % unitSize] = 3;
            if (!Arrays.equals(blank, headNow)) tag.write(head, blank);
            for (int u = 0; u < units; u++) if (u != head && !same[u]) tag.write(u, unit(plan, u, unitSize));
        }
        if (!bodySame || !same[head]) tag.write(head, unit(plan, head, unitSize));
        for (int u = 0; u < units; u++) {
            if (!Arrays.equals(Arrays.copyOf(tag.read(u), unitSize), unit(plan, u, unitSize))) throw new IOException("not kept");
        }
    }

    private static byte[] unit(byte[] plan, int u, int size) { return Arrays.copyOfRange(plan, u * size, (u + 1) * size); }
}
