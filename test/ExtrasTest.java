package in.vexq.nfckit;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Tag contents, and QR codes. "java ... ExtrasTest <folder>" also saves the codes as pictures for test/qr.swift to read back. */
public class ExtrasTest {
    static int checks;
    static void eq(String what, Object want, Object have) { checks++; if (!want.equals(have)) throw new AssertionError(what + ": wanted " + want + ", got " + have); }
    public static void main(String[] a) throws Exception {
        eq("mobile", "+919840012345", Payloads.phone("98400 12345")); eq("with 0", "+919840012345", Payloads.phone("098400-12345")); eq("with +", "+447700900123", Payloads.phone("+44 7700 900123")); eq("with 00", "+447700900123", Payloads.phone("0044 7700 900123")); eq("short", "112", Payloads.phone("112")); eq("stray +", "+9112", Payloads.phone("+91+12"));
        eq("sms", "sms:+919840012345?body=Hi%20there%20%26%20bye", Payloads.sms("9840012345", "Hi there & bye")); eq("sms alone", "sms:+919840012345", Payloads.sms("9840012345", ""));
        eq("wa", "https://wa.me/919840012345?text=Hello", Payloads.whatsapp("9840012345", "Hello")); eq("mail", "mailto:a@b.co?subject=Hi%20you", Payloads.mail("a@b.co ", "Hi you"));
        eq("upi", "upi://pay?pa=shop@upi&pn=My%20Shop&am=250&cu=INR", Payloads.upi("shop@upi", "My Shop", "250")); eq("upi open", "upi://pay?pa=shop@upi&cu=INR", Payloads.upi("shop@upi", "", ""));
        eq("place", "https://maps.google.com/?q=Marina%20Beach%2C%20Chennai", Payloads.place("Marina Beach, Chennai"));
        String card = Payloads.vcard("Asha Rao Kumar", "9840012345", "asha@x.in", "A, B; Co"); eq("card name", "Asha Rao Kumar", Payloads.vcardLine(card, "FN")); eq("card phone", "+919840012345", Payloads.vcardLine(card, "TEL")); eq("card firm", "A, B; Co", Payloads.vcardLine(card, "ORG")); eq("card n", "Kumar;Asha Rao;;;", Payloads.vcardLine(card, "N")); eq("card none", true, Payloads.vcardLine(Payloads.vcard("Asha", "", "", ""), "TEL") == null);
        byte[] w = Payloads.wifi("Home", "secret12"); StringBuilder hex = new StringBuilder(); for (byte b : w) hex.append(String.format("%02X", b));
        eq("wifi", "100E002F" + "1026000101" + "10450004486F6D65" + "100300020020" + "100F00020008" + "102700087365637265743132" + "10200006FFFFFFFFFFFF", hex.toString());
        eq("wifi qr", "WIFI:T:WPA;S:My\\;Net;P:a\\:b\\\\c;;", Payloads.wifiQr("My;Net", "a:b\\c")); eq("wifi open", "WIFI:T:nopass;S:Cafe;;", Payloads.wifiQr("Cafe", ""));
        List<String> samples = new ArrayList<>(Arrays.asList("A", "https://www.example.com/a-longer-link", "https://example.org", "WIFI:T:WPA;S:Home;P:secret12;;", card, "வணக்கம் ₹250", Payloads.upi("shop@upi", "My Shop", "250")));
        Random r = new Random(7); for (int n = 5; n <= 660; n += 13) { StringBuilder s = new StringBuilder(); for (int i = 0; i < n; i++) s.append((char) (33 + r.nextInt(94))); samples.add(s.toString()); }
        Set<Integer> sizes = new TreeSet<>();
        for (int i = 0; i < samples.size(); i++) {
            byte[] data = samples.get(i).getBytes(StandardCharsets.UTF_8); QrCode q = QrCode.of(data); checks++; if (q == null) throw new AssertionError("no code for " + data.length + " bytes"); sizes.add((q.size - 17) / 4);
            if (a.length == 0) continue;
            int s = 6, m = 4 * s; BufferedImage p = new BufferedImage(q.size * s + 2 * m, q.size * s + 2 * m, BufferedImage.TYPE_INT_RGB); for (int y = 0; y < p.getHeight(); y++) for (int x = 0; x < p.getWidth(); x++) { int qx = Math.floorDiv(x - m, s), qy = Math.floorDiv(y - m, s); p.setRGB(x, y, qx >= 0 && qy >= 0 && qx < q.size && qy < q.size && q.dark(qx, qy) ? 0 : 0xFFFFFF); }
            javax.imageio.ImageIO.write(p, "png", new File(a[0], String.format("%03d.png", i))); java.nio.file.Files.write(new File(a[0], String.format("%03d.txt", i)).toPath(), data);
        }
        eq("too much", true, QrCode.of(new byte[2000]) == null);
        System.out.println("Contents and codes: " + checks + " checks passed, QR versions " + sizes);
    }
}
