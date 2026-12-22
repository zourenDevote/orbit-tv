package com.diy.tv.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;

/**
 * Dynamic island-style status capsule at the top of the home screen.
 * Collapsed: now-playing + equalizer + weather. Expanded (OK): media card with
 * prev / play-pause / next and a status column (weather, core temp, volume).
 */
public class IslandView extends View {

    public interface Listener {
        void onAction(String action);
        void onExit();
        void onExpandChanged(boolean expanded);
    }

    private static final float DESIGN_W = 680f;
    private static final float PILL_W = 380f;
    private static final float PILL_H = 46f;
    private static final float PANEL_H = 162f;

    private static final int GOLD = 0xFFC8AA6E;
    private static final int GOLD_B = 0xFFF0E6D2;
    private static final int TEAL = 0xFF0AC8B9;
    private static final int MUTED = 0xFF8C97A8;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();

    private Listener listener;
    private boolean expanded = false;
    private int selectedControl = 1; // 0 prev, 1 play/pause, 2 next
    private float s = 1f;
    private Shader pillDiscShader;
    private Shader bigDiscShader;
    private Shader panelShader;

    private String title = "未在播放";
    private String artist = "ORBIT TV";
    private float progress = 0f;
    private boolean playing = false;
    private boolean hasMedia = false;
    private String timeText = "--:--";
    private String totalText = "--:--";
    private String weather = "--°C";
    private String coreTemp = "--°C";
    private String volume = "--%";

    public IslandView(Context c) {
        super(c);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setFocusableInTouchMode(true);
        setDefaultFocusHighlightEnabled(false);
    }

    public void setListener(Listener l) {
        listener = l;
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
        invalidate();
    }

    public void setStatus(String weather, String coreTemp, String volume) {
        this.weather = weather != null ? weather : "--°C";
        this.coreTemp = coreTemp != null ? coreTemp : "--°C";
        this.volume = volume != null ? volume : "--%";
        invalidate();
    }

    public boolean isExpanded() {
        return expanded;
    }

    public void collapse() {
        if (expanded) {
            expanded = false;
            invalidate();
        }
    }

    private void expand() {
        expanded = true;
        selectedControl = 1;
        invalidate();
        if (listener != null) listener.onExpandChanged(true);
    }

    private void collapseAndExit() {
        boolean was = expanded;
        expanded = false;
        invalidate();
        if (was && listener != null) listener.onExpandChanged(false);
        if (listener != null) listener.onExit();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        s = w / DESIGN_W;
        pillDiscShader = new SweepGradient(150f * s + 24f * s, 23f * s, new int[]{
                TEAL, 0xFF0B3C6E, GOLD, TEAL
        }, null);
        bigDiscShader = new SweepGradient(78f * s, 84f * s, new int[]{
                TEAL, 0xFF0B3C6E, GOLD, TEAL
        }, null);
        panelShader = new LinearGradient(0, 0, 0, PANEL_H * s,
                new int[]{0xF50A182A, 0xF5040A14}, null, Shader.TileMode.CLAMP);
    }

    @Override
    protected void onFocusChanged(boolean gainFocus, int direction, android.graphics.Rect previouslyFocusedRect) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect);
        invalidate();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (!expanded) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                expand();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                    || keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                    || keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                if (listener != null) listener.onExit();
                return true;
            }
            return super.onKeyDown(keyCode, event);
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            selectedControl = (selectedControl + 2) % 3;
            invalidate();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            selectedControl = (selectedControl + 1) % 3;
            invalidate();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            if (listener != null) {
                listener.onAction(selectedControl == 0 ? "prev"
                        : (selectedControl == 1 ? "toggle" : "next"));
            }
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            collapseAndExit();
            return true;
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (expanded) drawExpanded(c);
        else drawPill(c);
    }

    private void drawPill(Canvas c) {
        float x = (DESIGN_W - PILL_W) / 2f * s;
        float y = 0f;
        float w = PILL_W * s, h = PILL_H * s;
        float rad = h / 2f;
        boolean focused = hasFocus();

        r.set(x, y, x + w, y + h);
        p.setStyle(Paint.Style.FILL);
        p.setShader(null);
        p.setColor(0xEE040A12);
        c.drawRoundRect(r, rad, rad, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth((focused ? 1.8f : 1.2f) * s);
        p.setColor(focused ? 0xE6F0E6D2 : 0x73C8AA6E);
        c.drawRoundRect(r, rad, rad, p);
        if (focused) {
            p.setStrokeWidth(5f * s);
            p.setColor(0x220AC8B9);
            r.set(x - 3f * s, y - 3f * s, x + w + 3f * s, y + h + 3f * s);
            c.drawRoundRect(r, rad + 3f * s, rad + 3f * s, p);
        }

        // disc
        float dcx = x + 24f * s, dcy = y + 23f * s, dr = 16f * s;
        p.setStyle(Paint.Style.FILL);
        p.setShader(pillDiscShader);
        c.drawCircle(dcx, dcy, dr, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5f * s);
        p.setColor(0xCC040A12);
        c.drawCircle(dcx, dcy, dr - 3f * s, p);

        // title
        tp.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        tp.setLetterSpacing(0.04f);
        tp.setTextSize(13f * s);
        tp.setTextAlign(Paint.Align.LEFT);
        tp.setColor(GOLD_B);
        float titleX = x + 50f * s;
        float baseY = y + 28f * s;
        String t = TextUtils.ellipsize(title, tp, 110f * s, TextUtils.TruncateAt.END).toString();
        c.drawText(t, titleX, baseY, tp);
        float tw = tp.measureText(t);
        tp.setTypeface(Typeface.SANS_SERIF);
        tp.setLetterSpacing(0.02f);
        tp.setTextSize(11f * s);
        tp.setColor(MUTED);
        String ar = TextUtils.ellipsize(artist, tp, 66f * s, TextUtils.TruncateAt.END).toString();
        c.drawText(ar, titleX + tw + 6f * s, baseY, tp);

        // equalizer
        float eqX = x + 244f * s;
        float eqBase = y + 31f * s;
        float phase = (SystemClock.uptimeMillis() % 1000L) / 1000f * 6.283f;
        int[] hs = {6, 12, 8, 11};
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 4; i++) {
            float f = playing
                    ? (0.45f + 0.55f * Math.abs((float) Math.sin(phase + i * 0.8f)))
                    : 0.4f;
            float bh = hs[i] * s * f;
            float bx = eqX + i * 5f * s;
            r.set(bx, eqBase - bh, bx + 2.6f * s, eqBase);
            p.setColor(TEAL);
            c.drawRoundRect(r, 1.5f * s, 1.5f * s, p);
        }
        if (playing && !expanded && isShown()) {
            postInvalidateDelayed(150);
        }

        // divider + weather
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x4DC8AA6E);
        c.drawRect(x + 276f * s, y + 14f * s, x + 277f * s, y + 32f * s, p);
        tp.setTextSize(12f * s);
        tp.setColor(TEAL);
        tp.setLetterSpacing(0.04f);
        tp.setTypeface(Typeface.SANS_SERIF);
        String wstr = TextUtils.ellipsize(weather, tp, 80f * s, TextUtils.TruncateAt.END).toString();
        c.drawText(wstr, x + 286f * s, baseY, tp);
    }

    private void drawExpanded(Canvas c) {
        float w = DESIGN_W * s, h = PANEL_H * s;
        boolean focused = hasFocus();
        r.set(0, 0, w, h);
        p.setStyle(Paint.Style.FILL);
        p.setShader(panelShader);
        c.drawRoundRect(r, 30f * s, 30f * s, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f * s);
        p.setColor(0x8CC8AA6E);
        c.drawRoundRect(r, 30f * s, 30f * s, p);
        if (focused) {
            p.setStrokeWidth(5f * s);
            p.setColor(0x220AC8B9);
            r.set(-3f * s, -3f * s, w + 3f * s, h + 3f * s);
            c.drawRoundRect(r, 33f * s, 33f * s, p);
        }

        // big disc
        float dcx = 78f * s, dcy = 84f * s, dr = 52f * s;
        p.setStyle(Paint.Style.FILL);
        p.setShader(bigDiscShader);
        c.drawCircle(dcx, dcy, dr, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(12f * s);
        p.setColor(0xD1040A12);
        c.drawCircle(dcx, dcy, dr - 8f * s, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(GOLD_B);
        c.drawCircle(dcx, dcy, 6.5f * s, p);

        // title / artist
        tp.setTextAlign(Paint.Align.LEFT);
        tp.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        tp.setLetterSpacing(0.03f);
        tp.setTextSize(22f * s);
        tp.setColor(GOLD_B);
        String t = TextUtils.ellipsize(title, tp, 330f * s, TextUtils.TruncateAt.END).toString();
        c.drawText(t, 154f * s, 46f * s, tp);
        tp.setTypeface(Typeface.SANS_SERIF);
        tp.setLetterSpacing(0.05f);
        tp.setTextSize(12f * s);
        tp.setColor(MUTED);
        String ar = TextUtils.ellipsize(artist, tp, 330f * s, TextUtils.TruncateAt.END).toString();
        c.drawText(ar, 154f * s, 68f * s, tp);

        // progress
        float px = 154f * s, pw = 316f * s, py = 90f * s, ph = 4f * s;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x1AFFFFFF);
        r.set(px, py, px + pw, py + ph);
        c.drawRoundRect(r, ph / 2f, ph / 2f, p);
        float fillW = Math.max(0f, pw * progress);
        if (fillW > 1f) {
            r.set(px, py, px + fillW, py + ph);
            p.setColor(TEAL);
            c.drawRoundRect(r, ph / 2f, ph / 2f, p);
        }
        tp.setTextSize(10f * s);
        tp.setLetterSpacing(0.08f);
        tp.setColor(MUTED);
        tp.setTextAlign(Paint.Align.LEFT);
        c.drawText(timeText, px, 112f * s, tp);
        tp.setTextAlign(Paint.Align.RIGHT);
        c.drawText(totalText, px + pw, 112f * s, tp);

        // controls
        float cy = 132f * s;
        float[] cxs = {172f * s, 226f * s, 280f * s};
        float[] crs = {19f * s, 22f * s, 19f * s};
        for (int i = 0; i < 3; i++) {
            boolean sel = i == selectedControl;
            p.setStyle(Paint.Style.FILL);
            if (i == 1) {
                p.setColor(sel ? 0xFF8FF3EA : 0xFF16C9BB);
                c.drawCircle(cxs[i], cy, crs[i], p);
            } else {
                p.setColor(0xCC081424);
                c.drawCircle(cxs[i], cy, crs[i], p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth((sel ? 2f : 1.2f) * s);
                p.setColor(sel ? GOLD_B : 0x66C8AA6E);
                c.drawCircle(cxs[i], cy, crs[i], p);
            }
            // glyphs
            p.setStyle(Paint.Style.FILL);
            if (i == 1) {
                p.setColor(0xFF04202A);
                if (playing) {
                    c.drawRect(cxs[i] - 6f * s, cy - 7f * s, cxs[i] - 2f * s, cy + 7f * s, p);
                    c.drawRect(cxs[i] + 2f * s, cy - 7f * s, cxs[i] + 6f * s, cy + 7f * s, p);
                } else {
                    path.reset();
                    path.moveTo(cxs[i] - 5f * s, cy - 7f * s);
                    path.lineTo(cxs[i] + 7f * s, cy);
                    path.lineTo(cxs[i] - 5f * s, cy + 7f * s);
                    path.close();
                    c.drawPath(path, p);
                }
            } else {
                p.setColor(sel ? GOLD_B : GOLD);
                float dir = i == 0 ? -1f : 1f;
                for (int k = 0; k < 2; k++) {
                    float off = (k == 0 ? -3.5f : 3.5f) * dir * s;
                    path.reset();
                    path.moveTo(cxs[i] + off - 4f * dir * s, cy - 5.5f * s);
                    path.lineTo(cxs[i] + off + 4f * dir * s, cy);
                    path.lineTo(cxs[i] + off - 4f * dir * s, cy + 5.5f * s);
                    path.close();
                    c.drawPath(path, p);
                }
            }
        }

        // status column
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x33C8AA6E);
        c.drawRect(520f * s, 24f * s, 521f * s, 138f * s, p);
        String[] labels = {"WEATHER", "CORE TEMP", "VOLUME"};
        String[] values = {weather, coreTemp, volume};
        float[] ys = {46f * s, 86f * s, 126f * s};
        for (int i = 0; i < 3; i++) {
            tp.setTypeface(Typeface.SANS_SERIF);
            tp.setTextSize(9f * s);
            tp.setLetterSpacing(0.12f);
            tp.setTextAlign(Paint.Align.LEFT);
            tp.setColor(0xB30AC8B9);
            c.drawText(labels[i], 540f * s, ys[i], tp);
            tp.setTypeface(Typeface.create(Typeface.SERIF, Typeface.NORMAL));
            tp.setTextSize(14f * s);
            tp.setLetterSpacing(0.02f);
            tp.setTextAlign(Paint.Align.RIGHT);
            tp.setColor(GOLD_B);
            c.drawText(values[i], 660f * s, ys[i], tp);
        }
    }
}
