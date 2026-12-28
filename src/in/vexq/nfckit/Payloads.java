package in.vexq.nfckit;

import java.io.ByteArrayOutputStream;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Builds what goes inside each kind of tag. Plain Java, tested on the Mac (test/ExtrasTest.java). */
final class Payloads {
    private Payloads() {}

    /** Digits and a leading + only. Ten digits on their own are an Indian mobile number. */
    static String phone(String typed) {
        String d = typed.replaceAll("[^0-9+]", "").replaceAll("(?<!^)\\+", "");
        if (d.startsWith("00")) d = "+" + d.substring(2);
        if (d.matches("[6-9][0-9]{9}")) return "+91" + d;
        return d.matches("0[6-9][0-9]{9}") ? "+91" + d.substring(1) : d;
    }

    static String encode(String s) {
        try { return URLEncoder.encode(s, "UTF-8").replace("+", "%20"); } catch (UnsupportedEncodingException e) { throw new AssertionError(e); }
    }

    private static String ask(String base, String... pairs) {
        StringBuilder out = new StringBuilder(base);
        boolean first = !base.contains("?");
        for (int i = 0; i < pairs.length; i += 2) {
            if (pairs[i + 1].isEmpty()) continue;
            out.append(first ? '?' : '&').append(pairs[i]).append('=').append(encode(pairs[i + 1]));
            first = false;
        }
        return out.toString();
    }

    static String call(String number) { return "tel:" + phone(number); }

    static String sms(String number, String words) { return ask("sms:" + phone(number), "body", words); }

    static String mail(String to, String subject) { return ask("mailto:" + to.trim(), "subject", subject); }

    static String whatsapp(String number, String words) { return ask("https://wa.me/" + phone(number).replace("+", ""), "text", words); }

    static String upi(String id, String name, String amount) {
        // The @ must stay as it is: some payment apps do not decode it.
        return ask("upi://pay?pa=" + encode(id.trim()).replace("%40", "@"), "pn", name, "am", amount, "cu", "INR");
    }

    static String place(String where) { return ask("https://maps.google.com/", "q", where.trim()); }

    static String vcard(String name, String number, String mail, String company) {
        StringBuilder v = new StringBuilder("BEGIN:VCARD\r\nVERSION:3.0\r\nN:");
        int space = name.trim().lastIndexOf(' ');
        String first = space < 0 ? name.trim() : name.trim().substring(0, space), last = space < 0 ? "" : name.trim().substring(space + 1);
        v.append(plain(last)).append(';').append(plain(first)).append(";;;\r\nFN:").append(plain(name.trim())).append("\r\n");
        if (!company.isEmpty()) v.append("ORG:").append(plain(company)).append("\r\n");
        if (!number.isEmpty()) v.append("TEL;TYPE=CELL:").append(phone(number)).append("\r\n");
        if (!mail.isEmpty()) v.append("EMAIL:").append(plain(mail.trim())).append("\r\n");
        return v.append("END:VCARD\r\n").toString();
    }

    private static String plain(String s) { return s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n"); }

    /** One line of a contact card, or null. */
    static String vcardLine(String card, String key) {
        for (String line : card.split("\\r?\\n")) {
            int colon = line.indexOf(':');
            if (colon > 0 && line.substring(0, colon).split(";")[0].equalsIgnoreCase(key)) return line.substring(colon + 1).replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\");
        }
        return null;
    }

    /** What Android phones expect on a Wi-Fi tag (application/vnd.wfa.wsc). No password means an open network. */
    static byte[] wifi(String name, String password) {
        boolean open = password.isEmpty();
        ByteArrayOutputStream in = new ByteArrayOutputStream(), out = new ByteArrayOutputStream();
        put(in, 0x1026, new byte[] {1});
        put(in, 0x1045, name.getBytes(StandardCharsets.UTF_8));
        put(in, 0x1003, new byte[] {0, (byte) (open ? 0x01 : 0x20)});
        put(in, 0x100F, new byte[] {0, (byte) (open ? 0x01 : 0x08)});
        put(in, 0x1027, password.getBytes(StandardCharsets.UTF_8));
        put(in, 0x1020, new byte[] {-1, -1, -1, -1, -1, -1});
        put(out, 0x100E, in.toByteArray());
        return out.toByteArray();
    }

    private static void put(ByteArrayOutputStream out, int type, byte[] value) {
        out.write(type >> 8); out.write(type); out.write(value.length >> 8); out.write(value.length);
        out.write(value, 0, value.length);
    }

    /** The same network as a QR code, which iPhones understand too. */
    static String wifiQr(String name, String password) {
        return "WIFI:T:" + (password.isEmpty() ? "nopass" : "WPA") + ";S:" + quoted(name) + (password.isEmpty() ? "" : ";P:" + quoted(password)) + ";;";
    }

    private static String quoted(String s) { return s.replaceAll("([\\\\;,:\"])", "\\\\$1"); }
}
