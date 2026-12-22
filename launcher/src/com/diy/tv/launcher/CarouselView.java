package com.diy.tv.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

import java.util.ArrayList;
import java.util.List;

/**
 * Hextech carousel: physically rotating wheel of hexagon app nodes,
 * radar sweep, rune text ring, tick ring and pulsing hub.
 * Pure Canvas, one ambient animator + short rotation animators.
 */
public class CarouselView extends View {

    public static class Item {
        public final String label;
        public final String pkg;
        public final Bitmap icon;
        public final String glyph;
        public final boolean allApps;
        public final boolean liveTv;
        /** small type caption shown inside the hub, e.g. "直播 · 卫视" */
        public String type = "";
        public Item(String label, String pkg, Bitmap icon, String glyph, boolean allApps) {
            this(label, pkg, icon, glyph, allApps, false);
        }
        public Item(String label, String pkg, Bitmap icon, String glyph,
                    boolean allApps, boolean liveTv) {
            this.label = label; this.pkg = pkg; this.icon = icon;
            this.glyph = glyph; this.allApps = allApps; this.liveTv = liveTv;
        }
    }

    public interface Listener {
        void onLaunch(Item item);
        void onOpenAll();
        void onRequestQuickPanel();
        void onRequestIsland();
    }

    private static final float DESIGN = 1100f;
    private static final float R_ORBIT = 350f;
    private static final float NODE_SZ = 118f;
    private static final float NODE_SEL_SZ = 172f;
    private static final float HUB_SZ = 300f;

    private static final int GOLD = 0xFFC8AA6E;
    private static final int GOLD_BRIGHT = 0xFFF0E6D2;
    private static final int GOLD_DIM = 0xFF785A28;
    private static final int TEAL = 0xFF0AC8B9;
    private static final int MUTED = 0xFF8C97A8;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private android.graphics.DashPathEffect dashFx;
    private android.graphics.DashPathEffect dotFx;
    private Bitmap runeBmp;
    private float runeRadius;
    private final Paint runePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final List<Item> items = new ArrayList<>();
    private int selected = 0;
    private float rotationDeg = 0f;
    private float ambient = 0f;
    private float s = 1f;
    private float cx, cy;

    private ValueAnimator ambientAnimator;
    private ValueAnimator rotateAnimator;
    private ValueAnimator fxAnimator;
    private Listener listener;

    /** 0..1 one-shot gold sweep / burst ring over the selected node */
    private float sweepP = 1f;
    private float burstP = 1f;
    private final Path fxPath = new Path();
    private final Path fxSeg = new Path();
    private final android.graphics.PathMeasure fxMeasure = new android.graphics.PathMeasure();

    private SoundPool soundPool;
    private int sTick, sSelect, sLaunch, sPanel, sPower;
    private final Handler soundHandler = new Handler(Looper.getMainLooper());
    private volatile boolean soundsEnabled = true;
    private volatile boolean effectsEnabled = true;

    private final Typeface serif = Typeface.create(Typeface.SERIF, Typeface.BOLD);

    public CarouselView(Context c) {
        super(c);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setClickable(true);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        textPaint.setTypeface(Typeface.MONOSPACE);
        initSounds();
    }

    private void initSounds() {
        try {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            soundPool = new SoundPool.Builder()
                    .setMaxStreams(4)
                    .setAudioAttributes(attrs)
                    .build();
            sTick = loadSound("tick.wav");
            sSelect = loadSound("select.wav");
            sLaunch = loadSound("launch.wav");
            sPanel = loadSound("panel.wav");
            sPower = loadSound("power.wav");
        } catch (Exception ignored) {
        }
    }

    /** Copy asset to cache dir, then load by path (asset FD overload is awkward). */
    private int loadSound(String name) {
        try {
            java.io.File f = new java.io.File(getContext().getCacheDir(), name);
            if (!f.exists()) {
                try (java.io.InputStream in = getContext().getAssets().open(name);
                     java.io.FileOutputStream out = new java.io.FileOutputStream(f)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                    }
                }
            }
            return soundPool.load(f.getAbsolutePath(), 1);
        } catch (Exception e) {
            return 0;
        }
    }

    private void play(int id, float vol) {
        if (!soundsEnabled) return;
        if (soundPool == null || id == 0) return;
        try {
            soundPool.play(id, vol, vol, 1, 0, 1f);
        } catch (Exception ignored) {
        }
    }

    public void setUiSoundsEnabled(boolean on) {
        soundsEnabled = on;
    }

    public void setEffectsEnabled(boolean on) {
        effectsEnabled = on;
        if (!on && fxAnimator != null) fxAnimator.cancel();
    }

    public void setItems(List<Item> newItems) {
        items.clear();
        if (newItems != null) items.addAll(newItems);
        selected = 0;
        rotationDeg = 0f;
        sweepP = 1f;
        burstP = 1f;
        invalidate();
    }

    /* ---- sounds for the quick panel, driven by MainActivity ---- */
    public void playPanelTick() { play(sPanel, 0.5f); }
    public void playUiSelect() { play(sSelect, 0.5f); }
    public void playUiLaunch() { play(sLaunch, 0.6f); }
    public void playUiPower() { play(sPower, 0.55f); }

    public void setListener(Listener l) {
        listener = l;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        s = w / DESIGN;
        cx = w / 2f;
        cy = h / 2f;
        dashFx = new android.graphics.DashPathEffect(new float[]{d(10), d(16)}, 0);
        dotFx = new android.graphics.DashPathEffect(new float[]{d(2), d(14)}, 0);
        buildRuneBitmap();
    }

    /** Pre-render the rune text ring once (half-res is plenty for faint text). */
    private void buildRuneBitmap() {
        if (runeBmp != null) runeBmp.recycle();
        runeRadius = d(R_ORBIT + 58);
        int full = (int) (runeRadius * 2 + d(40));
        int half = Math.max(64, full / 2);
        runeBmp = Bitmap.createBitmap(half, half, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(runeBmp);
        c.scale(0.5f, 0.5f);
        float r = runeRadius;
        rect.set(full / 2f - r, full / 2f - r, full / 2f + r, full / 2f + r);
        Path p = new Path();
        p.addOval(rect, Path.Direction.CW);
        runePaint.setTextSize(d(15));
        runePaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.NORMAL));
        runePaint.setLetterSpacing(0.42f);
        runePaint.setColor(0x4DC8AA6E);
        runePaint.setStyle(Paint.Style.FILL);
        c.drawTextOnPath("HEXTECH · ORBIT TV · ARCANE POWER · CHANNEL 07 · ", p, 0, -d(6), runePaint);
    }

    private float d(float v) {
        return v * s;
    }

    /** On-demand ambient: animate for 2s after interaction, then freeze (CPU ~0). */
    public void kick() {
        if (!effectsEnabled) return;
        if (ambientAnimator != null && ambientAnimator.isRunning()) {
            ambientAnimator.cancel();
        }
        float from = ambient;
        float to = from + 2000f / 7000f; // two seconds of the 7s sweep cycle
        ambientAnimator = ValueAnimator.ofFloat(from, to);
        ambientAnimator.setDuration(2000);
        ambientAnimator.setInterpolator(new LinearInterpolator());
        ambientAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                ambient = (float) a.getAnimatedValue();
                postInvalidateDelayed(33);
            }
        });
        ambientAnimator.start();
    }

    public void resume() {
        postInvalidate();
    }

    public void pause() {
        if (ambientAnimator != null) ambientAnimator.cancel();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        kick();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (ambientAnimator != null) ambientAnimator.cancel();
        if (fxAnimator != null) fxAnimator.cancel();
        if (soundPool != null) {
            try { soundPool.release(); } catch (Exception ignored) { }
            soundPool = null;
        }
    }

    public void moveSelection(int dir) {
        int n = items.size();
        if (n == 0) return;
        selected = ((selected + dir) % n + n) % n;
        float target = rotationDeg - dir * (360f / n);
        if (rotateAnimator != null) rotateAnimator.cancel();
        rotateAnimator = ValueAnimator.ofFloat(rotationDeg, target);
        rotateAnimator.setDuration(320);
        rotateAnimator.setInterpolator(new DecelerateInterpolator());
        rotateAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                rotationDeg = (float) a.getAnimatedValue();
                postInvalidateOnAnimation();
            }
        });
        rotateAnimator.start();
        startFx();
        kick();
        play(sTick, 0.65f);
        soundHandler.postDelayed(new Runnable() {
            @Override public void run() { play(sSelect, 0.55f); }
        }, 150);
        invalidate();
    }

    public void activate() {
        if (items.isEmpty() || listener == null) return;
        play(sLaunch, 0.7f);
        Item it = items.get(selected);
        if (it.allApps) listener.onOpenAll();
        else listener.onLaunch(it);
    }

    /** One-shot 750ms FX over the selected node: gold sweep + burst hex. */
    private void startFx() {
        if (!effectsEnabled) return;
        if (fxAnimator != null) fxAnimator.cancel();
        sweepP = 0f;
        burstP = 0f;
        fxAnimator = ValueAnimator.ofFloat(0f, 1f);
        fxAnimator.setDuration(750);
        fxAnimator.setInterpolator(new DecelerateInterpolator());
        fxAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                sweepP = (float) a.getAnimatedValue();
                burstP = Math.min(1f, sweepP * 1.25f);
                postInvalidateOnAnimation();
            }
        });
        fxAnimator.start();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                moveSelection(-1);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (listener != null) listener.onRequestIsland();
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                moveSelection(1);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (listener != null) listener.onRequestQuickPanel();
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                activate();
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    private float toRad(float deg) {
        return (float) (deg * Math.PI / 180f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float elapsed = ambient * 7f;               // ambient animator is 7s
        float sweepDeg = ambient * 360f;
        float selP = (elapsed / 2.6f) % 1f;         // selected pulse: 2.6s
        float hubP = (elapsed / 3.4f) % 1f;         // hub pulse: 3.4s

        // rings (1:1 timings with carousel.html: 80s / 130s / 60s)
        drawCircle(canvas, R_ORBIT + 40, 0x40C8AA6E, 1.2f);
        drawCircle(canvas, R_ORBIT + 80, 0x380AC8B9, 1f);
        drawCircle(canvas, R_ORBIT + 120, 0x4C785A28, 1f);
        dashedCircle(canvas, R_ORBIT + 40, 0x380AC8B9, 1f, ambient * 31.5f, d(10));
        dottedCircle(canvas, R_ORBIT + 120, 0x260AC8B9, 1f, -ambient * 19.4f);

        // ticks (60s)
        drawTicks(canvas);

        // rune text ring (120s, reverse)
        drawRuneText(canvas);

        // radar sweep (7s)
        drawSweep(canvas, sweepDeg);

        // nodes
        drawNodes(canvas, selP);

        // hub
        drawHub(canvas, hubP);
    }

    private void drawCircle(Canvas c, float rDesign, int color, float widthDesign) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(widthDesign));
        paint.setShader(null);
        paint.setColor(color);
        c.drawCircle(cx, cy, d(rDesign), paint);
    }

    private void dashedCircle(Canvas c, float rDesign, int color, float w, float rot, float dash) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(w));
        paint.setColor(color);
        paint.setPathEffect(dashFx);
        rect.set(cx - d(rDesign), cy - d(rDesign), cx + d(rDesign), cy + d(rDesign));
        c.save();
        c.rotate(rot, cx, cy);
        c.drawOval(rect, paint);
        c.restore();
        paint.setPathEffect(null);
    }

    private void dottedCircle(Canvas c, float rDesign, int color, float w, float rot) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(w));
        paint.setColor(color);
        paint.setPathEffect(dotFx);
        rect.set(cx - d(rDesign), cy - d(rDesign), cx + d(rDesign), cy + d(rDesign));
        c.save();
        c.rotate(rot, cx, cy);
        c.drawOval(rect, paint);
        c.restore();
        paint.setPathEffect(null);
    }

    private void drawTicks(Canvas c) {
        paint.setStyle(Paint.Style.STROKE);
        c.save();
        c.rotate(ambient * 42f, cx, cy);
        for (int i = 0; i < 48; i++) {
            float deg = i * 7.5f;
            boolean big = (i % 6 == 0);
            paint.setStrokeWidth(d(1.4f));
            paint.setColor(big ? 0xBFF0E6D2 : 0x66C8AA6E);
            float a = toRad(deg - 90);
            float x1 = cx + (float) Math.cos(a) * d(R_ORBIT + 40);
            float y1 = cy + (float) Math.sin(a) * d(R_ORBIT + 40);
            float len = d(big ? 26 : 14);
            float x2 = cx + (float) Math.cos(a) * d(R_ORBIT + 40 + len);
            float y2 = cy + (float) Math.sin(a) * d(R_ORBIT + 40 + len);
            c.drawLine(x1, y1, x2, y2, paint);
        }
        c.restore();
    }

    private void drawRuneText(Canvas c) {
        if (runeBmp == null) return;
        float half = (runeRadius + d(20));
        c.save();
        c.rotate(-ambient * 21f, cx, cy);
        rect.set(cx - half, cy - half, cx + half, cy + half);
        c.drawBitmap(runeBmp, null, rect, paint);
        c.restore();
    }

    private void drawSweep(Canvas c, float sweepDeg) {
        float r = d(R_ORBIT + 120);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(60));
        paint.setShader(null);
        // trailing glow arc
        paint.setColor(0x140AC8B9);
        rect.set(cx - r, cy - r, cx + r, cy + r);
        c.drawArc(rect, sweepDeg - 26, 24, false, paint);
        // leading bright edge
        paint.setStrokeWidth(d(2f));
        paint.setColor(0x8C0AC8B9);
        c.drawArc(rect, sweepDeg - 2, 2, false, paint);
        paint.setStrokeWidth(d(1f));
        paint.setColor(0xB3F0E6D2);
        c.drawArc(rect, sweepDeg, 0.6f, false, paint);
    }

    private void drawNodes(Canvas c, float selP) {
        int n = items.size();
        for (int i = 0; i < n; i++) {
            float angle = -90f + (360f / n) * i + rotationDeg;
            float a = toRad(angle);
            float x = cx + (float) Math.cos(a) * d(R_ORBIT);
            float y = cy + (float) Math.sin(a) * d(R_ORBIT);
            boolean sel = (i == selected);
            drawNode(c, items.get(i), x, y, sel, selP);
        }
    }

    private void drawNode(Canvas c, Item item, float x, float y, boolean sel, float selP) {
        float size = d(sel ? NODE_SEL_SZ : NODE_SZ);
        float half = size / 2f;

        if (sel) {
            // expanding pulse rings (2.6s, like carousel.html)
            for (int k = 0; k < 2; k++) {
                float p = (selP + k * 0.5f) % 1f;
                float rr = half * (0.86f + 0.36f * p);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(d(2));
                paint.setShader(null);
                paint.setColor(((int) ((1f - p) * 0.8f * 255) << 24) | 0x0AC8B9);
                hexPath(x, y, rr);
                c.drawPath(path, paint);
            }
        }

        hexPath(x, y, half);

        // fill (solid colors - no per-frame shader allocation)
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(sel ? 0xFF0E2338 : 0xFF0C1A30);
        c.drawPath(path, paint);

        // border (+ breathing glow for selected)
        if (sel) {
            float breath = 0.5f + 0.5f * (float) Math.sin(selP * Math.PI * 2);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(12));
            paint.setColor(((int) (0x1A + 0x20 * breath) << 24) | 0x0AC8B9);
            c.drawPath(path, paint);
            paint.setStrokeWidth(d(4));
            paint.setColor(((int) (0x40 + 0x30 * breath) << 24) | 0xC8AA6E);
            c.drawPath(path, paint);
            paint.setStrokeWidth(d(2));
            paint.setColor(GOLD_BRIGHT);
            c.drawPath(path, paint);
        } else {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.5f));
            paint.setColor(0xCC785A28);
            c.drawPath(path, paint);
        }

        if (sel) {
            // outer double frame
            hexPath(x, y, half + d(11));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.5f));
            paint.setColor(0x8C0AC8B9);
            c.drawPath(path, paint);
        }

        // one-shot gold sweep travelling around the selected hex
        if (sel && sweepP < 1f) {
            hexPath(x, y, half - d(2));
            fxMeasure.setPath(path, false);
            float len = fxMeasure.getLength();
            float seg = len * 0.17f;
            float start = sweepP * (len + seg) - seg;
            float a0 = Math.max(0f, start);
            float a1 = Math.min(len, start + seg);
            if (a1 > a0) {
                fxSeg.reset();
                fxMeasure.getSegment(a0, a1, fxSeg, true);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(d(7));
                paint.setColor(0x3310E0D0);
                c.drawPath(fxSeg, paint);
                paint.setStrokeWidth(d(3));
                paint.setColor(0xF0F0E6D2);
                c.drawPath(fxSeg, paint);
                paint.setStrokeWidth(d(1.5f));
                paint.setColor(0xFFFFFFFF);
                c.drawPath(fxSeg, paint);
            }
        }

        // one-shot expanding hex burst
        if (sel && burstP < 1f) {
            float rr = half * (1.02f + 0.75f * burstP);
            hexPath(x, y, rr);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(2));
            paint.setColor((((int) ((1f - burstP) * 0.85f * 255)) << 24) | 0xF0E6D2);
            c.drawPath(path, paint);
        }

        // icon
        if (item.icon != null) {
            float isz = size * 0.44f;
            rect.set(x - isz / 2f, y - isz / 2f, x + isz / 2f, y + isz / 2f);
            c.drawBitmap(item.icon, null, rect, paint);
        } else if (item.glyph != null) {
            textPaint.setLetterSpacing(0f);
            textPaint.setTypeface(Typeface.MONOSPACE);
            textPaint.setTextSize(sel ? d(64) : d(42));
            textPaint.setColor(sel ? GOLD_BRIGHT : GOLD);
            textPaint.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float ty = y - (fm.ascent + fm.descent) / 2f;
            c.drawText(item.glyph, x, ty, textPaint);
        }

        // label under node
        textPaint.setLetterSpacing(sel ? 0.16f : 0.1f);
        textPaint.setTypeface(sel ? serif : Typeface.SANS_SERIF);
        textPaint.setTextSize(d(sel ? 17 : 13));
        textPaint.setColor(sel ? GOLD_BRIGHT : 0xFF9FB0C0);
        textPaint.setTextAlign(Paint.Align.CENTER);
        float ly = y + half + d(sel ? 34 : 26);
        c.drawText(item.label, x, ly, textPaint);
    }

    private void hexPath(float x, float y, float r) {
        path.reset();
        path.moveTo(x, y - r);
        path.lineTo(x + r * 0.866f, y - r * 0.5f);
        path.lineTo(x + r * 0.866f, y + r * 0.5f);
        path.lineTo(x, y + r);
        path.lineTo(x - r * 0.866f, y + r * 0.5f);
        path.lineTo(x - r * 0.866f, y - r * 0.5f);
        path.close();
    }

    private void drawHub(Canvas c, float hubP) {
        float breath = 0.5f + 0.5f * (float) Math.sin(hubP * Math.PI * 2);
        float half = d(HUB_SZ) / 2f;
        hexPath(cx, cy, half);

        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF0B1A2E);
        c.drawPath(path, paint);

        // pulsing outer hex (3.4s breathe)
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(8));
        paint.setColor((int) (0x12 + 0x22 * breath) << 24 | 0x0AC8B9);
        c.drawPath(path, paint);
        paint.setStrokeWidth(d(1.5f));
        paint.setColor(0xB3C8AA6E);
        c.drawPath(path, paint);

        // outer double frame around the hub (breathing)
        hexPath(cx, cy, half + d(14));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(1.5f));
        paint.setColor((((int) (0x40 + 0x38 * breath)) << 24) | 0x0AC8B9);
        c.drawPath(path, paint);

        Item it = items.isEmpty() ? null : items.get(selected);
        float iconY = cy - d(46);
        if (it != null) {
            if (it.icon != null) {
                float isz = d(96);
                rect.set(cx - isz / 2f, iconY - isz / 2f, cx + isz / 2f, iconY + isz / 2f);
                c.drawBitmap(it.icon, null, rect, paint);
            } else if (it.glyph != null) {
                textPaint.setLetterSpacing(0f);
                textPaint.setTypeface(Typeface.MONOSPACE);
                textPaint.setTextSize(d(62));
                textPaint.setColor(TEAL);
                textPaint.setTextAlign(Paint.Align.CENTER);
                Paint.FontMetrics fm = textPaint.getFontMetrics();
                c.drawText(it.glyph, cx, iconY - (fm.ascent + fm.descent) / 2f, textPaint);
            }

            textPaint.setTypeface(serif);
            textPaint.setLetterSpacing(0.1f);
            textPaint.setTextSize(d(22));
            textPaint.setColor(GOLD_BRIGHT);
            textPaint.setTextAlign(Paint.Align.CENTER);
            c.drawText(it.label, cx, cy + d(30), textPaint);

            textPaint.setTypeface(Typeface.SANS_SERIF);
            textPaint.setLetterSpacing(0.22f);
            textPaint.setTextSize(d(11));
            textPaint.setColor(0xC60AC8B9);
            c.drawText(it.type, cx, cy + d(60), textPaint);

            textPaint.setTypeface(Typeface.MONOSPACE);
            textPaint.setLetterSpacing(0.3f);
            textPaint.setTextSize(d(10));
            textPaint.setColor(0x9EC8AA6E);
            c.drawText("●  启 动", cx, cy + d(88), textPaint);
        }
    }
}
