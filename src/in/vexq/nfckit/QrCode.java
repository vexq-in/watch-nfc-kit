package in.vexq.nfckit;

import java.util.Arrays;

/** Makes a QR code (byte mode, versions 1 to 20). Plain Java; the results are checked with macOS's own reader. */
final class QrCode {
    private static final int[][] CHECK = { // check bytes per block, by version, for levels L and M
            {0, 7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28},
            {0, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26}};
    private static final int[][] BLOCKS = {
            {0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8},
            {0, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16}};
    private static final int MAX = 20;

    final int size;
    private final boolean[][] dark, fixed;
    private final int version, level;

    /** Null when there is too much for a code this watch can show. */
    static QrCode of(byte[] data) {
        for (int v = 1; v <= MAX; v++) for (int level = 1; level >= 0; level--) {
            // The sturdier level first; the plain one only when it keeps the code from growing.
            if (12 + data.length * 8 + (v < 10 ? 0 : 8) <= dataBytes(v, level) * 8) return new QrCode(v, level, data);
        }
        return null;
    }

    boolean dark(int x, int y) { return dark[y][x]; }

    private static int rawBits(int v) {
        int n = (16 * v + 128) * v + 64;
        if (v >= 2) { int a = v / 7 + 2; n -= (25 * a - 10) * a - 55; if (v >= 7) n -= 36; }
        return n;
    }

    private static int dataBytes(int v, int level) { return rawBits(v) / 8 - CHECK[level][v] * BLOCKS[level][v]; }

    private QrCode(int version, int level, byte[] data) {
        this.version = version;
        this.level = level;
        size = version * 4 + 17;
        dark = new boolean[size][size];
        fixed = new boolean[size][size];
        patterns();
        place(withChecks(bits(data)));
        int best = 0, least = Integer.MAX_VALUE;
        for (int m = 0; m < 8; m++) {
            mask(m); format(m);
            int p = penalty();
            if (p < least) { least = p; best = m; }
            mask(m); // the same again takes it off
        }
        mask(best);
        format(best);
    }

    private byte[] bits(byte[] data) {
        byte[] out = new byte[dataBytes(version, level)];
        int[] at = {0};
        put(out, at, 4, 4);
        put(out, at, data.length, version < 10 ? 8 : 16);
        for (byte b : data) put(out, at, b & 0xFF, 8);
        at[0] = Math.min(out.length * 8, at[0] + 4);
        for (int i = (at[0] + 7) / 8, pad = 0xEC; i < out.length; i++, pad ^= 0xEC ^ 0x11) out[i] = (byte) pad;
        return out;
    }

    private static void put(byte[] out, int[] at, int value, int count) {
        for (int i = count - 1; i >= 0; i--, at[0]++) out[at[0] >> 3] |= (value >> i & 1) << (7 - (at[0] & 7));
    }

    private byte[] withChecks(byte[] data) {
        int blocks = BLOCKS[level][version], check = CHECK[level][version], raw = rawBits(version) / 8, shortOnes = blocks - raw % blocks, shortLength = raw / blocks;
        byte[][] parts = new byte[blocks][];
        byte[] divisor = divisor(check);
        for (int i = 0, k = 0; i < blocks; i++) {
            byte[] d = Arrays.copyOfRange(data, k, k + shortLength - check + (i < shortOnes ? 0 : 1));
            k += d.length;
            byte[] block = Arrays.copyOf(d, shortLength + 1);
            System.arraycopy(remainder(d, divisor), 0, block, block.length - check, check);
            parts[i] = block;
        }
        byte[] out = new byte[raw];
        for (int i = 0, k = 0; i < parts[0].length; i++) for (int j = 0; j < blocks; j++) {
            if (i != shortLength - check || j >= shortOnes) out[k++] = parts[j][i]; // short blocks have a gap there
        }
        return out;
    }

    private static byte[] divisor(int degree) {
        byte[] out = new byte[degree];
        out[degree - 1] = 1;
        for (int i = 0, root = 1; i < degree; i++, root = times(root, 2)) for (int j = 0; j < degree; j++) {
            out[j] = (byte) times(out[j] & 0xFF, root);
            if (j + 1 < degree) out[j] ^= out[j + 1];
        }
        return out;
    }

    private static byte[] remainder(byte[] data, byte[] divisor) {
        byte[] out = new byte[divisor.length];
        for (byte b : data) {
            int factor = (b ^ out[0]) & 0xFF;
            System.arraycopy(out, 1, out, 0, out.length - 1);
            out[out.length - 1] = 0;
            for (int i = 0; i < out.length; i++) out[i] ^= times(divisor[i] & 0xFF, factor);
        }
        return out;
    }

    private static int times(int a, int b) {
        int z = 0;
        for (int i = 7; i >= 0; i--) z = z << 1 ^ (z >>> 7) * 0x11D ^ (b >>> i & 1) * a;
        return z;
    }

    private void set(int x, int y, boolean on) { dark[y][x] = on; fixed[y][x] = true; }

    private void patterns() {
        for (int i = 0; i < size; i++) { set(6, i, i % 2 == 0); set(i, 6, i % 2 == 0); }
        int[][] corners = {{3, 3}, {size - 4, 3}, {3, size - 4}};
        for (int[] c : corners) for (int dy = -4; dy <= 4; dy++) for (int dx = -4; dx <= 4; dx++) {
            int far = Math.max(Math.abs(dx), Math.abs(dy)), x = c[0] + dx, y = c[1] + dy;
            if (x >= 0 && x < size && y >= 0 && y < size) set(x, y, far != 2 && far != 4);
        }
        int[] at = alignment();
        for (int i = 0; i < at.length; i++) for (int j = 0; j < at.length; j++) {
            if (i == 0 && j == 0 || i == 0 && j == at.length - 1 || i == at.length - 1 && j == 0) continue;
            for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) set(at[i] + dx, at[j] + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
        }
        format(0);
        if (version < 7) return;
        int rest = version;
        for (int i = 0; i < 12; i++) rest = rest << 1 ^ (rest >>> 11) * 0x1F25;
        int bits = version << 12 | rest;
        for (int i = 0; i < 18; i++) {
            boolean on = (bits >>> i & 1) != 0;
            set(size - 11 + i % 3, i / 3, on);
            set(i / 3, size - 11 + i % 3, on);
        }
    }

    private int[] alignment() {
        if (version == 1) return new int[0];
        int n = version / 7 + 2, step = (version * 8 + n * 3 + 5) / (n * 4 - 4) * 2;
        int[] out = new int[n];
        out[0] = 6;
        for (int i = n - 1, p = size - 7; i >= 1; i--, p -= step) out[i] = p;
        return out;
    }

    private void format(int mask) {
        int data = (level == 0 ? 1 : 0) << 3 | mask, rest = data;
        for (int i = 0; i < 10; i++) rest = rest << 1 ^ (rest >>> 9) * 0x537;
        int bits = (data << 10 | rest) ^ 0x5412;
        for (int i = 0; i <= 5; i++) set(8, i, (bits >>> i & 1) != 0);
        set(8, 7, (bits >>> 6 & 1) != 0);
        set(8, 8, (bits >>> 7 & 1) != 0);
        set(7, 8, (bits >>> 8 & 1) != 0);
        for (int i = 9; i < 15; i++) set(14 - i, 8, (bits >>> i & 1) != 0);
        for (int i = 0; i < 8; i++) set(size - 1 - i, 8, (bits >>> i & 1) != 0);
        for (int i = 8; i < 15; i++) set(8, size - 15 + i, (bits >>> i & 1) != 0);
        set(8, size - 8, true);
    }

    private void place(byte[] all) {
        int i = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int v = 0; v < size; v++) for (int j = 0; j < 2; j++) {
                int x = right - j, y = (right + 1 & 2) == 0 ? size - 1 - v : v;
                if (fixed[y][x] || i >= all.length * 8) continue;
                dark[y][x] = (all[i >> 3] >>> (7 - (i & 7)) & 1) != 0;
                i++;
            }
        }
    }

    private void mask(int m) {
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
            boolean flip;
            switch (m) {
                case 0: flip = (x + y) % 2 == 0; break;
                case 1: flip = y % 2 == 0; break;
                case 2: flip = x % 3 == 0; break;
                case 3: flip = (x + y) % 3 == 0; break;
                case 4: flip = (x / 3 + y / 2) % 2 == 0; break;
                case 5: flip = x * y % 2 + x * y % 3 == 0; break;
                case 6: flip = (x * y % 2 + x * y % 3) % 2 == 0; break;
                default: flip = ((x + y) % 2 + x * y % 3) % 2 == 0;
            }
            if (flip && !fixed[y][x]) dark[y][x] ^= true;
        }
    }

    /** How hard this pattern is to scan: long runs, solid squares, false corners, and too much of one colour. */
    private int penalty() {
        int out = 0, on = 0;
        for (int turn = 0; turn < 2; turn++) for (int a = 0; a < size; a++) {
            int run = 0, seen = 0;
            boolean last = false;
            for (int b = 0; b < size; b++) {
                boolean d = turn == 0 ? dark[a][b] : dark[b][a];
                if (b > 0 && d == last) { run++; if (run == 5) out += 3; else if (run > 5) out++; }
                else run = 1;
                last = d;
                seen = (seen << 1 | (d ? 1 : 0)) & 0x7FF;
                if (b >= 10 && (seen == 0x5D0 || seen == 0x05D)) out += 40;
                if (turn == 0 && d) on++;
            }
        }
        for (int y = 0; y + 1 < size; y++) for (int x = 0; x + 1 < size; x++) if (dark[y][x] == dark[y][x + 1] && dark[y][x] == dark[y + 1][x] && dark[y][x] == dark[y + 1][x + 1]) out += 3;
        int total = size * size;
        return out + ((Math.abs(on * 20 - total * 10) + total - 1) / total - 1) * 10;
    }
}
