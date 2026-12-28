package in.vexq.nfckit;

import android.content.Context;
import android.util.AtomicFile;
import android.util.Log;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The last 100 things that were read, written or shared. Kept only on the watch. */
final class History {
    enum What { READ("Read"), WRITTEN("Written"), SHARED("Shared"), RECEIVED("From phone"), ERASED("Erased"); final String label; What(String label) { this.label = label; } }

    static final class Entry { long time; What what; String name; byte[] ndef; }

    private static final int MOST = 100;
    /** Writing the file waits its turn here, so it never holds up a tag or a phone. */
    private static final ExecutorService QUEUE = Executors.newSingleThreadExecutor();

    private History() {}

    private static AtomicFile file(Context c) { return new AtomicFile(new File(c.getFilesDir(), "history.json")); }

    static void add(Context any, What what, String name, byte[] ndef) {
        Context c = any.getApplicationContext();
        Entry e = new Entry();
        e.time = System.currentTimeMillis();
        e.what = what;
        e.name = name;
        e.ndef = ndef == null ? new byte[0] : ndef.clone();
        QUEUE.execute(() -> {
            synchronized (History.class) {
                List<Entry> all = all(c);
                all.add(0, e);
                write(c, all.size() > MOST ? all.subList(0, MOST) : all);
            }
        });
    }

    static synchronized List<Entry> all(Context c) {
        List<Entry> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(new String(file(c).readFully(), StandardCharsets.UTF_8));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Entry e = new Entry();
                e.time = o.getLong("time");
                e.what = What.valueOf(o.getString("what"));
                e.name = o.getString("name");
                e.ndef = Hex.parse(o.optString("ndef"));
                out.add(e);
            }
        } catch (FileNotFoundException nothingYet) {
            return out;
        } catch (IOException | JSONException | IllegalArgumentException e) {
            Log.w("NfcKit", "history could not be read", e); // only a log, so start again rather than stop the app
        }
        return out;
    }

    static synchronized void clear(Context c) { write(c, new ArrayList<>()); }

    private static void write(Context c, List<Entry> all) {
        AtomicFile f = file(c);
        FileOutputStream out = null;
        try {
            JSONArray a = new JSONArray();
            for (Entry e : all) a.put(new JSONObject().put("time", e.time).put("what", e.what.name()).put("name", e.name).put("ndef", Hex.of(e.ndef, "")));
            out = f.startWrite();
            out.write(a.toString().getBytes(StandardCharsets.UTF_8));
            f.finishWrite(out);
        } catch (IOException | JSONException e) {
            if (out != null) f.failWrite(out);
            Log.w("NfcKit", "history could not be written", e);
        }
    }
}
