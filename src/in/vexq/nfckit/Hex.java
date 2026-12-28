package in.vexq.nfckit;

final class Hex {
    private Hex() {}

    static String of(byte[] b, String between) {
        StringBuilder s = new StringBuilder();
        for (byte v : b) {
            if (s.length() > 0) s.append(between);
            s.append(Character.forDigit(v >> 4 & 15, 16)).append(Character.forDigit(v & 15, 16));
        }
        return s.toString().toUpperCase(java.util.Locale.ROOT);
    }

    static byte[] parse(String s) {
        byte[] b = new byte[s.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return b;
    }
}
