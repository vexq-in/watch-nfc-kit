package in.vexq.nfckit;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcel;
import android.os.ResultReceiver;
import android.util.Log;

/** Opens a tag's link, on the watch or on the paired phone. */
final class Open {
    private static final String WEAR = "com.google.android.wearable.", APP = WEAR + "app";

    private Open() {}

    static void onWatch(Screen from, String link) {
        try {
            from.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)));
        } catch (ActivityNotFoundException | SecurityException e) {
            from.buzz(false);
            from.note("The watch can't open this");
        }
    }

    /** The same request Google's own watch library sends; the watch passes it to the phone. */
    static void onPhone(Screen from, String link) {
        boolean[] answered = {false};
        Handler main = new Handler(Looper.getMainLooper());
        ResultReceiver answer = new ResultReceiver(main) {
            @Override protected void onReceiveResult(int code, Bundle data) {
                answered[0] = true;
                Log.i("NfcKit", "open on phone: " + (code == 0 ? "accepted" : "refused, " + code));
                from.note(code == 0 ? "Sent to your phone" : "Couldn't reach your phone");
            }
        };
        Parcel p = Parcel.obtain(); // the receiving app only knows the plain class
        answer.writeToParcel(p, 0);
        p.setDataPosition(0);
        ResultReceiver plain = ResultReceiver.CREATOR.createFromParcel(p);
        p.recycle();
        Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(link)).addCategory(Intent.CATEGORY_BROWSABLE);
        from.sendBroadcast(new Intent(WEAR + "intent.action.REMOTE_INTENT").setPackage(APP)
                .putExtra(WEAR + "intent.extra.INTENT", view).putExtra(WEAR + "intent.extra.RESULT_RECEIVER", plain));
        main.postDelayed(() -> { if (!answered[0]) from.note("No answer from your phone"); }, 5000);
    }
}
