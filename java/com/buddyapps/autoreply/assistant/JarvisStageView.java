package com.buddyapps.autoreply.assistant;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

/**
 * Full-screen ONLY PK JARVIS HUD backdrop: animated perspective grid,
 * rotating orbital telemetry rings, reactive aura and a live waveform
 * driven by real SpeechRecognizer RMS while listening.
 */
public class JarvisStageView extends View {
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private String state = "idle";
    private String character = "Nova";
    private boolean lowPower = false;
    private float level = 0f;
    private long started = SystemClock.uptimeMillis();
    private boolean shown = true;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!isAttachedToWindow() || !shown) return;
            invalidate();
            h.postDelayed(this, lowPower ? 90 : 33);
        }
    };

    public JarvisStageView(Context c) { super(c); init(); }
    public JarvisStageView(Context c, AttributeSet a) { super(c, a); init(); }

    private void init() {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        shown = true;
        h.removeCallbacks(tick);
        h.postDelayed(tick, 33);
    }

    @Override protected void onDetachedFromWindow() {
        shown = false;
        h.removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    public void setAnimationActive(boolean active) {
        shown = active;
        h.removeCallbacks(tick);
        if (active && isAttachedToWindow()) h.postDelayed(tick, lowPower ? 90 : 33);
        invalidate();
    }

    public void configure(String state, String character, boolean lowPower) {
        this.state = state == null ? "idle" : state;
        this.character = character == null ? "Nova" : character;
        this.lowPower = lowPower;
        invalidate();
    }

    public void setState(String s) {
        this.state = s == null ? "idle" : s;
        invalidate();
    }

    private int accent() {
        String id = character.startsWith("Astra") ? "Astra" : character.startsWith("Kai") ? "Kai"
                : character.startsWith("Mira") ? "Mira" : character.startsWith("Orion") ? "Orion"
                : character.startsWith("Riya") ? "Riya" : "Nova";
        if ("Kai".equals(id)) return Color.parseColor("#22D3EE");
        if ("Astra".equals(id)) return Color.parseColor("#B388FF");
        if ("Mira".equals(id)) return Color.parseColor("#FB7185");
        if ("Orion".equals(id)) return Color.parseColor("#34D399");
        if ("Riya".equals(id)) return Color.parseColor("#F59E0B");
        return Color.parseColor("#38BDF8");
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth(), hh = getHeight();
        if (w <= 0 || hh <= 0) return;
        float t = (SystemClock.uptimeMillis() - started) / 1000f;
        int a = accent();
        float cx = w / 2f;
        float cy = hh * 0.41f;

        // deep space base
        p.setShader(new LinearGradient(0, 0, 0, hh,
                new int[]{Color.parseColor("#050814"), Color.parseColor("#0A1024"), Color.parseColor("#05070F")},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        p.setStyle(Paint.Style.FILL);
        c.drawRect(0, 0, w, hh, p);
        p.setShader(null);

        // reactive aura behind character
        float pulse = 1f + (float) Math.sin(t * 1.6f) * 0.06f
                + ("listening".equals(state) ? AssistantVoice.lastLevel() * 0.35f : 0f);
        float auraR = Math.min(w, hh) * 0.48f * pulse;
        p.setShader(new RadialGradient(cx, cy, auraR,
                withAlpha(a, 55), Color.parseColor("#00000000"), Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, auraR, p);
        p.setShader(null);

        // subtle moving grid
        p.setStrokeWidth(1f);
        p.setColor(withAlpha(a, 16));
        float gap = Math.max(28f, w / 14f);
        float shift = lowPower ? 0f : (t * 8f) % gap;
        for (float x = -gap + shift; x < w + gap; x += gap) c.drawLine(x, 0, x, hh, p);
        for (float y = -gap + shift; y < hh + gap; y += gap) c.drawLine(0, y, w, y, p);

        // orbital rings around character
        float ringR = Math.min(w, hh) * 0.31f;
        p.setStyle(Paint.Style.STROKE);
        p.setShader(new SweepGradient(cx, cy,
                new int[]{withAlpha(a, 20), withAlpha(a, 180), withAlpha(a, 40), withAlpha(a, 160), withAlpha(a, 20)},
                new float[]{0f, 0.25f, 0.5f, 0.75f, 1f}));
        p.setStrokeWidth(1.6f);
        c.drawCircle(cx, cy, ringR, p);
        p.setStrokeWidth(1f);
        p.setAlpha(85);
        float rot = lowPower ? 0f : (t * 28f) % 360f;
        c.drawArc(new RectF(cx - ringR * 1.16f, cy - ringR * 1.16f, cx + ringR * 1.16f, cy + ringR * 1.16f),
                rot, 62f, false, p);
        c.drawArc(new RectF(cx - ringR * 1.16f, cy - ringR * 1.16f, cx + ringR * 1.16f, cy + ringR * 1.16f),
                180f + rot, 42f, false, p);
        p.setAlpha(255);
        p.setShader(null);

        // HUD corner brackets
        p.setColor(withAlpha(a, 110));
        p.setStrokeWidth(2f);
        float m = 14f, len = 26f;
        drawCorner(c, m, m, len, true, true);
        drawCorner(c, w - m, m, len, false, true);
        drawCorner(c, m, hh - m, len, true, false);
        drawCorner(c, w - m, hh - m, len, false, false);

        // live waveform strip above the bottom dock
        float baseY = hh * 0.745f;
        float span = w * 0.76f;
        int bars = 40;
        float step = span / bars;
        float x0 = cx - span / 2f;
        float speakingAmp;
        if ("speaking".equals(state)) {
            speakingAmp = 0.38f + 0.45f * (float) Math.abs(Math.sin(t * 9.2f) * Math.cos(t * 3.1f));
        } else if ("thinking".equals(state)) {
            speakingAmp = 0.22f + 0.18f * (float) Math.sin(t * 3f);
        } else if ("listening".equals(state)) {
            speakingAmp = Math.max(0.12f, AssistantVoice.lastLevel() * 1.35f);
        } else {
            speakingAmp = 0.08f + 0.05f * (float) Math.sin(t * 1.5f);
        }
        level = level + (speakingAmp - level) * 0.28f;
        for (int i = 0; i < bars; i++) {
            float u = i / (float) (bars - 1);
            float centerBias = (float) Math.sin(Math.PI * u);
            float wobble = 0.55f + 0.45f * (float) Math.abs(Math.sin(t * (4f + (i % 7) * 0.35f) + i * 0.45f));
            float barH = (6f + 58f * level * centerBias * wobble);
            float bx = x0 + i * step;
            p.setColor(withAlpha(a, 70 + (int) (150 * centerBias)));
            p.setStrokeWidth(Math.max(2f, step * 0.32f));
            p.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(bx, baseY - barH / 2f, bx, baseY + barH / 2f, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    private void drawCorner(Canvas c, float x, float y, float len, boolean left, boolean top) {
        float dx = left ? len : -len;
        float dy = top ? len : -len;
        c.drawLine(x, y, x + dx, y, p);
        c.drawLine(x, y, x, y + dy, p);
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }
}
