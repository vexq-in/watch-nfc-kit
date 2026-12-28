package in.vexq.nfckit;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RuntimeShader;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewTreeObserver;
import java.util.ArrayList;
import java.util.List;

/**
 * Liquid glass behind the buttons and rows of a page, live. It draws the radio waves, and for every row the same
 * waves bent, spread and lit the way thick glass would, on the graphics chip. When nothing moves, nothing is drawn.
 * The same light as in Glass, which makes the still pictures for tiles.
 */
class GlassBack extends View implements ViewTreeObserver.OnPreDrawListener, SensorEventListener {
    static final boolean LIVE = Build.VERSION.SDK_INT >= 33;

    private static final String WAVES = "uniform float2 from; uniform float first; uniform float gap; uniform float phase; uniform float power; uniform float reveal;"
            + "uniform float3 nearby; uniform float3 faraway;"
            // The light at three distances from the source at once: one for red, green and blue, which glass bends a little differently.
            + "float3 behind(float3 d, float soft) {"
            + "  float glow = exp(d.g * d.g * -0.1088 / (gap * gap)) * 0.42;"
            + "  float3 q = clamp((d - first) / (gap * 9.0), 0.0, 1.0), at = (d - first) / gap - phase, off = at - max(float3(0.0), floor(at + 0.5));"
            + "  float3 wave = exp(-off * off * soft) * (1.0 - q) * smoothstep(0.0, 0.8, at - off + phase);"
            + "  return mix(nearby, faraway, q.g) * (glow + 0.85 * wave) * power * reveal;"
            + "}"
            // Too small to see, but without it dark glows show steps.
            + "float3 smoothed(float3 c, float2 p) { return c + (fract(52.9829189 * fract(dot(floor(p), float2(0.06711056, 0.00583715)))) - 0.5) / 255.0; }";
    private static final String BACK = WAVES + "half4 main(float2 p) { return half4(half3(clamp(smoothed(behind(float3(distance(p, from)), 178.0), p), 0.0, 1.0)), 1.0) * half(reveal); }";
    private static final String PANE = WAVES + "uniform float4 box; uniform float corner; uniform float3 tintA; uniform float3 tintB; uniform float tint; uniform float seen; uniform float push; uniform float2 light;"
            + "half4 main(float2 p) {"
            + "  float2 mid = (box.xy + box.zw) * 0.5, half_ = (box.zw - box.xy) * 0.5, q = abs(p - mid) - half_ + corner;"
            + "  float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - corner, shadow = 0.55 * exp(-max(d, 0.0) / 7.0), cover = clamp(0.5 - d, 0.0, 1.0);"
            + "  if (cover <= 0.0) return half4(0.0, 0.0, 0.0, shadow * seen);"
            + "  float2 n = (q.x > 0.0 && q.y > 0.0) ? normalize(q) : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));"
            + "  n *= sign(p - mid);"
            + "  float rim = min(min(half_.x, half_.y) * 0.62, 34.0), t = clamp(1.0 + d / rim, 0.0, 1.0), down = (p.y - box.y) / (box.w - box.y);"
            // A rounded edge bends light more the steeper it gets, and blue a little more than red. Pressed glass is flatter.
            + "  float bend = (1.0 - sqrt(1.0 - t * t * 0.985)) * rim * (1.7 - 0.9 * push);"
            + "  float2 to = p - n * bend * 1.07 - from;"
            + "  float far = length(to), split = dot(to, n) / max(far, 1.0) * bend * 0.07;"
            + "  float3 c = behind(far + split * float3(1.0, 0.0, -1.0), 47.0) * 0.84;"
            // Calm in the middle, where the words are; lively at the edge, where the bending shows.
            + "  c = c * (tint > 0.5 ? 1.0 : 0.42 + 0.78 * smoothstep(0.12, 0.8, t)) + 0.105 - 0.04 * down + 0.07 * push;"
            + "  float facing = dot(n, light);"
            + "  if (tint > 0.0) {"
            + "    float3 own = mix(tintA, tintB, clamp((p.x - box.x + p.y - box.y) / (box.z - box.x + box.w - box.y), 0.0, 1.0)) * (1.10 - 0.30 * down);"
            + "    c = mix(c, own, tint);"
            + "    c += (0.20 * (1.0 - smoothstep(0.0, 0.62, down)) * (1.0 - smoothstep(0.25, 1.0, t)) + 0.34 * t * t * t * clamp(-facing, 0.0, 1.0)) * tint * (1.0 - clamp(c, 0.0, 1.0));"
            + "  }"
            + "  c += t * t * t * t * t * 0.10 * (0.4 + 0.6 * clamp(facing, 0.0, 1.0));"
            + "  float line = smoothstep(-3.2, -0.9, d) * (0.10 + pow(abs(facing), 2.2) * (facing > 0.0 ? 0.95 : 0.5));"
            + "  c = clamp(smoothed(c + (1.0 - clamp(c, 0.0, 1.0)) * line, p), 0.0, 1.0);"
            + "  return half4(half3(c * cover), cover + (1.0 - cover) * shadow) * half(seen);"
            + "}";

    static final class Pane {
        final View view;
        final float round;
        int from, to;
        float tint;
        private float push;
        private final float[] last = new float[7];

        Pane(View view, float round, int from, int to, float tint) { this.view = view; this.round = round; this.from = from; this.to = to; this.tint = tint; }
    }

    private static final int EDGE = 28;
    private final List<Pane> panes = new ArrayList<>();
    private final Paint back = new Paint(), glass = new Paint();
    private RuntimeShader backShader, paneShader;
    private final int[] here = new int[2], there = new int[2];
    private final float[] box = new float[7];
    private final boolean moving = ValueAnimator.areAnimatorsEnabled();
    private View source;
    private int life;
    private long start, before;
    private float phase = 0.55f, scrolled, fromX = Float.NaN, fromY, reveal = 1, tiltX, tiltY;
    private boolean dirty;

    /** Both programs are translated once, ahead of the first page. */
    static void prepare() {
        if (LIVE) new Thread(() -> { new RuntimeShader(BACK); new RuntimeShader(PANE); }, "glass").start();
    }

    GlassBack(Context c) {
        super(c);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        life = 2600;
        if (!LIVE) return;
        backShader = new RuntimeShader(BACK);
        paneShader = new RuntimeShader(PANE);
        back.setShader(backShader);
        glass.setShader(paneShader);
    }

    /** Waves come from this button, for this long, instead of from above the page. */
    void from(View button, int ms) { source = button; life = ms; }

    Pane add(View view, float round, int from, int to, float tint) {
        Pane p = new Pane(view, round, from, to, tint);
        panes.add(p);
        return p;
    }

    void tint(Pane p, int color, float amount) { p.from = p.to = color; p.tint = amount; dirty = true; invalidate(); }

    /** Lets the waves themselves come up slowly; the rows are glass from the start. */
    void reveal(int wait) {
        reveal = 0;
        ValueAnimator a = ValueAnimator.ofFloat(0, 1).setDuration(500);
        a.setStartDelay(wait);
        a.addUpdateListener(v -> { reveal = (float) v.getAnimatedValue(); invalidate(); });
        a.start();
    }

    /** The waves drift along with the page. */
    void scrolled(int pixels) { scrolled = pixels; }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnPreDrawListener(this);
        start = before = SystemClock.uptimeMillis();
    }

    @Override protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnPreDrawListener(this);
        listen(false);
        super.onDetachedFromWindow();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        listen(visibility == VISIBLE);
    }

    private void listen(boolean on) {
        SensorManager m = getContext().getSystemService(SensorManager.class);
        if (m == null || !LIVE) return;
        m.unregisterListener(this);
        Sensor s = m.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (on && s != null) m.registerListener(this, s, SensorManager.SENSOR_DELAY_UI);
    }

    /** The light stays where it is when the wrist turns. This alone never draws a frame; the next one simply uses it. */
    @Override public void onSensorChanged(SensorEvent e) {
        tiltX += (e.values[0] / 9.8f - tiltX) * 0.2f;
        tiltY += (e.values[1] / 9.8f - tiltY) * 0.2f;
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    /** Rows move, shrink and fade on their own; whenever one has, the glass under it follows in the same frame. */
    @Override public boolean onPreDraw() {
        if (!LIVE) return true;
        getLocationInWindow(here);
        boolean changed = dirty;
        if (source != null && source.getWidth() > 0) {
            source.getLocationInWindow(there);
            float x = there[0] - here[0] + source.getWidth() * scale(source) / 2, y = there[1] - here[1] + source.getHeight() * scale(source) / 2;
            y = Math.max(y, -getWidth() * 0.2f); // scrolled away, the waves still come from just above
            if (!(Math.abs(x - fromX) + Math.abs(y - fromY) < 0.5f)) { fromX = x; fromY = y; changed = true; }
        }
        for (Pane p : panes) if (place(p) && !java.util.Arrays.equals(box, p.last)) { System.arraycopy(box, 0, p.last, 0, box.length); changed = true; }
        if (changed) invalidate();
        dirty = false;
        return true;
    }

    private float scale(View v) {
        float s = 1;
        for (Object at = v; at instanceof View && at != getParent(); at = ((View) at).getParent()) s *= ((View) at).getScaleX();
        return s;
    }

    /** Where a row is on the screen right now: left, top, right, bottom, corner, how visible, pressed. False when it isn't there any more. */
    private boolean place(Pane p) {
        View v = p.view;
        java.util.Arrays.fill(box, 0);
        if (!v.isAttachedToWindow() || !v.isShown() || v.getWidth() == 0) return true;
        float s = 1, seen = 1;
        for (Object at = v; at instanceof View && at != getParent(); at = ((View) at).getParent()) { s *= ((View) at).getScaleX(); seen *= ((View) at).getAlpha(); }
        v.getLocationInWindow(there);
        float x = there[0] - here[0], y = there[1] - here[1], h = v.getHeight() * s;
        if (y > getHeight() + EDGE || y + h < -EDGE) return true;
        box[0] = x;
        box[1] = y;
        box[2] = x + v.getWidth() * s;
        box[3] = y + h;
        box[4] = Math.min(p.round * s, Math.min(v.getWidth() * s, h) / 2);
        box[5] = seen;
        box[6] = v.isPressed() ? 1 : 0;
        return true;
    }

    @Override protected void onDraw(Canvas canvas) {
        if (!LIVE) return;
        long now = SystemClock.uptimeMillis(), t = now - start;
        float dt = Math.min(50, now - before) / 1000f, w = getWidth(), left = moving ? Math.max(0, Math.min(1, (life - t) / 1500f)) : 0;
        before = now;
        phase += dt * 0.85f * left;
        boolean again = left > 0;
        float gap = w * 0.0875f, turn = phase + scrolled / (gap * 7);
        turn -= (float) Math.floor(turn);
        boolean own = source != null && !Float.isNaN(fromX);
        float lightX = -(0.55f + tiltX * 0.5f), lightY = -(0.835f - tiltY * 0.3f), len = (float) Math.hypot(lightX, lightY);
        for (RuntimeShader s : new RuntimeShader[] {backShader, paneShader}) {
            s.setFloatUniform("from", own ? fromX : w / 2, own ? fromY : -w * 0.16f);
            s.setFloatUniform("first", own ? source.getWidth() / 2f * 1.02f : w * 0.2f);
            s.setFloatUniform("gap", gap);
            s.setFloatUniform("phase", turn);
            s.setFloatUniform("power", own ? 1 : 0.7f);
            s.setFloatUniform("reveal", reveal);
            color(s, "nearby", Look.accent);
            color(s, "faraway", Look.second);
        }
        canvas.drawRect(0, 0, w, getHeight(), back);
        paneShader.setFloatUniform("light", lightX / len, lightY / len);
        for (Pane p : panes) {
            float target = p.last[6];
            if (p.push != target) { p.push += Math.signum(target - p.push) * Math.min(Math.abs(target - p.push), Math.max(dt, 0.016f) * (target > 0 ? 11 : 5)); again = true; }
            float[] b = p.last;
            if (b[5] < 0.01f || b[2] <= b[0]) continue;
            paneShader.setFloatUniform("box", b[0], b[1], b[2], b[3]);
            paneShader.setFloatUniform("corner", b[4]);
            paneShader.setFloatUniform("seen", b[5]);
            paneShader.setFloatUniform("push", p.push);
            paneShader.setFloatUniform("tint", p.tint);
            color(paneShader, "tintA", p.from);
            color(paneShader, "tintB", p.to);
            canvas.drawRect(Math.max(0, b[0] - EDGE), Math.max(0, b[1] - EDGE), Math.min(w, b[2] + EDGE), Math.min(getHeight(), b[3] + EDGE), glass);
        }
        if (again) postInvalidateOnAnimation();
    }

    private static void color(RuntimeShader s, String name, int c) { s.setFloatUniform(name, Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f); }
}
