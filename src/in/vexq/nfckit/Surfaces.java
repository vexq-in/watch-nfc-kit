package in.vexq.nfckit;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ResolveInfo;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;

/** Tells the watch that tiles, widgets and watch-face shortcuts have something new to show. */
final class Surfaces {
    private static final String ASK = "androidx.wear.tiles.TileUpdateRequesterService";

    private Surfaces() {}

    static void changed(Context context) {
        Context c = context.getApplicationContext();
        for (Class<?> s : new Class<?>[] {CardShortcut.class}) {
            c.sendBroadcast(new Intent("android.support.wearable.complications.ACTION_REQUEST_UPDATE_ALL").setPackage("com.google.android.wearable.app")
                    .putExtra("android.support.wearable.complications.EXTRA_PROVIDER_COMPONENT", new ComponentName(c, s))
                    .putExtra("android.support.wearable.complications.EXTRA_PENDING_INTENT", PendingIntent.getActivity(c, 0, new Intent(""), PendingIntent.FLAG_IMMUTABLE)));
        }
        for (ResolveInfo r : c.getPackageManager().queryIntentServices(new Intent("androidx.wear.tiles.action.BIND_UPDATE_REQUESTER"), 0)) {
            Intent bind = new Intent("androidx.wear.tiles.action.BIND_UPDATE_REQUESTER").setClassName(r.serviceInfo.packageName, r.serviceInfo.name);
            try {
                c.bindService(bind, new Asking(c), Context.BIND_AUTO_CREATE);
            } catch (SecurityException e) {
                Log.w("NfcKit", "Tiles can't be refreshed", e);
            }
        }
    }

    private static final class Asking implements ServiceConnection {
        private final Context c;

        Asking(Context c) { this.c = c; }

        @Override public void onServiceConnected(ComponentName name, IBinder watch) {
            for (Class<?> tile : new Class<?>[] {MainTile.class, SquareTile.class, HalfTile.class, Widget.class}) {
                Parcel p = Parcel.obtain();
                try {
                    p.writeInterfaceToken(ASK);
                    p.writeInt(1);
                    new ComponentName(c, tile).writeToParcel(p, 0);
                    p.writeInt(1);
                    p.writeInt(1);
                    p.writeByteArray(new byte[0]);
                    watch.transact(IBinder.FIRST_CALL_TRANSACTION + 1, p, null, IBinder.FLAG_ONEWAY);
                } catch (RemoteException e) {
                    Log.w("NfcKit", "Tiles can't be refreshed", e);
                } finally {
                    p.recycle();
                }
            }
            c.unbindService(this);
        }

        @Override public void onServiceDisconnected(ComponentName name) {}
    }
}
