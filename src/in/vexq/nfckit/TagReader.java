package in.vexq.nfckit;

import android.nfc.Tag;
import android.nfc.tech.IsoDep;
import android.nfc.tech.MifareClassic;
import android.nfc.tech.MifareUltralight;
import android.nfc.tech.NfcA;
import android.nfc.tech.NfcB;
import android.nfc.tech.NfcBarcode;
import android.nfc.tech.NfcF;
import android.nfc.tech.NfcV;
import android.nfc.tech.TagTechnology;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reads whatever one tag gives without a secret key. The watch's antenna is weak and contact often drops,
 * so this keeps what it has: call read() again when the same tag comes back and it carries on.
 */
final class TagReader {
    private static final int TODO = 0, OPEN = 1, FORUM = 2, LOCKED = 3;

    private final byte[] id;
    private final Map<String, String> facts = new LinkedHashMap<>();
    private final TreeMap<Integer, byte[]> memory = new TreeMap<>();
    private int[] sectors;
    private int total;
    private byte[] lastKey;

    String kind = "NFC tag";
    volatile byte[] ndef;
    /** Everything this tag will give has been read. */
    volatile boolean complete;
    private volatile String summary = "";
    /** Called once, on the NFC thread, as soon as the link or text is known. */
    Runnable onContents;

    /** Stop as soon as the link or text has been read, and leave the rest of the memory. */
    private final boolean quick;

    TagReader(Tag tag) { this(tag, false); }

    TagReader(Tag tag, boolean quick) { id = tag.getId(); this.quick = quick; }

    /** Bank cards and phones show a new made-up ID every time. */
    boolean hasRandomId() { return id.length == 4 && id[0] == 8; }

    String idText() { return id.length == 0 ? "none" : Hex.of(id, ":"); }

    boolean isFor(Tag tag) { return Arrays.equals(id, tag.getId()); }

    String contents() { return ndef == null ? "No link or text on it" : Records.describe(ndef); }

    String progress() { return total == 0 ? "Contact was lost." : "Read " + done() + " of " + total + " parts."; }

    /** How much of the tag has been read, 0 to 1. */
    float share() { int all = total; return all == 0 ? 0 : Math.min(1, done() / (float) all); }

    private int done() {
        if (sectors == null) return memory.size();
        int n = 0;
        for (int s : sectors) if (s != TODO) n++;
        return n;
    }

    /** What was known at the last pause in reading, so it is safe to use while reading goes on. */
    String details() { return summary; }

    private void contentsKnown() {
        if (onContents == null || ndef == null) return;
        summarise();
        Runnable tell = onContents;
        onContents = null;
        tell.run();
    }

    private void summarise() {
        StringBuilder s = new StringBuilder("Type: ").append(kind);
        for (Map.Entry<String, String> f : facts.entrySet()) s.append('\n').append(f.getKey()).append(": ").append(f.getValue());
        if (!memory.isEmpty()) {
            s.append("\n\nMemory");
            for (Map.Entry<Integer, byte[]> m : memory.entrySet()) s.append(String.format("\n%02X  ", m.getKey())).append(Hex.of(m.getValue(), " "));
        }
        summary = s.toString();
    }

    void read(Tag tag) {
        facts.put("ID", idText() + (hasRandomId() ? " (changes every time)" : ""));
        StringBuilder tech = new StringBuilder();
        for (String t : tag.getTechList()) tech.append(tech.length() > 0 ? ", " : "").append(t.substring(t.lastIndexOf('.') + 1));
        facts.put("Tech", tech.toString());
        NfcA a = NfcA.get(tag);
        if (a != null) facts.put("ATQA / SAK", Hex.of(a.getAtqa(), " ") + " / " + String.format("%02X", a.getSak()));

        TagTechnology link = null;
        try {
            if (MifareClassic.get(tag) != null) classic((MifareClassic) (link = MifareClassic.get(tag)));
            else if (MifareUltralight.get(tag) != null) type2((NfcA) (link = a));
            else if (NfcV.get(tag) != null) vicinity((NfcV) (link = NfcV.get(tag)));
            else if (IsoDep.get(tag) != null) smartCard((IsoDep) (link = IsoDep.get(tag)), NfcB.get(tag) != null);
            else if (NfcF.get(tag) != null) {
                kind = "FeliCa card";
                facts.put("System code", Hex.of(NfcF.get(tag).getSystemCode(), ""));
                facts.put("Note", "the watch shows only the ID of this kind");
                complete = true;
            } else if (NfcBarcode.get(tag) != null) {
                kind = "NFC barcode";
                memory.put(0, NfcBarcode.get(tag).getBarcode());
                complete = true;
            } else {
                if (a != null && (a.getSak() & 0x08) != 0) kind = "MIFARE Classic";
                complete = true;
            }
        } catch (IOException | RuntimeException lost) {
            Log.i("NfcKit", "contact lost: " + lost + ", " + progress());
        } finally {
            close(link);
        }
        summarise();
        Log.i("NfcKit", "read: kind=" + kind + " complete=" + complete + " parts=" + done() + "/" + total + " ndef=" + (ndef == null ? -1 : ndef.length));
    }

    private void space(int used, int max, boolean writable) {
        facts.put("Space", used + " of " + max + " bytes used");
        facts.put("Can be changed", writable ? "yes" : "no, it is locked");
    }

    /** After a refusal: still there means the tag said no; gone means contact was lost. */
    private static void mustBeThere(TagTechnology t) throws IOException {
        if (!t.isConnected()) throw new IOException("gone");
    }

    /** Only tries the published factory keys, so sectors with a private key stay locked. */
    private void classic(MifareClassic c) throws IOException {
        kind = "MIFARE Classic " + c.getSize() / 1024 + "K";
        total = c.getSectorCount();
        if (sectors == null) sectors = new int[total];
        c.connect();
        for (int i = 0; i < total; i++) {
            int s = i == 0 ? 1 : i == 1 ? 0 : i; // links start in sector 1, so that one goes first
            if (sectors[s] != TODO || quick && s == 0) continue; // sector 0 never holds the link
            byte[] key = quick ? c.authenticateSectorWithKeyA(s, MifareClassic.KEY_NFC_FORUM) ? MifareClassic.KEY_NFC_FORUM : null : open(c, s);
            if (quick && key == null) { mustBeThere(c); break; } // no link on this one
            if (key == null) { mustBeThere(c); sectors[s] = LOCKED; continue; }
            int first = c.sectorToBlock(s), count = c.getBlockCountInSector(s);
            for (int b = first; b < first + (quick ? count - 1 : count); b++) {
                if (memory.containsKey(b)) continue;
                try {
                    memory.put(b, c.readBlock(b));
                } catch (IOException refused) {
                    mustBeThere(c);
                    c.authenticateSectorWithKeyA(s, key); // a refused block ends the session
                }
            }
            sectors[s] = key == MifareClassic.KEY_NFC_FORUM ? FORUM : OPEN;
            if (ndef == null && sectors[s] == FORUM) classicNdef(c);
            contentsKnown();
            if (quick && ndef != null) break;
        }
        if (quick) { complete = true; return; }
        int locked = 0;
        for (int s : sectors) if (s == LOCKED) locked++;
        facts.put("Sectors", total - locked + " open, " + locked + " locked");
        complete = true;
    }

    private byte[] open(MifareClassic c, int sector) throws IOException {
        byte[][] keys = sector == 0
                ? new byte[][] {MifareClassic.KEY_MIFARE_APPLICATION_DIRECTORY, MifareClassic.KEY_DEFAULT}
                : new byte[][] {lastKey, MifareClassic.KEY_NFC_FORUM, MifareClassic.KEY_DEFAULT, MifareClassic.KEY_MIFARE_APPLICATION_DIRECTORY};
        for (int i = 0; i < keys.length; i++) {
            if (keys[i] == null || i > 0 && keys[i] == lastKey) continue;
            if (c.authenticateSectorWithKeyA(sector, keys[i])) {
                if (sector > 0) lastKey = keys[i];
                return keys[i];
            }
            mustBeThere(c);
        }
        return null;
    }

    private void classicNdef(MifareClassic c) {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        for (int s = 1; s < total && sectors[s] != TODO; s++) {
            if (sectors[s] != FORUM || s == 16) continue; // sector 16 is a directory on big cards
            int first = c.sectorToBlock(s), count = c.getBlockCountInSector(s) - 1; // the last block holds keys
            for (int b = first; b < first + count; b++) if (memory.containsKey(b)) data.write(memory.get(b), 0, 16);
        }
        ndef = Tlv.ndef(data.toByteArray());
    }

    /** NTAG and MIFARE Ultralight: pages of 4 bytes, read 4 pages at a time. */
    private void type2(NfcA a) throws IOException {
        kind = "MIFARE Ultralight or NTAG";
        a.connect();
        if (total == 0) {
            pages(a, 0);
            byte[] cc = memory.get(3);
            int size = (cc[2] & 0xFF) * 8;
            boolean formatted = cc[0] == (byte) 0xE1;
            total = !formatted ? 16 : size == 144 ? 45 : size == 496 ? 135 : size == 872 ? 231 : 4 + size / 4;
            if (formatted) kind = size == 144 ? "NTAG213" : size == 496 ? "NTAG215" : size == 872 ? "NTAG216" : kind;
            facts.put("Chip", kind);
        }
        kind = facts.get("Chip");
        for (int p = 4; p < total; p += 4) {
            if (memory.containsKey(p)) continue;
            try {
                pages(a, p);
            } catch (IOException refused) {
                mustBeThere(a);
                facts.put("Note", "the rest of the memory is locked");
                break;
            }
            if (ndef == null) type2Ndef();
            contentsKnown();
            if (quick && ndef != null) { complete = true; return; }
        }
        type2Ndef();
        complete = true;
    }

    private void pages(NfcA a, int p) throws IOException {
        byte[] four = a.transceive(new byte[] {0x30, (byte) p});
        if (four.length < 16) throw new IOException("refused");
        for (int i = 0; i < 4 && (total == 0 || p + i < total); i++) memory.put(p + i, Arrays.copyOfRange(four, i * 4, i * 4 + 4));
    }

    private void type2Ndef() {
        byte[] cc = memory.get(3);
        if (cc[0] != (byte) 0xE1) return;
        ndef = Tlv.ndef(joined(4));
        if (ndef != null) space(ndef.length, (cc[2] & 0xFF) * 8, (cc[3] & 0x0F) == 0);
    }

    /** Memory from one block on, up to the first gap. */
    private byte[] joined(int from) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = from; memory.containsKey(i); i++) out.write(memory.get(i), 0, memory.get(i).length);
        return out.toByteArray();
    }

    /** ISO 15693 tags, as used on books and ski passes. */
    private void vicinity(NfcV v) throws IOException {
        kind = "ISO 15693 tag";
        byte[] ask = new byte[11];
        ask[0] = 0x22;
        ask[1] = 0x20;
        System.arraycopy(id, 0, ask, 2, Math.min(8, id.length));
        v.connect();
        for (int b = memory.size(); b < 256; b++) {
            ask[10] = (byte) b;
            byte[] got;
            try {
                got = v.transceive(ask);
            } catch (IOException silent) {
                mustBeThere(v); // most tags stop answering after their last block
                break;
            }
            if (got.length < 2 || got[0] != 0) break;
            memory.put(b, Arrays.copyOfRange(got, 1, got.length));
        }
        byte[] all = joined(0);
        if (all.length > 8 && (all[0] == (byte) 0xE1 || all[0] == (byte) 0xE2)) {
            int start = all[2] == 0 ? 8 : 4;
            ndef = Tlv.ndef(Arrays.copyOfRange(all, start, all.length));
            if (ndef != null) space(ndef.length, all.length - start, (all[1] & 3) == 0);
        }
        complete = true;
    }

    private void smartCard(IsoDep card, boolean typeB) throws IOException {
        kind = "Smart card";
        facts.put("Standard", typeB ? "ISO 14443-4 B" : "ISO 14443-4 A");
        byte[] extra = typeB ? card.getHiLayerResponse() : card.getHistoricalBytes();
        if (extra != null && extra.length > 0) facts.put("Card info", Hex.of(extra, " "));
        card.connect();
        card.setTimeout(1500);
        if (!ok(card.transceive(Hex.parse("00A4040007D276000085010100")))) {
            facts.put("Note", "bank, travel and ID cards keep their contents locked");
            complete = true;
            return;
        }
        if (ok(card.transceive(Hex.parse("00A4000C02E103")))) {
            byte[] cc = card.transceive(Hex.parse("00B000000F"));
            if (ok(cc) && cc.length >= 17) {
                kind = "Type 4 tag";
                int step = Math.min(0xF0, (cc[3] & 0xFF) << 8 | cc[4] & 0xFF), max = ((cc[11] & 0xFF) << 8 | cc[12] & 0xFF) - 2;
                if (step > 0 && ok(card.transceive(new byte[] {0, (byte) 0xA4, 0, 0x0C, 2, cc[9], cc[10]}))) {
                    byte[] size = part(card, 0, 2);
                    int length = (size[0] & 0xFF) << 8 | size[1] & 0xFF;
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    while (out.size() < length) {
                        byte[] some = part(card, out.size() + 2, Math.min(step, length - out.size()));
                        out.write(some, 0, some.length);
                    }
                    ndef = out.toByteArray();
                    space(length, max, cc[14] == 0);
                }
            }
        }
        complete = true;
    }

    static boolean ok(byte[] r) { return r.length >= 2 && r[r.length - 2] == (byte) 0x90 && r[r.length - 1] == 0; }

    static byte[] part(IsoDep card, int offset, int length) throws IOException {
        byte[] r = card.transceive(new byte[] {0, (byte) 0xB0, (byte) (offset >> 8), (byte) offset, (byte) length});
        if (!ok(r) || r.length != length + 2) throw new IOException("short read");
        return Arrays.copyOf(r, length);
    }

    private static void close(TagTechnology t) {
        try { if (t != null) t.close(); } catch (IOException | RuntimeException ignored) { }
    }
}
