package com.diy.tv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

/**
 * Cheap ambient layer behind the hub: a pre-rendered sweep-gradient ring that
 * breathes at ~8 fps. A per-frame View alpha animation cost ~45% CPU on the
 * S905X3 and even redrawing the gradient at 8 fps was ~10%, so the ring is
 * baked to a half-resolution bitmap and only its alpha changes per frame.
 */
public class HubGlowView extends View {

    private static final long FRAME_MS = 400L;
    private static final float PERIOD_S = 3.4f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF dst = new RectF();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Bitmap glowBmp;
    private float phase;
    private boolean breathing;

    private final Runnable frame = new Runnable() {
        @Override public void run() {
            if (!breathing) return;
            phase += FRAME_MS / 1000f;
            float a = 0.5f + 0.35f * (float) Math.sin(phase / PERIOD_S * Math.PI * 2);
            paint.setAlpha(Math.max(0, Math.min(255, (int) (a * 255))));
            invalidate();
            handler.postDelayed(this, FRAME_MS);
        }
    };

    public HubGlowView(Context c) {
        super(c);
    }

    public void startBreathing() {
        if (breathing) return;
        breathing = true;
        handler.post(frame);
    }

    public void stopBreathing() {
        breathing = false;
        handler.removeCallbacks(frame);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        buildGlow(w, h);
    }

    /** Half-resolution baked ring: one drawBitmap per frame instead of gradient rasterization. */
    private void buildGlow(int w, int h) {
        if (glowBmp != null) glowBmp.recycle();
        int bw = Math.max(64, w / 2);
        int bh = Math.max(64, h / 2);
        glowBmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(glowBmp);
        c.scale(bw / (float) w, bh / (float) h);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.min(w, h) * 0.075f);
        p.setShader(new SweepGradient(w / 2f, h / 2f, new int[]{
                0x000AC8B9, 0x000AC8B9, 0x660AC8B9,
                0x220AC8B9, 0x000AC8B9, 0x000AC8B9
        }, new float[]{0f, 0.55f, 0.78f, 0.86f, 0.95f, 1f}));
        c.drawCircle(w / 2f, h / 2f, Math.min(w, h) * 0.42f, p);
        dst.set(0, 0, w, h);
        paint.setShader(null);
        paint.setAlpha(178);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (glowBmp == null) return;
        canvas.drawBitmap(glowBmp, null, dst, paint);
    }

    @Override
    protected void onDetachedFromWindow() {
        stopBreathing();
        super.onDetachedFromWindow();
    }
}
