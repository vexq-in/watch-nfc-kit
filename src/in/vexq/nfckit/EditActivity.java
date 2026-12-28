package in.vexq.nfckit;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Makes or edits one kind of tag, or renames a saved one. */
public class EditActivity extends Screen {
    static final String TEMPLATE = "template", KNOWN = "known", RENAME = "rename";
    private Template template;
    private EditText[] inputs;
    private String[] values;
    private TextView problem;
    private Store.Item old;
    private boolean rename;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String id = getIntent().getStringExtra(ItemActivity.ID);
        old = id == null ? null : Store.get(this, id);
        if (id != null && old == null) { finish(); return; }
        rename = getIntent().getBooleanExtra(RENAME, false);
        page();
        if (rename) {
            heading("Rename");
            values = new String[] {old.name};
            inputs = new EditText[] {input(new Template.Field("Name", "Name", Template.Field.WORDS, true), old.name, true)};
        } else {
            template = old != null ? editable(old) : Template.valueOf(getIntent().getStringExtra(TEMPLATE));
            values = start();
            heading(old != null ? "Edit" : template == Template.SOCIAL ? values[0] : "New " + (template == Template.WIFI || template == Template.UPI || template == Template.SMS ? template.label : template.label.toLowerCase(java.util.Locale.ROOT)));
            inputs = new EditText[template.fields.length];
            boolean several = template.fields.length > 1 && template.fields[0].input != Template.Field.HIDDEN;
            for (int i = 0; i < inputs.length; i++) {
                Template.Field f = template.fields[i];
                if (f.input == Template.Field.HIDDEN) continue;
                if (several) section(f.label + (f.needed ? "" : " (optional)"));
                inputs[i] = input(f, values[i], i == inputs.length - 1);
            }
        }
        problem = text(template == Template.LINK ? "tel:, mailto: and upi: work too" : template == Template.CALL || template == Template.WHATSAPP || template == Template.SMS ? "+91 is added if you leave it out" : "", 12, GREY, 400);
        problem.setPadding(dp(8), dp(6), dp(8), dp(8));
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-2, dp(46));
        at.gravity = Gravity.CENTER_HORIZONTAL;
        column.addView(pill("Save", true, this::save), at);
        scroll.enter(0);
    }

    /** The kind whose fields can be filled in from this item, or null when it can't be edited here. */
    static Template editable(Store.Item item) {
        if (item.typed != null && item.template != null) return Template.valueOf(item.template);
        return Records.onlyLink(item.ndef) != null ? Template.LINK : Records.onlyText(item.ndef) != null ? Template.TEXT : null;
    }

    private String[] start() {
        String[] out = new String[template.fields.length];
        String[] known = getIntent().getStringArrayExtra(KNOWN);
        java.util.Arrays.fill(out, "");
        if (old != null && old.typed != null) System.arraycopy(old.typed, 0, out, 0, Math.min(out.length, old.typed.length));
        else if (old != null) out[0] = template == Template.TEXT ? Records.onlyText(old.ndef) : Records.onlyLink(old.ndef);
        else if (known != null) System.arraycopy(known, 0, out, 0, Math.min(out.length, known.length));
        return out;
    }

    private EditText input(Template.Field f, String value, boolean last) {
        EditText e = new EditText(this);
        e.setTextSize(16);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(Color.rgb(99, 99, 102));
        e.setHint(f.hint);
        e.setContentDescription(f.label);
        e.setGravity(Gravity.CENTER);
        e.setPadding(dp(18), 0, dp(18), 0);
        e.setBackground(null);
        glass(e, dp(26), 0, 0, 0);
        e.setInputType(f.input);
        e.setTypeface(label("", 16, 0, 500).getTypeface());
        e.setImeOptions(last ? EditorInfo.IME_ACTION_DONE : EditorInfo.IME_ACTION_NEXT);
        e.setSingleLine(true);
        e.setText(value);
        // The watch keyboard covers the whole screen, so its tick goes on to the next field, and saves after the last.
        e.setOnEditorActionListener((v, action, event) -> {
            if (action == EditorInfo.IME_ACTION_NEXT) return false;
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(), 0);
            save();
            return true;
        });
        column.addView(e, new LinearLayout.LayoutParams(-1, dp(50)));
        return e;
    }

    private void save() {
        EditText first = null;
        for (int i = 0; i < inputs.length; i++) if (inputs[i] != null) {
            values[i] = inputs[i].getText().toString().trim();
            if (first == null) first = inputs[i];
        }
        String wrong = rename ? values[0].isEmpty() ? "Type a name first" : null : template.problem(values);
        byte[] ndef = wrong != null || rename ? null : template.build(values);
        if (ndef != null && !Type4Tag.fits(ndef.length)) wrong = "That is too long for a tag";
        if (wrong != null) { refuse(wrong, first); return; }
        Store.Item item = old != null ? old : new Store.Item();
        if (rename) item.name = values[0];
        else {
            item.ndef = ndef;
            item.details = "";
            item.template = template.name();
            item.typed = values;
            item.name = template == Template.APP && !values[0].isEmpty() ? values[0] : Store.nameFor(ndef, template.label);
        }
        Store.save(this, item);
        if (old == null) ListActivity.open(this, getIntent().getStringExtra(ListActivity.MODE), item.id);
        setResult(RESULT_OK);
        finish();
    }

    private void refuse(String why, EditText shake) {
        problem.setText(why);
        problem.setTextColor(RED);
        buzz(false);
        shake.animate().translationX(dp(5)).setDuration(60).withEndAction(() -> shake.animate().translationX(-dp(4)).setDuration(80)
                .withEndAction(() -> shake.animate().translationX(0).setDuration(120)));
    }
}
