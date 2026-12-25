package com.diy.tv.warm;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** Simple rounded-line icons for the warm home screen, drawn in a 24x24 design square. */
public class WarmIconDrawable extends Drawable {
    public static final int SUN = 0, TV = 1, FILM = 2, GRID = 3, PHONE = 4, GEAR = 5, POWER = 6, MOON = 7;

    private final int type;
    private int color;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    public WarmIconDrawable(int type, int color) {
        this.type = type;
        this.color = color;
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
    }

    public void setColor(int c) {
        color = c;
        invalidateSelf();
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        float s = Math.min(b.width(), b.height()) / 24f;
        c.save();
        c.translate(b.left + (b.width() - 24f * s) / 2f, b.top + (b.height() - 24f * s) / 2f);
        c.scale(s, s);
        fill.setColor(color);
        stroke.setColor(color);
        switch (type) {
            case SUN: drawSun(c); break;
            case TV: drawTv(c); break;
            case FILM: drawFilm(c); break;
            case GRID: drawGrid(c); break;
            case PHONE: drawPhone(c); break;
            case GEAR: drawGear(c); break;
            case POWER: drawPower(c); break;
            case MOON: drawMoon(c); break;
            default: break;
        }
        c.restore();
    }

    private void drawSun(Canvas c) {
        c.drawCircle(12f, 12f, 4.6f, fill);
        stroke.setStrokeWidth(1.9f);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * i / 4.0;
            float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
            c.drawLine(12 + cos * 7f, 12 + sin * 7f, 12 + cos * 9.8f, 12 + sin * 9.8f, stroke);
        }
    }

    private void drawTv(Canvas c) {
        stroke.setStrokeWidth(2.0f);
        rect.set(2.2f, 4.6f, 21.8f, 17.4f);
        c.drawRoundRect(rect, 2.6f, 2.6f, stroke);
        path.reset();
        path.moveTo(9.6f, 8.0f); path.lineTo(15.4f, 11f); path.lineTo(9.6f, 14.0f); path.close();
        c.drawPath(path, fill);
        c.drawLine(9.6f, 21f, 14.4f, 21f, stroke);
    }

    private void drawFilm(Canvas c) {
        stroke.setStrokeWidth(2.0f);
        rect.set(2.2f, 4.6f, 21.8f, 19.4f);
        c.drawRoundRect(rect, 2.6f, 2.6f, stroke);
        path.reset();
        path.moveTo(9.8f, 8.4f); path.lineTo(15.6f, 12f); path.lineTo(9.8f, 15.6f); path.close();
        c.drawPath(path, fill);
    }

    private void drawGrid(Canvas c) {
        rect.set(3f, 3f, 10.6f, 10.6f); c.drawRoundRect(rect, 2.2f, 2.2f, fill);
        rect.set(13.4f, 3f, 21f, 10.6f); c.drawRoundRect(rect, 2.2f, 2.2f, fill);
        rect.set(3f, 13.4f, 10.6f, 21f); c.drawRoundRect(rect, 2.2f, 2.2f, fill);
        rect.set(13.4f, 13.4f, 21f, 21f); c.drawRoundRect(rect, 2.2f, 2.2f, fill);
    }

    private void drawPhone(Canvas c) {
        stroke.setStrokeWidth(2.0f);
        rect.set(6.8f, 2.4f, 17.2f, 21.6f);
        c.drawRoundRect(rect, 3f, 3f, stroke);
        c.drawLine(10.6f, 18.4f, 13.4f, 18.4f, stroke);
    }

    private void drawGear(Canvas c) {
        stroke.setStrokeWidth(2.0f);
        c.drawCircle(12f, 12f, 3.4f, stroke);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * i / 4.0;
            float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
            c.drawLine(12 + cos * 6.3f, 12 + sin * 6.3f, 12 + cos * 9.6f, 12 + sin * 9.6f, stroke);
        }
    }

    private void drawPower(Canvas c) {
        stroke.setStrokeWidth(2.2f);
        c.drawLine(12f, 2.6f, 12f, 11.2f, stroke);
        rect.set(4.8f, 5.6f, 19.2f, 20.0f);
        c.drawArc(rect, -55f, 290f, false, stroke);
    }

    private void drawMoon(Canvas c) {
        path.reset();
        path.addCircle(12f, 12f, 8.2f, Path.Direction.CW);
        path.addCircle(16.2f, 8.8f, 7.4f, Path.Direction.CW);
        path.setFillType(Path.FillType.EVEN_ODD);
        c.drawPath(path, fill);
    }

    @Override public void setAlpha(int alpha) {
        fill.setAlpha(alpha); stroke.setAlpha(alpha);
    }
    @Override public void setColorFilter(ColorFilter cf) {
        fill.setColorFilter(cf); stroke.setColorFilter(cf);
    }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
