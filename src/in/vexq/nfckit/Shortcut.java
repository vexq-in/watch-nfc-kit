package in.vexq.nfckit;

import android.app.Service;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.support.wearable.complications.ComplicationText;

/** A shortcut on the watch face ("complication"), as the watch's own calls define it. */
abstract class Shortcut extends Service {
    private static final String ME = "android.support.wearable.complications.IComplicationProvider", FACE = "android.support.wearable.complications.IComplicationManager";
    private static final int SHORT_TEXT = 3, LONG_TEXT = 4, ICON = 6, SMALL_IMAGE = 7, NO_DATA = 10;

    abstract int icon();

    abstract String go();

    /** A few letters under the icon, and a whole line. */
    abstract String brief();

    abstract String line();

    @Override public IBinder onBind(Intent intent) { return binder; }

    private final Binder binder = new Binder() {
        { attachInterface(null, ME); }

        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
            if (code == INTERFACE_TRANSACTION) { out.writeString(ME); return true; }
            if (code < 1 || code > 10) return super.onTransact(code, in, out, flags);
            in.enforceInterface(ME);
            boolean waits = (flags & FLAG_ONEWAY) == 0;
            if (code == 1 || code == 9) { // wanted now
                int id = in.readInt(), type = in.readInt();
                IBinder face = in.readStrongBinder();
                if (waits) out.writeNoException();
                Parcel p = Parcel.obtain(), reply = Parcel.obtain();
                try {
                    p.writeInterfaceToken(FACE);
                    p.writeInt(id);
                    write(p, type);
                    face.transact(FIRST_CALL_TRANSACTION, p, reply, 0);
                    reply.readException();
                } finally {
                    p.recycle();
                    reply.recycle();
                }
            } else if (code == 4) {
                out.writeNoException();
                out.writeInt(4);
            } else if (code == 5) { // for the list to choose from
                int type = in.readInt();
                out.writeNoException();
                write(out, type);
            } else if (code == 8 || code == 10) {
                in.readInt();
                int type = in.readInt();
                out.writeNoException();
                write(out, type);
            } else if (waits) out.writeNoException();
            return true;
        }
    };

    private void write(Parcel p, int type) {
        Bundle b = new Bundle();
        Icon icon = Icon.createWithResource(this, icon());
        b.putParcelable("TAP_ACTION", Go.tap(this, go()));
        b.putParcelable("IMAGE_CONTENT_DESCRIPTION", new ComplicationText(line()));
        if (type == SMALL_IMAGE) { b.putParcelable("SMALL_IMAGE", icon); b.putInt("IMAGE_STYLE", 2); }
        else b.putParcelable("ICON", icon);
        if (type == SHORT_TEXT) b.putParcelable("SHORT_TEXT", new ComplicationText(brief()));
        if (type == LONG_TEXT) b.putParcelable("LONG_TEXT", new ComplicationText(line()));
        boolean known = type == SHORT_TEXT || type == LONG_TEXT || type == ICON || type == SMALL_IMAGE;
        p.writeInt(1);
        p.writeInt(known ? type : NO_DATA);
        p.writeBundle(known ? b : new Bundle());
    }
}
