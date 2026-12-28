package in.vexq.nfckit;

import android.content.Intent;
import android.os.Bundle;

/** Picks what kind of tag to make. Social and App have a second list. */
public class MakeActivity extends Screen {
    private static final String LIST = "list";
    private String mode;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        mode = getIntent().getStringExtra(ListActivity.MODE);
        String list = getIntent().getStringExtra(LIST);
        page();
        if (list == null) {
            heading("New tag");
            Grid grid = new Grid();
            for (Template t : Template.values()) grid.add(t.icon, t.color, t.label, b -> pick(t));
        } else if (list.equals(Template.SOCIAL.name())) {
            heading("Social");
            for (String[] n : Template.NETWORKS) card(R.drawable.ic_social, Template.SOCIAL.color, n[0], null, null, () -> edit(Template.SOCIAL, n[0]));
        } else {
            heading("Open an app");
            for (String[] a : Template.APPS) card(R.drawable.ic_app, Template.APP.color, a[0], null, null, () -> {
                Store.Item item = new Store.Item();
                item.template = Template.APP.name();
                item.typed = a.clone();
                item.ndef = Template.APP.build(a);
                item.name = a[0];
                Store.save(this, item);
                ListActivity.open(this, mode, item.id);
                setResult(RESULT_OK);
                finish();
            });
            card(R.drawable.ic_edit, Template.APP.color, "Another app", null, null, () -> edit(Template.APP));
        }
        scroll.enter(0);
    }

    private void pick(Template t) {
        if (t == Template.SOCIAL || t == Template.APP) startActivityForResult(new Intent(this, MakeActivity.class).putExtra(LIST, t.name()).putExtra(ListActivity.MODE, mode), 1);
        else edit(t);
    }

    private void edit(Template t, String... known) {
        startActivityForResult(new Intent(this, EditActivity.class).putExtra(EditActivity.TEMPLATE, t.name()).putExtra(EditActivity.KNOWN, known).putExtra(ListActivity.MODE, mode), 1);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (result == RESULT_OK) { setResult(RESULT_OK); finish(); }
    }
}
