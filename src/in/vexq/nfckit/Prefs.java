package in.vexq.nfckit;

import android.content.Context;
import android.content.SharedPreferences;

/** The choices in Settings, and which saved tag is "My card". */
final class Prefs {
    static final int BUZZ_OFF = 0, BUZZ_SOFT = 1, BUZZ_STRONG = 2;

    private Prefs() {}

    private static SharedPreferences of(Context c) { return c.getSharedPreferences("settings", Context.MODE_PRIVATE); }

    static Look look(Context c) {
        String name = of(c).getString("look", null);
        for (Look l : Look.values()) if (l.name().equals(name)) return l;
        return Look.GREEN;
    }

    static void look(Context c, Look l) { of(c).edit().putString("look", l.name()).apply(); l.use(); Surfaces.changed(c); }

    static int buzz(Context c) { return of(c).getInt("buzz", BUZZ_STRONG); }

    static void buzz(Context c, int level) { of(c).edit().putInt("buzz", level).apply(); }

    static boolean autoSave(Context c) { return of(c).getBoolean("autoSave", false); }

    static void autoSave(Context c, boolean on) { of(c).edit().putBoolean("autoSave", on).apply(); }

    static boolean autoPhone(Context c) { return of(c).getBoolean("autoPhone", false); }

    static void autoPhone(Context c, boolean on) { of(c).edit().putBoolean("autoPhone", on).apply(); }

    static String myCard(Context c) { return of(c).getString("myCard", null); }

    static void myCard(Context c, String id) { of(c).edit().putString("myCard", id).apply(); Surfaces.changed(c); }
}
