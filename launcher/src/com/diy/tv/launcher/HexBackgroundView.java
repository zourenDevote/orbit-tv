package com.diy.tv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

import java.util.Random;

/**
 * Fully static hextech background (zero animation, zero CPU while idle):
 * gradient + glows + hex lattice + corner ornaments + static star specks
 * + faint energy lines. Drawn once into a cached bitmap.
 */
public class HexBackgroundView extends View {

    private final Paint bgPaint = new Paint();
    private final Paint glowTeal = new Paint();
    private final Paint glowGold = new Paint();
    private final Paint hexPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sparkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path hexPath = new Path();
    private final Path cornerPath = new Path();

    private Bitmap staticLayer;
    private Bitmap wallpaperBmp;
    private float u = 1f;

    public HexBackgroundView(Context c) {
        super(c);
        hexPaint.setStyle(Paint.Style.STROKE);
        hexPaint.setStrokeWidth(dp(1));
        hexPaint.setColor(0x1A0A7886);
        cornerPaint.setStyle(Paint.Style.STROKE);
        cornerPaint.setStrokeWidth(dp(1));
        cornerPaint.setColor(0x47C8AA6E);
        sparkPaint.setStyle(Paint.Style.FILL);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    /** Kept for API compatibility - background has no animation. */
    public void resume() { }

    public void pause() { }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        u = w / 1920f;
        bgPaint.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xFF0A1428, 0xFF060F1D, 0xFF010A13},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        glowTeal.setShader(new RadialGradient(w * 0.5f, h * 0.42f, w * 0.42f,
                new int[]{0x330397AB, 0x00010313}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        glowGold.setShader(new RadialGradient(w * 0.78f, h * 0.12f, w * 0.28f,
                new int[]{0x24C8AA6E, 0x00010313}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        buildHexGrid(w, h);
        buildCorners(w, h);
        rebuildStaticLayer(w, h);
    }

    private void buildHexGrid(int w, int h) {
        hexPath.rewind();
        float hw = 27 * u * 1.4f, hh = 31 * u * 1.4f;
        float stepX = hw * 2f, stepY = hh * 3f;
        for (int row = -1; row * stepY / 1.5f < h + stepY; row++) {
            float cy = row * (stepY / 2f) + hh;
            float offset = (row % 2 == 0) ? 0 : hw;
            for (float cx = offset; cx < w + stepX; cx += stepX) {
                float y = cy - hh;
                hexPath.moveTo(cx, y + hh);
                hexPath.lineTo(cx + hw / 2f, y);
                hexPath.lineTo(cx + hw * 1.5f, y);
                hexPath.lineTo(cx + hw * 2f, y + hh);
                hexPath.lineTo(cx + hw * 1.5f, y + hh * 2f);
                hexPath.lineTo(cx + hw / 2f, y + hh * 2f);
                hexPath.close();
            }
        }
    }

    private void buildCorners(int w, int h) {
        cornerPath.rewind();
        float in = 20 * u, size = 230 * u, inner = 60 * u;
        cornerPath.moveTo(in, in + size); cornerPath.lineTo(in, in); cornerPath.lineTo(in + size, in);
        cornerPath.moveTo(in, in + inner); cornerPath.lineTo(in, in); cornerPath.lineTo(in + inner, in);
        cornerPath.moveTo(w - in - size, in); cornerPath.lineTo(w - in, in); cornerPath.lineTo(w - in, in + size);
        cornerPath.moveTo(w - in - inner, in); cornerPath.lineTo(w - in, in); cornerPath.lineTo(w - in, in + inner);
        cornerPath.moveTo(in, h - in - size); cornerPath.lineTo(in, h - in); cornerPath.lineTo(in + size, h - in);
        cornerPath.moveTo(in, h - in - inner); cornerPath.lineTo(in, h - in); cornerPath.lineTo(in + inner, h - in);
        cornerPath.moveTo(w - in - size, h - in); cornerPath.lineTo(w - in, h - in); cornerPath.lineTo(w - in, h - in - size);
        cornerPath.moveTo(w - in - inner, h - in); cornerPath.lineTo(w - in, h - in); cornerPath.lineTo(w - in, h - in - inner);
    }

    /** Render everything once into a half-res bitmap; onDraw is a single blit. */
    private void rebuildStaticLayer(int w, int h) {
        if (w <= 0 || h <= 0) return;
        if (staticLayer != null) staticLayer.recycle();
        int bw = Math.max(1, w / 2), bh = Math.max(1, h / 2);
        staticLayer = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(staticLayer);
        c.scale(bw / (float) w, bh / (float) h);
        if (loadWallpaper()) {
            drawWallpaperCover(c, w, h);
            Paint scrim = new Paint();
            scrim.setColor(0x99040A14);
            c.drawRect(0, 0, w, h, scrim);
        } else {
            c.drawRect(0, 0, w, h, bgPaint);
            c.drawRect(0, 0, w, h, glowTeal);
            c.drawRect(0, 0, w, h, glowGold);
        }
        c.drawPath(hexPath, hexPaint);
        c.drawPath(cornerPath, cornerPaint);

        // static energy lines with a fixed faint shimmer segment
        float left = 60 * u, right = w - 60 * u;
        barPaint.setShader(null);
        barPaint.setStrokeWidth(2 * u);
        barPaint.setColor(0x1AC8AA6E);
        c.drawLine(left, 118 * u, right, 118 * u, barPaint);
        c.drawLine(left, h - 118 * u, right, h - 118 * u, barPaint);

        // static star specks (like frozen sparks)
        Random rnd = new Random(42);
        for (int i = 0; i < 70; i++) {
            float x = rnd.nextFloat() * w;
            float y = rnd.nextFloat() * h;
            float r = (0.8f + rnd.nextFloat() * 1.8f) * u;
            float a = 0.15f + rnd.nextFloat() * 0.5f;
            sparkPaint.setColor(rnd.nextInt(10) < 3 ? 0xFFC8AA6E : 0xFF0AC8B9);
            sparkPaint.setAlpha((int) (255 * a));
            c.drawCircle(x, y, r, sparkPaint);
        }
    }

    private boolean loadWallpaper() {
        if (wallpaperBmp != null) return true;
        java.io.File f = new java.io.File(getContext().getFilesDir(), "wallpaper.img");
        if (!f.exists()) return false;
        try {
            android.graphics.BitmapFactory.Options bounds = new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);
            int sample = 1;
            while ((bounds.outWidth / sample) > 2560 || (bounds.outHeight / sample) > 2560) sample *= 2;
            android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            wallpaperBmp = android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
            return wallpaperBmp != null;
        } catch (Exception e) {
            wallpaperBmp = null;
            return false;
        }
    }

    private void drawWallpaperCover(Canvas c, int w, int h) {
        int iw = wallpaperBmp.getWidth(), ih = wallpaperBmp.getHeight();
        if (iw <= 0 || ih <= 0) return;
        float scale = Math.max(w / (float) iw, h / (float) ih);
        float sw = w / scale, sh = h / scale;
        float sx = (iw - sw) / 2f, sy = (ih - sh) / 2f;
        android.graphics.Rect src = new android.graphics.Rect(
                (int) sx, (int) sy, (int) (sx + sw), (int) (sy + sh));
        android.graphics.Rect dst = new android.graphics.Rect(0, 0, w, h);
        Paint bp = new Paint(Paint.FILTER_BITMAP_FLAG);
        c.drawBitmap(wallpaperBmp, src, dst, bp);
    }

    /** Reload (or clear) the custom wallpaper uploaded from the phone page. */
    public void reloadWallpaper() {
        if (wallpaperBmp != null) {
            wallpaperBmp.recycle();
            wallpaperBmp = null;
        }
        if (staticLayer != null) {
            staticLayer.recycle();
            staticLayer = null;
        }
        invalidate();
    }

    private final Paint blitPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

    @Override
    protected void onDraw(Canvas canvas) {
        if (staticLayer == null || staticLayer.getWidth() != getWidth() / 2) {
            rebuildStaticLayer(getWidth(), getHeight());
        }
        android.graphics.Rect dst = new android.graphics.Rect(0, 0, getWidth(), getHeight());
        canvas.drawBitmap(staticLayer, null, dst, blitPaint);
    }
}
