package com.buddyapps.autoreply;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/** ONLY PK portrait logo inside a liquid-glass circular rim with subtle shimmer. */
public class LogoView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean animate = false;
    private static Bitmap cached;

    public LogoView(Context c) {
        super(c);
    }

    public void setAnimated(boolean a) {
        animate = a;
    }

    private Bitmap logo() {
        if (cached == null || cached.isRecycled()) {
            try {
                cached = BitmapFactory.decodeResource(getResources(), R.drawable.logo_portrait);
            } catch (Throwable t) {
                cached = null;
            }
        }
        return cached;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f;
        float r = Math.min(w, h) / 2f * 0.88f;
        drawLogo(canvas, cx, cy, r, logo(), animate, paint);
        if (animate) postInvalidateDelayed(50);
    }

    public static void drawLogo(Canvas canvas, float cx, float cy, float r, Bitmap bmp, boolean animate, Paint p) {
        if (p == null) p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(cx, cy, r * 1.3f,
                new int[]{Color.parseColor("#66C9A6FF"), Color.parseColor("#33FFD48A"), Color.TRANSPARENT},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r * 1.3f, p);

        float pr = r * 0.90f;
        if (bmp != null) {
            BitmapShader shader = new BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            float scale = (pr * 2f) / Math.min(bmp.getWidth(), bmp.getHeight());
            m.setScale(scale, scale);
            m.postTranslate(cx - pr, cy - pr);
            shader.setLocalMatrix(m);
            p.setShader(shader);
            canvas.drawCircle(cx, cy, pr, p);
        } else {
            p.setShader(new RadialGradient(cx, cy, pr,
                    new int[]{Color.parseColor("#FFF3DC"), Color.parseColor("#FFD48A"), Color.parseColor("#9B72F2")},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, pr, p);
        }

        p.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r,
                new int[]{Color.parseColor("#F2C9A6FF"), Color.parseColor("#FFD48A"), Color.parseColor("#F2C9A6FF")},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(2f, r * 0.075f));
        canvas.drawCircle(cx, cy, r * 0.945f, p);

        p.setStrokeWidth(Math.max(1.2f, r * 0.045f));
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setShader(null);
        p.setColor(Color.parseColor("#66FFFFFF"));
        float phase = animate ? (SystemClock.uptimeMillis() % 3200) / 3200f * 360f : 32f;
        RectF oval = new RectF(cx - pr * 0.90f, cy - pr * 0.90f, cx + pr * 0.90f, cy + pr * 0.90f);
        canvas.drawArc(oval, phase, 56f, false, p);
        p.setColor(Color.parseColor("#40FFFFFF"));
        canvas.drawArc(oval, phase + 180f, 28f, false, p);
        p.setStyle(Paint.Style.FILL);
    }
}
