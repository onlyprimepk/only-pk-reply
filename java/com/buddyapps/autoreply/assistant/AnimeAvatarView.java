package com.buddyapps.autoreply.assistant;

import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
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
 * Holographic Anime AI character drawn on Canvas — no static sticker.
 * Supports 18 AI states with distinct eyes, brows, mouth, head/body motion,
 * lip-sync, blinking, per-character silhouettes/accessories, particle effects
 * and glass/JARVIS neon framing.
 */
public class AnimeAvatarView extends View {
    public static final String[] STATES = {
            "idle", "listening", "thinking", "speaking", "happy", "love",
            "funny", "surprised", "sad", "excited", "notification", "error",
            "greeting", "farewell", "curious", "serious", "confused", "celebrating"
    };

    private static final String[] STATE_EMOJIS = {
            "😊", "🎧", "🤔", "🗣️", "😁", "🥰❤️",
            "😂", "😲", "🥺", "🤩🔥", "👀", "😕",
            "👋", "🤝", "🧐", "🫡", "😵‍💫", "🎉"
    };

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    private String state = "idle";
    private String character = "Nova";
    private String customEmoji = "";
    private String animation = "Smooth";
    private boolean lowPower = false;
    private int frame = 0;
    private long blinkAt = 0;
    private long stateChangedAt = 0;
    private float lastBlinkProgress = 0f;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!isAttachedToWindow() || !shown) return;
            frame++;
            invalidate();
            h.postDelayed(this, frameIntervalMs());
        }
    };
    private boolean shown = true;

    public AnimeAvatarView(Context c) {
        super(c);
        init();
    }

    public AnimeAvatarView(Context c, AttributeSet a) {
        super(c, a);
        init();
    }

    private void init() {
        blinkAt = SystemClock.uptimeMillis() + 2200;
        stateChangedAt = blinkAt;
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    }

    private int frameIntervalMs() {
        if ("Off".equals(animation)) return 400;
        return lowPower ? 83 : 33;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        shown = true;
        h.removeCallbacks(tick);
        h.postDelayed(tick, frameIntervalMs());
    }

    @Override
    protected void onDetachedFromWindow() {
        shown = false;
        h.removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    public void setAnimationActive(boolean active) {
        shown = active;
        h.removeCallbacks(tick);
        if (active && isAttachedToWindow()) h.postDelayed(tick, frameIntervalMs());
        invalidate();
    }

    public void configure(String character, String animation, boolean lowPower) {
        this.character = character == null ? "Nova" : character;
        this.animation = animation == null ? "Smooth" : animation;
        this.lowPower = lowPower;
        h.removeCallbacks(tick);
        if (isAttachedToWindow() && shown) h.postDelayed(tick, frameIntervalMs());
        invalidate();
    }

    public void setState(String s) {
        if (s == null) s = "idle";
        for (String st : STATES) if (st.equals(s)) {
            if (!state.equals(s)) {
                state = s;
                stateChangedAt = SystemClock.uptimeMillis();
                customEmoji = "";
                invalidate();
            }
            return;
        }
        setState("idle");
    }

    public String getState() {
        return state;
    }

    public void showReactionEmoji(String emoji) {
        this.customEmoji = emoji == null ? "" : emoji;
        invalidate();
    }

    public static String emojiFor(String state) {
        for (int i = 0; i < STATES.length; i++) if (STATES[i].equals(state)) return STATE_EMOJIS[i];
        return "😊";
    }

    private String cid() {
        String c = character == null ? "Nova" : character;
        if (c.startsWith("Astra") || "Astra".equals(c)) return "Astra";
        if (c.startsWith("Kai") || "Kai".equals(c)) return "Kai";
        if (c.startsWith("Mira")) return "Mira";
        if (c.startsWith("Orion")) return "Orion";
        if (c.startsWith("Riya")) return "Riya";
        return "Nova";
    }

    private int accent() {
        String id = cid();
        if ("Kai".equals(id)) return Color.parseColor("#22D3EE");
        if ("Astra".equals(id)) return Color.parseColor("#B388FF");
        if ("Mira".equals(id)) return Color.parseColor("#FB7185");
        if ("Orion".equals(id)) return Color.parseColor("#34D399");
        if ("Riya".equals(id)) return Color.parseColor("#F59E0B");
        return Color.parseColor("#38BDF8");
    }

    private int accent2() {
        String id = cid();
        if ("Kai".equals(id)) return Color.parseColor("#3B82F6");
        if ("Astra".equals(id)) return Color.parseColor("#6366F1");
        if ("Mira".equals(id)) return Color.parseColor("#F472B6");
        if ("Orion".equals(id)) return Color.parseColor("#06B6D4");
        if ("Riya".equals(id)) return Color.parseColor("#F97316");
        return Color.parseColor("#A855F7");
    }

    private int hairMain() {
        String id = cid();
        if ("Kai".equals(id)) return Color.parseColor("#1E3A5F");
        if ("Astra".equals(id)) return Color.parseColor("#3B2667");
        if ("Mira".equals(id)) return Color.parseColor("#5B2145");
        if ("Orion".equals(id)) return Color.parseColor("#163B35");
        if ("Riya".equals(id)) return Color.parseColor("#4A2A12");
        return Color.parseColor("#2A2356");
    }

    private int hairHighlight() {
        String id = cid();
        if ("Kai".equals(id)) return Color.parseColor("#67E8F9");
        if ("Astra".equals(id)) return Color.parseColor("#D8B4FE");
        if ("Mira".equals(id)) return Color.parseColor("#FDA4AF");
        if ("Orion".equals(id)) return Color.parseColor("#6EE7B7");
        if ("Riya".equals(id)) return Color.parseColor("#FCD34D");
        return Color.parseColor("#7DD3FC");
    }

    private float motion() {
        if ("Off".equals(animation)) return 0f;
        return lowPower ? 0.35f : 1f;
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth(), hgt = getHeight();
        if (w < 10 || hgt < 10) return;
        float cx = w / 2f, cy = hgt / 2f;
        float r = Math.min(w, hgt) / 2f - 1f;
        long now = SystemClock.uptimeMillis();
        float t = "Off".equals(animation) ? 0f : now / 1000f;
        float m = motion();
        int accent = accent(), accent2 = accent2();

        // ---- outer holographic bloom
        p.setShader(new RadialGradient(cx, cy, r * 1.18f,
                new int[]{withAlpha(accent2, 0x30), withAlpha(accent, 0x18), 0x00000000},
                new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(cx, cy, r * 1.18f, p);
        p.setShader(null);

        // ---- glass disc
        p.setShader(new RadialGradient(cx - r * 0.18f, cy - r * 0.22f, r * 0.98f,
                new int[]{Color.parseColor("#1E2A4A"), Color.parseColor("#10142A"), Color.parseColor("#090B18")},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r * 0.94f, p);
        p.setShader(null);

        // ---- rotating JARVIS neon ring + HUD arcs
        float rot = "Off".equals(animation) ? 0f : (now % 12000) / 12000f * 360f;
        p.setShader(new SweepGradient(cx, cy, new int[]{accent, accent2, Color.parseColor("#22D3EE"), accent},
                new float[]{0f, 0.33f, 0.66f, 1f}));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.5f, r * 0.035f));
        p.setAlpha(210);
        c.drawCircle(cx, cy, r * 0.94f, p);
        p.setAlpha(70);
        p.setStrokeWidth(Math.max(1f, r * 0.014f));
        c.drawArc(new RectF(cx - r * 0.84f, cy - r * 0.84f, cx + r * 0.84f, cy + r * 0.84f),
                20f + rot, 95f, false, p);
        c.drawArc(new RectF(cx - r * 0.84f, cy - r * 0.84f, cx + r * 0.84f, cy + r * 0.84f),
                200f + rot, 75f, false, p);
        p.setShader(null);
        p.setAlpha(255);

        // ---- glass specular crescent
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#2AFFFFFF"));
        c.drawArc(new RectF(cx - r * 0.88f, cy - r * 0.88f, cx + r * 0.88f, cy + r * 0.88f),
                195f, 62f, true, p);

        // ---- body / shoulders with subtle breathing
        float breathe = (float) Math.sin(t * 2.2f) * r * 0.012f * m;
        float headTilt = headTiltDeg() * m + (float) Math.sin(t * 1.4f) * 1.4f * m;
        float bob = (float) Math.sin(t * 2.2f) * r * 0.018f * m;
        float hx = cx + (float) Math.sin(t * 0.9f) * r * 0.012f * m;
        float hy = cy + bob;

        c.save();
        c.translate(hx, hy + r * 0.02f);
        c.rotate(headTilt);

        // shoulders / collar
        p.setColor(hairMain());
        path.reset();
        path.moveTo(-r * 0.40f, r * 0.60f + breathe);
        path.quadTo(0f, r * 0.36f + breathe, r * 0.40f, r * 0.60f + breathe);
        path.lineTo(r * 0.42f, r * 0.85f);
        path.lineTo(-r * 0.42f, r * 0.85f);
        path.close();
        c.drawPath(path, p);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(accent);
        p.setAlpha(150);
        p.setStrokeWidth(r * 0.018f);
        c.drawLine(-r * 0.16f, r * 0.43f + breathe, 0f, r * 0.57f + breathe, p);
        c.drawLine(r * 0.16f, r * 0.43f + breathe, 0f, r * 0.57f + breathe, p);
        p.setAlpha(255);
        p.setStyle(Paint.Style.FILL);

        // ---- back hair / twin tails or spikes
        drawBackHair(c, r, t, m, accent, accent2);

        // ---- neck
        p.setColor(Color.parseColor("#F6D5C8"));
        c.drawRoundRect(new RectF(-r * 0.075f, r * 0.30f, r * 0.075f, r * 0.48f), r * 0.04f, r * 0.04f, p);

        // ---- face
        p.setShader(new LinearGradient(-r * 0.3f, -r * 0.28f, r * 0.3f, r * 0.34f,
                new int[]{Color.parseColor("#FFF2EA"), Color.parseColor("#F8D8CC")},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        path.reset();
        path.moveTo(-r * 0.30f, -r * 0.14f);
        path.quadTo(-r * 0.33f, r * 0.12f, -r * 0.20f, r * 0.27f);
        path.quadTo(0f, r * 0.40f, r * 0.20f, r * 0.27f);
        path.quadTo(r * 0.33f, r * 0.12f, r * 0.30f, -r * 0.14f);
        path.quadTo(r * 0.29f, -r * 0.34f, 0f, -r * 0.36f);
        path.quadTo(-r * 0.29f, -r * 0.34f, -r * 0.30f, -r * 0.14f);
        path.close();
        c.drawPath(path, p);
        p.setShader(null);

        // ears
        p.setColor(Color.parseColor("#F6D1C3"));
        c.drawOval(-r * 0.345f, -r * 0.02f, -r * 0.275f, r * 0.13f, p);
        c.drawOval(r * 0.275f, -r * 0.02f, r * 0.345f, r * 0.13f, p);

        // ---- eyes + brows
        float blink = blinkValue(now);
        drawEyes(c, r, blink, t, m, accent, accent2);

        // ---- blush
        if ("love".equals(state) || "happy".equals(state) || "excited".equals(state)
                || "funny".equals(state) || "greeting".equals(state) || "celebrating".equals(state)) {
            p.setColor(Color.parseColor("#55FB7185"));
            c.drawOval(-r * 0.245f, r * 0.08f, -r * 0.135f, r * 0.15f, p);
            c.drawOval(r * 0.135f, r * 0.08f, r * 0.245f, r * 0.15f, p);
        }

        // ---- nose + mouth
        p.setColor(Color.parseColor("#D8A79A"));
        c.drawCircle(0f, r * 0.095f, Math.max(1f, r * 0.012f), p);
        drawMouth(c, r, t, m, now);

        // ---- front hair / bangs
        drawFrontHair(c, r, t, m, accent, accent2);

        // ---- listening headset / thinking halo / notification ping
        drawStateAccessories(c, r, t, m, accent, accent2);

        c.restore();

        // ---- particles
        drawParticles(c, cx, cy, r, t, m, accent, accent2, now);

        // ---- emoji badge
        String em = customEmoji.isEmpty() ? emojiFor(state) : customEmoji;
        float badgeR = r * 0.27f;
        float bx = cx + r * 0.62f, by = cy + r * 0.62f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#E6161A2E"));
        c.drawCircle(bx, by, badgeR, p);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(accent);
        p.setAlpha(220);
        p.setStrokeWidth(Math.max(1f, r * 0.02f));
        c.drawCircle(bx, by, badgeR, p);
        p.setAlpha(255);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(badgeR * (em.length() > 2 ? 0.85f : 1.15f));
        p.setColor(Color.WHITE);
        p.setStyle(Paint.Style.FILL);
        c.drawText(em, bx, by + badgeR * 0.35f, p);
    }

    private float headTiltDeg() {
        if ("thinking".equals(state) || "confused".equals(state)) return -9f;
        if ("curious".equals(state) || "notification".equals(state)) return 7f;
        if ("greeting".equals(state)) return -4f;
        if ("celebrating".equals(state)) return 4f;
        if ("love".equals(state)) return 6f;
        if ("sad".equals(state)) return -7f;
        if ("error".equals(state)) return -4f;
        if ("funny".equals(state)) return 5f;
        return 0f;
    }

    private float blinkValue(long now) {
        if ("Off".equals(animation)) return 1f;
        if ("sleep".equals(state)) return 0f;
        if (now >= blinkAt) {
            long dur = 170;
            float x = (now - blinkAt) / (float) dur;
            if (x < 1f) {
                lastBlinkProgress = 1f - (float) Math.sin(Math.PI * Math.max(0f, Math.min(1f, x)));
                return Math.max(0.06f, lastBlinkProgress);
            }
            blinkAt = now + 2200 + (long) (Math.sin(now / 791.0) * 900 + 1300);
            lastBlinkProgress = 1f;
        }
        return 1f;
    }

    private void drawBackHair(Canvas c, float r, float t, float m, int accent, int accent2) {
        p.setShader(new LinearGradient(-r * 0.45f, -r * 0.4f, r * 0.45f, r * 0.6f,
                new int[]{hairMain(), Color.parseColor("#171530")}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        float sway = (float) Math.sin(t * 1.7f) * r * 0.03f * m;
        if ("Kai".equals(cid()) || "Orion".equals(cid())) {
            path.reset();
            path.moveTo(-r * 0.34f, -r * 0.25f);
            path.lineTo(-r * 0.44f, -r * 0.42f);
            path.lineTo(-r * 0.22f, -r * 0.34f);
            path.lineTo(-r * 0.10f, -r * 0.48f);
            path.lineTo(0f, -r * 0.34f);
            path.lineTo(r * 0.16f, -r * 0.47f);
            path.lineTo(r * 0.25f, -r * 0.31f);
            path.lineTo(r * 0.43f, -r * 0.38f);
            path.lineTo(r * 0.34f, -r * 0.12f);
            path.close();
            c.drawPath(path, p);
        } else {
            // flowing twin-tail / long hair
            path.reset();
            path.moveTo(-r * 0.30f, -r * 0.22f);
            path.quadTo(-r * 0.55f + sway, r * 0.10f, -r * 0.46f + sway, r * 0.56f);
            path.quadTo(-r * 0.32f + sway, r * 0.68f, -r * 0.24f + sway, r * 0.42f);
            path.quadTo(-r * 0.36f, r * 0.05f, -r * 0.24f, -r * 0.22f);
            path.close();
            c.drawPath(path, p);
            path.reset();
            path.moveTo(r * 0.30f, -r * 0.22f);
            path.quadTo(r * 0.55f - sway, r * 0.10f, r * 0.46f - sway, r * 0.56f);
            path.quadTo(r * 0.32f - sway, r * 0.68f, r * 0.24f - sway, r * 0.42f);
            path.quadTo(r * 0.36f, r * 0.05f, r * 0.24f, -r * 0.22f);
            path.close();
            c.drawPath(path, p);
            // hair ties glow
            p.setShader(null);
            p.setColor(accent);
            c.drawCircle(-r * 0.31f, -r * 0.18f, r * 0.035f, p);
            c.drawCircle(r * 0.31f, -r * 0.18f, r * 0.035f, p);
        }
        p.setShader(null);
    }

    private void drawEyes(Canvas c, float r, float blink, float t, float m, int accent, int accent2) {
        float eyeY = -r * 0.055f;
        float eyeX = r * 0.145f;
        float ew = r * 0.105f, eh = r * 0.125f * blink;
        boolean closed = "happy".equals(state) || "funny".equals(state) || "love".equals(state)
                || "celebrating".equals(state);
        boolean wide = "surprised".equals(state) || "excited".equals(state) || "curious".equals(state);
        if (wide) eh *= 1.2f;

        int browTilt = 0;
        if ("sad".equals(state) || "error".equals(state) || "serious".equals(state)) browTilt = 1;
        if ("thinking".equals(state) || "confused".equals(state)) browTilt = -1;
        if ("funny".equals(state) || "excited".equals(state) || "greeting".equals(state)) browTilt = 2;

        for (int side = -1; side <= 1; side += 2) {
            float ex = side * eyeX;
            // eyebrows
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.2f, r * 0.022f));
            p.setColor(hairMain());
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setPathEffect(null);
            path.reset();
            path.moveTo(ex - ew * 0.85f, eyeY - eh - r * 0.075f + (side * browTilt * r * 0.012f));
            path.quadTo(ex, eyeY - eh - r * 0.105f - (browTilt == 1 ? r * 0.018f : 0f),
                    ex + ew * 0.85f, eyeY - eh - r * 0.065f - (side * browTilt * r * 0.012f));
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);

            if (closed || blink < 0.18f) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1.5f, r * 0.028f));
                p.setColor(Color.parseColor("#3B2540"));
                path.reset();
                path.moveTo(ex - ew * 0.9f, eyeY + r * 0.01f);
                path.quadTo(ex, eyeY - (closed ? r * 0.04f : r * 0.02f), ex + ew * 0.9f, eyeY + r * 0.01f);
                c.drawPath(path, p);
                p.setStyle(Paint.Style.FILL);
                continue;
            }

            // sclera
            p.setColor(Color.WHITE);
            path.reset();
            path.moveTo(ex - ew, eyeY);
            path.quadTo(ex, eyeY - eh * 1.18f, ex + ew, eyeY - eh * 0.1f);
            path.quadTo(ex, eyeY + eh * 1.05f, ex - ew, eyeY);
            path.close();
            c.drawPath(path, p);

            // iris look direction
            float look = 0f;
            if ("notification".equals(state) || "curious".equals(state)) look = side == -1 ? r * 0.02f : r * 0.035f;
            if ("thinking".equals(state) || "confused".equals(state)) look = r * 0.03f;
            if ("error".equals(state) || "serious".equals(state)) look = -r * 0.02f;
            float ix = ex + look + (float) Math.sin(t * 0.8f) * r * 0.006f * m;
            float ir = Math.min(ew * 0.66f, eh * 0.68f);
            int irisTop = "love".equals(state) ? Color.parseColor("#F472B6") : accent;
            int irisBot = "love".equals(state) ? Color.parseColor("#A855F7") : accent2;
            p.setShader(new LinearGradient(ix, eyeY - ir, ix, eyeY + ir,
                    new int[]{Color.parseColor("#0F172A"), irisTop, irisBot},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            c.drawOval(ix - ir, eyeY - ir * 1.05f, ix + ir, eyeY + ir * 1.05f, p);
            p.setShader(null);
            p.setColor(Color.parseColor("#0B1020"));
            c.drawCircle(ix, eyeY, ir * 0.45f, p);
            p.setColor(Color.WHITE);
            c.drawCircle(ix - ir * 0.35f, eyeY - ir * 0.42f, Math.max(1f, ir * 0.28f), p);
            c.drawCircle(ix + ir * 0.36f, eyeY + ir * 0.32f, Math.max(0.8f, ir * 0.13f), p);

            // upper lash line
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.4f, r * 0.026f));
            p.setColor(Color.parseColor("#2A1A38"));
            path.reset();
            path.moveTo(ex - ew * 1.02f, eyeY - eh * 0.02f);
            path.quadTo(ex, eyeY - eh * 1.25f, ex + ew * 1.02f, eyeY - eh * 0.08f);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
        }

        // sad tear
        if ("sad".equals(state) && m > 0f) {
            p.setColor(Color.parseColor("#AA7DD3FC"));
            float ty = eyeY + eh * 1.1f + ((t * r * 0.22f) % (r * 0.25f));
            c.drawCircle(-eyeX + r * 0.09f, ty, r * 0.026f, p);
            c.drawCircle(eyeX + r * 0.09f, ty * 0.98f, r * 0.022f, p);
        }
    }

    private void drawMouth(Canvas c, float r, float t, float m, long now) {
        float my = r * 0.185f;
        p.setColor(Color.parseColor("#B85C6B"));
        if ("speaking".equals(state) || "excited".equals(state)) {
            float voice = AssistantVoice.lastLevel();
            float pulse = voice > 0.02f
                    ? Math.min(1f, voice * 1.6f + 0.2f)
                    : 0.55f + 0.45f * (float) Math.abs(Math.sin(t * 11f));
            float open = pulse * m;
            float mh = r * (0.085f + 0.075f * open);
            p.setColor(Color.parseColor("#8E3A52"));
            c.drawOval(-r * 0.085f, my - mh * 0.4f, r * 0.085f, my + mh, p);
            p.setColor(Color.parseColor("#F9A8B8"));
            c.drawOval(-r * 0.05f, my + mh * 0.35f, r * 0.05f, my + mh * 0.85f, p);
        } else if ("surprised".equals(state)) {
            c.drawOval(-r * 0.045f, my - r * 0.02f, r * 0.045f, my + r * 0.09f, p);
        } else if ("sad".equals(state) || "error".equals(state)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.4f, r * 0.022f));
            path.reset();
            path.moveTo(-r * 0.075f, my + r * 0.045f);
            path.quadTo(0f, my - r * 0.035f, r * 0.075f, my + r * 0.045f);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
        } else if ("thinking".equals(state)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.4f, r * 0.022f));
            path.reset();
            path.moveTo(-r * 0.06f, my + r * 0.015f);
            path.quadTo(r * 0.01f, my + r * 0.01f, r * 0.06f, my + r * 0.035f);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
        } else if ("love".equals(state)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.8f, r * 0.03f));
            path.reset();
            path.moveTo(-r * 0.09f, my);
            path.quadTo(0f, my + r * 0.11f, r * 0.09f, my);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
        } else if ("serious".equals(state)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.5f, r * 0.023f));
            path.reset();
            path.moveTo(-r * 0.075f, my + r * 0.015f);
            path.lineTo(r * 0.075f, my + r * 0.015f);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
        } else if ("confused".equals(state)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.5f, r * 0.023f));
            path.reset();
            path.moveTo(-r * 0.075f, my + r * 0.03f);
            path.quadTo(0f, my - r * 0.02f, r * 0.075f, my + r * 0.015f);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
        } else {
            // happy / funny / greeting / farewell / celebrating / idle / notification / listening
            float smile = ("funny".equals(state) || "happy".equals(state)
                    || "greeting".equals(state) || "celebrating".equals(state)) ? r * 0.11f : r * 0.065f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.6f, r * 0.025f));
            path.reset();
            path.moveTo(-r * 0.085f, my - r * 0.01f);
            path.quadTo(0f, my + smile, r * 0.085f, my - r * 0.01f);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
            if ("funny".equals(state) || "happy".equals(state)) {
                p.setColor(Color.parseColor("#E88B9A"));
                path.reset();
                path.moveTo(-r * 0.07f, my + r * 0.008f);
                path.quadTo(0f, my + smile * 0.92f, r * 0.07f, my + r * 0.008f);
                path.close();
                c.drawPath(path, p);
            }
        }
    }

    private void drawFrontHair(Canvas c, float r, float t, float m, int accent, int accent2) {
        p.setShader(new LinearGradient(-r * 0.35f, -r * 0.40f, r * 0.35f, r * 0.05f,
                new int[]{hairHighlight(), hairMain(), hairMain()}, new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        path.reset();
        path.moveTo(-r * 0.33f, -r * 0.11f);
        path.quadTo(-r * 0.36f, -r * 0.38f, 0f, -r * 0.40f);
        path.quadTo(r * 0.36f, -r * 0.38f, r * 0.33f, -r * 0.11f);
        path.lineTo(r * 0.24f, -r * 0.22f);
        path.lineTo(r * 0.17f, -r * 0.12f);
        path.lineTo(r * 0.07f, -r * 0.26f);
        path.lineTo(-r * 0.02f, -r * 0.11f);
        path.lineTo(-r * 0.13f, -r * 0.27f);
        path.lineTo(-r * 0.21f, -r * 0.13f);
        path.close();
        c.drawPath(path, p);
        p.setShader(null);

        // neon hair strand highlight
        p.setStyle(Paint.Style.STROKE);
        p.setColor(accent);
        p.setAlpha(140);
        p.setStrokeWidth(Math.max(1f, r * 0.014f));
        path.reset();
        path.moveTo(-r * 0.22f, -r * 0.31f);
        path.quadTo(-r * 0.05f, -r * 0.39f, r * 0.18f, -r * 0.33f);
        c.drawPath(path, p);
        p.setAlpha(255);
        p.setStyle(Paint.Style.FILL);

        // side locks
        p.setColor(hairMain());
        path.reset();
        path.moveTo(-r * 0.31f, -r * 0.16f);
        path.quadTo(-r * 0.37f, r * 0.08f, -r * 0.29f, r * 0.24f);
        path.lineTo(-r * 0.25f, -r * 0.05f);
        path.close();
        c.drawPath(path, p);
        path.reset();
        path.moveTo(r * 0.31f, -r * 0.16f);
        path.quadTo(r * 0.37f, r * 0.08f, r * 0.29f, r * 0.24f);
        path.lineTo(r * 0.25f, -r * 0.05f);
        path.close();
        c.drawPath(path, p);

        // Per-character signature details (all original, layered Canvas artwork)
        String id = cid();
        if ("Astra".equals(id)) {
            float sx = r * 0.24f, sy = -r * 0.27f;
            p.setColor(Color.parseColor("#FDE68A"));
            p.setShadowLayer(r * 0.08f, 0, 0, Color.parseColor("#F59E0B"));
            drawStar(c, sx, sy, r * 0.055f, r * 0.025f, 5);
            p.setShadowLayer(0, 0, 0, 0);
        } else if ("Mira".equals(id)) {
            // cute cat-ear headband
            p.setColor(hairMain());
            path.reset();
            path.moveTo(-r * 0.30f, -r * 0.28f);
            path.lineTo(-r * 0.36f, -r * 0.50f);
            path.lineTo(-r * 0.14f, -r * 0.36f);
            path.close();
            c.drawPath(path, p);
            path.reset();
            path.moveTo(r * 0.30f, -r * 0.28f);
            path.lineTo(r * 0.36f, -r * 0.50f);
            path.lineTo(r * 0.14f, -r * 0.36f);
            path.close();
            c.drawPath(path, p);
            p.setColor(Color.parseColor("#FDA4AF"));
            c.drawCircle(-r * 0.30f, -r * 0.36f, r * 0.035f, p);
            c.drawCircle(r * 0.30f, -r * 0.36f, r * 0.035f, p);
        } else if ("Orion".equals(id)) {
            // pro holographic visor / HUD eye-line
            p.setStyle(Paint.Style.STROKE);
            p.setColor(accent);
            p.setAlpha(190);
            p.setStrokeWidth(Math.max(1.4f, r * 0.022f));
            path.reset();
            path.moveTo(-r * 0.30f, -r * 0.11f);
            path.quadTo(0f, -r * 0.18f, r * 0.30f, -r * 0.11f);
            c.drawPath(path, p);
            p.setAlpha(255);
            p.setStyle(Paint.Style.FILL);
        } else if ("Riya".equals(id)) {
            // side ponytail + warm hairband
            p.setColor(hairMain());
            path.reset();
            path.moveTo(r * 0.31f, -r * 0.22f);
            path.quadTo(r * 0.58f, -r * 0.10f + (float) Math.sin(t * 2f) * r * 0.03f * m,
                    r * 0.50f, r * 0.36f);
            path.quadTo(r * 0.40f, r * 0.30f, r * 0.36f, -r * 0.10f);
            path.close();
            c.drawPath(path, p);
            p.setStyle(Paint.Style.STROKE);
            p.setColor(accent);
            p.setStrokeWidth(Math.max(1.4f, r * 0.025f));
            path.reset();
            path.moveTo(-r * 0.31f, -r * 0.18f);
            path.quadTo(0f, -r * 0.42f, r * 0.31f, -r * 0.18f);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
        }
    }

    private void drawStar(Canvas c, float cx, float cy, float outer, float inner, int points) {
        path.reset();
        for (int i = 0; i < points * 2; i++) {
            float a = (float) (-Math.PI / 2 + i * Math.PI / points);
            float rad = i % 2 == 0 ? outer : inner;
            float x = cx + (float) Math.cos(a) * rad;
            float y = cy + (float) Math.sin(a) * rad;
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        path.close();
        c.drawPath(path, p);
    }

    private void drawStateAccessories(Canvas c, float r, float t, float m, int accent, int accent2) {
        if ("listening".equals(state)) {
            p.setStyle(Paint.Style.STROKE);
            p.setColor(accent);
            p.setStrokeWidth(Math.max(1.8f, r * 0.028f));
            c.drawArc(new RectF(-r * 0.39f, -r * 0.22f, r * 0.39f, r * 0.36f), 175f, 190f, false, p);
            p.setColor(accent2);
            p.setAlpha(180);
            p.setStrokeWidth(Math.max(1.2f, r * 0.018f));
            float pulse = (float) (Math.sin(t * 6f) * 0.5 + 0.5) * r * 0.07f;
            c.drawCircle(-r * 0.35f, r * 0.04f, r * 0.075f + pulse, p);
            c.drawCircle(r * 0.35f, r * 0.04f, r * 0.075f + pulse, p);
            p.setAlpha(255);
            p.setStyle(Paint.Style.FILL);
            p.setColor(accent);
            c.drawRoundRect(new RectF(-r * 0.39f, -r * 0.02f, -r * 0.33f, r * 0.11f), r * 0.02f, r * 0.02f, p);
            c.drawRoundRect(new RectF(r * 0.33f, -r * 0.02f, r * 0.39f, r * 0.11f), r * 0.02f, r * 0.02f, p);
        } else if ("thinking".equals(state)) {
            p.setColor(Color.parseColor("#E0E7FF"));
            float base = t * 1.5f;
            for (int i = 0; i < 3; i++) {
                float a = base - i * 0.9f;
                c.drawCircle((float) Math.cos(a) * r * 0.48f, -r * 0.42f + (float) Math.sin(a) * r * 0.12f,
                        r * (0.022f + i * 0.01f), p);
            }
        } else if ("notification".equals(state)) {
            p.setColor(Color.parseColor("#FDE68A"));
            c.drawCircle(r * 0.34f, -r * 0.40f, r * 0.075f, p);
            p.setColor(Color.parseColor("#1E1B4B"));
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(r * 0.11f);
            c.drawText("!", r * 0.34f, -r * 0.36f, p);
        } else if ("error".equals(state)) {
            p.setColor(Color.parseColor("#FCA5A5"));
            c.drawCircle(r * 0.34f, -r * 0.40f, r * 0.075f, p);
            p.setColor(Color.parseColor("#3B0A0A"));
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(r * 0.12f);
            c.drawText("?", r * 0.34f, -r * 0.36f, p);
        }
    }

    private void drawParticles(Canvas c, float cx, float cy, float r, float t, float m, int accent, int accent2, long now) {
        if (m <= 0f) return;
        long age = now - stateChangedAt;
        int count = 0;
        if ("love".equals(state)) count = 6;
        else if ("excited".equals(state) || "happy".equals(state)) count = 7;
        else if ("funny".equals(state)) count = 6;
        else if ("surprised".equals(state)) count = 4;
        else if ("speaking".equals(state) || "listening".equals(state)) count = 4;
        else if ("notification".equals(state)) count = 3;
        if (count == 0) return;

        for (int i = 0; i < count; i++) {
            float ang = (float) (i * Math.PI * 2 / count + t * 0.55f);
            float rad = r * (0.72f + 0.15f * (float) Math.sin(t * 1.5f + i));
            float px = cx + (float) Math.cos(ang) * rad;
            float py = cy + (float) Math.sin(ang) * rad - ((age / 18f + i * 27f) % (r * 0.35f));
            p.setAlpha(190);
            if ("love".equals(state)) {
                p.setColor(Color.parseColor("#FB7185"));
                c.drawCircle(px - r * 0.018f, py - r * 0.012f, r * 0.022f, p);
                c.drawCircle(px + r * 0.018f, py - r * 0.012f, r * 0.022f, p);
                path.reset();
                path.moveTo(px - r * 0.036f, py - r * 0.01f);
                path.lineTo(px + r * 0.036f, py - r * 0.01f);
                path.lineTo(px, py + r * 0.055f);
                path.close();
                c.drawPath(path, p);
            } else if ("excited".equals(state) || "happy".equals(state) || "surprised".equals(state) || "notification".equals(state)) {
                p.setColor(i % 2 == 0 ? accent : Color.parseColor("#FDE68A"));
                drawStar(c, px, py, r * 0.04f, r * 0.018f, 4);
            } else if ("funny".equals(state)) {
                p.setColor(Color.parseColor("#FDE68A"));
                p.setTextSize(r * 0.09f);
                p.setTextAlign(Paint.Align.CENTER);
                c.drawText(i % 2 == 0 ? "✦" : "♪", px, py, p);
            } else {
                p.setColor(i % 2 == 0 ? accent : accent2);
                float bar = r * (0.03f + 0.045f * (float) Math.abs(Math.sin(t * 6f + i)));
                c.drawRoundRect(new RectF(px - r * 0.012f, py - bar, px + r * 0.012f, py + bar), r * 0.01f, r * 0.01f, p);
            }
            p.setAlpha(255);
        }
    }
}
