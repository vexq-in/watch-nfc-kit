package in.vexq.nfckit;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;

/** A tile, as androidx.wear.tiles defines the calls and messages, without needing that library. */
abstract class TileBase extends Service {
    private static final String ME = "androidx.wear.tiles.TileProvider", TILE = "androidx.wear.tiles.TileCallback", PICTURES = "androidx.wear.tiles.ResourcesCallback";
    private static final int WAVE_MS = 2800;

    /** The layout for a screen this many pixels wide. */
    abstract Board board(int screen);

    @Override public IBinder onBind(Intent intent) { return binder; }

    private final Binder binder = new Binder() {
        { attachInterface(null, ME); }

        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
            if (code == INTERFACE_TRANSACTION) { out.writeString(ME); return true; }
            if (code < 1 || code > 12) return super.onTransact(code, in, out, flags);
            in.enforceInterface(ME);
            if (code == 1) { out.writeNoException(); out.writeInt(1); return true; }
            if (code != 2 && code != 3) return true; // added, removed, entered, left: nothing to do
            in.readInt();
            byte[] request = new byte[0];
            if (in.readInt() != 0) { in.readInt(); request = in.createByteArray(); }
            IBinder back = in.readStrongBinder();
            byte[] screen = Pb.inside(request, code == 2 ? 1 : 3);
            float density = Pb.readReal(screen, 3, getResources().getDisplayMetrics().density);
            Board b = board(Math.round(Pb.read(screen, 1, 226) * density));
            answer(back, code == 2 ? TILE : PICTURES, code == 2 ? tile(b, density) : pictures(b, new String(Pb.inside(request, 1))));
            return true;
        }
    };

    private static void answer(IBinder to, String name, byte[] message) throws RemoteException {
        Parcel p = Parcel.obtain();
        try {
            p.writeInterfaceToken(name);
            p.writeInt(1);
            p.writeInt(1);
            p.writeByteArray(message);
            to.transact(IBinder.FIRST_CALL_TRANSACTION, p, null, IBinder.FLAG_ONEWAY);
        } finally {
            p.recycle();
        }
    }

    // The messages. The numbers are the field numbers in Google's tile.proto, layout.proto and resources.proto.

    private byte[] tile(Board b, float density) {
        Pb all = new Pb().msg(1, image("back"));
        for (int i = 0; i < 2; i++) all.msg(1, ring(b, density, i * WAVE_MS / 2));
        all.msg(1, image("front"));
        for (Board.Button button : b.buttons) all.msg(1, touch(button, density));
        expand(all).msg(4, new Pb().num(1, 2)).msg(5, new Pb().num(1, 2)); // centred
        Pb layout = new Pb().msg(1, new Pb().msg(3, all));
        return new Pb().str(1, Board.version(this)).msg(2, new Pb().msg(1, new Pb().msg(2, layout))).msg(3, new Pb().num(1, 1).num(2, 200)).done();
    }

    private static Pb expand(Pb box) { return box.msg(2, new Pb().msg(2, new Pb())).msg(3, new Pb().msg(2, new Pb())); }

    private static Pb dp(float v) { return new Pb().real(1, v); }

    private Pb image(String name) {
        return new Pb().msg(6, expand(new Pb().msg(1, new Pb().str(1, name))).msg(4, new Pb().num(1, 3))); // stretched to fit
    }

    /**
     * A wave that grows out from under the first button and fades, again and again. The watch runs endless movements only
     * while the tile is in view. It passes below the glass.
     */
    private Pb ring(Board b, float density, int delay) {
        Glass.Pane from = b.buttons.get(0).pane;
        float r = (from.right - from.left) / 2 * 0.96f, side = 2 * r / density, x = (from.left + from.right - b.width) / 2 / density, y = (from.top + from.bottom - b.height) / 2 / density;
        Pb look = new Pb().msg(4, new Pb().msg(1, dp(2.4f / density)).msg(2, color(Prefs.look(this).first)))
                .msg(5, new Pb().msg(1, color(0)).msg(2, new Pb().msg(1, dp(side / 2))))
                .msg(11, new Pb().msg(1, dp(x)).msg(2, dp(y)).msg(3, moving(1, b.reach() / r, delay)).msg(4, moving(1, b.reach() / r, delay))).msg(12, moving(1, 0, delay));
        Pb circle = new Pb().msg(2, new Pb().msg(1, dp(side))).msg(3, new Pb().msg(1, dp(side))).msg(6, look);
        return new Pb().msg(3, expand(new Pb().msg(1, new Pb().msg(3, circle))).msg(4, new Pb().num(1, 2)).msg(5, new Pb().num(1, 2)));
    }

    /** A number that runs from one value to another over and over, and the value to use where nothing can move. */
    private static Pb moving(float from, float to, int delay) {
        Pb ease = new Pb().msg(1, new Pb().real(1, 0.25f).real(2, 0.5f).real(3, 0.6f).real(4, 1));
        Pb spec = new Pb().num(1, WAVE_MS).num(2, delay).msg(3, ease).msg(4, new Pb().num(1, WAVE_MS).msg(2, ease).num(3, delay)).msg(5, new Pb().num(1, 0).num(2, 1));
        return new Pb().real(1, to).msg(2, new Pb().msg(6, new Pb().real(1, from).real(2, to).msg(3, spec)));
    }

    /** A box at a place, with these modifiers. */
    private static Pb at(float x, float y, float w, float h, Pb look) {
        Pb box = new Pb().msg(2, new Pb().msg(1, dp(h))).msg(3, new Pb().msg(1, dp(w))).msg(6, look);
        return new Pb().msg(3, expand(new Pb().msg(1, new Pb().msg(3, box))).msg(4, new Pb().num(1, 1)).msg(5, new Pb().num(1, 1))
                .msg(6, new Pb().msg(3, new Pb().msg(2, dp(x)).msg(3, dp(y)))));
    }

    private static Pb color(int argb) { return new Pb().num(1, argb & 0xFFFFFFFFL); }

    /** An invisible area over a drawn button: the tap, its name for a screen reader, and the shape of the ripple. */
    private Pb touch(Board.Button button, float density) {
        Glass.Pane p = button.pane;
        Pb extra = new Pb().str(1, Go.WHERE).msg(2, new Pb().msg(1, new Pb().str(1, button.go)));
        Pb open = new Pb().msg(1, new Pb().msg(1, new Pb().str(1, getPackageName()).str(2, Go.class.getName()).msg(3, extra)));
        Pb look = new Pb().msg(1, new Pb().str(1, button.go).msg(2, open))
                .msg(2, new Pb().num(2, 2).msg(4, new Pb().str(1, button.says)))
                .msg(5, new Pb().msg(1, color(0)).msg(2, new Pb().msg(1, dp(p.round / density))));
        return at(p.left / density, p.top / density, (p.right - p.left) / density, (p.bottom - p.top) / density, look);
    }

    private byte[] pictures(Board b, String version) {
        return new Pb().str(1, version).msg(2, still("back", b, Glass.Layer.BACK)).msg(2, still("front", b, Glass.Layer.FRONT)).done();
    }

    private static Pb still(String name, Board b, Glass.Layer layer) {
        return new Pb().str(1, name).msg(2, new Pb().msg(2, new Pb().bytes(1, b.picture(layer)).num(2, b.width).num(3, b.height)));
    }
}
