package in.vexq.nfckit;

import java.util.*;

public class Type4TagTest {
    static int full, cut; static int reads; static byte[] got; static int checks;
    static final Type4Tag.Listener L = new Type4Tag.Listener() { public void onRead() { reads++; } public void onGone(boolean c) { if (c) full++; else cut++; } public void onWritten(byte[] n) { got = n; } };
    static byte[] h(String s) { s = s.replace(" ", ""); byte[] b = new byte[s.length() / 2]; for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16); return b; }
    static String x(byte[] b) { StringBuilder s = new StringBuilder(); for (byte v : b) s.append(String.format("%02X", v)); return s.toString(); }
    static void eq(String what, Object want, Object have) { checks++; if (!want.equals(have)) throw new AssertionError(what + ": wanted " + want + ", got " + have); }
    static byte[] make(int n) { byte[] b = new byte[n]; new Random(n).nextBytes(b); return b; }
    static void open(Type4Tag t) { eq("aid", "9000", x(t.process(h("00A4040007D276000085010100")))); }
    static byte[] readAll(Type4Tag t) { // the way Android and iPhone read
        open(t); eq("sel cc", "9000", x(t.process(h("00A4000C02E103"))));
        byte[] cc = t.process(h("00B000000F")); eq("cc len", 17, cc.length); int step = (cc[3] & 0xFF) << 8 | cc[4] & 0xFF;
        eq("sel ndef", "9000", x(t.process(h("00A4000C02E104")))); byte[] l = t.process(h("00B0000002")); int n = (l[0] & 0xFF) << 8 | l[1] & 0xFF;
        byte[] out = new byte[n]; for (int o = 0; o < n; ) { int c = Math.min(step, n - o); byte[] r = t.process(new byte[] {0, (byte) 0xB0, (byte) ((o + 2) >> 8), (byte) (o + 2), (byte) c}); eq("chunk", c + 2, r.length); System.arraycopy(r, 0, out, o, c); o += c; } return out; }
    static byte[] upd(int off, byte[] d) { byte[] a = new byte[5 + d.length]; a[1] = (byte) 0xD6; a[2] = (byte) (off >> 8); a[3] = (byte) off; a[4] = (byte) d.length; System.arraycopy(d, 0, a, 5, d.length); return a; }
    public static void main(String[] a) {
        for (int n : new int[] {1, 3, 17, 244, 246, 247, 300, 1000, 5000, 32765}) { byte[] m = make(n); reads = 0; Type4Tag t = new Type4Tag(m, false, L); eq("read " + n, x(m), x(readAll(t))); eq("reported once", 1, reads); t.gone(); eq("again", x(m), x(readAll(t))); eq("reported twice", 2, reads); }
        eq("too big", false, Type4Tag.fits(32766));
        Type4Tag ro = new Type4Tag(make(20), false, L); eq("no file yet", "6986", x(ro.process(h("00B0000002")))); eq("file before aid", "6A82", x(ro.process(h("00A4000C02E104")))); eq("other aid", "6A82", x(ro.process(h("00A4040007A0000000031010")))); open(ro); ro.process(h("00A4000C02E104")); eq("read-only", "6982", x(ro.process(upd(0, h("0000"))))); eq("past end", "6B00", x(ro.process(h("00B07F0010")))); eq("unknown", "6D00", x(ro.process(h("00CA000000")))); eq("short", "6700", x(ro.process(h("00A4"))));
        for (int n : new int[] {5, 244, 900, 4094}) { byte[] m = make(n); got = null; Type4Tag t = new Type4Tag(new byte[0], true, L); reads = 0; eq("empty", 0, readAll(t).length); eq("empty is not a read", 0, reads);
            eq("len 0", "9000", x(t.process(upd(0, h("0000"))))); for (int o = 0; o < n; o += 246) eq("data", "9000", x(t.process(upd(o + 2, Arrays.copyOfRange(m, o, Math.min(n, o + 246)))))); eq("not yet", true, got == null);
            t.process(upd(0, new byte[] {(byte) (n >> 8), (byte) n})); eq("written " + n, x(m), x(got)); eq("reads back", x(m), x(readAll(t))); }
        Type4Tag t = new Type4Tag(new byte[0], true, L); open(t); t.process(h("00A4000C02E104")); got = null; t.process(upd(0, h("0005010203"))); eq("length first: wait", true, got == null); t.process(upd(5, h("0405"))); eq("length first: done", "0102030405", x(got)); eq("overflow", "6B00", x(t.process(upd(4090, new byte[20])))); eq("cc is fixed", "6982", x(cc(t)));
        eq("tlv", "D101", x(Tlv.ndef(h("0302D101FE")))); eq("tlv after lock and zeros", "AA", x(Tlv.ndef(h("0103A00C340000 0301AAFE 00")))); eq("tlv blank", "", x(Tlv.ndef(h("0300FE")))); eq("tlv none", true, Tlv.ndef(h("FE0301AA")) == null); eq("tlv cut off", true, Tlv.ndef(h("0305AABB")) == null); eq("tlv empty", true, Tlv.ndef(new byte[0]) == null);
        byte[] big = make(300), wrapped = new byte[305]; wrapped[0] = 3; wrapped[1] = (byte) 0xFF; wrapped[2] = 1; wrapped[3] = 44; System.arraycopy(big, 0, wrapped, 4, 300); eq("tlv long", x(big), x(Tlv.ndef(wrapped)));
        areas();
        full = cut = 0; Type4Tag g = new Type4Tag(make(300), false, L); g.gone(); eq("nobody came", 0, full + cut); readAll(g); g.gone(); eq("whole scan", "1 0", full + " " + cut); g.gone(); eq("gone once", "1 0", full + " " + cut);
        open(g); g.process(h("00A4000C02E104")); g.process(h("00B0000002")); g.gone(); eq("left early", "1 1", full + " " + cut); readAll(g); open(g); g.gone(); eq("read, then looked again", "2 1", full + " " + cut);
        System.out.println("Tag engine: " + checks + " checks passed");
    }
    /** Old link in, new link in, contact dropped at every possible moment, including halfway through a write. */
    static void areas() throws RuntimeException {
        byte[] lock = h("0103A00C34");
        for (int size : new int[] {4, 16}) for (byte[] before : new byte[][] {new byte[0], lock, h("000000")}) for (int oldLen : new int[] {0, 3, 15, 60, 300}) for (int newLen : new int[] {1, 9, 15, 23, 100, 254, 255, 400}) {
            byte[] was = make(oldLen), now = make(newLen + 1000); now = Arrays.copyOf(now, newLen); int start = before.length;
            byte[] first = AreaWriter.plan(before, was, size), plan = AreaWriter.plan(before, now, size); byte[] mem = Arrays.copyOf(first, 640);
            boolean done = false; int drop = 0, tries = 0;
            while (!done) { int[] left = {drop++}; if (++tries > 2000) throw new AssertionError("never finishes");
                AreaWriter.Memory m = new AreaWriter.Memory() {
                    void step() throws java.io.IOException { if (left[0]-- <= 0) throw new java.io.IOException("gone"); }
                    public byte[] read(int u) throws java.io.IOException { step(); return Arrays.copyOfRange(mem, u * size, u * size + size); }
                    public void write(int u, byte[] d) throws java.io.IOException { step(); System.arraycopy(d, 0, mem, u * size, size); } };
                try { AreaWriter.write(m, plan, start, size); done = true; } catch (java.io.IOException gone) { }
                byte[] seen = Tlv.ndef(mem); checks++;
                if (seen == null || seen.length > 0 && !Arrays.equals(seen, was) && !Arrays.equals(seen, now)) throw new AssertionError("broken contents, old " + oldLen + " new " + newLen + " unit " + size + " start " + start); }
            eq("written", x(now), x(Tlv.ndef(mem))); eq("kept what was before", x(before), x(Arrays.copyOf(mem, before.length))); eq("start", start, Tlv.start(mem)); }
    }
    static byte[] cc(Type4Tag t) { t.process(h("00A4000C02E103")); return t.process(upd(0, h("00"))); }
}
