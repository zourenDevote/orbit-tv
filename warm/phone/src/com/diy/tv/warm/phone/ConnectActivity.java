package com.diy.tv.warm.phone;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ConnectActivity extends Activity {

    static final Pattern URL_FIND = Pattern.compile("http://[^\\s<>\"']+");
    static final Pattern URL_VALID = Pattern.compile(
            "^http://(\\d{1,3}\\.){3}\\d{1,3}:\\d{1,5}/[a-z0-9]{8,64}/?$");

    private static final int REQ_SCAN = 11;
    private static final int REQ_CAM = 12;

    private static final int C_BG = 0xFFFFF8EE;
    private static final int C_GOLD = 0xFFFF7A1A;
    private static final int C_GOLD_B = 0xFF3E2B1E;
    private static final int C_TEAL = 0xFFE85D11;
    private static final int C_TEXT = 0xFF6B5240;
    private static final int C_MUTED = 0xFF9A8574;

    private EditText urlInput;
    private boolean shouldAutoConnect = false;

    static String extractUrl(String text) {
        if (text == null) return null;
        Matcher m = URL_FIND.matcher(text);
        if (!m.find()) return null;
        String u = m.group();
        while (u.length() > 0 && ".,;)]}>\"'".indexOf(u.charAt(u.length() - 1)) >= 0) {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }

    static String normalizeUrl(String raw) {
        if (raw == null) return null;
        String u = raw.trim();
        if (!URL_VALID.matcher(u).matches()) return null;
        if (!u.endsWith("/")) u = u + "/";
        return u;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window w = getWindow();
        w.setStatusBarColor(C_BG);
        w.setNavigationBarColor(C_BG);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        setContentView(buildUi());

        SharedPreferences sp = getSharedPreferences("conn", MODE_PRIVATE);
        String saved = sp.getString("url", "");
        if (urlInput != null && saved != null) urlInput.setText(saved);
        handleIntent(getIntent());
        if (shouldAutoConnect) {
            urlInput.post(new Runnable() {
                @Override public void run() { connect(); }
            });
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
        if (shouldAutoConnect) connect();
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            String url = extractUrl(text);
            if (url != null) {
                if (urlInput != null) urlInput.setText(url);
                shouldAutoConnect = true;
            }
        }
        Uri intentUrl = intent.getData();
        if (intentUrl != null) {
            String url = extractUrl(intentUrl.toString());
            if (url != null) {
                if (urlInput != null) urlInput.setText(url);
                shouldAutoConnect = true;
            }
        }
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(C_BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(48), dp(24), dp(24));

        FrameLayout crestBox = new FrameLayout(this);
        GradientDrawable crestBg = new GradientDrawable();
        crestBg.setShape(GradientDrawable.OVAL);
        crestBg.setColor(0xFFFFFFFF);
        crestBox.setBackground(crestBg);
        TextView crest = new TextView(this);
        crest.setText("☀");
        crest.setTextSize(TypedValue.COMPLEX_UNIT_SP, 32);
        crest.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        crest.setTextColor(0xFFFF9A2E);
        crest.setGravity(Gravity.CENTER);
        crestBox.addView(crest, new FrameLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        root.addView(crestBox, new LinearLayout.LayoutParams(dp(76), dp(76)));

        TextView title = new TextView(this);
        title.setText("暖阳 TV 遥控");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        title.setTextColor(C_GOLD_B);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(16);
        root.addView(title, tlp);

        TextView sub = new TextView(this);
        sub.setText("用手机遥控客厅电视");
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        sub.setTextColor(C_MUTED);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        root.addView(sub, slp);

        TextView steps = new TextView(this);
        steps.setText("① 电视上打开「手机遥控」\n"
                + "② 用「扫一扫」扫描电视上的二维码\n"
                + "③ 或粘贴电视上显示的完整地址\n"
                + "手机与电视需连接同一个 Wi-Fi");
        steps.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        steps.setTextColor(C_TEXT);
        steps.setLineSpacing(dp(6), 1f);
        steps.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable card = new GradientDrawable();
        card.setColor(0xFFFFFFFF);
        card.setStroke(dp(1), 0x33B48C64);
        card.setCornerRadius(dp(14));
        steps.setBackground(card);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stlp.topMargin = dp(22);
        root.addView(steps, stlp);

        urlInput = new EditText(this);
        urlInput.setHint("http://192.168.1.100:8790/abcd1234/");
        urlInput.setHintTextColor(0x669A8574);
        urlInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        urlInput.setTextColor(C_TEAL);
        urlInput.setTypeface(Typeface.MONOSPACE);
        urlInput.setSingleLine(true);
        urlInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        urlInput.setPadding(dp(14), dp(14), dp(14), dp(14));
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(0xFFFFFFFF);
        inputBg.setStroke(dp(1), 0x66FF9650);
        inputBg.setCornerRadius(dp(12));
        urlInput.setBackground(inputBg);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = dp(14);
        root.addView(urlInput, ilp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(12);
        root.addView(row, rlp);

        TextView scanBtn = makeButton("扫一扫", true);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b1.rightMargin = dp(6);
        row.addView(scanBtn, b1);

        TextView pasteBtn = makeButton("粘贴地址", false);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b2.leftMargin = dp(6);
        row.addView(pasteBtn, b2);

        TextView connectBtn = makeButton("连接电视", true);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12);
        root.addView(connectBtn, clp);

        TextView foot = new TextView(this);
        foot.setText("连接后可遥控方向键、打开应用、上传壁纸和更新频道");
        foot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        foot.setTextColor(C_MUTED);
        foot.setGravity(Gravity.CENTER);
        foot.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        flp.topMargin = dp(18);
        root.addView(foot, flp);

        scanBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startScan(); }
        });
        pasteBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pasteUrl(); }
        });
        connectBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { connect(); }
        });

        scroll.addView(root, new ScrollView.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private TextView makeButton(String text, boolean primary) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(10), dp(13), dp(10), dp(13));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(13));
        if (primary) {
            g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0xFFFF9838, 0xFFFF6A0A});
            g.setCornerRadius(dp(13));
            b.setTextColor(0xFFFFFFFF);
        } else {
            g.setColor(0xFFFFFFFF);
            g.setStroke(dp(1), 0x33B48C64);
            b.setTextColor(C_GOLD_B);
        }
        b.setBackground(g);
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    private void startScan() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAM);
        } else {
            startActivityForResult(new Intent(this, ScanActivity.class), REQ_SCAN);
        }
    }

    private void pasteUrl() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null
                && cm.getPrimaryClip().getItemCount() > 0) {
            ClipData.Item item = cm.getPrimaryClip().getItemAt(0);
            CharSequence cs = item.coerceToText(this);
            String url = extractUrl(cs != null ? cs.toString() : null);
            if (url != null) {
                urlInput.setText(url);
                toast("已粘贴地址");
                return;
            }
        }
        toast("剪贴板里没有电视控制地址");
    }

    private void connect() {
        String url = normalizeUrl(urlInput.getText() != null ? urlInput.getText().toString() : "");
        if (url == null) {
            toast("地址格式不对，应类似 http://192.168.1.100:8790/abcd1234/");
            return;
        }
        getSharedPreferences("conn", MODE_PRIVATE).edit().putString("url", url).apply();
        Intent i = new Intent(this, RemoteActivity.class);
        i.putExtra("url", url);
        startActivity(i);
        finish();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SCAN && resultCode == RESULT_OK && data != null) {
            String url = data.getStringExtra("url");
            if (url != null) {
                urlInput.setText(url);
                connect();
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_CAM) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startActivityForResult(new Intent(this, ScanActivity.class), REQ_SCAN);
            } else {
                toast("需要相机权限才能扫码，可手动粘贴地址");
            }
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static class HexCrestDrawable extends Drawable {
        private final float size;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Path innerPath = new Path();

        HexCrestDrawable(float size) {
            this.size = size;
            fill.setStyle(Paint.Style.FILL);
            fill.setShader(new android.graphics.RadialGradient(size * 0.5f, size * 0.3f, size * 0.72f,
                    new int[]{0xFF12405A, 0xFF04101C}, new float[]{0f, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(size * 0.035f);
            stroke.setColor(0xFFC8AA6E);
            inner.setStyle(Paint.Style.STROKE);
            inner.setStrokeWidth(size * 0.018f);
            inner.setColor(0xAA0AC8B9);
        }

        @Override
        protected void onBoundsChange(android.graphics.Rect b) {
            path.rewind();
            innerPath.rewind();
            float cx = b.exactCenterX(), cy = b.exactCenterY();
            float r = Math.min(b.width(), b.height()) * 0.48f;
            buildHex(path, cx, cy, r);
            buildHex(innerPath, cx, cy, r * 0.8f);
        }

        private void buildHex(Path p, float cx, float cy, float r) {
            for (int i = 0; i < 6; i++) {
                double a = Math.toRadians(-90 + i * 60);
                float x = cx + (float) Math.cos(a) * r;
                float y = cy + (float) Math.sin(a) * r;
                if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
            }
            p.close();
        }

        @Override
        public void draw(Canvas canvas) {
            canvas.drawPath(path, fill);
            canvas.drawPath(path, stroke);
            canvas.drawPath(innerPath, inner);
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter colorFilter) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
