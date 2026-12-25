package com.diy.tv.warm;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.io.File;

/**
 * Warm cream background: sunrise glow + soft hills, baked once into a bitmap.
 * If the user uploaded a wallpaper from the phone page it is drawn cover-style
 * with a light warm scrim so the UI stays readable.
 */
public class WarmBackgroundView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap layer;
    private Bitmap wallpaper;
    private boolean wallpaperChecked = false;

    public WarmBackgroundView(Context c) {
        super(c);
        paint.setFilterBitmap(true);
    }

    /** Kept for API compatibility - background has no animation. */
    public void resume() { }

    public void pause() { }

    public void reloadWallpaper() {
        loadWallpaper();
        rebuild();
        invalidate();
    }

    private void loadWallpaper() {
        wallpaperChecked = true;
        File f = new File(getContext().getFilesDir(), "wallpaper.img");
        wallpaper = f.exists() ? BitmapFactory.decodeFile(f.getAbsolutePath()) : null;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (!wallpaperChecked) loadWallpaper();
        rebuild();
    }

    private void rebuild() {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
        Canvas c = new Canvas(b);

        if (wallpaper != null) {
            float scale = Math.max((float) w / wallpaper.getWidth(), (float) h / wallpaper.getHeight());
            float dw = wallpaper.getWidth() * scale, dh = wallpaper.getHeight() * scale;
            c.save();
            c.translate((w - dw) / 2f, (h - dh) / 2f);
            c.drawBitmap(wallpaper, new Rect(0, 0, wallpaper.getWidth(), wallpaper.getHeight()),
                    new RectF(0, 0, dw, dh), paint);
            c.restore();
            c.drawColor(0x59FFF4E4); // light warm scrim
        } else {
            Paint p = new Paint();
            p.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{0xFFFFF9EF, 0xFFFFEFD9, 0xFFFFE2C4},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);

            float sx = w * 0.86f, sy = h * 0.02f, sr = w * 0.34f;
            Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
            glow.setShader(new RadialGradient(sx, sy, sr,
                    new int[]{0xA6FFD06E, 0x40FFD06E, 0x00FFD06E},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(sx, sy, sr, glow);

            float br = w * 0.42f;
            Paint glow2 = new Paint(Paint.ANTI_ALIAS_FLAG);
            glow2.setShader(new RadialGradient(0, h, br,
                    new int[]{0x6BFFA678, 0x00FFA678},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(0, h, br, glow2);

            Paint hill1 = new Paint(Paint.ANTI_ALIAS_FLAG);
            hill1.setColor(0x8CFFD9B2);
            Path p1 = new Path();
            p1.moveTo(0, h * 0.80f);
            p1.cubicTo(w * 0.14f, h * 0.72f, w * 0.25f, h * 0.84f, w * 0.40f, h * 0.80f);
            p1.cubicTo(w * 0.54f, h * 0.76f, w * 0.66f, h * 0.70f, w * 0.81f, h * 0.77f);
            p1.cubicTo(w * 0.90f, h * 0.80f, w * 0.96f, h * 0.79f, w, h * 0.76f);
            p1.lineTo(w, h); p1.lineTo(0, h); p1.close();
            c.drawPath(p1, hill1);

            Paint hill2 = new Paint(Paint.ANTI_ALIAS_FLAG);
            hill2.setColor(0x80FFCBA0);
            Path p2 = new Path();
            p2.moveTo(0, h * 0.90f);
            p2.cubicTo(w * 0.18f, h * 0.85f, w * 0.32f, h * 0.94f, w * 0.45f, h * 0.90f);
            p2.cubicTo(w * 0.60f, h * 0.86f, w * 0.74f, h * 0.81f, w * 0.87f, h * 0.88f);
            p2.cubicTo(w * 0.93f, h * 0.91f, w * 0.97f, h * 0.89f, w, h * 0.87f);
            p2.lineTo(w, h); p2.lineTo(0, h); p2.close();
            c.drawPath(p2, hill2);
        }
        layer = b;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (layer != null) canvas.drawBitmap(layer, 0, 0, null);
        else canvas.drawColor(0xFFFFF8EE);
    }
}
