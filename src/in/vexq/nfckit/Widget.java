package in.vexq.nfckit;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * A Wear widget: saved tags, each one tap away from being simulated, in the two sizes the watch has. It is sent as a
 * Remote Compose document, the drawing format of androidx.compose.remote, written out by hand here.
 */
public class Widget extends Service {
    private static final String ME = "androidx.glance.wear.parcel.IWearWidgetProvider", ANSWER = "androidx.glance.wear.parcel.IWearWidgetCallback", DONE = "androidx.glance.wear.parcel.IExecutionCallback";

    @Override public IBinder onBind(Intent intent) { return binder; }

    private final Binder binder = new Binder() {
        { attachInterface(null, ME); }

        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
            if (code == INTERFACE_TRANSACTION) { out.writeString(ME); return true; }
            if (code < 1 || code > 7) return super.onTransact(code, in, out, flags);
            in.enforceInterface(ME);
            if (code == 1) { out.writeNoException(); out.writeInt(1); return true; }
            byte[] request = payload(in);
            IBinder back = in.readStrongBinder();
            if (back == null) return true;
            Parcel p = Parcel.obtain();
            try {
                p.writeInterfaceToken(code == 2 ? ANSWER : DONE);
                if (code == 2) content(p, request);
                back.transact(FIRST_CALL_TRANSACTION, p, null, FLAG_ONEWAY);
            } finally {
                p.recycle();
            }
            return true;
        }
    };

    /** The bytes in a one-field parcelable. Each says how long it is, so newer ones with more in them still read right. */
    private static byte[] payload(Parcel in) {
        if (in.readInt() == 0) return new byte[0];
        int start = in.dataPosition(), size = in.readInt();
        byte[] b = in.createByteArray();
        in.setDataPosition(start + size);
        return b == null ? new byte[0] : b;
    }

    private void content(Parcel p, byte[] request) {
        float density = getResources().getDisplayMetrics().density;
        // The size leaves out the margins, but the picture fills the whole shape.
        float w = Pb.readReal(request, 2, 160) + 2 * Pb.readReal(request, 6, 0), h = Pb.readReal(request, 3, 62) + 2 * Pb.readReal(request, 7, 0), round = Pb.readReal(request, 8, 26);
        int width = Math.round(w * density), height = Math.round(h * density);
        Board b = h > 110 ? Board.tags(this, width, height, round * density, Board.saved(this)) : Board.tag(this, width, height, round * density, Board.saved(this));
        Bundle taps = new Bundle(), extras = new Bundle();
        for (int i = 0; i < b.buttons.size(); i++) taps.putParcelable(String.valueOf(i), Go.tap(this, b.buttons.get(i).go));
        extras.putParcelable("pending_intents", taps);
        p.writeInt(1);
        int start = p.dataPosition();
        p.writeInt(0);
        p.writeByteArray(new Pb().bytes(1, document(b)).str(2, getString(R.string.app_name)).done());
        p.writeInt(1);
        extras.writeToParcel(p, 0);
        int end = p.dataPosition();
        p.setDataPosition(start);
        p.writeInt(end - start);
        p.setDataPosition(end);
    }

    // The drawing. The numbers are operations of androidx.compose.remote.core.Operations.

    private static final int PICTURE = 50, SEND = 51, INDEX = 60, NAME = 70, FILL = 1, EXACT = 0, START = 1, TOP = 4;

    private static byte[] document(Board b) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(bytes);
        try {
            o.writeByte(0); // the header: version 1.1.0 and three facts
            o.writeInt(1 | 0x048C0000);
            o.writeInt(1);
            o.writeInt(0);
            o.writeInt(3);
            fact(o, 5, b.width);
            fact(o, 6, b.height);
            fact(o, 14, 0x800); // made for a watch widget
            byte[] picture = b.picture(Glass.Layer.ALL);
            o.writeByte(101);
            o.writeInt(PICTURE);
            o.writeInt(b.width);
            o.writeInt(b.height);
            o.writeInt(picture.length);
            o.write(picture);
            text(o, SEND, "SendPendingIntent");
            for (int i = 0; i < b.buttons.size(); i++) {
                o.writeByte(140);
                o.writeInt(INDEX + i);
                o.writeInt(i);
                text(o, NAME + i, b.buttons.get(i).says);
            }
            int id = -3;
            o.writeByte(200);
            o.writeInt(id--);
            box(o, id--);
            size(o, FILL, 1, 1);
            o.writeByte(201);
            o.writeInt(id--);
            o.writeByte(234); // the picture, stretched to fit
            o.writeInt(id--);
            o.writeInt(-1);
            o.writeInt(PICTURE);
            o.writeInt(6);
            o.writeFloat(1);
            size(o, FILL, 1, 1);
            o.writeByte(214);
            for (int i = 0; i < b.buttons.size(); i++) {
                Glass.Pane p = b.buttons.get(i).pane;
                box(o, id--);
                o.writeByte(58);
                o.writeFloat(p.left);
                o.writeFloat(p.top);
                o.writeFloat(0);
                o.writeFloat(0);
                size(o, EXACT, p.right - p.left, p.bottom - p.top);
                o.writeByte(54);
                for (int k = 0; k < 4; k++) o.writeFloat(p.round);
                o.writeByte(250); // its name, for a screen reader
                o.writeInt(NAME + i);
                o.writeByte(0);
                o.writeInt(0);
                o.writeInt(0);
                o.writeByte(0);
                o.writeBoolean(true);
                o.writeBoolean(true);
                o.writeByte(59); // a tap sends intent number i
                o.writeByte(210);
                o.writeInt(SEND);
                o.writeInt(1);
                o.writeInt(INDEX + i);
                o.writeByte(214);
                o.writeByte(201);
                o.writeInt(id--);
                o.writeByte(214);
                o.writeByte(214);
            }
            o.writeByte(214);
            o.writeByte(214);
            o.writeByte(214);
        } catch (IOException e) {
            throw new IllegalStateException(e); // writing to memory doesn't fail
        }
        return bytes.toByteArray();
    }

    private static void fact(DataOutputStream o, int tag, int value) throws IOException { o.writeShort(tag); o.writeShort(4); o.writeInt(value); }

    private static void text(DataOutputStream o, int id, String s) throws IOException {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        o.writeByte(102);
        o.writeInt(id);
        o.writeInt(b.length);
        o.write(b);
    }

    private static void box(DataOutputStream o, int id) throws IOException { o.writeByte(202); o.writeInt(id); o.writeInt(-1); o.writeInt(START); o.writeInt(TOP); }

    private static void size(DataOutputStream o, int type, float w, float h) throws IOException {
        o.writeByte(16);
        o.writeInt(type);
        o.writeFloat(w);
        o.writeByte(67);
        o.writeInt(type);
        o.writeFloat(h);
    }
}
