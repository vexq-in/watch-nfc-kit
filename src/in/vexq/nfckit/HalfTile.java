package in.vexq.nfckit;

/** Samsung's 2x1 tile. The size was measured on the watch. */
public class HalfTile extends TileBase {
    @Override Board board(int screen) { return Board.small(this, Math.round(screen * 411 / 480f), Math.round(screen * 159 / 480f), screen * 79 / 480f); }
}
