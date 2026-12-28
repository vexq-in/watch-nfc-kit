package in.vexq.nfckit;

/**
 * Liquid glass over radio waves, worked out pixel by pixel. Tiles and widgets are still pictures, so they get this one;
 * inside the app GlassBack draws the same thing live on the graphics chip. No Android in here, so it can be tried on a computer.
 */
final class Glass {
    /** One piece of glass: a rounded box, clear or coloured. */
    static final class Pane {
        final float left, top, right, bottom, round;
        final int from, to;
        final float tint;

        Pane(float left, float top, float right, float bottom, float round, int from, int to, float tint) {
            this.left = left; this.top = top; this.right = right; this.bottom = bottom; this.round = round;
            this.from = from; this.to = to; this.tint = tint;
        }

        static Pane clear(float left, float top, float right, float bottom, float round) { return new Pane(left, top, right, bottom, round, 0, 0, 0); }

        static Pane circle(float x, float y, float r) { return clear(x - r, y - r, x + r, y + r, r); }

        Pane tinted(int from, int to, float amount) { return new Pane(left, top, right, bottom, round, from, to, amount); }

        /** Distance to the edge, negative inside. */
        float edge(float x, float y) {
            float dx = Math.abs(x - (left + right) / 2) - (right - left) / 2 + round, dy = Math.abs(y - (top + bottom) / 2) - (bottom - top) / 2 + round;
            return (float) Math.hypot(Math.max(dx, 0), Math.max(dy, 0)) + Math.min(Math.max(dx, dy), 0) - round;
        }
    }

    final int width, height;
    /** Where the waves come from, the radius of the first one, the distance between them, and their strength. */
    float x, y, first, gap, strength = 1;
    /** How light the page itself is, and how round its corners are when it is a slab of glass too (0: it isn't). */
    float base, round;
    int near, far;

    Glass(int width, int height, int near, int far) { this.width = width; this.height = height; this.near = near; this.far = far; }

    private static float channel(int c, int shift) { return (c >>> shift & 255) / 255f; }

    private static float clamp(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    private static float smooth(float from, float to, float v) { float t = clamp((v - from) / (to - from)); return t * t * (3 - 2 * t); }

    /** One colour of what lies behind the glass: a glow and the waves. "soft" widens the waves, as frosted glass does. */
    private float behind(float px, float py, int shift, float soft) {
        float d = (float) Math.hypot(px - x, py - y), reach = gap * 5.2f, p = clamp((d - first) / reach);
        float a = channel(near, shift), b = channel(far, shift), color = a + (b - a) * p;
        float glow = (float) Math.exp(-d * d / (reach * reach * 0.34f)) * 0.42f;
        float k = Math.max(0, Math.round((d - first) / gap)), off = d - first - k * gap, wide = gap * (0.075f + soft);
        float wave = (float) Math.exp(-off * off / (wide * wide)) * (1 - p) * (1 - 0.45f * clamp(soft * 5));
        return base + color * (glow + 0.85f * wave) * strength;
    }

    /** Which layers to draw: all of it, only what lies behind, or only the panes with their shadows on nothing. */
    enum Layer { ALL, BACK, FRONT }

    /** ARGB pixels. */
    int[] draw(Layer layer, Pane... panes) {
        int[] out = new int[width * height];
        for (int i = 0, py = 0; py < height; py++) for (int px = 0; px < width; px++, i++) out[i] = pixel(px + 0.5f, py + 0.5f, layer, panes);
        return out;
    }

    private int pixel(float px, float py, Layer layer, Pane[] panes) {
        Pane pane = null;
        float d = 1e6f;
        if (layer != Layer.BACK) for (Pane q : panes) {
            float e = q.edge(px, py);
            if (e < d) { d = e; pane = q; }
        }
        float cover = clamp(0.5f - d), shadow = d < 30 ? 0.55f * (float) Math.exp(-Math.max(d, 0) / 7) : 0; // glass stands above the page
        if (layer == Layer.FRONT) {
            float a = cover + (1 - cover) * shadow;
            if (a < 0.004f) return 0;
            float[] g = cover > 0 ? glass(px, py, d, pane) : new float[3];
            return Math.round(a * 255) << 24 | rgb(g[0] * cover / a, g[1] * cover / a, g[2] * cover / a, px, py);
        }
        float[] c = {behind(px, py, 16, 0), behind(px, py, 8, 0), behind(px, py, 0, 0)};
        if (round > 0) {
            float e = Pane.clear(0, 0, width, height, round).edge(px, py), up = clamp(1 - py / height * 1.3f), line = smooth(-3f, -1f, e) * (0.10f + 0.34f * up);
            for (int k = 0; k < 3; k++) c[k] += (1 - c[k]) * line;
        }
        for (int k = 0; k < 3; k++) c[k] *= 1 - shadow;
        if (cover > 0) {
            float[] g = glass(px, py, d, pane);
            for (int k = 0; k < 3; k++) c[k] += (g[k] - c[k]) * cover;
        }
        return 0xFF000000 | rgb(c[0], c[1], c[2], px, py);
    }

    private static int rgb(float r, float g, float b, float px, float py) { return byteOf(r, px, py) << 16 | byteOf(g, px, py) << 8 | byteOf(b, px, py); }

    private float[] glass(float px, float py, float d, Pane q) {
        float nx = q.edge(px + 0.5f, py) - q.edge(px - 0.5f, py), ny = q.edge(px, py + 0.5f) - q.edge(px, py - 0.5f), len = (float) Math.hypot(nx, ny);
        if (len > 1e-4f) { nx /= len; ny /= len; }
        float side = Math.min(q.right - q.left, q.bottom - q.top) / 2, rim = Math.min(side * 0.62f, 34), t = clamp(1 + d / rim);
        // A rounded edge bends light more the steeper it gets, and blue a little more than red.
        float bend = (1 - (float) Math.sqrt(1 - t * t * 0.985f)) * rim * 1.7f, down = (py - q.top) / (q.bottom - q.top);
        float facing = -(nx * 0.55f + ny * 0.835f), line = smooth(-3.2f, -0.9f, d), light = (float) Math.pow(Math.abs(facing), 2.2) * (facing > 0 ? 0.95f : 0.5f);
        float[] c = new float[3];
        for (int k = 0; k < 3; k++) {
            int shift = 16 - 8 * k;
            float by = bend * (1 + 0.07f * k), v = behind(px - nx * by, py - ny * by, shift, 0.07f);
            // Calm in the middle, where the words are; lively at the edge, where the bending shows.
            float calm = q.tint > 0 ? 1 : 0.42f + 0.78f * smooth(0.12f, 0.8f, t);
            v = (v - base) * calm + base + 0.095f - 0.04f * down;
            if (q.tint > 0) {
                float a = channel(q.from, shift), b = channel(q.to, shift), along = clamp((px - q.left + py - q.top) / (q.right - q.left + q.bottom - q.top));
                v += ((a + (b - a) * along) * (1.10f - 0.30f * down) - v) * q.tint;
                v += (0.20f * smooth(0.62f, 0, down) * smooth(1, 0.25f, t) + 0.34f * (float) Math.pow(t, 3) * clamp(-facing)) * (1 - clamp(v)); // sheen above, gathered light below
            }
            v += (float) Math.pow(t, 5) * 0.10f * (0.4f + 0.6f * clamp(facing));
            c[k] = clamp(v + (1 - clamp(v)) * line * (0.10f + light));
        }
        return c;
    }

    /** A pattern too small to see, so dark gradients don't show steps. */
    private static int byteOf(float v, float px, float py) {
        int ix = (int) px, iy = (int) py;
        float n = ((52.9829189f * ((0.06711056f * ix + 0.00583715f * iy) % 1)) % 1) - 0.5f;
        return Math.max(0, Math.min(255, Math.round(v * 255 + n)));
    }
}
