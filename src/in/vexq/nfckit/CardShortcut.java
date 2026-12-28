package in.vexq.nfckit;

/** Watch-face shortcut: share My card. */
public class CardShortcut extends Shortcut {
    @Override int icon() { return R.drawable.ic_star; }

    @Override String go() { return Go.CARD; }

    @Override String brief() { return "Card"; }

    @Override String line() {
        Store.Item mine = Store.myCard(this);
        return mine == null ? "My card" : mine.name;
    }
}
