package com.diy.tv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import java.util.Date;

/**
 * Idle screen saver: split-flap clock (HH:MM), date, weather, core temp and a
 * now-playing strip. Redraws only on minute change / flip frames, so idle CPU
 * stays near zero.
 */
public class ScreensaverView extends View {

    private static final int GOLD = 0xFFC8AA6E;
    private static final int GOLD_B = 0xFFF0E6D2;
    private static final int TEAL = 0xFF0AC8B9;
    private static final int MUTED = 0xFF8C97A8;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final int[] cur = new int[4];
    private final int[] old = new int[4];
    private final long[] animStart = new long[4];
    private final boolean[] animating = new boolean[4];
    private boolean initialized = false;

    private Bitmap bgBitmap;
    private Shader cardShader;
    private float s = 1f;
    private float clockTop = 230f;
    private float cardW = 190f;
    private float cardH = 280f;
    private float gap = 24f;
    private float colonW = 16f;

    private String title = "未在播放";
    private String artist = "ORBIT TV";
    private float progress = 0f;
    private boolean playing = false;
    private boolean hasMedia = false;
    private String timeText = "--:--";
    private String totalText = "--:--";
    private String weather = "--°C";
    private String coreTemp = "--°C";
    private String dateStr = "";

    private final Runnable minuteTick = new Runnable() {
        @Override public void run() {
            updateClock(true);
            scheduleMinute();
        }
    };

    public ScreensaverView(Context c) {
        super(c);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setClickable(true);
        setDefaultFocusHighlightEnabled(false);
    }

    public void setMedia(String title, String artist, float progress, boolean playing,
                         boolean hasMedia, String timeText, String totalText) {
        this.title = title != null ? title : "未在播放";
        this.artist = artist != null ? artist : "";
        this.progress = Math.max(0f, Math.min(1f, progress));
        this.playing = playing;
        this.hasMedia = hasMedia;
        this.timeText = timeText != null ? timeText : "--:--";
        this.totalText = totalText != null ? totalText : "--:--";
        if (isShown()) invalidate();
    }

    public void setStatus(String weather, String coreTemp) {
        this.weather = weather != null ? weather : "--°C";
        this.coreTemp = coreTemp != null ? coreTemp : "--°C";
        if (isShown()) invalidate();
    }

    public void onShown() {
        handler.removeCallbacks(minuteTick);
        updateClock(false);
        scheduleMinute();
        invalidate();
    }

    public void onHidden() {
        handler.removeCallbacks(minuteTick);
    }

    private void scheduleMinute() {
        handler.removeCallbacks(minuteTick);
        long delay = 60000L - (System.currentTimeMillis() % 60000L) + 60L;
        handler.postDelayed(minuteTick, delay);
    }

    private void updateClock(boolean animate) {
        Date d = new Date();
        int hh = d.getHours(), mm = d.getMinutes();
        int[] nd = {hh / 10, hh % 10, mm / 10, mm % 10};
        long now = SystemClock.uptimeMillis();
        for (int i = 0; i < 4; i++) {
            if (!initialized || !animate) {
                cur[i] = nd[i];
                old[i] = nd[i];
                animating[i] = false;
            } else if (cur[i] != nd[i]) {
                old[i] = cur[i];
                cur[i] = nd[i];
                animStart[i] = now;
                animating[i] = true;
            }
        }
        initialized = true;
        String[] wd = {"星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"};
        dateStr = d.getYear() + 1900 + "年" + (d.getMonth() + 1) + "月" + d.getDate() + "日 · " + wd[d.getDay()];
        if (isShown()) invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        s = w / 1920f;
        clockTop = 230f * s;
        cardW = 190f * s;
        cardH = 280f * s;
        gap = 24f * s;
        colonW = 16f * s;
        cardShader = new LinearGradient(0, clockTop, 0, clockTop + cardH,
                new int[]{0xFF102238, 0xFF07121F}, null, Shader.TileMode.CLAMP);
        buildBackground(w, h);
    }

    private void buildBackground(int w, int h) {
        if (bgBitmap != null) bgBitmap.recycle();
        int bw = Math.max(1, w / 2), bh = Math.max(1, h / 2);
        bgBitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bgBitmap);
        c.scale(bw / (float) w, bh / (float) h);

        Paint bp = new Paint();
        bp.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xFF061020, 0xFF030812, 0xFF01050B},
                new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, bp);
        bp.setShader(new RadialGradient(w * 0.5f, h * 0.42f, w * 0.55f,
                new int[]{0x330397AB, 0x00010313}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, bp);
        bp.setShader(new RadialGradient(w * 0.82f, h * 0.10f, w * 0.38f,
                new int[]{0x24C8AA6E, 0x00010313}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, bp);

        // faint hex lattice
        float u = w / 1920f;
        float hw = 27 * u * 1.4f, hh = 31 * u * 1.4f;
        float stepX = hw * 2f, stepY = hh * 3f;
        Path hp = new Path();
        for (int row = -1; row * stepY / 1.5f < h + stepY; row++) {
            float cy = row * (stepY / 2f) + hh;
            float offset = (row % 2 == 0) ? 0 : hw;
            for (float cx = offset; cx < w + stepX; cx += stepX) {
                float y = cy - hh;
                hp.moveTo(cx, y + hh);
                hp.lineTo(cx + hw / 2f, y);
                hp.lineTo(cx + hw * 1.5f, y);
                hp.lineTo(cx + hw * 2f, y + hh);
                hp.lineTo(cx + hw * 1.5f, y + hh * 2f);
                hp.lineTo(cx + hw / 2f, y + hh * 2f);
                hp.close();
            }
        }
        Paint hpPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        hpPaint.setStyle(Paint.Style.STROKE);
        hpPaint.setStrokeWidth(1f * u);
        hpPaint.setColor(0x1A0A7886);
        c.drawPath(hp, hpPaint);

        // vignette
        Paint vg = new Paint();
        vg.setShader(new RadialGradient(w * 0.5f, h * 0.45f, w * 0.72f,
                new int[]{0x00010810, 0x99010810, 0xE601060C},
                new float[]{0f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, vg);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bgBitmap == null) return;
        android.graphics.Rect dst = new android.graphics.Rect(0, 0, getWidth(), getHeight());
        canvas.drawBitmap(bgBitmap, null, dst, bgPaint);

        float W = getWidth(), H = getHeight();
        float total = 4 * cardW + 4 * gap + colonW;
        float startX = (W - total) / 2f;
        float[] xs = {
                startX,
                startX + cardW + gap,
                startX + 2 * (cardW + gap) + colonW + gap,
                startX + 3 * (cardW + gap) + colonW + gap
        };
        boolean anyAnim = false;
        for (int i = 0; i < 4; i++) {
            if (drawFlipDigit(canvas, xs[i], clockTop, i)) anyAnim = true;
        }

        // colon
        float colonCx = startX + 2 * (cardW + gap) + colonW / 2f;
        float cy = clockTop + cardH / 2f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(GOLD_B);
        canvas.drawCircle(colonCx, cy - 34f * s, 8f * s, p);
        canvas.drawCircle(colonCx, cy + 34f * s, 8f * s, p);

        // date · weather · core temp
        float metaY = clockTop + cardH + 70f * s;
        tp.setTypeface(Typeface.SANS_SERIF);
        tp.setLetterSpacing(0.12f);
        tp.setTextSize(16f * s);
        tp.setTextAlign(Paint.Align.LEFT);
        String wstr = weather;
        String cstr = "CORE " + coreTemp;
        float w1 = tp.measureText(dateStr);
        float w2 = tp.measureText(wstr);
        float w3 = tp.measureText(cstr);
        float dotW = 26f * s;
        float totalW = w1 + w2 + w3 + dotW * 2f;
        float x = (W - totalW) / 2f;
        tp.setColor(0xFFC7D3E0);
        canvas.drawText(dateStr, x, metaY, tp);
        x += w1;
        p.setColor(0xB3C8AA6E);
        canvas.drawCircle(x + dotW / 2f, metaY - 5f * s, 2.6f * s, p);
        x += dotW;
        tp.setColor(TEAL);
        canvas.drawText(wstr, x, metaY, tp);
        x += w2;
        canvas.drawCircle(x + dotW / 2f, metaY - 5f * s, 2.6f * s, p);
        x += dotW;
        canvas.drawText(cstr, x, metaY, tp);

        // now-playing pill
        float pillW = 580f * s, pillH = 46f * s;
        float pillX = (W - pillW) / 2f;
        float pillY = clockTop + cardH + 120f * s;
        r.set(pillX, pillY, pillX + pillW, pillY + pillH);
        p.setStyle(Paint.Style.FILL);
        p.setShader(null);
        p.setColor(0xB3050E18);
        canvas.drawRoundRect(r, pillH / 2f, pillH / 2f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f * s);
        p.setColor(0x42C8AA6E);
        canvas.drawRoundRect(r, pillH / 2f, pillH / 2f, p);

        float eqX = pillX + 22f * s;
        float eqBase = pillY + pillH / 2f + 8f * s;
        int[] hs = {6, 12, 8, 11};
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 4; i++) {
            float bh = hs[i] * s * (playing ? 0.85f : 0.4f);
            float bx = eqX + i * 5f * s;
            r.set(bx, eqBase - bh, bx + 2.6f * s, eqBase);
            p.setColor(TEAL);
            canvas.drawRoundRect(r, 1.5f * s, 1.5f * s, p);
        }
        float textX = eqX + 30f * s;
        tp.setTypeface(Typeface.SANS_SERIF);
        tp.setLetterSpacing(0.2f);
        tp.setTextSize(11f * s);
        tp.setTextAlign(Paint.Align.LEFT);
        tp.setColor(0xBF0AC8B9);
        canvas.drawText("正在播放", textX, pillY + pillH / 2f + 4f * s, tp);
        float labelW = tp.measureText("正在播放");
        tp.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        tp.setLetterSpacing(0.04f);
        tp.setTextSize(16f * s);
        tp.setColor(hasMedia ? GOLD_B : 0xFF9FB0C0);
        String now = hasMedia ? (title + (artist.isEmpty() ? "" : " — " + artist)) : "未在播放 · ORBIT TV";
        float avail = pillW - (textX - pillX) - labelW - 46f * s - 170f * s;
        now = TextUtils.ellipsize(now, tp, Math.max(40f * s, avail), TextUtils.TruncateAt.END).toString();
        canvas.drawText(now, textX + labelW + 14f * s, pillY + pillH / 2f + 5f * s, tp);

        // progress bar at the right
        float pw = 130f * s;
        float px = pillX + pillW - 22f * s - pw;
        float py = pillY + pillH / 2f - 1.5f * s;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x1FFFFFFF);
        r.set(px, py, px + pw, py + 3f * s);
        canvas.drawRoundRect(r, 1.5f * s, 1.5f * s, p);
        if (hasMedia && progress > 0f) {
            p.setColor(TEAL);
            r.set(px, py, px + pw * progress, py + 3f * s);
            canvas.drawRoundRect(r, 1.5f * s, 1.5f * s, p);
        }

        // top labels
        tp.setTypeface(Typeface.SANS_SERIF);
        tp.setTextSize(11f * s);
        tp.setLetterSpacing(0.3f);
        tp.setTextAlign(Paint.Align.LEFT);
        tp.setColor(0x8CC8AA6E);
        canvas.drawText("ORBIT TV // SCREEN SAVER", 60f * s, 52f * s, tp);
        tp.setTextAlign(Paint.Align.RIGHT);
        tp.setColor(0xBF0AC8B9);
        tp.setLetterSpacing(0.2f);
        canvas.drawText("IDLE MODE · " + coreTemp, W - 60f * s, 52f * s, tp);

        // bottom hint
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setLetterSpacing(0.24f);
        tp.setTextSize(12f * s);
        tp.setColor(0xA68C97A8);
        canvas.drawText("按任意键唤醒", W / 2f, H - 44f * s, tp);

        if (anyAnim) postInvalidateOnAnimation();
    }

    /** @return true while this digit is still flipping */
    private boolean drawFlipDigit(Canvas c, float x, float y, int idx) {
        long now = SystemClock.uptimeMillis();
        boolean anim = animating[idx];
        float prog = anim ? Math.min(1f, (now - animStart[idx]) / 520f) : 1f;
        if (anim && prog >= 1f) {
            animating[idx] = false;
            anim = false;
        }
        int newV = cur[idx], oldV = old[idx];
        float half = y + cardH / 2f;

        drawHalf(c, x, y, newV, true, false);
        drawHalf(c, x, y, (anim && prog < 0.5f) ? oldV : newV, false, false);

        if (anim) {
            if (prog < 0.5f) {
                float k = Math.max(0.02f, 1f - prog * 2f);
                c.save();
                c.clipRect(x, y, x + cardW, half);
                c.translate(0, half);
                c.scale(1f, k);
                c.translate(0, -half);
                drawHalf(c, x, y, oldV, true, true);
                c.restore();
            } else {
                float k = Math.max(0.02f, (prog - 0.5f) * 2f);
                c.save();
                c.clipRect(x, half, x + cardW, y + cardH);
                c.translate(0, half);
                c.scale(1f, k);
                c.translate(0, -half);
                drawHalf(c, x, y, newV, false, true);
                c.restore();
            }
        }

        // split line
        p.setStyle(Paint.Style.FILL);
        p.setShader(null);
        p.setColor(0xC8000000);
        c.drawRect(x, half - 1.5f * s, x + cardW, half + 1.5f * s, p);
        p.setColor(0x12FFFFFF);
        c.drawRect(x, half + 1.5f * s, x + cardW, half + 2.4f * s, p);
        return anim;
    }

    private void drawHalf(Canvas c, float x, float y, int val, boolean top, boolean raw) {
        c.save();
        if (!raw) {
            r.set(x, y, x + cardW, y + cardH);
            path.reset();
            path.addRoundRect(r, 22f * s, 22f * s, Path.Direction.CW);
            c.clipPath(path);
        }
        if (top) c.clipRect(x, y, x + cardW, y + cardH / 2f);
        else c.clipRect(x, y + cardH / 2f, x + cardW, y + cardH);
        drawCard(c, x, y, val);
        c.restore();
    }

    private void drawCard(Canvas c, float x, float y, int val) {
        r.set(x, y, x + cardW, y + cardH);
        p.setStyle(Paint.Style.FILL);
        p.setShader(cardShader);
        c.drawRoundRect(r, 22f * s, 22f * s, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.3f * s);
        p.setColor(0x80C8AA6E);
        c.drawRoundRect(r, 22f * s, 22f * s, p);

        tp.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        tp.setTextSize(224f * s);
        tp.setLetterSpacing(0f);
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setColor(0xFFF0E6D2);
        Paint.FontMetrics fm = tp.getFontMetrics();
        float baseline = y + cardH / 2f - (fm.ascent + fm.descent) / 2f;
        c.drawText(String.valueOf(val), x + cardW / 2f, baseline, tp);
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(minuteTick);
        if (bgBitmap != null) {
            bgBitmap.recycle();
            bgBitmap = null;
        }
        super.onDetachedFromWindow();
    }
}
