package in.vexq.nfckit;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Color;
import android.graphics.drawable.Icon;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.support.wearable.complications.ComplicationText;
import android.util.Log;
import android.widget.ImageView;

/** Stands in for a watch face: asks both shortcuts for every kind of data, and shows what comes back. */
public class PreviewFaceActivity extends Screen {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        page();
        heading("Shortcuts");
        for (Class<?> c : new Class<?>[] {ReadShortcut.class, CardShortcut.class}) bindService(new Intent(this, c), new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName n, IBinder b) { for (int type : new int[] {3, 4, 6, 7, 5}) ask(b, type, n.getShortClassName()); }

            @Override public void onServiceDisconnected(ComponentName n) {}
        }, Context.BIND_AUTO_CREATE);
    }

    private void ask(IBinder shortcut, int type, String name) {
        Parcel p = Parcel.obtain(), r = Parcel.obtain();
        try {
            p.writeInterfaceToken("android.support.wearable.complications.IComplicationProvider");
            p.writeInt(7);
            p.writeInt(type);
            p.writeStrongBinder(new Binder() {
                @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
                    in.enforceInterface("android.support.wearable.complications.IComplicationManager");
                    int id = in.readInt(), there = in.readInt(), got = in.readInt();
                    Bundle b = in.readBundle(getClassLoader());
                    // Through bytes and back, as it goes from one app to another.
                    Parcel wire = Parcel.obtain();
                    wire.writeBundle(b);
                    wire.setDataPosition(0);
                    Bundle all = wire.readBundle(ComplicationText.class.getClassLoader());
                    if (out != null) out.writeNoException();
                    runOnUiThread(() -> show(name, type, code + "/" + id + "/" + there + "/" + got, got, all));
                    return true;
                }
            });
            shortcut.transact(IBinder.FIRST_CALL_TRANSACTION, p, r, 0);
            r.readException();
        } catch (RemoteException e) {
            Log.e("NfcFace", name, e);
        } finally {
            p.recycle();
            r.recycle();
        }
    }

    private void show(String name, int type, String numbers, int got, Bundle b) {
        ComplicationText shorter = b.getParcelable("SHORT_TEXT"), longer = b.getParcelable("LONG_TEXT");
        Icon icon = b.getParcelable(type == 7 ? "SMALL_IMAGE" : "ICON");
        PendingIntent tap = b.getParcelable("TAP_ACTION");
        String words = shorter != null ? words(shorter) : longer != null ? words(longer) : "-";
        Log.i("NfcFace", name + " type " + type + " " + numbers + " text=" + words + " icon=" + (icon != null && icon.loadDrawable(this) != null) + " tap=" + (tap != null) + " keys=" + b.keySet());
        if (icon == null) return;
        ImageView i = icon(R.drawable.ic_scan, Color.WHITE);
        android.widget.TextView t = card(R.drawable.ic_scan, name + " " + type, words, null, () -> { try { tap.send(); } catch (PendingIntent.CanceledException e) { Log.e("NfcFace", "tap", e); } });
        ((ImageView) ((android.view.ViewGroup) t.getParent().getParent()).getChildAt(0)).setImageIcon(icon);
    }

    private static String words(ComplicationText t) {
        Parcel p = Parcel.obtain();
        t.writeToParcel(p, 0);
        p.setDataPosition(0);
        String s = String.valueOf(p.readBundle().getCharSequence("surrounding_string"));
        p.recycle();
        return s;
    }
}
