package in.vexq.nfckit;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import java.nio.charset.StandardCharsets;

/** A tag's contents as a QR code, for phones without NFC. Tap to close. */
public class QrActivity extends Screen {
    private static final String WORDS = "words";

    static void open(Screen from, byte[] ndef) {
        String words = Records.qr(ndef);
        if (words == null || QrCode.of(words.getBytes(StandardCharsets.UTF_8)) == null) { from.buzz(false); from.note("Too much for a QR code"); return; }
        from.startActivity(new Intent(from, QrActivity.class).putExtra(WORDS, words), from.still());
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        WindowManager.LayoutParams p = getWindow().getAttributes();
        p.screenBrightness = 1;
        getWindow().setAttributes(p);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Code code = new Code(this, QrCode.of(getIntent().getStringExtra(WORDS).getBytes(StandardCharsets.UTF_8)));
        code.setContentDescription("QR code. Tap to close.");
        code.setOnClickListener(v -> finish());
        code.postDelayed(() -> getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON), 90000);
        root().addView(code);
    }

    /** The white face opens like a wave from the middle, and the squares follow it. */
    private static final class Code extends View {
        private final QrCode code;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), square = new Paint();
        private final OvershootInterpolator pop = new OvershootInterpolator(1.4f);
        private float t = ValueAnimator.areAnimatorsEnabled() ? 0 : 1;

        Code(Context c, QrCode code) {
            super(c);
            this.code = code;
            if (t == 1) return;
            ValueAnimator a = ValueAnimator.ofFloat(0, 1).setDuration(900);
            a.setInterpolator(null);
            a.addUpdateListener(v -> { t = (float) v.getAnimatedValue(); invalidate(); });
            a.start();
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), c = w / 2f, open = EASE.getInterpolation(Math.min(1, t / 0.5f));
            paint.setColor(Look.blend(Look.accent, Color.WHITE, Math.min(1, t / 0.4f)));
            canvas.drawCircle(c, c, c * open, paint);
            int unit = (int) (w * 0.67f / code.size);
            float start = Math.round(c - unit * code.size / 2f), middle = code.size / 2f;
            square.setColor(Color.BLACK);
            for (int y = 0; y < code.size; y++) for (int x = 0; x < code.size; x++) {
                if (!code.dark(x, y)) continue;
                float left = start + x * unit, top = start + y * unit;
                if (t >= 1) { canvas.drawRect(left, top, left + unit, top + unit, square); continue; }
                float far = (float) Math.hypot(x - middle, y - middle) / (middle * 1.42f), p = Math.min(1, (t - 0.2f - far * 0.45f) / 0.33f);
                if (p <= 0) continue;
                float less = unit * (1 - pop.getInterpolation(p)) / 2;
                canvas.drawRect(left + less, top + less, left + unit - less, top + unit - less, square);
            }
        }
    }
}
