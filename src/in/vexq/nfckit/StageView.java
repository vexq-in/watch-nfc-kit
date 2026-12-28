package in.vexq.nfckit;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.os.SystemClock;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;

/**
 * The dot that shows where to hold the tag, and the radio waves round it. Waves come in while reading and go out
 * while sharing; data runs along them during contact. It draws on its own thread, so the app's main thread stays
 * free to answer a phone that is scanning the watch.
 */
class StageView extends SurfaceView implements SurfaceHolder.Callback, Runnable {
    enum Mode {
        /** Waiting for a tag: waves close in on the dot. */ IN,
        /** Being a tag: waves leave the dot. */ OUT,
        /** In contact, reading: data streams into the dot. */ WORK,
        /** In contact, writing: data streams out of the dot. */ SEND,
        /** The dot rises, bursts and becomes a tick. */ DONE,
        /** The waves break up, the dot rises, turns red and shakes. */ FAIL,
        /** Finding the best spot: signal arcs light up as contact is felt. */ MEASURE,
        /** Looking for a tag nearby: a beam sweeps round, and arcs light up when one is found. */ SEEK
    }

    private static final int MOVE_MS = 460, TICK_AT = 200, TICK_MS = 260, WAVE_MS = 3000, WAVES = 4, SPECKS = 18, SPARKS = 22;
    private static final long LIVELY_MS = 15000;
    /** One turn of a circle, worked out once: every wave uses it on every frame. */
    private static final int STEPS = 240;
    private static final float[] COS = new float[STEPS], SIN = new float[STEPS];
    static {
        for (int k = 0; k < STEPS; k++) { COS[k] = (float) Math.cos(2 * Math.PI * k / STEPS); SIN[k] = (float) Math.sin(2 * Math.PI * k / STEPS); }
    }
    private static final Interpolator GLIDE = new PathInterpolator(0.3f, 0, 0, 1), SPRING = new OvershootInterpolator(1.6f),
            EVEN = new PathInterpolator(0.4f, 0, 0.2f, 1), OUT = new PathInterpolator(0, 0, 0.2f, 1);

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG), beam = new Paint(Paint.ANTI_ALIAS_FLAG), veil = new Paint();
    private final Path path = new Path();
    private final Matrix matrix = new Matrix();
    private final Badge.Painter badge = new Badge.Painter();
    private final boolean moving = ValueAnimator.areAnimatorsEnabled();
    private Shader glowShader;
    private int glowColor;
    private Thread thread;

    // Guarded by this.
    private boolean running, changed; // changed: something new to draw, even if it came while a frame was on its way out
    private Mode mode = Mode.IN, before = Mode.IN;
    private long since, blip;
    private float x, y, r, fromX, fromY, fromR, toX, toY, toR, level, levelShown;
    private int color = Look.accent, fromColor = Look.accent, toColor = Look.accent, deck, deckAt;
    private float deckShown, w0;

    StageView(Context context) {
        super(context);
        getHolder().addCallback(this);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Start the dot as the button that was tapped. Pixels from the middle of the screen. */
    synchronized void startFrom(float px, float py, float pr, int c) { x = px; y = py; r = pr; color = c; }

    synchronized void set(Mode next, Spot spot) {
        float half = getResources().getDisplayMetrics().widthPixels / 2f;
        boolean ends = next == Mode.DONE || next == Mode.FAIL, contact = next == Mode.WORK || next == Mode.SEND;
        if (r == 0) { x = spot.x * half; y = spot.y * half; }
        fromX = x; fromY = y; fromR = r; fromColor = color;
        toX = ends ? 0 : spot.x * half;
        toY = (ends ? Badge.Y : spot.y) * half;
        toR = (ends ? Badge.R : contact ? 0.13f : 0.105f) * half;
        toColor = next == Mode.FAIL ? Screen.RED : next == Mode.MEASURE || next == Mode.SEEK ? Color.WHITE : Look.accent;
        before = mode;
        mode = next;
        level = levelShown = 0;
        since = 0; // the clock starts with the first frame that can be seen
        changed = true;
        notifyAll();
    }

    /** Contact felt at this spot, or how much has been read, 0 to 1. */
    synchronized void setLevel(float value) { level = value; changed = true; notifyAll(); }

    /** One strong ring: another tag was saved or written. */
    synchronized void blip() { blip = SystemClock.uptimeMillis(); changed = true; notifyAll(); }

    /** Small marks along the top edge: which of the saved tags is being shared. */
    synchronized void setDeck(int count, int at) {
        if (deck == 0) deckShown = at;
        deck = count;
        deckAt = at;
        changed = true;
        notifyAll();
    }

    @Override public synchronized void surfaceCreated(SurfaceHolder holder) {
        running = true;
        thread = new Thread(this, "stage");
        thread.start();
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) { }

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        Thread ending;
        synchronized (this) { running = false; ending = thread; notifyAll(); }
        boolean interrupted = false;
        while (ending != null && ending.isAlive()) {
            try { ending.join(); } catch (InterruptedException e) { interrupted = true; }
        }
        if (interrupted) Thread.currentThread().interrupt();
    }

    @Override public void run() {
        while (true) {
            Canvas canvas = getHolder().getSurface().isValid() ? getHolder().lockHardwareCanvas() : null;
            long rest;
            synchronized (this) {
                changed = false;
                if (canvas != null) rest = frame(canvas, SystemClock.uptimeMillis());
                else rest = 16;
            }
            if (canvas != null) getHolder().unlockCanvasAndPost(canvas);
            synchronized (this) {
                if (!running) return;
                try {
                    if (changed) continue;
                    if (rest < 0) wait();
                    else if (rest > 0) wait(rest);
                } catch (InterruptedException e) { return; }
                if (!running) return;
            }
        }
    }

    /** Draws one moment. Returns how long nothing will change: 0 keeps going, below 0 means until told. */
    private long frame(Canvas canvas, long now) {
        if (since == 0) since = now;
        float w = w0 = canvas.getWidth(), cx = w / 2f, cy = canvas.getHeight() / 2f, t = moving ? now - since : 1e6f;
        boolean ends = mode == Mode.DONE || mode == Mode.FAIL;
        float go = clamp(t / MOVE_MS), glide = GLIDE.getInterpolation(go);
        x = mix(fromX, toX, glide);
        y = mix(fromY, toY, glide);
        r = Math.max(0, mix(fromR, toR, ends ? SPRING.getInterpolation(go) : glide));
        color = Look.blend(fromColor, toColor, clamp(t / 260));
        canvas.drawColor(Color.BLACK);
        float px = cx + x, py = cy + y, line = w * 0.0085f;
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);

        if (ends) {
            ending(canvas, cx, cy, px, py, w, line, t);
            return t < 1300 ? 0 : -1;
        }

        float on = clamp((t - 200) / 700), pulse = moving ? (float) Math.sin(now / 900.0) : 0;
        boolean contact = mode == Mode.WORK || mode == Mode.SEND;
        levelShown += (level - levelShown) * (moving ? 0.16f : 1);
        float strength = contact ? 0.5f : mode == Mode.MEASURE || mode == Mode.SEEK ? 0.12f + 0.4f * clamp(levelShown * 3) : 0.27f + 0.05f * pulse;
        glow(canvas, px, py, w * (contact ? 0.62f : 0.52f), mode == Mode.MEASURE || mode == Mode.SEEK ? Look.accent : color, strength * on);

        if (mode == Mode.IN || mode == Mode.OUT) {
            waves(canvas, px, py, w, t, on, mode == Mode.OUT, 1);
            specks(canvas, px, py, w, now, on * 0.8f, mode == Mode.OUT, 3600, 0);
        } else if (contact) {
            waves(canvas, px, py, w, t * 2.6f, on, mode == Mode.SEND, 0.55f);
            specks(canvas, px, py, w, now, 1, mode == Mode.SEND, 780, w * 0.055f);
        } else if (mode == Mode.SEEK) {
            sweep(canvas, px, py, w, now, on * (1 - clamp(levelShown * 4)));
            signal(canvas, px, py, w, line, now);
        } else signal(canvas, px, py, w, line, now);
        veil(canvas, w, contact ? 0.5f : 0.62f);

        if (contact) {
            paint.setStrokeWidth(line * 1.15f);
            float around = r + line * 3.4f, turn = now % 1100 * 360f / 1100;
            paint.setColor(Look.alpha(color, 0.22f));
            canvas.drawCircle(px, py, around, paint);
            if (levelShown > 0.01f) {
                paint.setColor(color);
                canvas.drawArc(px - around, py - around, px + around, py + around, -90, 360 * clamp(levelShown), false, paint);
            } else for (int i = 0; i < 2; i++) for (int k = 0; k < 6; k++) { // two comets with fading tails
                paint.setColor(Look.alpha(i == 0 ? color : Look.second, 1 - k / 6f));
                canvas.drawArc(px - around, py - around, px + around, py + around, turn + i * 180 - k * 15, 14, false, paint);
            }
        } else if (mode == Mode.MEASURE) {
            float around = r + line * 3.2f;
            paint.setStrokeWidth(line);
            paint.setColor(Color.rgb(58, 58, 60));
            canvas.drawCircle(px, py, around, paint);
            if (levelShown > 0.004f) {
                paint.setColor(Look.accent);
                canvas.drawArc(px - around, py - around, px + around, py + around, -90, 360 * clamp(levelShown), false, paint);
            }
        }
        if (mode == Mode.MEASURE || mode == Mode.SEEK) color = Look.blend(color, Look.accent, clamp(levelShown * 6));

        float bump = 0;
        if (moving && blip > 0 && now - blip < 700) {
            float p = (now - blip) / 700f;
            for (int i = 0; i < 3; i++) ring(canvas, px, py, clamp(p * 1.35f - i * 0.16f), r, w * (0.42f - i * 0.07f), w * 0.011f, 0.9f);
            sparks(canvas, px, py, w * 0.27f, p, line);
            bump = (float) Math.sin(p * Math.PI) * 0.4f;
        }
        float beat = contact ? 0.07f * (float) Math.sin(now / 75.0) : mode == Mode.IN || mode == Mode.OUT ? 0.035f * pulse : 0;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawCircle(px, py, r * (1 + bump + (moving ? beat : 0)), paint);
        paint.setColor(Look.alpha(Color.WHITE, 0.35f)); // a small light on the dot, so it reads as round
        canvas.drawCircle(px - r * 0.28f, py - r * 0.32f, r * 0.2f, paint);
        deck(canvas, cx, cy, w);
        if (!moving) return Math.abs(level - levelShown) > 0.002f ? 0 : -1;
        return !contact && t > LIVELY_MS ? 16 : 0; // half speed after a while, to spare the battery
    }

    // Waves

    /** Radio waves: smooth rings, with bursts of signal running round their edge. */
    private void waves(Canvas canvas, float px, float py, float w, float t, float on, boolean outward, float ripple) {
        if (!moving) {
            for (int i = 1; i <= 3; i++) wave(canvas, px, py, r + w * 0.12f * i, 0, 0, w * 0.006f, Look.alpha(Look.blend(color, Look.second, i / 3f), 0.5f - i * 0.1f));
            return;
        }
        for (int i = 0; i < WAVES; i++) {
            float p = (t / WAVE_MS + i / (float) WAVES) % 1;
            if (!outward) p = 1 - p;
            float shape = (float) Math.sin(Math.PI * Math.min(1, p * 1.02f)), alpha = on * (float) Math.pow(shape, 0.7) * mix(0.95f, 0.35f, p);
            wave(canvas, px, py, mix(r * 0.9f, w * 0.86f, (float) Math.pow(p, 1.15)), w * 0.019f * shape * ripple, t / 700f * (i % 2 == 0 ? 1 : -1) + i,
                    mix(w * 0.0125f, w * 0.004f, p), Look.alpha(Look.blend(color, Look.second, p), alpha));
        }
    }

    private void wave(Canvas canvas, float px, float py, float radius, float height, float turn, float thick, int c) {
        if (Color.alpha(c) < 5) return;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(thick);
        paint.setColor(c);
        height *= clamp((radius - w0 * 0.1f) / (w0 * 0.22f)); // calm near the dot, livelier further out
        if (height < 0.6f) { canvas.drawCircle(px, py, radius, paint); return; }
        path.rewind();
        float c3 = (float) Math.cos(turn), s3 = (float) Math.sin(turn), c24 = (float) Math.cos(turn * 5), s24 = (float) Math.sin(turn * 5);
        for (int k = 0; k < STEPS; k++) {
            // cos(3a + turn) says where the bursts are, sin(24a + 5 turn) is the signal inside them.
            int k3 = k * 3 % STEPS, k24 = k * 24 % STEPS;
            float burst = 0.5f + 0.5f * (COS[k3] * c3 - SIN[k3] * s3), d = radius + height * burst * burst * burst * (SIN[k24] * c24 + COS[k24] * s24);
            if (k == 0) path.moveTo(px + d * COS[k], py + d * SIN[k]);
            else path.lineTo(px + d * COS[k], py + d * SIN[k]);
        }
        path.close();
        canvas.drawPath(path, paint);
    }

    /** Bits of data on their way to or from the dot. With a tail they are streaks. */
    private void specks(Canvas canvas, float px, float py, float w, long now, float on, boolean outward, float every, float tail) {
        if (!moving) return;
        for (int i = 0; i < SPECKS; i++) {
            float seed = (i * 0.618034f) % 1, p = (now / every * (0.75f + 0.5f * seed) + i * 0.377f) % 1;
            if (!outward) p = 1 - p;
            double a = 2 * Math.PI * seed + 0.25 * Math.sin(now / 1300.0 + i);
            float d = mix(r * 1.1f, w * 0.72f, p), shape = (float) Math.sin(Math.PI * p);
            float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
            paint.setColor(Look.alpha(Look.blend(color, Look.second, p), on * shape));
            paint.setStrokeWidth(w * (0.006f + 0.006f * ((i * 7) % 3) / 2f));
            float back = Math.max(0.1f, tail * shape);
            canvas.drawLine(px + dx * d, py + dy * d, px + dx * (d + back), py + dy * (d + back), paint);
        }
    }

    /** Signal arcs between the dot and the middle of the face. They light up one after another. */
    private void signal(Canvas canvas, float px, float py, float w, float line, long now) {
        float toMiddle = Math.abs(toX) + Math.abs(toY) < 1 ? -90 : (float) Math.toDegrees(Math.atan2(-toY, -toX));
        for (int i = 0; i < 4; i++) {
            float d = r + w * (0.055f + 0.046f * i), lit = clamp(levelShown * 4 - i), wobble = moving && lit > 0 ? 0.12f * (float) Math.sin(now / 140.0 - i) : 0;
            paint.setStrokeWidth(line * (1.5f + 0.5f * lit));
            paint.setColor(lit > 0.02f ? Look.alpha(Look.blend(Look.accent, Look.second, i / 3f), 0.25f + 0.75f * lit - Math.abs(wobble)) : Color.rgb(44, 44, 46));
            canvas.drawArc(px - d, py - d, px + d, py + d, toMiddle - 42, 84, false, paint);
        }
    }

    /** A beam going round the dot, as on a radar. */
    private void sweep(Canvas canvas, float px, float py, float w, long now, float on) {
        if (!moving || on <= 0.01f) return;
        if (beam.getShader() == null) {
            beam.setShader(new SweepGradient(0, 0, new int[] {0, 0, Look.alpha(Look.accent, 0.5f), 0}, new float[] {0, 0.72f, 0.998f, 1}));
        }
        matrix.setRotate(now % 2400 * 360f / 2400);
        matrix.postTranslate(px, py);
        beam.getShader().setLocalMatrix(matrix);
        beam.setAlpha(Math.round(255 * clamp(on) * 0.8f));
        canvas.drawCircle(px, py, w * 0.85f, beam);
        for (int i = 1; i <= 3; i++) {
            paint.setStrokeWidth(w * 0.003f);
            paint.setColor(Look.alpha(Look.accent, on * 0.2f));
            canvas.drawCircle(px, py, w * 0.23f * i, paint);
        }
    }

    // Endings

    private void ending(Canvas canvas, float cx, float cy, float px, float py, float w, float line, float t) {
        boolean good = mode == Mode.DONE;
        float rise = clamp(t / 420);
        if (moving && rise < 1 && (before == Mode.WORK || before == Mode.SEND || before == Mode.IN || before == Mode.OUT)) {
            // The waves let go: they fly on when it worked and break up when it did not.
            for (int i = 0; i < 3; i++) {
                float d = w * (0.16f + 0.17f * i) * (1 + 0.5f * OUT.getInterpolation(rise));
                int c = Look.alpha(good ? Look.blend(Look.accent, Look.second, i / 2f) : Screen.RED, (1 - rise) * 0.6f);
                if (good) wave(canvas, cx + fromX, cy + fromY, d, w * 0.02f, t / 200f, w * 0.007f, c);
                else for (int k = 0; k < 12; k++) {
                    paint.setColor(c);
                    paint.setStrokeWidth(w * 0.008f);
                    float off = (float) Math.sin(k * 5.3 + i) * w * 0.05f * rise;
                    canvas.drawArc(cx + fromX - d - off, cy + fromY - d - off, cx + fromX + d + off, cy + fromY + d + off, k * 30 + off, 16 * (1 - rise), false, paint);
                }
            }
        }
        glow(canvas, px, py, w * 0.42f, color, (good ? 0.42f : 0.36f) * clamp((t - 120) / 300) * (1 - 0.45f * clamp((t - 700) / 600)));
        if (good) {
            float p = clamp((t - 190) / 900);
            for (int i = 0; i < 3; i++) ring(canvas, px, py, clamp(p * 1.4f - i * 0.18f), toR, w * (0.46f - 0.09f * i), w * 0.012f, 0.85f);
            sparks(canvas, px, py, w * 0.31f, p, line);
        } else {
            float shake = clamp((t - 240) / 420);
            px += (float) Math.sin(shake * Math.PI * 5) * (1 - shake) * w * 0.022f;
        }
        badge.draw(canvas, px, py, r, color, good, EVEN.getInterpolation(clamp((t - TICK_AT) / TICK_MS)));
    }

    private void ring(Canvas canvas, float px, float py, float p, float from, float to, float thick, float strong) {
        if (p <= 0 || p >= 1) return;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(thick * (1 - 0.7f * p));
        paint.setColor(Look.alpha(Look.blend(Look.accent, Look.second, p), strong * (1 - p)));
        canvas.drawCircle(px, py, mix(from, to, OUT.getInterpolation(p)), paint);
    }

    private void sparks(Canvas canvas, float px, float py, float reach, float p, float line) {
        if (p <= 0 || p >= 1) return;
        float go = OUT.getInterpolation(p);
        for (int i = 0; i < SPARKS; i++) {
            float seed = (i * 0.618034f) % 1, far = reach * (0.55f + 0.45f * ((i * 5) % 7) / 6f), d = mix(toR, far, go), length = line * 3.5f * (1 - go);
            double a = 2 * Math.PI * (i + 0.4 * seed) / SPARKS;
            float dx = (float) Math.cos(a), dy = (float) Math.sin(a), fall = p * p * reach * 0.12f;
            paint.setStrokeWidth(line * (0.6f + 0.6f * seed));
            paint.setColor(Look.alpha(i % 3 == 0 ? Color.WHITE : i % 3 == 1 ? Look.accent : Look.second, 1 - p));
            canvas.drawLine(px + dx * d, py + dy * d + fall, px + dx * (d + length), py + dy * (d + length) + fall, paint);
        }
    }

    // Light

    private void glow(Canvas canvas, float px, float py, float radius, int c, float strength) {
        if (strength <= 0.004f) return;
        if (glowShader == null || glowColor != c) {
            glowColor = c;
            glowShader = new RadialGradient(0, 0, 1, new int[] {c, Look.alpha(c, 0.42f), Look.alpha(c, 0.1f), Look.alpha(c, 0)}, new float[] {0, 0.3f, 0.65f, 1}, Shader.TileMode.CLAMP);
        }
        matrix.setScale(radius, radius);
        matrix.postTranslate(px, py);
        glowShader.setLocalMatrix(matrix);
        glow.setShader(glowShader);
        glow.setAlpha(Math.round(255 * clamp(strength)));
        canvas.drawCircle(px, py, radius, glow);
    }

    /** Dims the waves behind the words, so those stay easy to read. */
    private void veil(Canvas canvas, float w, float strength) {
        if (toY <= 0) return; // the words are elsewhere
        if (veil.getShader() == null) {
            veil.setShader(new LinearGradient(0, 0, 0, w * 0.74f, new int[] {Color.BLACK, Color.BLACK, 0}, new float[] {0, 0.72f, 1}, Shader.TileMode.CLAMP));
        }
        veil.setAlpha(Math.round(255 * strength));
        canvas.drawRect(0, 0, w, w * 0.74f, veil);
    }

    private void deck(Canvas canvas, float cx, float cy, float w) {
        if (deck < 2) return;
        deckShown += (deckAt - deckShown) * (moving ? 0.2f : 1);
        int shown = Math.min(deck, 15);
        float at = deckShown * (shown - 1) / (deck - 1), d = w * 0.468f;
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < shown; i++) {
            double a = Math.toRadians(-90 + (i - (shown - 1) / 2f) * 5.2f);
            float near = clamp(1 - Math.abs(i - at));
            paint.setColor(Look.blend(Color.rgb(72, 72, 76), Look.accent, near));
            canvas.drawCircle(cx + d * (float) Math.cos(a), cy + d * (float) Math.sin(a), w * (0.0075f + 0.0055f * near), paint);
        }
    }

    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }

    private static float mix(float a, float b, float p) { return a + (b - a) * p; }
}
