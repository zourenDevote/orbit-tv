package com.diy.tv.warm.phone;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Camera;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class ScanActivity extends Activity implements SurfaceHolder.Callback {

    private SurfaceView surface;
    private Camera camera;
    private Camera.Size previewSize;
    private final AtomicBoolean decoding = new AtomicBoolean(false);
    private ExecutorService exec;
    private volatile boolean finished = false;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(0xFF000000);
        getWindow().setNavigationBarColor(0xFF000000);
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            toast("需要相机权限才能扫码");
            finish();
            return;
        }
        exec = Executors.newSingleThreadExecutor();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        surface = new SurfaceView(this);
        root.addView(surface, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        surface.getHolder().addCallback(this);

        root.addView(new ScanOverlay(this), new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        TextView hint = new TextView(this);
        hint.setText("对准电视上的二维码");
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        hint.setTextColor(0xFFFFF6EA);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(16), dp(11), dp(16), dp(11));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xD93E2B1E);
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), 0x66FF9650);
        hint.setBackground(bg);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        hlp.bottomMargin = dp(40);
        root.addView(hint, hlp);

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (surface != null && surface.getHolder().getSurface() != null
                && surface.getHolder().getSurface().isValid() && camera == null) {
            openCamera(surface.getHolder());
        }
    }

    @Override
    protected void onPause() {
        releaseCamera();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        finished = true;
        releaseCamera();
        if (exec != null) exec.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        openCamera(holder);
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        if (camera != null) {
            try {
                camera.stopPreview();
                camera.setPreviewDisplay(holder);
                startPreview();
            } catch (Exception e) {
                // keep the previous preview if the surface is not ready yet
            }
        }
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        releaseCamera();
    }

    private void openCamera(SurfaceHolder holder) {
        if (camera != null || finished) return;
        try {
            camera = Camera.open();
        } catch (Exception e) {
            camera = null;
            toast("无法打开相机，请返回手动输入地址");
            finish();
            return;
        }
        try {
            Camera.Parameters p = camera.getParameters();
            List<Camera.Size> sizes = p.getSupportedPreviewSizes();
            Camera.Size best = null;
            if (sizes != null) {
                for (Camera.Size s : sizes) {
                    if (s.width < 480) continue;
                    if (best == null) { best = s; continue; }
                    int d1 = Math.abs(s.width - 960);
                    int d2 = Math.abs(best.width - 960);
                    if (d1 < d2) best = s;
                }
            }
            if (best == null && sizes != null && !sizes.isEmpty()) best = sizes.get(0);
            previewSize = best;
            if (best != null) p.setPreviewSize(best.width, best.height);
            List<String> focus = p.getSupportedFocusModes();
            if (focus != null && focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO)) {
                p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
            }
            camera.setParameters(p);
            camera.setDisplayOrientation(90);
            camera.setPreviewDisplay(holder);
            startPreview();
        } catch (Exception e) {
            releaseCamera();
            toast("相机初始化失败，请返回手动输入地址");
            finish();
        }
    }

    private void startPreview() {
        if (camera == null || previewSize == null) return;
        final int w = previewSize.width, h = previewSize.height;
        final int bufSize = w * h * 3 / 2;
        try {
            camera.setPreviewCallbackWithBuffer(new Camera.PreviewCallback() {
                @Override
                public void onPreviewFrame(final byte[] data, Camera cam) {
                    if (data == null) return;
                    if (decoding.get() || finished) {
                        cam.addCallbackBuffer(data);
                        return;
                    }
                    decoding.set(true);
                    final byte[] copy = data.clone();
                    cam.addCallbackBuffer(data);
                    try {
                        exec.execute(new Runnable() {
                            @Override public void run() {
                                Result r = null;
                                try {
                                    PlanarYUVLuminanceSource src =
                                            new PlanarYUVLuminanceSource(copy, w, h, 0, 0, w, h, false);
                                    BinaryBitmap bmp = new BinaryBitmap(new HybridBinarizer(src));
                                    Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
                                    hints.put(DecodeHintType.POSSIBLE_FORMATS,
                                            Collections.singletonList(BarcodeFormat.QR_CODE));
                                    hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
                                    r = new MultiFormatReader().decode(bmp, hints);
                                } catch (Exception ignored) {
                                }
                                decoding.set(false);
                                if (r != null) {
                                    final String url = ConnectActivity.extractUrl(r.getText());
                                    if (url != null) {
                                        ui.post(new Runnable() {
                                            @Override public void run() { done(url); }
                                        });
                                    }
                                }
                            }
                        });
                    } catch (Exception e) {
                        decoding.set(false);
                    }
                }
            });
            camera.addCallbackBuffer(new byte[bufSize]);
            camera.startPreview();
        } catch (Exception e) {
            toast("相机预览失败，请返回手动输入地址");
            finish();
        }
    }

    private void done(String url) {
        if (finished) return;
        finished = true;
        Intent out = new Intent();
        out.putExtra("url", url);
        setResult(RESULT_OK, out);
        finish();
    }

    private void releaseCamera() {
        if (camera != null) {
            try {
                camera.stopPreview();
            } catch (Exception ignored) {
            }
            try {
                camera.setPreviewCallbackWithBuffer(null);
            } catch (Exception ignored) {
            }
            try {
                camera.release();
            } catch (Exception ignored) {
            }
            camera = null;
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static class ScanOverlay extends View {
        private final Paint corner = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;

        ScanOverlay(Context c) {
            super(c);
            density = c.getResources().getDisplayMetrics().density;
            corner.setColor(0xFFFF7A1A);
            corner.setStyle(Paint.Style.STROKE);
            corner.setStrokeWidth(4f * density);
            corner.setStrokeCap(Paint.Cap.ROUND);
            border.setColor(0x66FF7A1A);
            border.setStyle(Paint.Style.STROKE);
            border.setStrokeWidth(1f * density);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            float side = Math.min(w, h) * 0.62f;
            float left = (w - side) / 2f, top = (h - side) / 2f;
            float right = left + side, bottom = top + side;
            float len = side * 0.16f;
            canvas.drawRect(left, top, right, bottom, border);
            canvas.drawLine(left, top + len, left, top, corner);
            canvas.drawLine(left, top, left + len, top, corner);
            canvas.drawLine(right - len, top, right, top, corner);
            canvas.drawLine(right, top, right, top + len, corner);
            canvas.drawLine(left, bottom - len, left, bottom, corner);
            canvas.drawLine(left, bottom, left + len, bottom, corner);
            canvas.drawLine(right - len, bottom, right, bottom, corner);
            canvas.drawLine(right, bottom, right, bottom - len, corner);
        }
    }
}
