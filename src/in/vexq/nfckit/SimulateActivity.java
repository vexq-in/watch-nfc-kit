package in.vexq.nfckit;

import android.content.ComponentName;
import android.nfc.cardemulation.CardEmulation;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.MotionEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The watch acts as a tag. With an item it shares that item; without one, a phone can write to it. */
public class SimulateActivity extends NfcScreen implements Type4Tag.Listener {
    private Store.Item item;
    private CardEmulation cards;
    private ComponentName service;
    /** One touch often reads the tag several times, with short gaps. Gaps below this are still the same touch. */
    private static final long SAME_TOUCH_MS = 1500, SHOW_MS = 3200;
    private final Handler later = new Handler(Looper.getMainLooper());
    private final Runnable waiting = this::waiting, tooSoon = this::tooSoon;
    private boolean received, counted;
    private long lastSeen;
    private int scans;
    /** The other saved tags: turning the bezel goes through them. */
    private final List<Store.Item> deck = new ArrayList<>();
    private int at;
    private float turned;
    private long lastTurn, lastMove;
    private boolean gone;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        service = new ComponentName(this, TagService.class);
        boolean share = getIntent().hasExtra(ItemActivity.ID) || getIntent().hasExtra(ItemActivity.NDEF);
        if (!share) return;
        item = ItemActivity.from(this, getIntent());
        if (item == null) { gone = true; finish(); return; }
        if (!getIntent().hasExtra(ItemActivity.ID)) return;
        for (Store.Item i : Store.all(this)) if (!Records.blank(i.ndef) && Type4Tag.fits(i.ndef.length)) {
            if (i.id.equals(item.id)) at = deck.size();
            deck.add(i);
        }
    }

    @Override void begin() {
        if (received || gone) return;
        try {
            Type4Tag tag = new Type4Tag(item == null ? new byte[0] : item.ndef, item == null, this);
            cards = CardEmulation.getInstance(nfc);
            boolean registered = cards.registerAidsForService(service, CardEmulation.CATEGORY_OTHER, Collections.singletonList(Type4Tag.AID));
            boolean preferred = cards.setPreferredService(this, service);
            Log.i("NfcKit", "simulating: registered=" + registered + " preferred=" + preferred);
            if (!registered) throw new IllegalStateException("Android did not accept the simulated tag");
            TagService.active = tag;
            openStage().art.setDeck(deck.size(), at);
            waiting();
        } catch (RuntimeException e) {
            Log.w("NfcKit", "Could not simulate", e);
            stage(StageView.Mode.FAIL, "Can't simulate", String.valueOf(e.getMessage()));
        }
    }

    private void waiting() {
        Stage s = openStage();
        if (item == null) {
            s.mark(R.drawable.ic_phone, Look.accent);
            stage(StageView.Mode.IN, "Get from phone", "Write from its NFC app, holding it to the dot");
            return;
        }
        Template kind = item.kind();
        s.mark(kind == null ? R.drawable.ic_card : kind.icon, kind == null ? GREY : kind.color);
        stage(StageView.Mode.OUT, item.name, scans == 0 ? "Hold a phone to the dot" : scans == 1 ? "Scanned once" : "Scanned " + scans + " times", "QR", () -> QrActivity.open(this, item.ndef));
    }

    /** The bezel goes through the saved tags, but never while a phone is reading this one. */
    @Override public boolean onGenericMotionEvent(MotionEvent e) {
        if (e.getAction() != MotionEvent.ACTION_SCROLL || !e.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER) || deck.size() < 2 || cards == null) return super.onGenericMotionEvent(e);
        long now = SystemClock.elapsedRealtime();
        if (now - lastMove > 600) turned = 0; // a new turn, not the rest of an old one
        lastMove = now;
        turned -= e.getAxisValue(MotionEvent.AXIS_SCROLL);
        boolean inUse = now - TagService.lastAsked < SAME_TOUCH_MS;
        if (Math.abs(turned) < 1 || now - lastTurn < 160 || inUse) return true;
        turnTo(at + (turned > 0 ? 1 : -1));
        turned = 0;
        lastTurn = now;
        return true;
    }

    private void turnTo(int next) {
        if (next < 0 || next >= deck.size()) { buzz(false); return; }
        at = next;
        item = deck.get(at);
        scans = 0;
        counted = false;
        later.removeCallbacksAndMessages(null);
        TagService.active = new Type4Tag(item.ndef, false, this);
        tick();
        openStage().art.setDeck(deck.size(), at);
        waiting();
        stayAwake();
    }

    private void tooSoon() {
        buzz(false);
        stage(StageView.Mode.FAIL, "Too soon", "Hold the phone there a little longer");
        later.postDelayed(waiting, SHOW_MS);
    }

    @Override protected void onPause() {
        TagService.active = null;
        later.removeCallbacksAndMessages(null);
        if (cards != null) {
            try {
                cards.unsetPreferredService(this);
                cards.removeAidsForService(service, CardEmulation.CATEGORY_OTHER);
            } catch (RuntimeException e) {
                Log.w("NfcKit", "Could not stop simulating cleanly", e);
            }
            cards = null;
        }
        super.onPause();
    }

    // These arrive while the phone waits for an answer, so the screen work is posted for afterwards.

    @Override public void onRead() {
        if (item != null) later.post(() -> {
            later.removeCallbacks(tooSoon);
            boolean sameTouch = counted && SystemClock.elapsedRealtime() - lastSeen < SAME_TOUCH_MS;
            lastSeen = SystemClock.elapsedRealtime();
            if (sameTouch) return;
            counted = true;
            scans++;
            Log.i("NfcKit", "scan completed, number " + scans);
            later.removeCallbacks(waiting);
            buzzDone();
            stage(StageView.Mode.DONE, "Scanned", item.name);
            History.add(this, History.What.SHARED, item.name, item.ndef);
            stayAwake();
            later.postDelayed(waiting, SHOW_MS);
        });
    }

    @Override public void onGone(boolean complete) {
        if (item != null) later.post(() -> {
            long now = SystemClock.elapsedRealtime();
            boolean justScanned = counted && now - lastSeen < SAME_TOUCH_MS;
            if (complete || justScanned) { lastSeen = now; return; }
            // Phones often connect twice, so wait a moment before calling it a failure.
            Log.i("NfcKit", "moved away before the scan finished");
            later.removeCallbacks(waiting);
            later.removeCallbacks(tooSoon);
            later.postDelayed(tooSoon, SAME_TOUCH_MS);
        });
    }

    @Override public void onWritten(byte[] ndef) {
        runOnUiThread(() -> {
            if (received || Records.parse(ndef) == null) return;
            received = true;
            buzz(true);
            Store.Item got = new Store.Item();
            got.ndef = ndef;
            got.name = Store.nameFor(ndef, "From phone");
            Store.save(this, got);
            History.add(this, History.What.RECEIVED, got.name, ndef);
            ListActivity.open(this, ListActivity.BROWSE, got.id);
            finish();
        });
    }
}
