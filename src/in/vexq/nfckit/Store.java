package in.vexq.nfckit;

import android.content.Context;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Saved tags, newest first, in one private file on the watch. */
final class Store {
    static final class Item {
        String id = UUID.randomUUID().toString();
        String name = "";
        String details = "";
        byte[] ndef = new byte[0];
        /** Set when it was made here: the kind, and what was typed. */
        String template;
        String[] typed;

        Template kind() { return template != null ? Template.valueOf(template) : Records.template(ndef); }
    }

    private Store() {}

    private static AtomicFile file(Context c) { return new AtomicFile(new File(c.getFilesDir(), "tags.json")); }

    static synchronized List<Item> all(Context c) {
        List<Item> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(new String(file(c).readFully(), StandardCharsets.UTF_8));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Item item = new Item();
                item.id = o.getString("id");
                item.name = o.getString("name");
                item.details = o.optString("details");
                item.ndef = Hex.parse(o.optString("ndef"));
                item.template = o.has("template") ? o.getString("template") : null;
                if (o.has("typed")) {
                    JSONArray t = o.getJSONArray("typed");
                    item.typed = new String[t.length()];
                    for (int k = 0; k < item.typed.length; k++) item.typed[k] = t.getString(k);
                }
                out.add(item);
            }
        } catch (FileNotFoundException firstRun) {
            return out;
        } catch (IOException | JSONException e) {
            throw new IllegalStateException("Saved tags could not be read", e);
        }
        return out;
    }

    /** The saved tag that opens with one tap, or null. */
    static Item myCard(Context c) {
        String id = Prefs.myCard(c);
        return id == null ? null : get(c, id);
    }

    static Item get(Context c, String id) {
        for (Item i : all(c)) if (i.id.equals(id)) return i;
        return null;
    }

    static synchronized void save(Context c, Item item) {
        List<Item> items = all(c);
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id.equals(item.id)) { items.set(i, item); write(c, items); return; }
        }
        items.add(0, item);
        write(c, items);
    }

    /** Saves a tag that was read. The same tag again updates its entry instead of adding another. */
    static synchronized Item saveTag(Context c, TagReader r) {
        Item item = null;
        if (!r.hasRandomId()) for (Item i : all(c)) if ((i.details + "\n").contains("\nID: " + r.idText() + "\n")) { item = i; break; }
        byte[] ndef = r.ndef != null ? r.ndef : new byte[0];
        boolean isNew = item == null;
        if (isNew) item = new Item();
        if (isNew || !java.util.Arrays.equals(item.ndef, ndef)) {
            item.name = nameFor(ndef, r.kind);
            item.template = null;
            item.typed = null;
        }
        // A quick scan knows less than a full read of the same tag, so it must not replace it.
        boolean knowsLess = !isNew && java.util.Arrays.equals(item.ndef, ndef) && item.details.contains("\n\nMemory") && !r.details().contains("\n\nMemory");
        if (!knowsLess) item.details = r.details();
        item.ndef = ndef;
        save(c, item);
        return item;
    }

    static synchronized void delete(Context c, String id) {
        List<Item> items = all(c);
        items.removeIf(i -> i.id.equals(id));
        write(c, items);
    }

    private static void write(Context c, List<Item> items) {
        AtomicFile f = file(c);
        FileOutputStream out = null;
        try {
            JSONArray a = new JSONArray();
            for (Item i : items) {
                a.put(new JSONObject().put("id", i.id).put("name", i.name).put("details", i.details).put("ndef", Hex.of(i.ndef, ""))
                        .put("template", i.template).put("typed", i.typed == null ? null : new JSONArray(i.typed)));
            }
            out = f.startWrite();
            out.write(a.toString().getBytes(StandardCharsets.UTF_8));
            f.finishWrite(out);
            Surfaces.changed(c); // widgets show these tags
        } catch (IOException | JSONException e) {
            if (out != null) f.failWrite(out);
            throw new IllegalStateException("Saved tags could not be written", e);
        }
    }

    /** A short name from the contents: the site for a link, the network for Wi-Fi, the first words for text. */
    static String nameFor(byte[] ndef, String fallback) {
        String s = Records.template(ndef) == null ? fallback : Records.label(ndef);
        if (s.trim().isEmpty()) s = fallback;
        s = s.trim().replace('\n', ' ');
        return s.length() > 40 ? s.substring(0, 39) + "…" : s;
    }
}
