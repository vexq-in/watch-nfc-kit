package in.vexq.nfckit;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Draws the widget's two pictures for the watch's own list, with made-up tags, into this app's files. */
public class PreviewWidgetActivity extends Screen {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        page();
        List<Store.Item> tags = new ArrayList<>();
        tags.add(sample("example.com", Template.LINK, "https://example.com"));
        tags.add(sample("Home Wi-Fi", Template.WIFI, "Home Wi-Fi", "sample-pass"));
        save("preview_tag.png", Board.tag(this, 411, 159, 79, tags));
        save("preview_tags.png", Board.tags(this, 459, 333, 166, tags));
        heading("Saved");
    }

    private static Store.Item sample(String name, Template kind, String... typed) {
        Store.Item i = new Store.Item();
        i.name = name;
        i.template = kind.name();
        i.ndef = kind.build(typed);
        return i;
    }

    private void save(String file, Board b) {
        byte[] p = b.picture(Glass.Layer.ALL);
        try (FileOutputStream out = openFileOutput(file, MODE_PRIVATE)) {
            BitmapFactory.decodeByteArray(p, 0, p.length).compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
