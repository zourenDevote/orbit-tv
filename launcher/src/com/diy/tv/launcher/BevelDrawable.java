package com.diy.tv.launcher;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Hextech card frame: beveled corners, blue gradient fill, gold border,
 * faint inner gold line. Stateless across draw() calls - shader and style
 * are re-applied on every draw so focus redraws never lose the fill.
 */
public class BevelDrawable extends Drawable {

    private final Path outer = new Path();
    private final Path inner = new Path();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Shader fillShader;
    private float borderWidth = 1f;
    private final float bevel;
    private final int fillTop;
    private final int fillBottom;
    private final int border;
    private final int innerLine;

    public BevelDrawable(float bevelPx, int fillTop, int fillBottom, int border, int innerLine) {
        this.bevel = bevelPx;
        this.fillTop = fillTop;
        this.fillBottom = fillBottom;
        this.border = border;
        this.innerLine = innerLine;
    }

    @Override
    protected void onBoundsChange(android.graphics.Rect bounds) {
        float w = bounds.width(), h = bounds.height();
        float b = Math.min(bevel, Math.min(w, h) / 4f);
        outer.rewind();
        outer.moveTo(b, 0);
        outer.lineTo(w, 0);
        outer.lineTo(w, h - b);
        outer.lineTo(w - b, h);
        outer.lineTo(0, h);
        outer.lineTo(0, b);
        outer.close();

        float i = b * 0.55f;
        inner.rewind();
        inner.moveTo(i, 0);
        inner.lineTo(w, 0);
        inner.lineTo(w, h - i);
        inner.lineTo(w - i, h);
        inner.lineTo(0, h);
        inner.lineTo(0, i);
        inner.close();

        fillShader = new LinearGradient(0, 0, 0, h, fillTop, fillBottom, Shader.TileMode.CLAMP);
        borderWidth = Math.max(1f, bevel * 0.07f);
    }

    @Override
    public void draw(Canvas canvas) {
        android.graphics.Rect r = getBounds();
        canvas.save();
        canvas.translate(r.left, r.top);

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(fillShader);
        canvas.drawPath(outer, paint);

        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(borderWidth);
        paint.setColor(border);
        canvas.drawPath(outer, paint);

        paint.setStrokeWidth(1f);
        paint.setColor(innerLine);
        canvas.drawPath(inner, paint);

        canvas.restore();
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
