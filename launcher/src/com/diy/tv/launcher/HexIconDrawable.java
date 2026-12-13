package com.diy.tv.launcher;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Hexagonal icon frame with teal glow fill and gold border.
 */
public class HexIconDrawable extends Drawable {

    private final Path hex = new Path();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    @Override
    protected void onBoundsChange(android.graphics.Rect bounds) {
        float w = bounds.width(), h = bounds.height();
        hex.rewind();
        hex.moveTo(w * 0.5f, 0);
        hex.lineTo(w, h * 0.25f);
        hex.lineTo(w, h * 0.75f);
        hex.lineTo(w * 0.5f, h);
        hex.lineTo(0, h * 0.75f);
        hex.lineTo(0, h * 0.25f);
        hex.close();
        paint.setShader(new RadialGradient(w * 0.5f, h * 0.28f, w * 0.72f,
                new int[]{0x400AC8B9, 0xF5010A13}, new float[]{0f, 1f},
                Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(Canvas canvas) {
        android.graphics.Rect r = getBounds();
        canvas.save();
        canvas.translate(r.left, r.top);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setShader(new RadialGradient(r.width() * 0.5f, r.height() * 0.28f,
                Math.max(r.width(), r.height()) * 0.72f,
                new int[]{0x400AC8B9, 0xF5010A13}, new float[]{0f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawPath(hex, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, r.width() * 0.025f));
        paint.setColor(0xFF785A28);
        canvas.drawPath(hex, paint);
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
