package android.support.wearable.complications;

import android.os.Bundle;
import android.os.Parcel;
import android.os.Parcelable;

/** The text of a watch-face shortcut. The watch looks this class up by its name, so name and package must stay as they are. */
public final class ComplicationText implements Parcelable {
    private final CharSequence text;

    public ComplicationText(CharSequence text) { this.text = text; }

    @Override public int describeContents() { return 0; }

    @Override public void writeToParcel(Parcel out, int flags) {
        Bundle b = new Bundle();
        b.putCharSequence("surrounding_string", text);
        out.writeBundle(b);
    }

    public static final Creator<ComplicationText> CREATOR = new Creator<ComplicationText>() {
        @Override public ComplicationText createFromParcel(Parcel in) { return new ComplicationText(in.readBundle(ComplicationText.class.getClassLoader()).getCharSequence("surrounding_string")); }

        @Override public ComplicationText[] newArray(int size) { return new ComplicationText[size]; }
    };
}
