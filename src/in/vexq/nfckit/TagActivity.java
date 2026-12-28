package in.vexq.nfckit;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.nfc.NfcAdapter;
import android.nfc.Tag;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Everything that is done by holding a tag to the watch. */
public class TagActivity extends NfcScreen implements NfcAdapter.ReaderCallback {
    enum Job {
        READ, /** Reads and saves tag after tag. */ MANY, WRITE, /** The same contents onto tag after tag. */ WRITE_MANY,
        /** One tag's contents onto another. */ COPY, ERASE, /** Whether two tags hold the same. */ COMPARE
    }

    static final String JOB = "job";
    private static final int ALL = NfcAdapter.FLAG_READER_NFC_A | NfcAdapter.FLAG_READER_NFC_B | NfcAdapter.FLAG_READER_NFC_F
            | NfcAdapter.FLAG_READER_NFC_V | NfcAdapter.FLAG_READER_NFC_BARCODE;
    private Job job;
    /** Tags finished in this round, so one that is still there is not counted or written twice. */
    private final Set<String> finishedTags = new HashSet<>();
    private volatile Store.Item toWrite;
    private volatile boolean busy, showing, agreed;
    private TagReader reader;
    /** The first tag of a copy or a comparison. */
    private volatile TagReader source;
    /** Set once a tag has been written: only the check is left, and only this tag counts. */
    private TagReader check;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String wanted = getIntent().getStringExtra(JOB);
        job = wanted == null ? Job.READ : Job.valueOf(wanted);
        if (job == Job.WRITE || job == Job.WRITE_MANY) {
            toWrite = ItemActivity.from(this, getIntent());
            if (toWrite == null) finish();
        } else if (job == Job.ERASE) {
            toWrite = new Store.Item();
            toWrite.name = "Erase";
            toWrite.ndef = Records.NOTHING;
        }
    }

    private boolean one() { return job == Job.READ; }

    @Override void begin() {
        if (showing || toWrite == null && (job == Job.WRITE || job == Job.WRITE_MANY)) return; // a result is on screen, or this is closing
        if (job == Job.ERASE && !agreed) {
            openStage().mark(R.drawable.ic_erase, RED);
            stage(StageView.Mode.IN, "Erase a tag", "Clears its link or text", "Start", () -> { agreed = true; refresh(); });
            return; // nothing is wiped before Start has been tapped
        }
        waiting();
        try {
            Bundle options = new Bundle();
            options.putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, one() || job == Job.WRITE || job == Job.ERASE ? 1000 : 300);
            // Skip Android's own check: it reconnects several times, which this small antenna doesn't survive,
            // and when it does succeed this watch never passes the tag on to the app.
            nfc.enableReaderMode(this, this, ALL | NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK, options);
        } catch (UnsupportedOperationException e) {
            Log.w("NfcKit", "Reader mode refused", e);
            stage(StageView.Mode.FAIL, "Can't read", "This device won't let apps read tags.");
        }
    }

    /** What to do next, in words. */
    private void waiting() {
        Stage s = openStage();
        Template kind = toWrite == null ? null : toWrite.kind();
        s.mark(0, 0);
        switch (job) {
            case READ: stage(StageView.Mode.IN, "Read", "Hold a tag to the dot"); break;
            case MANY: next(null, true); break;
            case WRITE:
                if (kind != null) s.mark(kind.icon, kind.color);
                stage(StageView.Mode.OUT, toWrite.name, "Hold a tag to the dot. This replaces what's on it.");
                break;
            case WRITE_MANY:
                if (kind != null) s.mark(kind.icon, kind.color);
                int n = finishedTags.size();
                stage(StageView.Mode.OUT, n == 0 ? toWrite.name : n + " written", n == 0 ? "Hold tag after tag to the dot. Each one is replaced." : "Hold the next tag to the dot", n == 0 ? null : "Done", this::finish);
                break;
            case ERASE:
                s.mark(R.drawable.ic_erase, RED);
                stage(StageView.Mode.OUT, "Erase", "Hold the tag to the dot");
                break;
            case COPY:
                s.mark(R.drawable.ic_copy, Look.accent);
                if (source == null) stage(StageView.Mode.IN, "Copy a tag", "Hold the original to the dot");
                else stage(StageView.Mode.OUT, "Now the new tag", Records.brief(toWrite.name));
                break;
            default:
                s.mark(R.drawable.ic_compare, Look.accent);
                if (source == null) stage(StageView.Mode.IN, "Compare", "Hold the first tag to the dot");
                else stage(StageView.Mode.IN, "Now the second", "First: " + Records.label(ndefOf(source)));
        }
    }

    @Override protected void onPause() {
        try { if (nfc != null) nfc.disableReaderMode(this); } catch (UnsupportedOperationException ignored) { }
        super.onPause();
    }

    @Override public void onTagDiscovered(Tag tag) {
        if (busy || showing) return;
        busy = true;
        try {
            if (source != null && source.isFor(tag)) {
                runOnUiThread(() -> { buzz(false); stage(StageView.Mode.IN, "Same tag", "Take it away and hold the other one"); });
            } else if (toWrite != null) {
                if (check == null && finishedTags.contains(Hex.of(tag.getId(), ":"))) return; // still the one just written
                runOnUiThread(() -> { buzz(true); stage(StageView.Mode.SEND, job == Job.ERASE ? "Erasing" : "Writing", "Keep still"); });
                writeAndCheck(tag);
            } else read(tag);
        } finally {
            busy = false;
        }
    }

    // Reading

    private void read(Tag tag) {
        // Reading a link takes about a tenth of a second, so "Keep still" only shows when it takes longer.
        View window = getWindow().getDecorView();
        Runnable working = () -> stage(StageView.Mode.WORK, "Reading", "Keep still");
        window.postDelayed(working, 250);
        if (reader == null || !reader.isFor(tag)) reader = new TagReader(tag, !one());
        TagReader r = reader;
        boolean[] early = {false}; // the contents went on screen while reading went on
        if (one() && r.ndef == null) r.onContents = () -> {
            early[0] = true;
            window.removeCallbacks(working);
            showing = true;
            runOnUiThread(() -> show(r, false));
        };
        r.read(tag);
        window.removeCallbacks(working);
        if (early[0]) { runOnUiThread(() -> rest(r, true)); return; }
        if (!one() && r.complete) {
            reader = null;
            if (job == Job.MANY) keep(r);
            else if (job == Job.COPY) copy(r);
            else compare(r);
            return;
        }
        showing = one() && (r.complete || r.ndef != null);
        runOnUiThread(() -> {
            if (showing) { show(r, true); return; }
            buzz(false);
            stage(StageView.Mode.IN, "Hold it again", r.progress() + " It carries on from there.", one() ? "Show" : null, () -> { showing = true; show(r, true); });
            openStage().art.setLevel(r.share());
        });
    }

    private static byte[] ndefOf(TagReader r) { return r.ndef == null ? new byte[0] : r.ndef; }

    private void copy(TagReader r) {
        if (Records.blank(r.ndef)) {
            showing = true;
            runOnUiThread(() -> { finished(); buzz(false); stage(StageView.Mode.FAIL, "Nothing to copy", "There is no link or text on that tag", "Try again", () -> again(false)); });
            return;
        }
        Store.Item item = new Store.Item();
        item.ndef = r.ndef;
        item.name = Store.nameFor(r.ndef, r.kind);
        toWrite = item;
        source = r;
        runOnUiThread(() -> { buzzDone(); waiting(); openStage().art.blip(); stayAwake(); });
    }

    private void compare(TagReader r) {
        if (source == null) {
            source = r;
            runOnUiThread(() -> { buzzDone(); waiting(); openStage().art.blip(); stayAwake(); });
            return;
        }
        showing = true;
        TagReader first = source;
        runOnUiThread(() -> {
            if (isFinishing()) return;
            finished();
            comparedPage(first.kind, first.idText(), ndefOf(first), r.kind, r.idText(), ndefOf(r));
        });
    }

    void comparedPage(String kind1, String id1, byte[] one, String kind2, String id2, byte[] two) {
        boolean same = Arrays.equals(one, two);
        if (same) { buzzDone(); tickThenPage(); }
        else { buzz(false); page(); }
        text(same ? "Same contents" : "Not the same", 18, same ? Color.WHITE : 0xFFFFA62B, 600);
        text(same ? Records.label(one) : "These two hold different things", 13, GREY, 400);
        space(10);
        LinearLayout row = roundRow();
        round(row, R.drawable.ic_again, "Again", false, b -> again(false));
        round(row, R.drawable.ic_check, "Done", true, b -> finish());
        section("First");
        facts(Records.facts(one) + "\nType: " + kind1 + "\nID: " + id1);
        section("Second");
        facts(Records.facts(two) + "\nType: " + kind2 + "\nID: " + id2);
        if (!same) scroll.enter(0);
    }

    /** Scan many: save this tag and stay ready for the next. */
    private void keep(TagReader r) {
        boolean worthSaving = !Records.blank(r.ndef) || !r.hasRandomId();
        boolean isNew = worthSaving && finishedTags.add(r.hasRandomId() ? r.contents() : r.idText());
        String name = worthSaving ? Store.saveTag(this, r).name : r.kind + " (nothing to save)";
        if (isNew) History.add(this, History.What.READ, name, r.ndef);
        runOnUiThread(() -> {
            if (isFinishing()) return;
            buzz(true);
            next(worthSaving && !isNew ? name + ", already scanned" : name, isNew);
        });
    }

    private void next(String last, boolean isNew) {
        int n = finishedTags.size();
        stage(StageView.Mode.IN, n == 0 ? "Scan many" : n + (n == 1 ? " tag" : " tags"), last != null ? last : "Hold tags to the dot",
                n == 0 ? null : "Done", () -> { startActivity(new Intent(this, ListActivity.class).putExtra(ListActivity.MODE, ListActivity.BROWSE)); finish(); });
        if (last != null && isNew) openStage().art.blip();
        stayAwake();
    }

    private void finished() {
        if (nfc != null && !isDestroyed()) nfc.disableReaderMode(this);
    }

    private void again(boolean sameTag) {
        if (!sameTag) reader = null;
        check = null;
        showing = false;
        if (job == Job.COMPARE) source = null;
        refresh();
    }

    // Writing

    /** Writes, then connects afresh and reads the tag the way any phone would. */
    private void writeAndCheck(Tag tag) {
        String title = "Hold it again", problem = null;
        if (check == null) {
            problem = TagWriter.write(tag, toWrite.ndef);
            if (problem == null) check = new TagReader(tag, true);
        } else if (!check.isFor(tag)) {
            runOnUiThread(() -> { buzz(false); stage(StageView.Mode.IN, "Other tag", "Hold the one you just wrote"); });
            return;
        }
        boolean lost = TagWriter.LOST.equals(problem);
        if (check != null) {
            runOnUiThread(() -> stage(StageView.Mode.WORK, "Checking", "Keep still"));
            check.read(tag);
            if (check.ndef == null && !check.complete) {
                Log.i("NfcKit", "check: contact lost, needs another touch");
                title = "Touch to check";
                lost = true;
            } else if (!Arrays.equals(check.ndef, toWrite.ndef)) {
                problem = "The tag now says: " + check.contents();
            }
            if (!lost) Log.i("NfcKit", "check: " + (problem == null ? "matches, reads " + check.contents() : problem));
        }
        if (!lost && problem == null) {
            History.add(this, job == Job.ERASE ? History.What.ERASED : History.What.WRITTEN, job == Job.ERASE ? "A tag" : toWrite.name, toWrite.ndef);
            if (job == Job.WRITE_MANY) {
                finishedTags.add(Hex.of(tag.getId(), ":"));
                check = null;
                runOnUiThread(() -> { if (isFinishing()) return; buzzDone(); waiting(); openStage().art.blip(); stayAwake(); });
                return;
            }
        }
        showing = !lost;
        boolean toCheck = check != null;
        String heading = title, news = problem;
        runOnUiThread(() -> {
            if (showing) { written(news); return; }
            buzz(false);
            stage(StageView.Mode.IN, heading, toCheck ? "It's written. Hold the same tag once more." : news + " It carries on from there.");
        });
    }

    private void written(String problem) {
        if (isFinishing()) return;
        finished();
        if (problem != null) { buzz(false); stage(StageView.Mode.FAIL, "Not written", problem, job == Job.WRITE_MANY ? "Next tag" : "Try again", () -> again(false)); return; }
        buzzDone();
        writtenPage(job == Job.ERASE ? "Erased" : job == Job.COPY ? "Copied" : "Written", check.ndef);
    }

    void writtenPage(String title, byte[] now) {
        tickThenPage();
        text(title, 18, Color.WHITE, 600);
        text(Records.blank(now) ? "Checked: it's empty now" : "Checked: " + Records.label(now), 13, GREY, 400);
        space(10);
        LinearLayout row = roundRow();
        round(row, R.drawable.ic_again, "Another", false, b -> again(false));
        round(row, R.drawable.ic_check, "Done", true, b -> finish());
    }

    // The result of reading

    private TagReader shown;
    private LinearLayout tail;

    /** The link or text at once; the facts and memory follow underneath when reading has ended. */
    private void show(TagReader r, boolean ended) {
        if (isFinishing()) return;
        buzz(true);
        shown = r;
        readPage(ndefOf(r), r.kind, () -> {
            ListActivity.open(this, ListActivity.BROWSE, Store.saveTag(this, r).id);
            finish();
        });
        tail = new LinearLayout(this);
        tail.setOrientation(LinearLayout.VERTICAL);
        column.addView(tail, new LinearLayout.LayoutParams(-1, -2));
        History.add(this, History.What.READ, Store.nameFor(ndefOf(r), r.kind), r.ndef);
        String link = Records.openable(r.ndef);
        if (link != null && Prefs.autoPhone(this)) Open.onPhone(this, link);
        rest(r, ended);
    }

    void readPage(byte[] ndef, String chip, Runnable save) {
        tickThenPage();
        Template kind = Records.template(ndef);
        boolean full = !Records.blank(ndef);
        TextView main = text("", 17, full ? Color.WHITE : GREY, 600);
        fit(main, full ? Records.label(ndef) : "No link or text on it", 17, 14, Math.round(width() * 0.74f));
        main.setMaxLines(6);
        text(kind == null ? chip : kind.label + " · " + chip, 13, GREY, 400);
        space(10);
        LinearLayout row = roundRow();
        round(row, R.drawable.ic_again, "Again", false, b -> again(false));
        round(row, R.drawable.ic_saved, "Save", true, b -> save.run());
        if (!full) return;
        round(row, R.drawable.ic_qr, "QR", false, b -> QrActivity.open(this, ndef));
        space(4);
        String link = Records.openable(ndef);
        if (link != null) {
            card(R.drawable.ic_phone, "Open on phone", null, null, () -> Open.onPhone(this, link));
            card(R.drawable.ic_open, "Open on watch", null, null, () -> Open.onWatch(this, link));
        }
        Intent same = new Intent().putExtra(ItemActivity.NDEF, ndef).putExtra(ItemActivity.NAME, Store.nameFor(ndef, chip));
        card(R.drawable.ic_waves, "Simulate it", null, null, () -> startActivity(new Intent(this, SimulateActivity.class).putExtras(same), still()));
        card(R.drawable.ic_copy, "Copy to a tag", null, null, () -> startActivity(new Intent(this, TagActivity.class).putExtras(same).putExtra(JOB, Job.WRITE.name()), still()));
        section("Contents");
        facts(Records.facts(ndef));
    }

    private void rest(TagReader r, boolean ended) {
        if (r != shown || !showing || isFinishing()) return; // another tag was started meanwhile
        LinearLayout page = column;
        column = tail;
        tail.removeAllViews();
        if (!ended) {
            text("Keep holding for the full memory", 12, GREY, 400).setPadding(dp(16), dp(12), dp(16), dp(6));
            progress(r);
        } else {
            finished();
            if (Prefs.autoSave(this) && !r.hasRandomId()) { Store.saveTag(this, r); note("Saved"); }
            if (!r.complete) card(R.drawable.ic_scan, "Read the rest", null, null, () -> again(true));
            section("Tag");
            facts(r.details());
        }
        column = page;
    }

    /** A bar that fills while the rest of the tag is read. */
    private void progress(TagReader r) {
        View bar = new View(this);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {Look.accent, Look.second});
        g.setCornerRadius(dp(3));
        bar.setBackground(g);
        bar.setPivotX(0);
        bar.setScaleX(0);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-1, dp(5));
        at.leftMargin = at.rightMargin = dp(36);
        tail.addView(bar, at);
        bar.post(new Runnable() {
            @Override public void run() {
                if (!bar.isAttachedToWindow()) return;
                bar.setScaleX(bar.getScaleX() + (r.share() - bar.getScaleX()) * 0.3f);
                bar.postOnAnimation(this);
            }
        });
    }
}
