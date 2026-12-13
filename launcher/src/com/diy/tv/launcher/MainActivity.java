package com.diy.tv.launcher;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * ZOUREN TV - Hextech carousel home screen.
 * Rotating wheel of frequently used apps, selected item shown in the hub,
 * "全部应用" opens the full app list.
 */
public class MainActivity extends Activity {

    private static final int BG = 0xFF010A13;
    private static final int GOLD = 0xFFC8AA6E;
    private static final int GOLD_BRIGHT = 0xFFF0E6D2;
    private static final int TEAL = 0xFF0AC8B9;
    private static final int TEXT = 0xFFF0E6D2;
    private static final int MUTED = 0xFF8C97A8;

    /** quick-access wheel priority: package -> label */
    private static final String[][] PRIORITY = {
            {"org.xbmc.kodi", "Kodi 直播"},
            {"com.ktcp.tvvideo", "云视听极光"},
            {"com.ktcp.svideo", "云视听极光极速版"},
            {"com.newtv.cboxtv", "央视频TV"},
            {"com.dangbeimarket", "当贝市场"},
            {"com.alphainventor.filemanager", "文件管理器"},
            {"com.droidlogic.tv.settings", "设置"},
            {"com.cpuid.cpu_z", "CPU-Z"},
            {"com.finalwire.aida64", "AIDA64"},
            {"org.xbmc.kodi", "Kodi"},
            {"com.lizongying.mytv0", "我的电视"},
    };
    private static final int MAX_WHEEL = 8;

    private final PackageManager pm() {
        return getPackageManager();
    }

    private float designW;

    private FrameLayout root;
    private HexBackgroundView bg;
    private CarouselView carousel;
    private FrameLayout overlay;
    private TextView timeView;
    private TextView dateView;
    private TextView memView;
    private TextView tempView;
    private TextView storageView;
    private TextView hints;
    private HubGlowView glow;

    private LinearLayout quickPanel;
    private final List<View> quickRows = new ArrayList<>();
    private TextView networkSub;

    private FrameLayout powerOverlay;
    private View powerCancel;
    private View powerConfirm;
    private View focusBeforePower;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.CHINA);
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("MM / dd  EEE", Locale.CHINA);
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            updateClock();
            updateStats();
            handler.postDelayed(this, 10_000L);
        }
    };

    private final List<AppEntry> allApps = new ArrayList<>();

    private static class AppEntry {
        final String label;
        final String pkg;
        final Bitmap icon;
        AppEntry(String label, String pkg, Bitmap icon) {
            this.label = label; this.pkg = pkg; this.icon = icon;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        hideSystemUi();
        designW = getResources().getDisplayMetrics().widthPixels / 1920f;

        root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        root.setClipChildren(false);
        bg = new HexBackgroundView(this);
        root.addView(bg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        buildTopBar();
        buildSideStats();

        // cheap ambient glow behind the hub (alpha animated on the compositor)
        glow = new HubGlowView(this);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(px(460), px(460));
        glp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        glp.topMargin = px(335);
        root.addView(glow, glp);

        carousel = new CarouselView(this);
        carousel.setListener(new CarouselView.Listener() {
            @Override public void onLaunch(CarouselView.Item item) {
                if (item.liveTv) {
                    startActivity(new Intent(MainActivity.this, LiveTvActivity.class));
                } else if (item.allApps) {
                    showAllApps();
                } else {
                    launch(item.pkg);
                }
            }
            @Override public void onOpenAll() {
                showAllApps();
            }
            @Override public void onRequestQuickPanel() {
                if (!quickRows.isEmpty()) quickRows.get(0).requestFocus();
            }
        });
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(px(1100), px(1100));
        clp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        clp.topMargin = px(15);
        root.addView(carousel, clp);
        carousel.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                if (focused) setHints(WHEEL_HINT);
            }
        });

        buildQuickPanel();

        hints = new TextView(this);
        hints.setText(WHEEL_HINT);
        hints.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(15));
        hints.setLetterSpacing(0.16f);
        hints.setTextColor(MUTED);
        hints.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.gravity = Gravity.BOTTOM;
        hlp.bottomMargin = px(86);
        root.addView(hints, hlp);

        TextView footer = new TextView(this);
        footer.setText("ORBIT TV  //  BUILD-07  //  HEXTECH CAROUSEL");
        footer.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(12));
        footer.setTypeface(Typeface.SERIF);
        footer.setLetterSpacing(0.3f);
        footer.setTextColor(0x55C8AA6E);
        footer.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.gravity = Gravity.BOTTOM;
        flp.bottomMargin = px(40);
        root.addView(footer, flp);

        buildPowerOverlay();

        setContentView(root);
        loadAppsAsync();
    }

    private static final String WHEEL_HINT =
            "◀ ▶ 轮转选择    ● 启动    ▼ 系统快捷    返回 全部应用";
    private static final String PANEL_HINT =
            "▲ ▼ 选择    ● 执行    ◀ 返回轮盘";

    private void setHints(String text) {
        if (hints != null) hints.setText(text);
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private void buildTopBar() {
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(px(60), px(42), px(60), 0);

        FrameLayout crest = new FrameLayout(this);
        crest.setBackground(new HexIconDrawable());
        TextView z = new TextView(this);
        z.setText("Z");
        z.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(26));
        z.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        z.setTextColor(GOLD_BRIGHT);
        z.setGravity(Gravity.CENTER);
        crest.addView(z, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        top.addView(crest, wrapMargins(0, 0, 18, 0));
        crest.getLayoutParams().width = px(56);
        crest.getLayoutParams().height = px(64);

        TextView logo = new TextView(this);
        logo.setText("ORBIT TV");
        logo.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(34));
        logo.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        logo.setTextColor(GOLD_BRIGHT);
        logo.setLetterSpacing(0.06f);
        logo.setShadowLayer(px(20), 0, 0, 0x59C8AA6E);
        top.addView(logo, wrap());
        logo.post(new Runnable() {
            @Override public void run() {
                logo.getPaint().setShader(new android.graphics.LinearGradient(0, 0, 0,
                        logo.getHeight(), 0xFFF5ECD8, 0xFFC8AA6E,
                        android.graphics.Shader.TileMode.CLAMP));
                logo.invalidate();
            }
        });

        TextView sub = new TextView(this);
        sub.setText("HEXTECH  CAROUSEL");
        sub.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(12));
        sub.setTextColor(0x99C8AA6E);
        sub.setLetterSpacing(0.34f);
        top.addView(sub, wrapMargins(16, 0, 0, 0));

        View spacer = new View(this);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView chip = statusTag("HEXTECH CORE ONLINE", 0xFF0AC8B9, 0x660AC8B9);
        top.addView(chip, wrapMargins(0, 0, 12, 0));
        TextView chip2 = statusTag("SYSTEM NOMINAL", GOLD, 0x99785A28);
        top.addView(chip2, wrapMargins(0, 0, 20, 0));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        timeView = new TextView(this);
        timeView.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(30));
        timeView.setTypeface(Typeface.SERIF);
        timeView.setTextColor(GOLD_BRIGHT);
        timeView.setGravity(Gravity.END);
        dateView = new TextView(this);
        dateView.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(13));
        dateView.setTextColor(MUTED);
        dateView.setLetterSpacing(0.1f);
        dateView.setGravity(Gravity.END);
        right.addView(timeView);
        right.addView(dateView);
        top.addView(right, wrap());
        updateClock();

        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        root.addView(top, tlp);
    }

    private TextView statusTag(String s, int color, int stroke) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(11));
        tv.setTextColor(color);
        tv.setLetterSpacing(0.18f);
        tv.setPadding(px(14), px(7), px(14), px(7));
        GradientDrawable bgd = new GradientDrawable();
        bgd.setCornerRadius(px(0));
        bgd.setColor(0xC0050E18);
        bgd.setStroke(px(1), stroke);
        tv.setBackground(bgd);
        return tv;
    }

    private void buildSideStats() {
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        LinearLayout tempBox = statBox("CORE TEMP", socTemp());
        tempView = (TextView) tempBox.getChildAt(1);
        side.addView(tempBox);
        LinearLayout memBox = statBox("MEMORY", memoryPct());
        memView = (TextView) memBox.getChildAt(1);
        side.addView(memBox);
        LinearLayout storeBox = statBox("STORAGE", storagePct());
        storageView = (TextView) storeBox.getChildAt(1);
        side.addView(storeBox);
        side.addView(statBox("BUILD", "07"));
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.gravity = Gravity.LEFT | Gravity.CENTER_VERTICAL;
        slp.leftMargin = px(60);
        root.addView(side, slp);
    }

    private LinearLayout statBox(String k, String v) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(18), px(12), px(18), px(12));
        GradientDrawable bgd = new GradientDrawable();
        bgd.setColor(0xB3050E18);
        bgd.setStroke(px(1), 0x80785A28);
        box.setBackground(bgd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                px(200), ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(14);
        box.setLayoutParams(lp);

        TextView kt = new TextView(this);
        kt.setText(k);
        kt.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(10));
        kt.setLetterSpacing(0.24f);
        kt.setTextColor(0xB30AC8B9);

        TextView vt = new TextView(this);
        vt.setText(v);
        vt.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(20));
        vt.setTypeface(Typeface.SERIF);
        vt.setTextColor(GOLD_BRIGHT);
        vt.setTag("mem");
        box.addView(kt);
        box.addView(vt);
        return box;
    }

    /** System-wide RAM utilization (4GB box memory). */
    private String memoryPct() {
        try {
            android.app.ActivityManager am = (android.app.ActivityManager)
                    getSystemService(ACTIVITY_SERVICE);
            android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            long used = mi.totalMem - mi.availMem;
            int pct = (int) (used * 100 / mi.totalMem);
            return pct + "%";
        } catch (Exception e) {
            return "--%";
        }
    }

    /** Real SoC temperature from Amlogic thermal zone (millidegrees). */
    private String socTemp() {
        try (java.io.BufferedReader r = new java.io.BufferedReader(
                new java.io.FileReader("/sys/class/thermal/thermal_zone0/temp"))) {
            String line = r.readLine();
            if (line != null) {
                int milli = Integer.parseInt(line.trim());
                return (milli / 1000) + "°C";
            }
        } catch (Exception ignored) {
        }
        return "--°C";
    }

    /** Storage usage of /data (the 25GB user area). */
    private String storagePct() {
        try {
            android.os.StatFs st = new android.os.StatFs("/data");
            long total = st.getTotalBytes();
            long avail = st.getAvailableBytes();
            if (total <= 0) return "--%";
            return (((total - avail) * 100) / total) + "%";
        } catch (Exception e) {
            return "--%";
        }
    }

    private void updateStats() {
        if (storageView != null) {
            String s = storagePct();
            storageView.setText(s);
            try {
                int v = Integer.parseInt(s.replace("%", "").trim());
                storageView.setTextColor(v >= 90 ? 0xFFFFB36B : GOLD_BRIGHT);
            } catch (Exception ignored) {
                storageView.setTextColor(GOLD_BRIGHT);
            }
        }
        if (tempView != null) {
            String t = socTemp();
            tempView.setText(t);
            try {
                int v = Integer.parseInt(t.replace("°C", "").trim());
                tempView.setTextColor(v >= 90 ? 0xFFFF5A5A : (v >= 80 ? 0xFFFFB36B : GOLD_BRIGHT));
            } catch (Exception ignored) {
                tempView.setTextColor(GOLD_BRIGHT);
            }
        }
        if (memView != null) {
            String m = memoryPct();
            memView.setText(m);
            try {
                int v = Integer.parseInt(m.replace("%", "").trim());
                memView.setTextColor(v >= 85 ? 0xFFFFB36B : GOLD_BRIGHT);
            } catch (Exception ignored) {
                memView.setTextColor(GOLD_BRIGHT);
            }
        }
        if (networkSub != null) {
            String ns = networkStatus();
            networkSub.setText(ns);
            networkSub.setTextColor(ns.startsWith("●") ? 0xCC0AC8B9 : MUTED);
        }
    }

    /* ================= system quick panel ================= */

    private void buildQuickPanel() {
        quickPanel = new LinearLayout(this);
        quickPanel.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText("SYSTEM // 系统快捷");
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(10));
        title.setLetterSpacing(0.3f);
        title.setTextColor(0x9EC8AA6E);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                px(272), ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = px(4);
        tlp.bottomMargin = px(6);
        quickPanel.addView(title, tlp);

        View line = new View(this);
        line.setBackgroundColor(0x33C8AA6E);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                px(272), Math.max(1, px(1)));
        llp.bottomMargin = px(12);
        quickPanel.addView(line, llp);

        addQuickItem("设", "设置", "系统设置", new Runnable() {
            @Override public void run() { openSettings(); }
        });
        networkSub = addQuickItem("网", "网络", networkStatus(), new Runnable() {
            @Override public void run() { openNetwork(); }
        });
        addQuickItem("投", "投屏", "无线显示", new Runnable() {
            @Override public void run() { openCast(); }
        });
        addQuickItem("电", "电源", "关机 / 重启", new Runnable() {
            @Override public void run() { showPowerDialog(); }
        });

        FrameLayout.LayoutParams qlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qlp.gravity = Gravity.RIGHT | Gravity.CENTER_VERTICAL;
        qlp.rightMargin = px(60);
        root.addView(quickPanel, qlp);
    }

    /** @return the subtitle TextView so the network row can refresh live */
    private TextView addQuickItem(String glyph, String name, String sub, final Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(14), px(12), px(16), px(12));
        row.setFocusable(true);
        row.setClickable(true);
        row.setDefaultFocusHighlightEnabled(false);
        row.setBackground(normalCard());
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                px(272), ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = px(12);
        row.setLayoutParams(rlp);

        FrameLayout iconBox = new FrameLayout(this);
        iconBox.setBackground(new HexIconDrawable());
        LinearLayout.LayoutParams ibp = new LinearLayout.LayoutParams(px(38), px(38));
        ibp.rightMargin = px(14);
        row.addView(iconBox, ibp);

        TextView g = new TextView(this);
        g.setText(glyph);
        g.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(18));
        g.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        g.setTextColor(TEAL);
        g.setGravity(Gravity.CENTER);
        iconBox.addView(g, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView nt = new TextView(this);
        nt.setText(name);
        nt.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(16));
        nt.setTextColor(GOLD_BRIGHT);
        nt.setLetterSpacing(0.06f);
        TextView st = new TextView(this);
        st.setText(sub);
        st.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(10));
        st.setTextColor(MUTED);
        st.setLetterSpacing(0.1f);
        texts.addView(nt);
        texts.addView(st);
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                v.setBackground(focused ? focusCard() : normalCard());
                v.animate().translationX(focused ? -px(8) : 0f).setDuration(180).start();
                if (focused) {
                    setHints(PANEL_HINT);
                    if (carousel != null) carousel.playPanelTick();
                }
            }
        });
        row.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN
                        && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    if (carousel != null) carousel.requestFocus();
                    return true;
                }
                return false;
            }
        });
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (carousel != null) carousel.playUiSelect();
                action.run();
            }
        });
        quickPanel.addView(row);
        quickRows.add(row);
        return st;
    }

    private android.graphics.drawable.Drawable normalCard() {
        return new BevelDrawable(px(12), 0xD30A1428, 0xD3050E18, 0x80785A28, 0x2E0AC8B9);
    }

    private android.graphics.drawable.Drawable focusCard() {
        return new BevelDrawable(px(12), 0xF0102A38, 0xF0060E1A, 0xFFF0E6D2, 0x660AC8B9);
    }

    private void openSettings() {
        Intent probe = pm().getLaunchIntentForPackage("com.droidlogic.tv.settings");
        if (probe != null) {
            probe.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(probe);
            return;
        }
        startSettingsIntent(new Intent(Settings.ACTION_SETTINGS));
    }

    private void openNetwork() {
        startSettingsIntent(new Intent(Settings.ACTION_WIFI_SETTINGS));
    }

    private void openCast() {
        Intent cast = new Intent("android.settings.CAST_SETTINGS");
        if (cast.resolveActivity(pm()) != null) {
            startSettingsIntent(cast);
            return;
        }
        Intent wireless = new Intent(Settings.ACTION_WIRELESS_SETTINGS);
        if (wireless.resolveActivity(pm()) != null) {
            startSettingsIntent(wireless);
        } else {
            Toast.makeText(this, "此设备未提供投屏设置", Toast.LENGTH_SHORT).show();
        }
    }

    private void startSettingsIntent(Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "打不开系统设置", Toast.LENGTH_SHORT).show();
        }
    }

    /** wlan0 / eth0 IPv4 address, shown in the quick panel. */
    private String networkStatus() {
        try {
            java.util.Enumeration<NetworkInterface> ifs = NetworkInterface.getNetworkInterfaces();
            String wired = null;
            while (ifs != null && ifs.hasMoreElements()) {
                NetworkInterface ni = ifs.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                String n = ni.getName();
                if (!n.startsWith("wlan") && !n.startsWith("eth")) continue;
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    InetAddress a = ia.getAddress();
                    if (a instanceof Inet4Address) {
                        String s = "● 已连接 · " + a.getHostAddress();
                        if (n.startsWith("eth")) wired = s;
                        else return s;
                    }
                }
            }
            if (wired != null) return wired;
        } catch (Exception ignored) {
        }
        return "○ 未连接";
    }

    /* ================= power confirm dialog ================= */

    private void buildPowerOverlay() {
        powerOverlay = new FrameLayout(this);
        powerOverlay.setBackgroundColor(0xCC010810);
        powerOverlay.setVisibility(View.GONE);
        powerOverlay.setClickable(true);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setPadding(px(38), px(38), px(38), px(30));
        panel.setBackground(new BevelDrawable(px(22), 0xF50A182A, 0xF5040A14,
                0x8CC8AA6E, 0x330AC8B9));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                px(520), ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.gravity = Gravity.CENTER;
        powerOverlay.addView(panel, plp);

        TextView title = new TextView(this);
        title.setText("POWER // 电源");
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(11));
        title.setLetterSpacing(0.3f);
        title.setTextColor(0xCC0AC8B9);
        panel.addView(title);

        TextView msg = new TextView(this);
        msg.setText("确认关闭 ORBIT TV？");
        msg.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(26));
        msg.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        msg.setTextColor(GOLD_BRIGHT);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = px(16);
        mlp.bottomMargin = px(26);
        panel.addView(msg, mlp);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.CENTER);
        powerCancel = powerButton("取消");
        powerConfirm = powerButton("确认关机");
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                px(150), ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.rightMargin = px(18);
        btns.addView(powerCancel, blp);
        btns.addView(powerConfirm, new LinearLayout.LayoutParams(
                px(150), ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(btns);

        TextView mh = new TextView(this);
        mh.setText("◀ ▶ 选择    ● 确认    返回 取消");
        mh.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(11));
        mh.setLetterSpacing(0.16f);
        mh.setTextColor(0xB38C97A8);
        LinearLayout.LayoutParams mhlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mhlp.topMargin = px(24);
        panel.addView(mh, mhlp);

        powerCancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hidePowerDialog(); }
        });
        powerConfirm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hidePowerDialog();
                powerOff();
            }
        });

        root.addView(powerOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private TextView powerButton(String text) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(15));
        b.setLetterSpacing(0.12f);
        b.setTextColor(MUTED);
        b.setGravity(Gravity.CENTER);
        b.setPadding(px(22), px(12), px(22), px(12));
        b.setFocusable(true);
        b.setClickable(true);
        b.setDefaultFocusHighlightEnabled(false);
        b.setBackground(normalButton());
        b.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                v.setBackground(focused ? focusButton() : normalButton());
                if (focused && carousel != null) carousel.playPanelTick();
            }
        });
        b.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int keyCode, KeyEvent event) {
                // keep focus inside the dialog
                return event.getAction() == KeyEvent.ACTION_DOWN
                        && (keyCode == KeyEvent.KEYCODE_DPAD_UP
                        || keyCode == KeyEvent.KEYCODE_DPAD_DOWN);
            }
        });
        return b;
    }

    private android.graphics.drawable.Drawable normalButton() {
        return new BevelDrawable(px(9), 0xCC0A1428, 0xCC050E18, 0x8C785A28, 0x260AC8B9);
    }

    private android.graphics.drawable.Drawable focusButton() {
        return new BevelDrawable(px(9), 0xF0102636, 0xF0060E1A, 0xFFF0E6D2, 0x660AC8B9);
    }

    private void showPowerDialog() {
        if (powerOverlay == null) return;
        focusBeforePower = getCurrentFocus();
        powerOverlay.setVisibility(View.VISIBLE);
        if (carousel != null) carousel.playUiPower();
        if (powerCancel != null) powerCancel.requestFocus();
    }

    private void hidePowerDialog() {
        if (powerOverlay == null) return;
        powerOverlay.setVisibility(View.GONE);
        if (carousel != null) carousel.playPanelTick();
        if (focusBeforePower != null) focusBeforePower.requestFocus();
        else if (carousel != null) carousel.requestFocus();
    }

    private void powerOff() {
        Toast.makeText(this, "正在关机…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "reboot -p"});
                    int code = p.waitFor();
                    if (code != 0) failPowerOff();
                } catch (Exception e) {
                    failPowerOff();
                }
            }
        }, "power-off").start();
    }

    private void failPowerOff() {
        handler.post(new Runnable() {
            @Override public void run() {
                Toast.makeText(MainActivity.this, "关机失败：需要 root 授权",
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private void startGlow() {
        if (glow != null) glow.startBreathing();
    }

    private void loadAppsAsync() {
        new Thread(new Runnable() {
            @Override public void run() {
                Intent intent = new Intent(Intent.ACTION_MAIN);
                intent.addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> ris = pm().queryIntentActivities(intent, 0);
                final List<AppEntry> found = new ArrayList<>();
                for (ResolveInfo ri : ris) {
                    if (ri.activityInfo == null) continue;
                    String pkg = ri.activityInfo.packageName;
                    if (pkg.equals(getPackageName())) continue;
                    CharSequence label = ri.loadLabel(pm());
                    Drawable d = ri.loadIcon(pm());
                    found.add(new AppEntry(label != null ? label.toString() : pkg, pkg, toBitmap(d)));
                }
                Collections.sort(found, new Comparator<AppEntry>() {
                    @Override public int compare(AppEntry a, AppEntry b) {
                        return a.label.compareToIgnoreCase(b.label);
                    }
                });
                handler.post(new Runnable() {
                    @Override public void run() {
                        allApps.clear();
                        allApps.addAll(found);
                        buildWheel();
                        if (overlay != null) {
                            buildOverlayList();
                        }
                    }
                });
            }
        }, "app-scan").start();
    }

    private Bitmap toBitmap(Drawable d) {
        if (d == null) return null;
        int size = 144;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        d.setBounds(0, 0, size, size);
        d.draw(c);
        return bmp;
    }

    private AppEntry findApp(String pkg) {
        for (AppEntry e : allApps) if (e.pkg.equals(pkg)) return e;
        return null;
    }

    private void buildWheel() {
        List<CarouselView.Item> items = new ArrayList<>();
        CarouselView.Item all = new CarouselView.Item("全部应用", null, null, "▦", true);
        all.type = "应用库";
        items.add(all);
        for (String[] p : PRIORITY) {
            if (items.size() >= MAX_WHEEL) break;
            AppEntry e = findApp(p[0]);
            if (e != null) {
                CarouselView.Item it = new CarouselView.Item(e.label, e.pkg, e.icon, null, false);
                it.type = typeFor(e.pkg);
                items.add(it);
            }
        }
        for (AppEntry e : allApps) {
            if (items.size() >= MAX_WHEEL) break;
            boolean dup = false;
            for (CarouselView.Item it : items) {
                if (e.pkg.equals(it.pkg)) { dup = true; break; }
            }
            if (!dup) {
                CarouselView.Item it = new CarouselView.Item(e.label, e.pkg, e.icon, null, false);
                it.type = typeFor(e.pkg);
                items.add(it);
            }
        }
        carousel.setItems(items);
        updateStats();
    }

    private String typeFor(String pkg) {
        if (pkg == null) return "应用库";
        switch (pkg) {
            case "org.xbmc.kodi": return "直播 · 卫视";
            case "com.ktcp.tvvideo":
            case "com.ktcp.svideo": return "点播 · 影视";
            case "com.newtv.cboxtv": return "直播 · 央视";
            case "com.dangbeimarket": return "应用市场";
            case "com.alphainventor.filemanager": return "工具 · 文件";
            case "com.cpuid.cpu_z":
            case "com.finalwire.aida64": return "工具 · 硬件";
            case "com.droidlogic.tv.settings": return "系统设置";
            default: return "应用";
        }
    }

    private void showAllApps() {
        if (overlay == null) {
            overlay = new FrameLayout(this);
            overlay.setBackgroundColor(0xF5010A13);
            LinearLayout panel = new LinearLayout(this);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setPadding(px(60), px(36), px(60), px(24));
            overlay.addView(panel, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            TextView title = new TextView(this);
            title.setText("全部应用");
            title.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(22));
            title.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
            title.setTextColor(GOLD_BRIGHT);
            title.setPadding(0, 0, 0, px(16));
            panel.addView(title);

            ScrollView sc = new ScrollView(this);
            sc.setClipChildren(false);
            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            list.setClipChildren(false);
            sc.addView(list);
            panel.addView(sc, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            overlay.setTag(list);
            root.addView(overlay, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            buildOverlayList();
        }
        overlay.setVisibility(View.VISIBLE);
        focusFirstRow();
    }

    /** Give the D-pad to the overlay list (it used to stay on the carousel). */
    private void focusFirstRow() {
        if (overlay == null) return;
        LinearLayout list = (LinearLayout) overlay.getTag();
        if (list != null && list.getChildCount() > 0) {
            list.getChildAt(0).requestFocus();
        } else {
            overlay.requestFocus();
        }
    }

    private void buildOverlayList() {
        if (overlay == null) return;
        LinearLayout list = (LinearLayout) overlay.getTag();
        if (list == null) return;
        list.removeAllViews();
        for (final AppEntry e : allApps) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(px(12), px(8), px(12), px(8));
            GradientDrawable bgd = new GradientDrawable();
            bgd.setColor(0xE60A1428);
            bgd.setStroke(px(1), 0xCC785A28);
            row.setBackground(bgd);
            row.setFocusable(true);
            row.setClickable(true);
            row.setDefaultFocusHighlightEnabled(false);
            row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean focused) {
                    GradientDrawable bg2 = new GradientDrawable();
                    bg2.setCornerRadius(px(8));
                    if (focused) {
                        bg2.setColor(0x33123A4E);
                        bg2.setStroke(px(2), GOLD);
                    } else {
                        bg2.setColor(0xE60A1428);
                        bg2.setStroke(px(1), 0xCC785A28);
                    }
                    v.setBackground(bg2);
                }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = px(8);
            row.setLayoutParams(rlp);

            FrameLayout iconBox = new FrameLayout(this);
            iconBox.setBackground(new HexIconDrawable());
            LinearLayout.LayoutParams ibp = new LinearLayout.LayoutParams(px(40), px(40));
            ibp.rightMargin = px(16);
            row.addView(iconBox, ibp);

            ImageView iv = new ImageView(this);
            if (e.icon != null) iv.setImageDrawable(new BitmapDrawable(getResources(), e.icon));
            iconBox.addView(iv, new FrameLayout.LayoutParams(px(24), px(24), Gravity.CENTER));

            TextView tv = new TextView(this);
            tv.setText(e.label);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(16));
            tv.setTextColor(TEXT);
            row.addView(tv);

            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    overlay.setVisibility(View.GONE);
                    carousel.requestFocus();
                    launch(e.pkg);
                }
            });
            list.addView(row);
        }
        // If the overlay is on screen, hand focus to the fresh list
        if (overlay.getVisibility() == View.VISIBLE && list.getChildCount() > 0) {
            list.getChildAt(0).requestFocus();
        }
    }

    private void launch(String pkg) {
        Intent i = pm().getLaunchIntentForPackage(pkg);
        if (i == null) {
            Toast.makeText(this, "打不开: " + pkg, Toast.LENGTH_SHORT).show();
            return;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (Exception ex) {
            Toast.makeText(this, "启动失败", Toast.LENGTH_SHORT).show();
        }
    }

    private void updateClock() {
        Date now = new Date();
        timeView.setText(timeFmt.format(now));
        dateView.setText(dateFmt.format(now));
    }

    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams wrapMargins(int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = wrap();
        lp.leftMargin = px(l);
        lp.topMargin = px(t);
        lp.rightMargin = px(r);
        lp.bottomMargin = px(b);
        return lp;
    }

    private int px(float designPx) {
        return Math.round(designPx * designW);
    }

    private boolean isQuickFocused() {
        View v = getCurrentFocus();
        while (v != null) {
            if (v == quickPanel) return true;
            android.view.ViewParent p = v.getParent();
            v = (p instanceof View) ? (View) p : null;
        }
        return false;
    }

    @Override
    public void onBackPressed() {
        if (powerOverlay != null && powerOverlay.getVisibility() == View.VISIBLE) {
            hidePowerDialog();
        } else if (overlay != null && overlay.getVisibility() == View.VISIBLE) {
            overlay.setVisibility(View.GONE);
            carousel.requestFocus();
        } else if (isQuickFocused()) {
            carousel.requestFocus();
        } else if (carousel != null && carousel.hasFocus()) {
            showAllApps();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN
                && event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (powerOverlay != null && powerOverlay.getVisibility() == View.VISIBLE) {
                hidePowerDialog();
                return true;
            }
            if (overlay != null && overlay.getVisibility() == View.VISIBLE) {
                overlay.setVisibility(View.GONE);
                carousel.requestFocus();
                return true;
            }
            if (isQuickFocused()) {
                carousel.requestFocus();
                return true;
            }
            if (carousel != null && carousel.hasFocus()) {
                showAllApps();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUi();
        updateClock();
        if (bg != null) bg.resume();
        if (carousel != null) {
            carousel.resume();
            carousel.requestFocus();
        }
        startGlow();
        updateStats();
        // Re-scan installed apps so installs/uninstalls show up without a full restart
        loadAppsAsync();
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, 10_000L);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (bg != null) bg.pause();
        if (carousel != null) carousel.pause();
        if (glow != null) glow.stopBreathing();
        handler.removeCallbacks(ticker);
    }
}
