package in.vexq.nfckit;

/** Watch-face shortcut: read a tag. */
public class ReadShortcut extends Shortcut {
    @Override int icon() { return R.drawable.ic_scan; }

    @Override String go() { return Go.READ; }

    @Override String brief() { return "Read"; }

    @Override String line() { return "Read a tag"; }
}
