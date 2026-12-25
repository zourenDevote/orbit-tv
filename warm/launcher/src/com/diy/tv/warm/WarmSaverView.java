package com.diy.tv.warm;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;

import java.util.Calendar;

/**
 * Warm screensaver: big split-flap style clock cards, date, weather, core temp
 * and now-playing strip. Redraws only every 15 s while visible.
 */
public class WarmSaverView extends View {
    private static final int BROWN = 0xFF3E2B1E, BROWN2 = 0xFF6B5240, MUTED = 0xFF9A8574;
    private static final int ORANGE = 0xFFFF7A1A, ORANGE_D = 0xFFE85D11;

    private final Paint bg = new Paint();
    private final Paint card = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint split = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint digit = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint colon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable onWake;

    private float u = 1f;
    private String weather = "--°C", coreTemp = "--°C";
    private String mediaTitle = "", mediaArtist = "", mediaTime = "--:--", mediaTotal = "--:--";
    private boolean mediaHas = false, mediaPlaying = false;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            invalidate();
            handler.postDelayed(this, 15000L);
        }
    };

    public WarmSaverView(Context c) {
        super(c);
        setFocusable(true);
        setClickable(true);
        text.setTextAlign(Paint.Align.CENTER);
    }

    public void setOnWake(Runnable r) { onWake = r; }

    public void setMedia(String title, String artist, float progress, boolean playing,
                         boolean has, String time, String total) {
        mediaTitle = title; mediaArtist = artist; mediaPlaying = playing;
        mediaHas = has; mediaTime = time; mediaTotal = total;
        if (getVisibility() == VISIBLE) invalidate();
    }

    public void setStatus(String weather, String coreTemp) {
        this.weather = weather; this.coreTemp = coreTemp;
        if (getVisibility() == VISIBLE) invalidate();
    }

    public void onShown() {
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    public void onHidden() {
        handler.removeCallbacks(ticker);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_UP) {
            if (onWake != null) onWake.run();
            return true;
        }
        return true;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        u = w / 1920f;
        bg.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xFFFFF6E8, 0xFFFFE7CC, 0xFFFFD9B5},
                new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        card.setColor(0xFFFFFBF3);
        card.setShadowLayer(px(22), 0, px(10), 0x38A06428);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        split.setColor(0x1AA06E3C);
        digit.setColor(BROWN);
        digit.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        digit.setTextAlign(Paint.Align.CENTER);
        colon.setColor(ORANGE);
        text.setColor(BROWN2);
        pill.setColor(0xB3FFFFFF);
    }

    private float px(float v) { return v * u; }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        c.drawRect(0, 0, w, h, bg);

        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setShader(new RadialGradient(w * 0.78f, 0, w * 0.42f,
                new int[]{0x80FFC86E, 0x00FFC86E}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(w * 0.78f, 0, w * 0.42f, glow);

        Calendar cal = Calendar.getInstance();
        String hh = String.format(java.util.Locale.ROOT, "%02d", cal.get(Calendar.HOUR_OF_DAY));
        String mm = String.format(java.util.Locale.ROOT, "%02d", cal.get(Calendar.MINUTE));

        float cardW = px(256), cardH = px(324), gap = px(72);
        float totalW = cardW * 2 + gap;
        float x0 = (w - totalW) / 2f;
        float y0 = h * 0.255f;
        float cy = y0 + cardH / 2f;

        rect.set(x0, y0, x0 + cardW, y0 + cardH);
        c.drawRoundRect(rect, px(44), px(44), card);
        rect.set(x0 + cardW + gap, y0, x0 + cardW * 2 + gap, y0 + cardH);
        c.drawRoundRect(rect, px(44), px(44), card);

        // split line
        c.drawRect(x0, cy - px(2), x0 + cardW, cy + px(2), split);
        c.drawRect(x0 + cardW + gap, cy - px(2), x0 + cardW * 2 + gap, cy + px(2), split);

        // digits
        digit.setTextSize(px(172));
        Paint.FontMetrics fm = digit.getFontMetrics();
        float base = cy - (fm.ascent + fm.descent) / 2f;
        c.drawText(hh, x0 + cardW / 2f, base, digit);
        c.drawText(mm, x0 + cardW + gap + cardW / 2f, base, digit);

        // colon
        float cx = x0 + cardW + gap / 2f;
        c.drawCircle(cx, cy - px(22), px(13), colon);
        c.drawCircle(cx, cy + px(22), px(13), colon);

        // date (+ lunar)
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("M月d日 EEEE", java.util.Locale.CHINA);
        String dateStr = df.format(cal.getTime());
        String lunar = LunarUtil.forTime(cal.getTimeInMillis());
        if (!lunar.isEmpty()) dateStr = dateStr + " · " + lunar;
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        text.setColor(BROWN);
        text.setTextSize(px(46));
        float y = y0 + cardH + px(86);
        c.drawText(dateStr, w / 2f, y, text);

        // weather + core temp
        text.setColor(BROWN2);
        text.setTypeface(Typeface.DEFAULT);
        text.setTextSize(px(34));
        y += px(66);
        c.drawText(weather + "  ·  核心温度 " + coreTemp, w / 2f, y, text);

        // now playing strip
        if (mediaHas && !mediaTitle.isEmpty()) {
            String label = "▶ 正在播放 · " + mediaTitle;
            text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            text.setTextSize(px(30));
            float tw = text.measureText(label);
            float pw = tw + px(64), ph = px(66);
            float py = y + px(40);
            rect.set((w - pw) / 2f, py, (w + pw) / 2f, py + ph);
            c.drawRoundRect(rect, px(999), px(999), pill);
            text.setColor(ORANGE_D);
            Paint.FontMetrics m2 = text.getFontMetrics();
            c.drawText(label, w / 2f, py + ph / 2f - (m2.ascent + m2.descent) / 2f, text);
        }

        // wake hint
        text.setTypeface(Typeface.DEFAULT);
        text.setTextSize(px(26));
        text.setColor(MUTED);
        c.drawText("按任意键唤醒", w / 2f, h - px(72), text);
    }
}
