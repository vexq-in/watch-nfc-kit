package in.vexq.nfckit;

import android.nfc.Tag;
import android.nfc.tech.IsoDep;
import android.nfc.tech.MifareClassic;
import android.nfc.tech.MifareUltralight;
import android.nfc.tech.NfcA;
import android.nfc.tech.TagTechnology;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

/** Writes a message straight to a tag. Never touches lock settings, keys or the maker's block. */
final class TagWriter {
    /** Contact was lost: hold the same tag there again and it carries on. */
    static final String LOST = "Contact was lost.";
    private static final String LOCKED = "This tag is locked and can't be changed", FORMAT = "This tag is blank inside. Format it once with a phone app, then try again";

    private TagWriter() {}

    /** Null when it was written and read back correctly, else what went wrong. */
    static String write(Tag tag, byte[] ndef) {
        TagTechnology link = null;
        String result;
        try {
            if (MifareClassic.get(tag) != null) result = classic((MifareClassic) (link = MifareClassic.get(tag)), ndef);
            else if (MifareUltralight.get(tag) != null) result = type2((NfcA) (link = NfcA.get(tag)), ndef);
            else if (IsoDep.get(tag) != null) result = type4((IsoDep) (link = IsoDep.get(tag)), ndef);
            else result = "This kind of tag can't be written by the watch";
        } catch (IOException | RuntimeException e) {
            boolean there = false;
            try { there = link != null && link.isConnected(); } catch (RuntimeException ignored) { }
            Log.i("NfcKit", "write stopped: " + e + ", still there=" + there);
            result = there && "refused".equals(e.getMessage()) ? LOCKED : LOST;
        } finally {
            try { if (link != null) link.close(); } catch (IOException | RuntimeException ignored) { }
        }
        Log.i("NfcKit", "write: " + (result == null ? "ok, " + ndef.length + " bytes" : result));
        return result;
    }

    private static String tooBig(int needs, int holds) { return "Too big: needs " + needs + " bytes, the tag holds " + holds; }

    private static String classic(MifareClassic c, byte[] ndef) throws IOException {
        c.connect();
        byte[] plan = AreaWriter.plan(new byte[0], ndef, 16);
        int most = Math.min(16, c.getSectorCount()) - 1, holds = most * 48;
        if (plan.length > holds) return tooBig(plan.length, holds);
        if (!c.authenticateSectorWithKeyA(1, MifareClassic.KEY_NFC_FORUM)) {
            if (!c.isConnected()) return LOST;
            return c.authenticateSectorWithKeyA(1, MifareClassic.KEY_DEFAULT) ? FORMAT : c.isConnected() ? LOCKED : LOST;
        }
        int[] open = {1};
        AreaWriter.write(new AreaWriter.Memory() {
            /** Unit 0 is the first block of sector 1; the key block at the end of each sector is skipped. */
            private int block(int unit) throws IOException {
                int sector = 1 + unit / 3;
                if (open[0] != sector) {
                    if (!c.authenticateSectorWithKeyA(sector, MifareClassic.KEY_NFC_FORUM)) throw new IOException("refused");
                    open[0] = sector;
                }
                return c.sectorToBlock(sector) + unit % 3;
            }

            @Override public byte[] read(int unit) throws IOException { return c.readBlock(block(unit)); }

            @Override public void write(int unit, byte[] data) throws IOException {
                int b = block(unit);
                try { c.writeBlock(b, data); } catch (IOException e) { throw new IOException("refused", e); }
            }
        }, plan, 0, 16);
        return null;
    }

    private static String type2(NfcA a, byte[] ndef) throws IOException {
        a.connect();
        byte[] first = a.transceive(new byte[] {0x30, 0});
        if (first.length < 16) return LOST;
        if (first[12] != (byte) 0xE1) return FORMAT;
        if ((first[15] & 0x0F) != 0) return LOCKED;
        int holds = (first[14] & 0xFF) * 8;
        byte[] start = new byte[Math.min(16, holds)]; // lock settings, if any, come first
        System.arraycopy(a.transceive(new byte[] {0x30, 4}), 0, start, 0, start.length);
        int at = Math.max(0, Tlv.start(start));
        byte[] plan = AreaWriter.plan(Arrays.copyOf(start, at), ndef, 4);
        if (plan.length > holds) return tooBig(plan.length, holds);
        AreaWriter.write(new AreaWriter.Memory() {
            @Override public byte[] read(int unit) throws IOException { return a.transceive(new byte[] {0x30, (byte) (4 + unit)}); }

            @Override public void write(int unit, byte[] d) throws IOException {
                byte[] r = a.transceive(new byte[] {(byte) 0xA2, (byte) (4 + unit), d[0], d[1], d[2], d[3]});
                if (r.length > 0 && (r[0] & 0x0F) != 0x0A) throw new IOException("refused");
            }
        }, plan, at, 4);
        return null;
    }

    private static String type4(IsoDep card, byte[] ndef) throws IOException {
        card.connect();
        card.setTimeout(1500);
        if (!TagReader.ok(card.transceive(Hex.parse("00A4040007D276000085010100")))) return "This card can't hold links";
        if (!TagReader.ok(card.transceive(Hex.parse("00A4000C02E103")))) return "This card can't hold links";
        byte[] cc = card.transceive(Hex.parse("00B000000F"));
        if (!TagReader.ok(cc) || cc.length < 17) return LOST;
        if (cc[14] != 0) return LOCKED;
        int step = Math.min(0xF0, (cc[5] & 0xFF) << 8 | cc[6] & 0xFF), holds = ((cc[11] & 0xFF) << 8 | cc[12] & 0xFF) - 2;
        if (ndef.length > holds) return tooBig(ndef.length, holds);
        if (step < 2 || !TagReader.ok(card.transceive(new byte[] {0, (byte) 0xA4, 0, 0x0C, 2, cc[9], cc[10]}))) return LOST;
        update(card, 0, new byte[2]);
        for (int o = 0; o < ndef.length; o += step) update(card, o + 2, Arrays.copyOfRange(ndef, o, Math.min(ndef.length, o + step)));
        update(card, 0, new byte[] {(byte) (ndef.length >> 8), (byte) ndef.length});
        ByteArrayOutputStream back = new ByteArrayOutputStream();
        while (back.size() < ndef.length) {
            byte[] some = TagReader.part(card, back.size() + 2, Math.min(step, ndef.length - back.size()));
            back.write(some, 0, some.length);
        }
        return Arrays.equals(back.toByteArray(), ndef) ? null : LOST;
    }

    private static void update(IsoDep card, int offset, byte[] data) throws IOException {
        byte[] cmd = new byte[5 + data.length];
        cmd[1] = (byte) 0xD6;
        cmd[2] = (byte) (offset >> 8);
        cmd[3] = (byte) offset;
        cmd[4] = (byte) data.length;
        System.arraycopy(data, 0, cmd, 5, data.length);
        if (!TagReader.ok(card.transceive(cmd))) throw new IOException("refused");
    }
}
