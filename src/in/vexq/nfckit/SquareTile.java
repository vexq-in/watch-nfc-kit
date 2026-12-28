package in.vexq.nfckit;

/** Samsung's 2x2 tile, which shares its page with a 2x1 one. The size was measured on the watch. */
public class SquareTile extends TileBase {
    @Override Board board(int screen) { return Board.large(this, Math.round(screen * 459 / 480f), Math.round(screen * 333 / 480f), screen * 166 / 480f); }
}
