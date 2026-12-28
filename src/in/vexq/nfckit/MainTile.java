package in.vexq.nfckit;

/** The full-screen tile. */
public class MainTile extends TileBase {
    @Override Board board(int screen) { return Board.full(this, screen); }
}
