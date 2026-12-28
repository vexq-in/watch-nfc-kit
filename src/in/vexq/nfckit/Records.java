package in.vexq.nfckit;

import android.net.Uri;
import android.nfc.FormatException;
import android.nfc.NdefMessage;
import android.nfc.NdefRecord;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns tag contents (NDEF) into words, and words into tag contents. */
final class Records {
    private Records() {}

    static byte[] link(String value) { return new NdefMessage(NdefRecord.createUri(value)).toByteArray(); }

    static byte[] text(String value) { return new NdefMessage(NdefRecord.createTextRecord("en", value)).toByteArray(); }

    static byte[] mime(String type, byte[] body) { return new NdefMessage(NdefRecord.createMime(type, body)).toByteArray(); }

    static byte[] app(String id) { return new NdefMessage(NdefRecord.createApplicationRecord(id)).toByteArray(); }

    /** What a wiped tag holds: one record that says "nothing here". */
    static final byte[] NOTHING = {(byte) 0xD0, 0, 0};

    static boolean blank(byte[] ndef) {
        NdefMessage m = ndef == null ? null : parse(ndef);
        if (m == null) return ndef == null || ndef.length == 0;
        for (NdefRecord r : m.getRecords()) if (r.getTnf() != NdefRecord.TNF_EMPTY) return false;
        return true;
    }

    /** Which kind of tag this is, or null when it is something unusual. */
    static Template template(byte[] ndef) {
        NdefMessage m = ndef == null || blank(ndef) ? null : parse(ndef);
        if (m == null) return null;
        NdefRecord r = m.getRecords()[0];
        String type = new String(r.getType(), StandardCharsets.US_ASCII);
        if (is(r, NdefRecord.RTD_TEXT)) return Template.TEXT;
        if (type.equals("application/vnd.wfa.wsc")) return Template.WIFI;
        if (type.equalsIgnoreCase("text/vcard") || type.equalsIgnoreCase("text/x-vcard")) return Template.CONTACT;
        if (type.equals("android.com:pkg")) return Template.APP;
        Uri u = r.toUri();
        if (u == null) return null;
        String scheme = String.valueOf(u.getScheme()).toLowerCase(Locale.ROOT), host = String.valueOf(u.getHost()).toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
        switch (scheme) {
            case "tel": return Template.CALL;
            case "sms": case "smsto": return Template.SMS;
            case "mailto": return Template.MAIL;
            case "upi": return Template.UPI;
            case "geo": return Template.PLACE;
            default:
        }
        if (host.equals("wa.me")) return Template.WHATSAPP;
        if (host.equals("maps.google.com") || host.equals("maps.app.goo.gl")) return Template.PLACE;
        return network(u.toString()) != null ? Template.SOCIAL : Template.LINK;
    }

    private static String[] network(String link) {
        String l = brief(link);
        for (String[] n : Template.NETWORKS) {
            String base = brief(n[1] + "x").replaceFirst("x$", "");
            if (l.startsWith(base) && l.length() > base.length() && l.indexOf('/', base.length()) < 0) return new String[] {n[0], l.substring(base.length())};
        }
        return null;
    }

    /** The contents in facts, one "Name: value" a line. */
    static String facts(byte[] ndef) {
        Template t = template(ndef);
        if (t == null) return "Contents: " + (blank(ndef) ? "nothing" : describe(ndef).replace('\n', ' '));
        NdefRecord r = parse(ndef).getRecords()[0];
        Uri u = r.toUri();
        StringBuilder out = new StringBuilder();
        switch (t) {
            case TEXT: add(out, "Text", textOf(r)); break;
            case WIFI: add(out, "Network", words(field(r.getPayload(), 0x1045))); add(out, "Password", words(field(r.getPayload(), 0x1027))); break;
            case APP: add(out, "App", appName(r)); add(out, "App ID", words(r.getPayload())); break;
            case CONTACT:
                String card = words(r.getPayload());
                add(out, "Name", Payloads.vcardLine(card, "FN")); add(out, "Phone", Payloads.vcardLine(card, "TEL"));
                add(out, "Email", Payloads.vcardLine(card, "EMAIL")); add(out, "Company", Payloads.vcardLine(card, "ORG"));
                break;
            case CALL: add(out, "Number", target(u)); break;
            case SMS: add(out, "To", target(u)); add(out, "Message", ask(u, "body")); break;
            case MAIL: add(out, "To", target(u)); add(out, "Subject", ask(u, "subject")); break;
            case WHATSAPP: add(out, "Number", "+" + u.getLastPathSegment()); add(out, "Message", ask(u, "text")); break;
            case UPI: add(out, "Pay to", ask(u, "pa")); add(out, "Name", ask(u, "pn")); add(out, "Amount", ask(u, "am").isEmpty() ? "" : "₹" + ask(u, "am")); break;
            case PLACE: add(out, "Place", ask(u, "q").isEmpty() ? u.toString() : ask(u, "q")); break;
            case SOCIAL: String[] n = network(u.toString()); add(out, n[0], n[1]); add(out, "Link", u.toString()); break;
            default: add(out, "Link", u.toString());
        }
        int more = parse(ndef).getRecords().length - 1;
        if (more > 0) add(out, "Also", describe(ndef).replaceFirst("(?s)^[^\n]*\n", "").replace('\n', ' '));
        return out.toString();
    }

    private static void add(StringBuilder out, String name, String value) {
        if (value != null && !value.trim().isEmpty()) out.append(out.length() > 0 ? "\n" : "").append(name).append(": ").append(value.trim().replace('\n', ' '));
    }

    private static String words(byte[] b) { return b == null ? "" : new String(b, StandardCharsets.UTF_8); }

    /** The number or address in links like tel:, sms: and mailto:. */
    private static String target(Uri u) { return Uri.decode(u.getEncodedSchemeSpecificPart().replaceFirst("\\?.*$", "").replaceFirst("^//", "")); }

    /** A value after the question mark; also works for sms: and mailto:, which Android's own reader refuses. */
    private static String ask(Uri u, String key) {
        String all = u.toString();
        int q = all.indexOf('?');
        if (q < 0) return "";
        for (String pair : all.substring(q + 1).split("&")) if (pair.startsWith(key + "=")) return Uri.decode(pair.substring(key.length() + 1).replace("+", "%20"));
        return "";
    }

    private static String appName(NdefRecord r) {
        String id = words(r.getPayload());
        for (String[] a : Template.APPS) if (a[1].equals(id)) return a[0];
        return id;
    }

    /** The one thing to show big: the site, the network, the name on the card. */
    static String label(byte[] ndef) {
        Template t = template(ndef);
        if (t == null) return blank(ndef) ? "Empty" : describe(ndef);
        if (t == Template.LINK) return brief(parse(ndef).getRecords()[0].toUri().toString());
        if (t == Template.TEXT) return textOf(parse(ndef).getRecords()[0]);
        String[] lines = facts(ndef).split("\n");
        String first = lines[0];
        if (t == Template.UPI && lines.length > 1 && lines[1].startsWith("Name: ")) first = lines[1];
        return first.substring(first.indexOf(": ") + 2);
    }

    /** A link that can be opened, or null. */
    static String openable(byte[] ndef) {
        Template t = template(ndef);
        if (t == null || t == Template.TEXT || t == Template.WIFI || t == Template.CONTACT) return null;
        NdefRecord r = parse(ndef).getRecords()[0];
        return t == Template.APP ? "https://play.google.com/store/apps/details?id=" + words(r.getPayload()) : r.toUri().toString();
    }

    /** The same contents for a QR code. */
    static String qr(byte[] ndef) {
        Template t = template(ndef);
        if (t == null) return blank(ndef) ? null : describe(ndef);
        NdefRecord r = parse(ndef).getRecords()[0];
        if (t == Template.WIFI) return Payloads.wifiQr(words(field(r.getPayload(), 0x1045)), words(field(r.getPayload(), 0x1027)));
        if (t == Template.CONTACT) return words(r.getPayload());
        return t == Template.TEXT ? textOf(r) : openable(ndef);
    }

    /** Adds https:// unless the link already starts with something like tel:, mailto: or upi:. */
    static String tidyLink(String value) {
        String v = value.trim();
        if (!v.isEmpty() && !v.matches("(?s)[a-zA-Z][a-zA-Z0-9+-]*:.*")) v = "https://" + v;
        // Watch keyboards like to start with a capital; that never matters in a site's name.
        Matcher site = Pattern.compile("(?is)^(https?://[^/?#]*)(.*)$").matcher(v);
        return site.matches() ? site.group(1).toLowerCase(Locale.ROOT) + site.group(2) : v;
    }

    /** Without https:// and a closing slash, the way a browser shows it. */
    static String brief(String contents) { return contents.replaceFirst("^https?://(www\\.)?", "").replaceFirst("/$", ""); }

    static NdefMessage parse(byte[] ndef) {
        try {
            return ndef.length == 0 ? null : new NdefMessage(ndef);
        } catch (FormatException e) {
            return null;
        }
    }

    static String describe(byte[] ndef) {
        NdefMessage m = parse(ndef);
        if (m == null) return ndef.length == 0 ? "Empty" : "Unreadable contents";
        StringBuilder out = new StringBuilder();
        for (NdefRecord r : m.getRecords()) {
            if (out.length() > 0) out.append('\n');
            out.append(describe(r));
        }
        return out.toString();
    }

    /** The link in a tag that holds just one link, else null. */
    static String onlyLink(byte[] ndef) {
        NdefMessage m = parse(ndef);
        if (m == null || m.getRecords().length != 1) return null;
        NdefRecord r = m.getRecords()[0];
        return is(r, NdefRecord.RTD_URI) && r.toUri() != null ? r.toUri().toString() : null;
    }

    /** The words in a tag that holds just one text note, else null. */
    static String onlyText(byte[] ndef) {
        NdefMessage m = parse(ndef);
        return m != null && m.getRecords().length == 1 && is(m.getRecords()[0], NdefRecord.RTD_TEXT) ? textOf(m.getRecords()[0]) : null;
    }

    private static boolean is(NdefRecord r, byte[] type) {
        return r.getTnf() == NdefRecord.TNF_WELL_KNOWN && Arrays.equals(r.getType(), type);
    }

    private static String textOf(NdefRecord r) {
        byte[] p = r.getPayload();
        if (p.length == 0) return "";
        int skip = Math.min(p.length, 1 + (p[0] & 0x3F));
        Charset set = (p[0] & 0x80) == 0 ? StandardCharsets.UTF_8 : StandardCharsets.UTF_16;
        return new String(p, skip, p.length - skip, set);
    }

    private static String describe(NdefRecord r) {
        if (r.getTnf() == NdefRecord.TNF_EMPTY) return "Empty";
        if (is(r, NdefRecord.RTD_TEXT)) return textOf(r);
        if (is(r, NdefRecord.RTD_SMART_POSTER)) return describe(r.getPayload());
        String type = new String(r.getType(), StandardCharsets.US_ASCII);
        if (r.getTnf() == NdefRecord.TNF_EXTERNAL_TYPE) {
            String body = new String(r.getPayload(), StandardCharsets.UTF_8);
            return type.equals("android.com:pkg") ? "Opens the app " + body : type + ": " + printable(r.getPayload());
        }
        if (r.getTnf() == NdefRecord.TNF_MIME_MEDIA) {
            if (type.equals("application/vnd.wfa.wsc")) return wifi(r.getPayload());
            return type + "\n" + printable(r.getPayload());
        }
        Uri uri = r.toUri();
        return uri != null ? uri.toString() : "Record " + type + ": " + printable(r.getPayload());
    }

    private static String wifi(byte[] p) {
        byte[] name = field(p, 0x1045), key = field(p, 0x1027);
        return "Wi-Fi: " + (name == null ? "unknown" : new String(name, StandardCharsets.UTF_8))
                + (key == null ? "" : "\nPassword: " + new String(key, StandardCharsets.UTF_8));
    }

    /** Wi-Fi tags hold type-length-value fields, inside one wrapper (0x100E). */
    private static byte[] field(byte[] p, int wanted) {
        for (int i = 0; i + 4 <= p.length; ) {
            int type = (p[i] & 0xFF) << 8 | p[i + 1] & 0xFF, length = (p[i + 2] & 0xFF) << 8 | p[i + 3] & 0xFF;
            if (i + 4 + length > p.length) return null;
            byte[] value = Arrays.copyOfRange(p, i + 4, i + 4 + length);
            if (type == wanted) return value;
            if (type == 0x100E) { byte[] inner = field(value, wanted); if (inner != null) return inner; }
            i += 4 + length;
        }
        return null;
    }

    private static String printable(byte[] b) {
        String s = new String(b, StandardCharsets.UTF_8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == 0xFFFD || Character.isISOControl(c) && !Character.isWhitespace(c)) return Hex.of(b, " ");
        }
        return s;
    }
}
