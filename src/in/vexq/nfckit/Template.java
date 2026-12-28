package in.vexq.nfckit;

import android.text.InputType;

/** The kinds of tag that can be made, with what has to be typed for each. */
enum Template {
    LINK("Link", R.drawable.ic_link, 0xFF4AA3FF, new Field("Link", "example.com", Field.LINK, true)),
    WIFI("Wi-Fi", R.drawable.ic_wifi, 0xFF5AC8FA, new Field("Network name", "Home", Field.EXACT, true), new Field("Password", "empty if open", Field.EXACT, false)),
    CONTACT("Contact", R.drawable.ic_contact, 0xFFFFA62B, new Field("Name", "Asha Rao", Field.NAME, true), new Field("Phone", "98400 12345", Field.PHONE, false),
            new Field("Email", "asha@example.com", Field.MAIL, false), new Field("Company", "", Field.NAME, false)),
    WHATSAPP("WhatsApp", R.drawable.ic_whatsapp, 0xFF30D158, new Field("Number", "98400 12345", Field.PHONE, true), new Field("Message", "Hi!", Field.WORDS, false)),
    UPI("UPI", R.drawable.ic_upi, 0xFFC27BFF, new Field("UPI ID", "name@bank", Field.MAIL, true), new Field("Name", "Shown to the payer", Field.NAME, false), new Field("Amount in ₹", "any", Field.AMOUNT, false)),
    CALL("Call", R.drawable.ic_call, 0xFF34C759, new Field("Number", "98400 12345", Field.PHONE, true)),
    SMS("SMS", R.drawable.ic_sms, 0xFF66D4CF, new Field("Number", "98400 12345", Field.PHONE, true), new Field("Message", "Hi!", Field.WORDS, false)),
    MAIL("Email", R.drawable.ic_mail, 0xFFFF7A6B, new Field("To", "name@example.com", Field.MAIL, true), new Field("Subject", "", Field.WORDS, false)),
    PLACE("Place", R.drawable.ic_place, 0xFFFF6482, new Field("Address or place", "Marina Beach, Chennai", Field.WORDS, true)),
    SOCIAL("Social", R.drawable.ic_social, 0xFFFF7AB6, new Field("Network", "", Field.HIDDEN, true), new Field("Username", "yourname", Field.LINK, true)),
    APP("App", R.drawable.ic_app, 0xFFFFD60A, new Field("App", "", Field.HIDDEN, false), new Field("Android app ID", "com.example.app", Field.LINK, true)),
    TEXT("Text", R.drawable.ic_text, 0xFFB0B0B8, new Field("Text", "Hello", Field.WORDS, true));

    static final class Field {
        static final int HIDDEN = 0, URI = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, LINK = URI,
                EXACT = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, NAME = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                PHONE = InputType.TYPE_CLASS_PHONE, MAIL = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                WORDS = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, AMOUNT = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL;
        final String label, hint;
        final int input;
        final boolean needed;

        Field(String label, String hint, int input, boolean needed) { this.label = label; this.hint = hint; this.input = input; this.needed = needed; }
    }

    static final String[][] NETWORKS = {{"Instagram", "https://instagram.com/"}, {"LinkedIn", "https://www.linkedin.com/in/"}, {"YouTube", "https://youtube.com/@"},
            {"Facebook", "https://facebook.com/"}, {"X", "https://x.com/"}, {"Threads", "https://www.threads.net/@"}, {"Telegram", "https://t.me/"},
            {"Snapchat", "https://www.snapchat.com/add/"}, {"GitHub", "https://github.com/"}};

    static final String[][] APPS = {{"WhatsApp", "com.whatsapp"}, {"WA Business", "com.whatsapp.w4b"}, {"Instagram", "com.instagram.android"}, {"YouTube", "com.google.android.youtube"},
            {"Spotify", "com.spotify.music"}, {"Google Maps", "com.google.android.apps.maps"}, {"Google Pay", "com.google.android.apps.nbu.paisa.user"}, {"PhonePe", "com.phonepe.app"},
            {"Chrome", "com.android.chrome"}, {"Gmail", "com.google.android.gm"}, {"Telegram", "org.telegram.messenger"}, {"LinkedIn", "com.linkedin.android"},
            {"Netflix", "com.netflix.mediaclient"}, {"Uber", "com.ubercab"}, {"Swiggy", "in.swiggy.android"}, {"Zomato", "com.application.zomato"}};

    final String label;
    final int icon, color;
    final Field[] fields;

    Template(String label, int icon, int color, Field... fields) { this.label = label; this.icon = icon; this.color = color; this.fields = fields; }

    /** What is wrong with the typed values, or null. */
    String problem(String[] v) {
        for (int i = 0; i < fields.length; i++) if (fields[i].needed && v[i].isEmpty()) return fields[i].label + " is missing";
        switch (this) {
            case LINK: return Records.tidyLink(v[0]).matches("(?s).*\\s.*") ? "A link can't have spaces" : null;
            case WIFI: return !v[1].isEmpty() && v[1].length() < 8 ? "Wi-Fi passwords have 8 letters or more" : null;
            case CONTACT: return number(v[1]);
            case CALL: case SMS: case WHATSAPP: return number(v[0]);
            case MAIL: return v[0].matches("\\S+@\\S+\\.\\S+") ? null : "That isn't an email address";
            case UPI: return !v[0].matches("\\S+@\\S+") ? "A UPI ID looks like name@bank" : !v[2].isEmpty() && !v[2].matches("[0-9]{1,7}(\\.[0-9]{1,2})?") ? "Check the amount" : null;
            case APP: return v[1].matches("[A-Za-z][\\w]*(\\.[\\w]+)+") ? null : "An app ID looks like com.example.app";
            case SOCIAL: return v[1].matches("\\S+") ? null : "Usernames have no spaces";
            default: return null;
        }
    }

    private static String number(String v) { return v.isEmpty() || Payloads.phone(v).replace("+", "").length() >= 3 ? null : "That number is too short"; }

    byte[] build(String[] v) {
        switch (this) {
            case LINK: return Records.link(Records.tidyLink(v[0]));
            case WIFI: return Records.mime("application/vnd.wfa.wsc", Payloads.wifi(v[0], v[1]));
            case CONTACT: return Records.mime("text/vcard", Payloads.vcard(v[0], v[1], v[2], v[3]).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            case WHATSAPP: return Records.link(Payloads.whatsapp(v[0], v[1]));
            case UPI: return Records.link(Payloads.upi(v[0], v[1], v[2]));
            case CALL: return Records.link(Payloads.call(v[0]));
            case SMS: return Records.link(Payloads.sms(v[0], v[1]));
            case MAIL: return Records.link(Payloads.mail(v[0], v[1]));
            case PLACE: return Records.link(Payloads.place(v[0]));
            case APP: return Records.app(v[1]);
            case SOCIAL:
                for (String[] n : NETWORKS) if (n[0].equals(v[0])) return Records.link(n[1] + v[1].replaceFirst("^@", ""));
                throw new IllegalArgumentException(v[0]);
            default: return Records.text(v[0]);
        }
    }
}
