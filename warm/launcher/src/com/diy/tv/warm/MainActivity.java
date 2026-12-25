package com.diy.tv.warm;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 暖阳 TV - warm, simple home screen made for parents.
 * 6-tile grid (看电视 / 看剧 / 更多应用 / 手机遥控 / 设置 / 电源),
 * big clock + weather + now-playing pill, warm screensaver, phone control.
 */
public class MainActivity extends Activity {

    private static final int BROWN = 0xFF3E2B1E;
    private static final int BROWN2 = 0xFF6B5240;
    private static final int MUTED = 0xFF9A8574;
    private static final int ORANGE = 0xFFFF7A1A;
    private static final int ORANGE_D = 0xFFE85D11;
    private static final int YELLOW = 0xFFFFC53D;
    private static final int RED = 0xFFD94A3D;
    private static final int GREEN = 0xFF3F9E6A;
    private static final int CREAM = 0xFFFFF8EE;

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
    private static final String PREFS_UI = "ui_prefs";
    private static final String PREFS_WHEEL = "wheel_cfg";

    private final PackageManager pm() {
        return getPackageManager();
    }

    private float designW;

    private FrameLayout root;
    private FrameLayout homeLayer;
    private FrameLayout overlayHost;
    private WarmBackgroundView bg;
    private WarmSounds sounds;
    private WarmSaverView saver;

    /* top bar */
    private LinearLayout playingPill;
    private TextView pillTri;
    private TextView pillText;
    private TextView greetView, clockView, dateView, weatherView;
    private TextView hints;
    private TextView saverBtn;

    /* tiles */
    private final List<Tile> tiles = new ArrayList<>();
    private int selectedTile = 0;

    /* overlays */
    private FrameLayout overlay;          // all apps
    private LinearLayout overlayGrid;
    private FrameLayout powerOverlay;
    private View powerCancel, powerConfirm;
    private View focusBeforePower;
    private FrameLayout phoneOverlay;
    private ImageView phoneQrView;
    private TextView phoneUrlView, phoneStatusView;
    private View phoneRotateBtn;
    private View focusBeforePhone;
    private FrameLayout mediaOverlay;
    private TextView mediaTitleView, mediaArtistView, mediaTimeView, mediaTotalView, mediaToggleBtn;
    private ProgressBar mediaProgressBar;
    private TextView mediaChipsView;

    /* media / weather state */
    private volatile boolean mediaFetching = false;
    private volatile String mediaTitle = "未在播放";
    private volatile String mediaArtist = "暖阳 TV";
    private volatile float mediaProgress = 0f;
    private volatile boolean mediaPlaying = false;
    private volatile boolean mediaHas = false;
    private volatile int mediaPlayerId = -1;
    private volatile String mediaTime = "--:--";
    private volatile String mediaTotal = "--:--";
    private volatile String weatherLabel = "--°C";
    private volatile long weatherAt = 0L;
    private volatile double weatherLat = 39.9042;
    private volatile double weatherLon = 116.4074;
    private volatile String weatherCity = "";
    private volatile boolean weatherAuto = true;
    private volatile long weatherIpAt = 0L;

    private volatile boolean isForeground = false;
    private volatile String lastLaunchedPkg;
    private volatile String keyEventDev;
    private volatile List<AppEntry> appsSnapshot = Collections.emptyList();
    private volatile Set<String> wheelPkgs = Collections.emptySet();
    private volatile List<String> wheelOrderList = Collections.emptyList();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.CHINA);
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("M月d日 EEEE", Locale.CHINA);
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            updateClock();
            updateIslandStatus();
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

    private static class Tile {
        View view;
        View iconWrap;
        ImageView icon;
        WarmIconDrawable drawable;
        TextView name, sub;
        GradientDrawable normalBg, focusBg, iconNormal, iconFocus;
        int hue;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        hideSystemUi();
        designW = getResources().getDisplayMetrics().widthPixels / 1920f;
        SharedPreferences uiPrefs = getSharedPreferences(PREFS_UI, MODE_PRIVATE);
        if ("manual".equals(uiPrefs.getString("weather_mode", "auto"))) {
            weatherAuto = false;
            weatherCity = uiPrefs.getString("weather_city", "北京");
            weatherLat = uiPrefs.getFloat("weather_lat", 39.9042f);
            weatherLon = uiPrefs.getFloat("weather_lon", 116.4074f);
        } else {
            weatherAuto = true;
            weatherCity = uiPrefs.getString("weather_auto_city", "");
            weatherLat = uiPrefs.getFloat("weather_auto_lat", 39.9042f);
            weatherLon = uiPrefs.getFloat("weather_auto_lon", 116.4074f);
        }
        weatherLabel = weatherDisplay(null);

        root = new FrameLayout(this);
        root.setBackgroundColor(CREAM);
        root.setClipChildren(false);

        bg = new WarmBackgroundView(this);
        root.addView(bg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        sounds = new WarmSounds(this);

        homeLayer = new FrameLayout(this);
        root.addView(homeLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        overlayHost = new FrameLayout(this);
        root.addView(overlayHost, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        buildHome();

        buildPowerOverlay();
        buildPhoneOverlay();
        buildMediaOverlay();

        saver = new WarmSaverView(this);
        saver.setVisibility(View.GONE);
        saver.setOnWake(new Runnable() {
            @Override public void run() { hideSaver(); }
        });
        root.addView(saver, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        phoneServer = PhoneServer.start(this);
        applyPrefs();

        setContentView(root);
        loadAppsAsync();
    }

    /* ================= design helpers ================= */

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private float px(float v) { return Math.round(v * designW); }

    private GradientDrawable round(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(px(radius));
        return g;
    }

    private GradientDrawable roundStroke(int color, float radius, float stroke, int strokeColor) {
        GradientDrawable g = round(color, radius);
        g.setStroke(Math.max(1, Math.round(px(stroke))), strokeColor);
        return g;
    }

    private GradientDrawable grad(int top, int bottom, float radius) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        g.setCornerRadius(px(radius));
        return g;
    }

    private GradientDrawable gradStroke(int top, int bottom, float radius, float stroke, int strokeColor) {
        GradientDrawable g = grad(top, bottom, radius);
        g.setStroke(Math.max(1, Math.round(px(stroke))), strokeColor);
        return g;
    }

    private GradientDrawable circle(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    private TextView textView(String s, float size, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size));
        tv.setTextColor(color);
        tv.setIncludeFontPadding(false);
        if (bold) tv.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        return tv;
    }

    /* ================= home screen ================= */

    private static final String HOME_HINT = "◀ ▶ ▲ ▼ 选择    确定 打开    返回 全部应用";

    private void buildHome() {
        buildTopBar();
        buildTiles();

        hints = textView(HOME_HINT, 20, MUTED, false);
        hints.setLetterSpacing(0.04f);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.LEFT | Gravity.BOTTOM);
        hlp.leftMargin = Math.round(px(56));
        hlp.bottomMargin = Math.round(px(26));
        homeLayer.addView(hints, hlp);

        // screensaver entry, bottom-right
        saverBtn = textView("屏保", 24, BROWN2, true);
        saverBtn.setSingleLine(true);
        saverBtn.setGravity(Gravity.CENTER_VERTICAL);
        saverBtn.setPadding(Math.round(px(24)), 0, Math.round(px(28)), 0);
        saverBtn.setBackground(roundStroke(0xBFFFFFFF, 999, 2, 0x40FF9A50));
        final WarmIconDrawable moon = new WarmIconDrawable(WarmIconDrawable.MOON, ORANGE_D);
        moon.setBounds(0, 0, Math.round(px(28)), Math.round(px(28)));
        saverBtn.setCompoundDrawables(moon, null, null, null);
        saverBtn.setCompoundDrawablePadding(Math.round(px(8)));
        saverBtn.setFocusable(true);
        saverBtn.setClickable(true);
        saverBtn.setDefaultFocusHighlightEnabled(false);
        saverBtn.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                saverBtn.setBackground(focused
                        ? gradStroke(0xFFFF8E2E, 0xFFFF6A0A, 999, 5, YELLOW)
                        : roundStroke(0xBFFFFFFF, 999, 2, 0x40FF9A50));
                moon.setColor(focused ? 0xFFFFFFFF : ORANGE_D);
                saverBtn.setTextColor(focused ? 0xFFFFFFFF : BROWN2);
                saverBtn.animate().scaleX(focused ? 1.05f : 1f).scaleY(focused ? 1.05f : 1f)
                        .setDuration(140).start();
                if (focused && sounds != null) sounds.playTick();
            }
        });
        saverBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (sounds != null) sounds.playSelect();
                showSaver();
            }
        });
        FrameLayout.LayoutParams sbp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(px(56)),
                Gravity.RIGHT | Gravity.BOTTOM);
        sbp.rightMargin = Math.round(px(56));
        sbp.bottomMargin = Math.round(px(20));
        homeLayer.addView(saverBtn, sbp);
    }

    private void buildTopBar() {
        FrameLayout top = new FrameLayout(this);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = Math.round(px(72));
        tlp.rightMargin = Math.round(px(72));
        tlp.topMargin = Math.round(px(34));
        tlp.height = Math.round(px(152));
        homeLayer.addView(top, tlp);

        // brand
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.HORIZONTAL);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout logoBox = new FrameLayout(this);
        logoBox.setBackground(circle(0xFFFFFFFF));
        ImageView logoIcon = new ImageView(this);
        logoIcon.setImageDrawable(new WarmIconDrawable(WarmIconDrawable.SUN, 0xFFFF9A2E));
        logoBox.addView(logoIcon, new FrameLayout.LayoutParams(
                Math.round(px(62)), Math.round(px(62)), Gravity.CENTER));
        brand.addView(logoBox, new LinearLayout.LayoutParams(Math.round(px(88)), Math.round(px(88))));
        TextView brandName = textView("暖阳 TV", 42, BROWN, true);
        brandName.setLetterSpacing(0.04f);
        LinearLayout.LayoutParams bnlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bnlp.leftMargin = Math.round(px(20));
        brand.addView(brandName, bnlp);
        top.addView(brand, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.LEFT | Gravity.CENTER_VERTICAL));

        // clock / date / weather
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        greetView = textView("", 26, BROWN2, true);
        greetView.setGravity(Gravity.END);
        greetView.setLetterSpacing(0.06f);
        clockView = textView("20:30", 76, BROWN, true);
        clockView.setGravity(Gravity.END);
        LinearLayout dl = new LinearLayout(this);
        dl.setOrientation(LinearLayout.HORIZONTAL);
        dl.setGravity(Gravity.CENTER_VERTICAL);
        dateView = textView("", 26, BROWN2, false);
        dl.addView(dateView);
        weatherView = textView("--°C", 26, BROWN, true);
        weatherView.setSingleLine(true);
        weatherView.setGravity(Gravity.CENTER_VERTICAL);
        weatherView.setPadding(Math.round(px(16)), Math.round(px(4)),
                Math.round(px(18)), Math.round(px(4)));
        weatherView.setBackground(round(0xBFFFFFFF, 999));
        WarmIconDrawable wxIcon = new WarmIconDrawable(WarmIconDrawable.SUN, 0xFFFFB02E);
        wxIcon.setBounds(0, 0, Math.round(px(28)), Math.round(px(28)));
        weatherView.setCompoundDrawables(wxIcon, null, null, null);
        weatherView.setCompoundDrawablePadding(Math.round(px(8)));
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.leftMargin = Math.round(px(16));
        dl.addView(weatherView, wlp);
        right.addView(greetView);
        right.addView(clockView);
        right.addView(dl);
        top.addView(right, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.RIGHT | Gravity.CENTER_VERTICAL));

        // now-playing pill (the warm "island")
        playingPill = new LinearLayout(this);
        playingPill.setOrientation(LinearLayout.HORIZONTAL);
        playingPill.setGravity(Gravity.CENTER_VERTICAL);
        playingPill.setPadding(Math.round(px(28)), 0, Math.round(px(28)), 0);
        playingPill.setBackground(pillBackground(false));
        playingPill.setFocusable(true);
        playingPill.setClickable(true);
        playingPill.setDefaultFocusHighlightEnabled(false);
        pillTri = textView("▶", 22, ORANGE, true);
        LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ptlp.rightMargin = Math.round(px(12));
        playingPill.addView(pillTri, ptlp);
        pillText = textView("正在播放", 26, BROWN, true);
        pillText.setSingleLine(true);
        playingPill.addView(pillText);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(px(62)),
                Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        plp.topMargin = Math.round(px(10));
        top.addView(playingPill, plp);
        playingPill.setVisibility(View.GONE);
        playingPill.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                playingPill.setBackground(pillBackground(focused));
                pillText.setTextColor(focused ? 0xFFFFFFFF : BROWN);
                pillTri.setTextColor(focused ? 0xFFFFFFFF : ORANGE);
                playingPill.animate().scaleX(focused ? 1.05f : 1f).scaleY(focused ? 1.05f : 1f)
                        .setDuration(150).start();
                if (focused && sounds != null) sounds.playTick();
            }
        });
        playingPill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (mediaHas) showMediaOverlay();
                else Toast.makeText(MainActivity.this, "未在播放", Toast.LENGTH_SHORT).show();
            }
        });
        updateClock();
    }

    private Drawable pillBackground(boolean focused) {
        if (focused) {
            return gradStroke(0xFFFF8E2E, 0xFFFF6A0A, 999, 5, YELLOW);
        }
        return roundStroke(0xDBFFFFFF, 999, 2, 0x4DFF7A1A);
    }

    private void buildTiles() {
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setGravity(Gravity.CENTER_HORIZONTAL);

        Tile t0 = makeTile(WarmIconDrawable.TV, 0xFFFF7A1A, 0xFFFFF0DC, "看电视", "CCTV · 卫视直播", false,
                new Runnable() { @Override public void run() { launchKodi(); } });
        Tile t1 = makeTile(WarmIconDrawable.FILM, 0xFFE85D3D, 0xFFFFE9E2, "看剧", "电视剧 · 电影 · 综艺", false,
                new Runnable() { @Override public void run() { launchVideo(); } });
        Tile t2 = makeTile(WarmIconDrawable.GRID, 0xFFD9941A, 0xFFFFF4DA, "更多应用", "全部电视应用", false,
                new Runnable() { @Override public void run() { showAllApps(); } });
        Tile t3 = makeTile(WarmIconDrawable.PHONE, 0xFF3F9E6A, 0xFFE9F5EE, "手机遥控", "手机扫码", false,
                new Runnable() { @Override public void run() { showPhoneLink(); } });
        Tile t4 = makeTile(WarmIconDrawable.GEAR, 0xFFB07A45, 0xFFF7EBDC, "设置", "系统设置", false,
                new Runnable() { @Override public void run() { openSettings(); } });
        Tile t5 = makeTile(WarmIconDrawable.POWER, 0xFFD94A3D, 0xFFFFE9E5, "电源", "关机 / 重启", true,
                new Runnable() { @Override public void run() { showPowerDialog(); } });

        addRowTile(row1, t0, 40);
        addRowTile(row1, t1, 40);
        addRowTile(row1, t2, 0);
        addRowTile(row2, t3, 40);
        addRowTile(row2, t4, 40);
        addRowTile(row2, t5, 0);
        grid.addView(row1, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams r2lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2lp.topMargin = Math.round(px(34));
        grid.addView(row2, r2lp);

        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        glp.topMargin = Math.round(px(250));
        homeLayer.addView(grid, glp);
    }

    private void addRowTile(LinearLayout row, Tile t, int rightMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                Math.round(px(412)), Math.round(px(316)));
        if (rightMargin > 0) lp.rightMargin = Math.round(px(rightMargin));
        row.addView(t.view, lp);
    }

    private Tile makeTile(final int iconType, final int hue, final int tint,
                          String label, String sub, final boolean dangerFocus, final Runnable action) {
        final Tile t = new Tile();
        t.hue = hue;
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setGravity(Gravity.CENTER);
        view.setFocusable(true);
        view.setClickable(true);
        view.setDefaultFocusHighlightEnabled(false);
        t.view = view;
        t.normalBg = round(0xFFFFFDF9, 36);
        t.focusBg = dangerFocus
                ? gradStroke(0xFFE46255, 0xFFD94A3D, 36, 8, YELLOW)
                : gradStroke(0xFFFF9838, 0xFFFF6A0A, 36, 8, YELLOW);
        view.setBackground(t.normalBg);

        FrameLayout iconWrap = new FrameLayout(this);
        t.iconNormal = circle(tint);
        t.iconFocus = circle(0x3DFFFFFF);
        iconWrap.setBackground(t.iconNormal);
        t.iconWrap = iconWrap;
        ImageView icon = new ImageView(this);
        t.drawable = new WarmIconDrawable(iconType, hue);
        icon.setImageDrawable(t.drawable);
        t.icon = icon;
        iconWrap.addView(icon, new FrameLayout.LayoutParams(
                Math.round(px(78)), Math.round(px(78)), Gravity.CENTER));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                Math.round(px(132)), Math.round(px(132)));
        ilp.bottomMargin = Math.round(px(4));
        view.addView(iconWrap, ilp);

        t.name = textView(label, 46, BROWN, true);
        t.name.setGravity(Gravity.CENTER);
        t.name.setLetterSpacing(0.04f);
        view.addView(t.name);

        t.sub = textView(sub, 22, MUTED, true);
        t.sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Math.round(px(6));
        view.addView(t.sub, slp);

        view.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                applyTileFocus(t, focused);
                if (focused) {
                    int idx = tiles.indexOf(t);
                    if (idx >= 0) selectedTile = idx;
                    if (sounds != null) sounds.playTick();
                }
            }
        });
        view.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (sounds != null) sounds.playSelect();
                action.run();
            }
        });
        tiles.add(t);
        return t;
    }

    private void applyTileFocus(Tile t, boolean focused) {
        t.view.setBackground(focused ? t.focusBg : t.normalBg);
        t.iconWrap.setBackground(focused ? t.iconFocus : t.iconNormal);
        t.drawable.setColor(focused ? 0xFFFFFFFF : t.hue);
        t.name.setTextColor(focused ? 0xFFFFFFFF : BROWN);
        t.sub.setTextColor(focused ? 0xE6FFFFFF : MUTED);
        t.view.animate().scaleX(focused ? 1.045f : 1f).scaleY(focused ? 1.045f : 1f)
                .setDuration(150).start();
    }

    private void focusHome() {
        if (tiles.isEmpty()) return;
        int i = Math.max(0, Math.min(selectedTile, tiles.size() - 1));
        tiles.get(i).view.requestFocus();
    }

    private void setHomeFocusable(boolean on) {
        for (Tile t : tiles) t.view.setFocusable(on);
        if (playingPill != null) playingPill.setFocusable(on);
        if (saverBtn != null) saverBtn.setFocusable(on);
    }

    /* ================= actions ================= */

    private void launchKodi() {
        launchFirst("org.xbmc.kodi");
    }

    private void launchVideo() {
        launchFirst("com.ktcp.svideo", "com.ktcp.tvvideo", "com.newtv.cboxtv");
    }

    private void launchFirst(String... pkgs) {
        for (String p : pkgs) {
            if (pm().getLaunchIntentForPackage(p) != null) {
                launch(p);
                return;
            }
        }
        Toast.makeText(this, "还没有安装，可在当贝市场下载", Toast.LENGTH_LONG).show();
    }

    private void launch(String pkg) {
        Intent i = pm().getLaunchIntentForPackage(pkg);
        if (i == null) {
            Toast.makeText(this, "打不开: " + pkg, Toast.LENGTH_SHORT).show();
            return;
        }
        lastLaunchedPkg = pkg;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            if (sounds != null) sounds.playLaunch();
            startActivity(i);
        } catch (Exception ex) {
            Toast.makeText(this, "启动失败", Toast.LENGTH_SHORT).show();
        }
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

    /** wlan0 / eth0 IPv4 address. */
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
                        String s = "已连接 · " + a.getHostAddress();
                        if (n.startsWith("eth")) wired = s;
                        else return s;
                    }
                }
            }
            if (wired != null) return wired;
        } catch (Exception ignored) {
        }
        return "未连接";
    }

    /* ================= clock / weather / status ================= */

    private void updateClock() {
        Date now = new Date();
        if (clockView != null) clockView.setText(timeFmt.format(now));
        if (dateView != null) {
            String lunar = LunarUtil.forTime(now.getTime());
            dateView.setText(dateFmt.format(now) + (lunar.isEmpty() ? "" : " · " + lunar));
        }
        if (greetView != null) greetView.setText(greeting());
    }

    private String greeting() {
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        if (h < 5) return "夜深了";
        if (h < 11) return "早上好";
        if (h < 13) return "中午好";
        if (h < 18) return "下午好";
        return "晚上好";
    }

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

    private String volumePct() {
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            return (max > 0 ? cur * 100 / max : 0) + "%";
        } catch (Exception e) {
            return "--%";
        }
    }

    private void updateIslandStatus() {
        String temp = socTemp();
        if (weatherView != null) weatherView.setText(weatherLabel);
        if (mediaChipsView != null) {
            mediaChipsView.setText(weatherLabel + "  ·  核心温度 " + temp + "  ·  音量 " + volumePct());
        }
        if (saver != null) saver.setStatus(weatherLabel, temp);
    }

    /* ================= island / screensaver / media ================= */

    private final Runnable saverIdleRunnable = new Runnable() {
        @Override public void run() {
            if (!isForeground || saverOpen()) return;
            if (!prefBool("saver", true)) return;
            if (phoneOverlay != null && phoneOverlay.getVisibility() == View.VISIBLE) return;
            if (powerOverlay != null && powerOverlay.getVisibility() == View.VISIBLE) return;
            if (mediaOverlay != null && mediaOverlay.getVisibility() == View.VISIBLE) return;
            if (overlay != null && overlay.getVisibility() == View.VISIBLE) return;
            if (playingPill != null && playingPill.hasFocus()) return;
            showSaver();
        }
    };

    private final Runnable mediaPoll = new Runnable() {
        @Override public void run() {
            fetchMedia();
            handler.postDelayed(this, 5000L);
        }
    };

    private final Runnable weatherRunnable = new Runnable() {
        @Override public void run() {
            fetchWeather();
            handler.postDelayed(this, 30 * 60 * 1000L);
        }
    };

    private void resetIdleTimer() {
        handler.removeCallbacks(saverIdleRunnable);
        if (!isForeground || saverOpen()) return;
        if (!prefBool("saver", true)) return;
        handler.postDelayed(saverIdleRunnable, 120_000L);
    }

    private boolean saverOpen() {
        return saver != null && saver.getVisibility() == View.VISIBLE;
    }

    private void showSaver() {
        if (saver == null || saverOpen()) return;
        setHomeFocusable(false);
        saver.setMedia(mediaTitle, mediaArtist, mediaProgress, mediaPlaying, mediaHas,
                mediaTime, mediaTotal);
        saver.setStatus(weatherLabel, socTemp());
        saver.setVisibility(View.VISIBLE);
        saver.requestFocus();
        saver.onShown();
        handler.removeCallbacks(saverIdleRunnable);
        if (sounds != null) sounds.playSelect();
    }

    private void hideSaver() {
        if (!saverOpen()) return;
        saver.onHidden();
        saver.setVisibility(View.GONE);
        setHomeFocusable(true);
        focusHome();
        resetIdleTimer();
    }

    private void applyMediaToViews() {
        if (playingPill != null) {
            boolean show = mediaHas && prefBool("island", true);
            playingPill.setVisibility(show ? View.VISIBLE : View.GONE);
            pillText.setText("正在播放 · " + mediaTitle);
        }
        if (saver != null && saverOpen()) {
            saver.setMedia(mediaTitle, mediaArtist, mediaProgress, mediaPlaying, mediaHas,
                    mediaTime, mediaTotal);
        }
        if (mediaOverlay != null && mediaOverlay.getVisibility() == View.VISIBLE) {
            updateMediaOverlay();
        }
        updateIslandStatus();
    }

    private JSONObject kodiRpc(String method, JSONObject params) {
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection)
                    new java.net.URL("http://127.0.0.1:8080/jsonrpc").openConnection();
            c.setConnectTimeout(300);
            c.setReadTimeout(700);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            JSONObject req = new JSONObject();
            req.put("jsonrpc", "2.0");
            req.put("method", method);
            req.put("id", 1);
            if (params != null) req.put("params", params);
            java.io.OutputStream os = c.getOutputStream();
            os.write(req.toString().getBytes("UTF-8"));
            os.close();
            if (c.getResponseCode() != 200) {
                c.disconnect();
                return null;
            }
            java.io.InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            c.disconnect();
            return new JSONObject(new String(bo.toByteArray(), "UTF-8"));
        } catch (Exception e) {
            return null;
        }
    }

    private void fetchMedia() {
        if (mediaFetching) return;
        mediaFetching = true;
        new Thread(new Runnable() {
            @Override public void run() {
                boolean has = false;
                String title = "未在播放", artist = "暖阳 TV";
                float prog = 0f;
                boolean playing = false;
                int pid = -1;
                String tm = "--:--", tt = "--:--";
                try {
                    JSONObject resp = kodiRpc("Player.GetActivePlayers", null);
                    JSONArray players = resp != null ? resp.optJSONArray("result") : null;
                    if (players != null && players.length() > 0) {
                        JSONObject first = players.optJSONObject(0);
                        if (first != null) {
                            pid = first.optInt("playerid", 0);
                            JSONObject ip = new JSONObject();
                            ip.put("playerid", pid);
                            ip.put("properties", new JSONArray()
                                    .put("title").put("artist").put("showtitle").put("label"));
                            JSONObject itemResp = kodiRpc("Player.GetItem", ip);
                            JSONObject itemRes = itemResp != null ? itemResp.optJSONObject("result") : null;
                            JSONObject item = itemRes != null ? itemRes.optJSONObject("item") : null;
                            if (item != null) {
                                String t = item.optString("title", "");
                                if (t.isEmpty()) t = item.optString("label", "");
                                String a = item.optString("artist", "");
                                if (a.isEmpty()) a = item.optString("showtitle", "");
                                if (a.isEmpty()) a = "Kodi";
                                title = t.isEmpty() ? "正在播放" : t;
                                artist = a;
                            }
                            JSONObject pp = new JSONObject();
                            pp.put("playerid", pid);
                            pp.put("properties", new JSONArray()
                                    .put("percentage").put("time").put("totaltime").put("speed"));
                            JSONObject propResp = kodiRpc("Player.GetProperties", pp);
                            JSONObject props = propResp != null ? propResp.optJSONObject("result") : null;
                            if (props != null) {
                                prog = (float) (props.optDouble("percentage", 0.0) / 100.0);
                                playing = props.optInt("speed", 1) != 0;
                                tm = fmtSeconds(props.optJSONObject("time"));
                                tt = fmtSeconds(props.optJSONObject("totaltime"));
                            }
                        }
                        has = true;
                    }
                } catch (Exception ignored) {
                }
                mediaHas = has;
                mediaTitle = title;
                mediaArtist = artist;
                mediaProgress = prog;
                mediaPlaying = playing;
                mediaPlayerId = pid;
                mediaTime = tm;
                mediaTotal = tt;
                mediaFetching = false;
                handler.post(new Runnable() {
                    @Override public void run() { applyMediaToViews(); }
                });
            }
        }, "media-poll").start();
    }

    private static String fmtSeconds(JSONObject t) {
        if (t == null) return "--:--";
        int h = t.optInt("hours", 0), m = t.optInt("minutes", 0), sec = t.optInt("seconds", 0);
        if (h > 0) return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.ROOT, "%d:%02d", m, sec);
    }

    private void mediaAction(final String action) {
        if (!mediaHas || mediaPlayerId < 0) {
            Toast.makeText(this, "未在播放", Toast.LENGTH_SHORT).show();
            return;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    if ("toggle".equals(action)) {
                        JSONObject params = new JSONObject();
                        params.put("playerid", mediaPlayerId);
                        kodiRpc("Player.PlayPause", params);
                    } else {
                        JSONObject params = new JSONObject();
                        params.put("action", "prev".equals(action) ? "previous" : "next");
                        kodiRpc("Input.ExecuteAction", params);
                    }
                } catch (Exception ignored) {
                }
                try { Thread.sleep(350); } catch (Exception ignored) { }
                fetchMedia();
            }
        }, "media-action").start();
    }

    private void fetchWeather() {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    long now = System.currentTimeMillis();
                    if (weatherAuto && (weatherIpAt == 0L || now - weatherIpAt > 30 * 60 * 1000L)) {
                        IpLoc loc = ipLocate();
                        weatherIpAt = now;
                        if (loc != null) {
                            weatherLat = loc.lat;
                            weatherLon = loc.lon;
                            if (loc.city != null && !loc.city.isEmpty()) weatherCity = loc.city;
                            SharedPreferences.Editor ed = getSharedPreferences(PREFS_UI, MODE_PRIVATE).edit();
                            ed.putString("weather_auto_city", weatherCity);
                            ed.putFloat("weather_auto_lat", (float) weatherLat);
                            ed.putFloat("weather_auto_lon", (float) weatherLon);
                            ed.apply();
                            weatherAt = 0L;
                            weatherLabel = weatherDisplay(null);
                            handler.post(new Runnable() {
                                @Override public void run() { updateIslandStatus(); }
                            });
                        }
                    }
                    if (weatherAt > 0 && now - weatherAt < 30 * 60 * 1000L) return;
                    String url = String.format(Locale.ROOT,
                            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                                    + "&current=temperature_2m,weather_code&timezone=Asia%%2FShanghai",
                            weatherLat, weatherLon);
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                    c.setConnectTimeout(4000);
                    c.setReadTimeout(5000);
                    if (c.getResponseCode() != 200) {
                        c.disconnect();
                        return;
                    }
                    java.io.InputStream in = c.getInputStream();
                    java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[2048];
                    int n;
                    while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                    in.close();
                    c.disconnect();
                    JSONObject o = new JSONObject(new String(bo.toByteArray(), "UTF-8"));
                    JSONObject cur = o.optJSONObject("current");
                    if (cur != null) {
                        double t = cur.optDouble("temperature_2m", Double.NaN);
                        int code = cur.optInt("weather_code", 0);
                        if (!Double.isNaN(t)) {
                            weatherLabel = weatherDisplay(weatherText(code) + " " + Math.round(t) + "°C");
                            weatherAt = now;
                            handler.post(new Runnable() {
                                @Override public void run() { updateIslandStatus(); }
                            });
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        }, "weather-poll").start();
    }

    /** "城市 · 晴 9°C" (or just the weather part when no city is known). */
    private String weatherDisplay(String wx) {
        String city = weatherCity == null ? "" : weatherCity;
        String w = wx == null ? "--°C" : wx;
        return city.isEmpty() ? w : city + " · " + w;
    }

    private static class IpLoc {
        double lat, lon;
        String city;
    }

    /** IP-based city guess (ip-api.com free endpoint, HTTP, Chinese names). */
    private static IpLoc ipLocate() {
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
                    "http://ip-api.com/json/?lang=zh-CN&fields=status,city,regionName,country,lat,lon").openConnection();
            c.setConnectTimeout(4000);
            c.setReadTimeout(5000);
            if (c.getResponseCode() != 200) {
                c.disconnect();
                return null;
            }
            java.io.InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            c.disconnect();
            JSONObject o = new JSONObject(new String(bo.toByteArray(), "UTF-8"));
            if (!"success".equals(o.optString("status"))) return null;
            double lat = o.optDouble("lat", Double.NaN);
            double lon = o.optDouble("lon", Double.NaN);
            if (Double.isNaN(lat) || Double.isNaN(lon)) return null;
            String city = o.optString("city", "");
            if (city.isEmpty()) city = o.optString("regionName", "");
            IpLoc r = new IpLoc();
            r.lat = lat;
            r.lon = lon;
            r.city = city;
            return r;
        } catch (Exception e) {
            return null;
        }
    }

    /** Manual city: resolve with Open-Meteo geocoding, save coords, refresh weather. */
    private void setWeatherCity(final String city) {
        new Thread(new Runnable() {
            @Override public void run() {
                double[] geo = geocode(city);
                if (geo == null) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            Toast.makeText(MainActivity.this, "没有找到这个城市：" + city,
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                    return;
                }
                weatherAuto = false;
                weatherCity = city;
                weatherLat = geo[0];
                weatherLon = geo[1];
                weatherAt = 0L;
                SharedPreferences.Editor ed = getSharedPreferences(PREFS_UI, MODE_PRIVATE).edit();
                ed.putString("weather_mode", "manual");
                ed.putString("weather_city", weatherCity);
                ed.putFloat("weather_lat", (float) weatherLat);
                ed.putFloat("weather_lon", (float) weatherLon);
                ed.apply();
                weatherLabel = weatherDisplay(null);
                handler.post(new Runnable() {
                    @Override public void run() { updateIslandStatus(); }
                });
                fetchWeather();
            }
        }, "weather-geo").start();
    }

    /** Automatic city: detect from public IP next time weather refreshes. */
    private void setWeatherAuto() {
        weatherAuto = true;
        weatherIpAt = 0L;
        weatherAt = 0L;
        SharedPreferences.Editor ed = getSharedPreferences(PREFS_UI, MODE_PRIVATE).edit();
        ed.putString("weather_mode", "auto");
        ed.apply();
        weatherLabel = weatherDisplay(null);
        updateIslandStatus();
        fetchWeather();
    }

    private static double[] geocode(String city) {
        try {
            String q = java.net.URLEncoder.encode(city, "UTF-8");
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
                    "https://geocoding-api.open-meteo.com/v1/search?name=" + q
                            + "&count=1&language=zh&format=json").openConnection();
            c.setConnectTimeout(4000);
            c.setReadTimeout(5000);
            if (c.getResponseCode() != 200) {
                c.disconnect();
                return null;
            }
            java.io.InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            c.disconnect();
            JSONObject o = new JSONObject(new String(bo.toByteArray(), "UTF-8"));
            JSONArray results = o.optJSONArray("results");
            if (results == null || results.length() == 0) return null;
            JSONObject r = results.optJSONObject(0);
            if (r == null) return null;
            double lat = r.optDouble("latitude", Double.NaN);
            double lon = r.optDouble("longitude", Double.NaN);
            if (Double.isNaN(lat) || Double.isNaN(lon)) return null;
            return new double[]{lat, lon};
        } catch (Exception e) {
            return null;
        }
    }

    private static String weatherText(int code) {
        if (code == 0) return "晴";
        if (code <= 3) return code == 1 ? "少云" : (code == 2 ? "多云" : "阴");
        if (code == 45 || code == 48) return "雾";
        if (code >= 51 && code <= 67) return "雨";
        if (code >= 71 && code <= 77) return "雪";
        if (code >= 80 && code <= 82) return "阵雨";
        if (code >= 85 && code <= 86) return "阵雪";
        if (code >= 95) return "雷雨";
        return "多云";
    }

    /* ================= media card overlay (expanded island) ================= */

    private void buildMediaOverlay() {
        mediaOverlay = new FrameLayout(this);
        mediaOverlay.setBackgroundColor(0x733E2B1E);
        mediaOverlay.setVisibility(View.GONE);
        mediaOverlay.setClickable(true);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(Math.round(px(56)), Math.round(px(44)), Math.round(px(56)), Math.round(px(44)));
        card.setBackground(round(0xFFFFFBF4, 48));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                Math.round(px(900)), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        mediaOverlay.addView(card, clp);

        TextView tag = textView("正在播放", 24, MUTED, true);
        tag.setLetterSpacing(0.12f);
        card.addView(tag);

        mediaTitleView = textView(mediaTitle, 42, BROWN, true);
        mediaTitleView.setGravity(Gravity.CENTER);
        mediaTitleView.setSingleLine(true);
        mediaTitleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Math.round(px(12));
        card.addView(mediaTitleView, tlp);

        mediaArtistView = textView(mediaArtist, 28, BROWN2, false);
        mediaArtistView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = Math.round(px(6));
        card.addView(mediaArtistView, alp);

        mediaProgressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        mediaProgressBar.setMax(1000);
        mediaProgressBar.setProgressTintList(ColorStateList.valueOf(ORANGE));
        mediaProgressBar.setProgressBackgroundTintList(ColorStateList.valueOf(0xFFF1E4D2));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(px(12)));
        plp.topMargin = Math.round(px(22));
        card.addView(mediaProgressBar, plp);

        LinearLayout times = new LinearLayout(this);
        times.setOrientation(LinearLayout.HORIZONTAL);
        mediaTimeView = textView("--:--", 24, MUTED, false);
        mediaTotalView = textView("--:--", 24, MUTED, false);
        View sp = new View(this);
        times.addView(mediaTimeView);
        times.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        times.addView(mediaTotalView);
        LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tblp.topMargin = Math.round(px(8));
        card.addView(times, tblp);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.CENTER);
        TextView prev = mediaButton("上一个", new Runnable() {
            @Override public void run() { if (sounds != null) sounds.playSelect(); mediaAction("prev"); }
        });
        mediaToggleBtn = mediaButton("暂停", new Runnable() {
            @Override public void run() { if (sounds != null) sounds.playSelect(); mediaAction("toggle"); }
        });
        TextView next = mediaButton("下一个", new Runnable() {
            @Override public void run() { if (sounds != null) sounds.playSelect(); mediaAction("next"); }
        });
        LinearLayout.LayoutParams blp1 = new LinearLayout.LayoutParams(
                Math.round(px(230)), Math.round(px(96)));
        blp1.rightMargin = Math.round(px(26));
        btns.addView(prev, blp1);
        LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(
                Math.round(px(230)), Math.round(px(96)));
        blp2.rightMargin = Math.round(px(26));
        btns.addView(mediaToggleBtn, blp2);
        btns.addView(next, new LinearLayout.LayoutParams(
                Math.round(px(230)), Math.round(px(96))));
        LinearLayout.LayoutParams btlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btlp.topMargin = Math.round(px(28));
        card.addView(btns, btlp);

        mediaChipsView = textView("", 26, BROWN2, true);
        mediaChipsView.setGravity(Gravity.CENTER);
        mediaChipsView.setPadding(Math.round(px(26)), Math.round(px(12)),
                Math.round(px(26)), Math.round(px(12)));
        mediaChipsView.setBackground(round(0xFFFFF1DE, 999));
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chlp.topMargin = Math.round(px(22));
        card.addView(mediaChipsView, chlp);

        root.addView(mediaOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private TextView mediaButton(String label, final Runnable action) {
        final TextView b = textView(label, 30, BROWN, true);
        b.setGravity(Gravity.CENTER);
        b.setFocusable(true);
        b.setClickable(true);
        b.setDefaultFocusHighlightEnabled(false);
        final Drawable normal = round(0xFFFFFFFF, 30);
        final Drawable focus = gradStroke(0xFFFF8E2E, 0xFFFF6A0A, 30, 6, YELLOW);
        b.setBackground(normal);
        b.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                b.setBackground(focused ? focus : normal);
                b.setTextColor(focused ? 0xFFFFFFFF : BROWN);
                b.animate().scaleX(focused ? 1.05f : 1f).scaleY(focused ? 1.05f : 1f)
                        .setDuration(140).start();
                if (focused && sounds != null) sounds.playTick();
            }
        });
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        return b;
    }

    private void updateMediaOverlay() {
        if (mediaTitleView == null) return;
        mediaTitleView.setText(mediaTitle);
        mediaArtistView.setText(mediaArtist);
        mediaTimeView.setText(mediaTime);
        mediaTotalView.setText(mediaTotal);
        if (mediaProgressBar != null) mediaProgressBar.setProgress(Math.round(mediaProgress * 1000));
        if (mediaToggleBtn != null) mediaToggleBtn.setText(mediaPlaying ? "暂停" : "播放");
        if (mediaChipsView != null) {
            mediaChipsView.setText(weatherLabel + "  ·  核心温度 " + socTemp() + "  ·  音量 " + volumePct());
        }
    }

    private void showMediaOverlay() {
        if (mediaOverlay == null) return;
        updateMediaOverlay();
        setHomeFocusable(false);
        mediaOverlay.setVisibility(View.VISIBLE);
        if (mediaToggleBtn != null) mediaToggleBtn.requestFocus();
        if (sounds != null) sounds.playSelect();
    }

    private void hideMediaOverlay() {
        if (mediaOverlay == null || mediaOverlay.getVisibility() != View.VISIBLE) return;
        mediaOverlay.setVisibility(View.GONE);
        setHomeFocusable(true);
        if (playingPill != null && playingPill.getVisibility() == View.VISIBLE) {
            playingPill.requestFocus();
        } else {
            focusHome();
        }
    }

    /* ================= phone control ================= */

    private PhoneServer phoneServer;

    private boolean prefBool(String key, boolean def) {
        return getSharedPreferences(PREFS_UI, MODE_PRIVATE).getBoolean(key, def);
    }

    private void applyPrefs() {
        boolean soundsOn = prefBool("sounds", true);
        if (sounds != null) sounds.setEnabled(soundsOn);
        boolean islandOn = prefBool("island", true);
        if (playingPill != null) {
            playingPill.setVisibility(islandOn && mediaHas ? View.VISIBLE : View.GONE);
        }
        if (!prefBool("saver", true)) {
            handler.removeCallbacks(saverIdleRunnable);
        }
    }

    private void buildPhoneOverlay() {
        phoneOverlay = new FrameLayout(this);
        phoneOverlay.setBackgroundColor(0x733E2B1E);
        phoneOverlay.setVisibility(View.GONE);
        phoneOverlay.setClickable(true);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.HORIZONTAL);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setPadding(Math.round(px(68)), Math.round(px(56)), Math.round(px(68)), Math.round(px(56)));
        panel.setBackground(round(0xFFFFFBF4, 52));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                Math.round(px(1120)), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        phoneOverlay.addView(panel, plp);

        FrameLayout qrWrap = new FrameLayout(this);
        qrWrap.setBackground(roundStroke(0xFFFFFFFF, 32, 3, 0x59FF9650));
        qrWrap.setPadding(Math.round(px(22)), Math.round(px(22)), Math.round(px(22)), Math.round(px(22)));
        phoneQrView = new ImageView(this);
        phoneQrView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qrWrap.addView(phoneQrView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                Math.round(px(360)), Math.round(px(360)));
        qlp.rightMargin = Math.round(px(56));
        panel.addView(qrWrap, qlp);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        panel.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView head = textView("手机遥控", 56, BROWN, true);
        right.addView(head);

        TextView desc = textView("用手机扫码遥控电视", 28, BROWN2, false);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = Math.round(px(18));
        right.addView(desc, dlp);

        phoneUrlView = textView("", 28, ORANGE_D, true);
        phoneUrlView.setTypeface(Typeface.MONOSPACE);
        phoneUrlView.setPadding(Math.round(px(24)), Math.round(px(14)),
                Math.round(px(24)), Math.round(px(14)));
        phoneUrlView.setBackground(round(0xFFFFF1DE, 18));
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ulp.topMargin = Math.round(px(22));
        right.addView(phoneUrlView, ulp);

        phoneStatusView = textView("● 服务已就绪 · 仅局域网可用", 24, GREEN, true);
        LinearLayout.LayoutParams splp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        splp.topMargin = Math.round(px(20));
        right.addView(phoneStatusView, splp);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);
        final TextView rotate = textView("更换令牌", 26, ORANGE_D, true);
        rotate.setPadding(Math.round(px(26)), Math.round(px(16)),
                Math.round(px(26)), Math.round(px(16)));
        rotate.setFocusable(true);
        rotate.setClickable(true);
        rotate.setDefaultFocusHighlightEnabled(false);
        final Drawable rNormal = roundStroke(0xFFFFFFFF, 22, 2, 0x4DFF9650);
        final Drawable rFocus = gradStroke(0xFFFF8E2E, 0xFFFF6A0A, 22, 5, YELLOW);
        rotate.setBackground(rNormal);
        rotate.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                rotate.setBackground(focused ? rFocus : rNormal);
                rotate.setTextColor(focused ? 0xFFFFFFFF : ORANGE_D);
                rotate.animate().scaleX(focused ? 1.05f : 1f).scaleY(focused ? 1.05f : 1f)
                        .setDuration(140).start();
                if (focused && sounds != null) sounds.playTick();
            }
        });
        rotate.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { rotatePhoneToken(); }
        });
        phoneRotateBtn = rotate;
        btnRow.addView(rotate);

        TextView closeHint = textView("按返回键关闭", 24, MUTED, false);
        LinearLayout.LayoutParams chl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chl.leftMargin = Math.round(px(24));
        btnRow.addView(closeHint, chl);
        LinearLayout.LayoutParams brlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brlp.topMargin = Math.round(px(26));
        right.addView(btnRow, brlp);

        root.addView(phoneOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void updatePhoneQr() {
        if (phoneQrView == null || phoneStatusView == null || phoneUrlView == null) return;
        String url = phoneServer != null ? phoneServer.url() : null;
        if (url == null) {
            phoneQrView.setImageBitmap(null);
            phoneUrlView.setText("未连接局域网 · 请检查 Wi-Fi");
            phoneStatusView.setText("○ 服务未就绪");
            return;
        }
        Bitmap qr = PhoneServer.qrBitmap(url, Math.round(px(300)));
        phoneQrView.setImageBitmap(qr);
        phoneUrlView.setText(url);
        String addr = phoneServer.addressText();
        phoneStatusView.setText("● 服务已就绪 · " + addr);
    }

    private void showPhoneLink() {
        if (phoneOverlay == null) return;
        if (phoneServer == null || !phoneServer.isRunning()) {
            phoneServer = PhoneServer.start(this);
        }
        focusBeforePhone = getCurrentFocus();
        setHomeFocusable(false);
        updatePhoneQr();
        phoneOverlay.setVisibility(View.VISIBLE);
        if (sounds != null) sounds.playSelect();
        if (phoneRotateBtn != null) phoneRotateBtn.requestFocus();
    }

    private void hidePhoneLink() {
        if (phoneOverlay == null) return;
        phoneOverlay.setVisibility(View.GONE);
        setHomeFocusable(true);
        if (sounds != null) sounds.playPanel();
        focusHome();
    }

    private void rotatePhoneToken() {
        if (phoneServer == null) return;
        phoneServer.rotateToken();
        updatePhoneQr();
        Toast.makeText(this, "已更换令牌，旧二维码失效", Toast.LENGTH_SHORT).show();
        if (sounds != null) sounds.playSelect();
    }

    /** State JSON for the phone page. Safe to call from the HTTP worker thread. */
    public JSONObject phoneState() {
        JSONObject o = new JSONObject();
        try {
            o.put("name", "客厅电视");
            o.put("model", android.os.Build.MODEL);
            String ip = PhoneServer.lanAddress();
            o.put("ip", ip != null ? ip : "");
            o.put("port", phoneServer != null ? phoneServer.port() : 0);
            o.put("url", phoneServer != null ? phoneServer.url() : "");
            o.put("state", isForeground ? "桌面" : "运行中");
            o.put("temp", socTemp());
            o.put("mem", memoryPct());
            o.put("storage", storagePct());
            o.put("version", "0.2");
            o.put("build", "02");
            o.put("weatherCity", weatherCity);
            o.put("wallpaper", new File(getFilesDir(), "wallpaper.img").exists());
            JSONObject prefs = new JSONObject();
            prefs.put("sounds", prefBool("sounds", true));
            prefs.put("effects", prefBool("effects", true));
            prefs.put("glow", prefBool("glow", true));
            prefs.put("island", prefBool("island", true));
            prefs.put("saver", prefBool("saver", true));
            prefs.put("weatherCity", weatherCity);
            prefs.put("weatherAuto", weatherAuto);
            o.put("prefs", prefs);

            List<String> storedOrder = savedWheelOrder();
            if (storedOrder == null) storedOrder = defaultWheelOrder();
            JSONArray orderArr = new JSONArray();
            for (String pkg : storedOrder) orderArr.put(pkg);
            o.put("order", orderArr);

            Set<String> hidden = savedHidden();
            Set<String> wheel = wheelPkgs;
            List<String> order = wheelOrderList;
            List<AppEntry> snap = appsSnapshot;
            List<AppEntry> ordered = new ArrayList<>();
            Set<String> added = new HashSet<>();
            for (String pkg : order) {
                for (AppEntry e : snap) {
                    if (e.pkg.equals(pkg) && added.add(pkg)) {
                        ordered.add(e);
                        break;
                    }
                }
            }
            for (AppEntry e : snap) if (added.add(e.pkg)) ordered.add(e);
            JSONArray arr = new JSONArray();
            for (AppEntry e : ordered) {
                JSONObject a = new JSONObject();
                a.put("pkg", e.pkg);
                a.put("label", e.label);
                a.put("type", typeFor(e.pkg));
                boolean w = wheel.contains(e.pkg);
                a.put("wheel", w);
                a.put("hidden", hidden.contains(e.pkg));
                a.put("order", w ? order.indexOf(e.pkg) : -1);
                arr.put(a);
            }
            o.put("apps", arr);
        } catch (Exception ignored) {
        }
        return o;
    }

    public void phoneRemote(final String cmd) {
        runOnUiThread(new Runnable() {
            @Override public void run() { handleRemoteOnUi(cmd); }
        });
    }

    private void handleRemoteOnUi(String cmd) {
        if ("volup".equals(cmd) || "voldown".equals(cmd)) {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                        "volup".equals(cmd) ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER,
                        AudioManager.FLAG_SHOW_UI);
            }
            updateIslandStatus();
            return;
        }
        int key = -1;
        if ("up".equals(cmd)) key = KeyEvent.KEYCODE_DPAD_UP;
        else if ("down".equals(cmd)) key = KeyEvent.KEYCODE_DPAD_DOWN;
        else if ("left".equals(cmd)) key = KeyEvent.KEYCODE_DPAD_LEFT;
        else if ("right".equals(cmd)) key = KeyEvent.KEYCODE_DPAD_RIGHT;
        else if ("ok".equals(cmd)) key = KeyEvent.KEYCODE_DPAD_CENTER;
        else if ("back".equals(cmd)) key = KeyEvent.KEYCODE_BACK;
        else if ("home".equals(cmd)) key = KeyEvent.KEYCODE_HOME;
        if (key < 0) return;
        if (key == KeyEvent.KEYCODE_HOME) {
            lastLaunchedPkg = null;
            if (!isForeground) {
                try {
                    Intent hi = new Intent(this, MainActivity.class);
                    hi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP
                            | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                    startActivity(hi);
                } catch (Exception e) {
                    injectKeyGlobal(KeyEvent.KEYCODE_HOME);
                }
            }
            return;
        }
        if (isForeground) {
            long now = SystemClock.uptimeMillis();
            dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, key, 0));
            dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, key, 0));
        } else if ("org.xbmc.kodi".equals(lastLaunchedPkg)) {
            // Kodi's JSON-RPC is ~4 ms vs ~140 ms for raw input injection
            kodiInput(cmd, key);
        } else {
            injectKeyGlobal(key);
        }
    }

    /** Fast path for Kodi: Input.Up / Down / Left / Right / Select / Back on port 8080. */
    private void kodiInput(final String cmd, final int fallbackKey) {
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                try {
                    String method = null;
                    if ("up".equals(cmd)) method = "Input.Up";
                    else if ("down".equals(cmd)) method = "Input.Down";
                    else if ("left".equals(cmd)) method = "Input.Left";
                    else if ("right".equals(cmd)) method = "Input.Right";
                    else if ("ok".equals(cmd)) method = "Input.Select";
                    else if ("back".equals(cmd)) method = "Input.Back";
                    if (method != null) {
                        java.net.HttpURLConnection c = (java.net.HttpURLConnection)
                                new java.net.URL("http://127.0.0.1:8080/jsonrpc").openConnection();
                        c.setConnectTimeout(300);
                        c.setReadTimeout(800);
                        c.setRequestMethod("POST");
                        c.setDoOutput(true);
                        c.setRequestProperty("Content-Type", "application/json");
                        String body = "{\"jsonrpc\":\"2.0\",\"method\":\"" + method + "\",\"id\":1}";
                        java.io.OutputStream os = c.getOutputStream();
                        os.write(body.getBytes("UTF-8"));
                        os.close();
                        if (c.getResponseCode() == 200) {
                            java.io.InputStream is = c.getInputStream();
                            byte[] buf = new byte[256];
                            int n = is.read(buf);
                            is.close();
                            if (n > 0) {
                                String resp = new String(buf, 0, n, "UTF-8");
                                ok = resp.contains("\"result\"");
                            }
                        }
                        c.disconnect();
                    }
                } catch (Exception ignored) {
                }
                if (!ok) injectKeyGlobal(fallbackKey);
            }
        }, "kodi-input").start();
    }

    private static int linuxKeyCode(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP: return 103;
            case KeyEvent.KEYCODE_DPAD_DOWN: return 108;
            case KeyEvent.KEYCODE_DPAD_LEFT: return 105;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return 106;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER: return 28;
            case KeyEvent.KEYCODE_BACK: return 158;
            case KeyEvent.KEYCODE_HOME: return 102;
            default: return 0;
        }
    }

    /** Locate the primary keypad event node: aml_keypad > gpio-keys > any *keypad. */
    private String keyEventDev() {
        if (keyEventDev != null) return keyEventDev;
        String best = null;
        int bestScore = 0;
        try {
            java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.FileReader("/proc/bus/input/devices"));
            String line;
            String name = "";
            String handlers = "";
            while (true) {
                line = r.readLine();
                if (line == null || line.trim().isEmpty()) {
                    if (!name.isEmpty()) {
                        int score = 0;
                        if (name.contains("aml_keypad")) score = 3;
                        else if (name.contains("gpio-keys")) score = 2;
                        else if (name.contains("keypad")) score = 1;
                        if (score > bestScore) {
                            java.util.regex.Matcher m = java.util.regex.Pattern
                                    .compile("event(\\d+)").matcher(handlers);
                            if (m.find()) {
                                best = "/dev/input/event" + m.group(1);
                                bestScore = score;
                            }
                        }
                    }
                    name = "";
                    handlers = "";
                    if (line == null) break;
                } else if (line.startsWith("N: Name=")) {
                    name = line;
                } else if (line.startsWith("H: Handlers=")) {
                    handlers = line;
                }
            }
            r.close();
        } catch (Exception ignored) {
        }
        keyEventDev = best != null ? best : "/dev/input/event1";
        return keyEventDev;
    }

    /* ---- one persistent root shell: SuperSU asks once, then keys reuse it ---- */
    private Process rootProc;
    private java.io.OutputStream rootIn;
    private long rootDeniedUntil = 0L;

    private void drainStream(final java.io.InputStream in) {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    byte[] buf = new byte[256];
                    while (in.read(buf) != -1) { }
                } catch (Exception ignored) {
                }
            }
        }, "root-drain").start();
    }

    private synchronized boolean rootCommand(String cmd) {
        try {
            if (rootProc == null || !rootProc.isAlive()) {
                if (SystemClock.uptimeMillis() < rootDeniedUntil) return false;
                rootProc = Runtime.getRuntime().exec(new String[]{"su"});
                rootIn = rootProc.getOutputStream();
                drainStream(rootProc.getInputStream());
                drainStream(rootProc.getErrorStream());
                final Process started = rootProc;
                handler.postDelayed(new Runnable() {
                    @Override public void run() {
                        synchronized (MainActivity.this) {
                            if (rootProc == started && !started.isAlive()) {
                                rootDeniedUntil = SystemClock.uptimeMillis() + 8000L;
                            }
                        }
                    }
                }, 1200L);
            }
            rootIn.write((cmd + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            rootIn.flush();
            return true;
        } catch (Exception e) {
            closeRootShell();
            return false;
        }
    }

    private synchronized void closeRootShell() {
        try { if (rootIn != null) rootIn.close(); } catch (Exception ignored) { }
        try { if (rootProc != null) rootProc.destroy(); } catch (Exception ignored) { }
        rootProc = null;
        rootIn = null;
    }

    /** Control other apps while they are in the foreground (needs root). */
    private void injectKeyGlobal(final int keyCode) {
        new Thread(new Runnable() {
            @Override public void run() {
                int code = linuxKeyCode(keyCode);
                if (code > 0) {
                    String dev = keyEventDev();
                    rootCommand("sendevent " + dev + " 1 " + code + " 1; sendevent " + dev
                            + " 1 " + code + " 0; sendevent " + dev + " 0 0 0");
                } else {
                    rootCommand("input keyevent " + keyCode);
                }
            }
        }, "phone-key").start();
    }

    public void phoneLaunch(final String pkg) {
        lastLaunchedPkg = pkg;
        runOnUiThread(new Runnable() {
            @Override public void run() { launch(pkg); }
        });
    }

    public void phoneSetWheelConfig(final JSONArray order, final JSONArray hidden) {
        SharedPreferences.Editor ed = getSharedPreferences(PREFS_WHEEL, MODE_PRIVATE).edit();
        if (order != null) ed.putString("order", order.toString());
        if (hidden != null) ed.putString("hidden", hidden.toString());
        ed.apply();
        runOnUiThread(new Runnable() {
            @Override public void run() { updateWheelMeta(); }
        });
    }

    public void phoneSetPrefs(JSONObject o) {
        SharedPreferences.Editor ed = getSharedPreferences(PREFS_UI, MODE_PRIVATE).edit();
        if (o.has("sounds")) ed.putBoolean("sounds", o.optBoolean("sounds", true));
        if (o.has("effects")) ed.putBoolean("effects", o.optBoolean("effects", true));
        if (o.has("glow")) ed.putBoolean("glow", o.optBoolean("glow", true));
        if (o.has("island")) ed.putBoolean("island", o.optBoolean("island", true));
        if (o.has("saver")) ed.putBoolean("saver", o.optBoolean("saver", true));
        final String newCity = o.has("weatherCity") ? o.optString("weatherCity", "").trim() : "";
        final boolean newAuto = o.has("weatherCityAuto") && o.optBoolean("weatherCityAuto", false);
        if (!newCity.isEmpty()) ed.putString("weather_city", newCity);
        ed.apply();
        runOnUiThread(new Runnable() {
            @Override public void run() {
                applyPrefs();
                if (newAuto) setWeatherAuto();
                else if (!newCity.isEmpty()) setWeatherCity(newCity);
            }
        });
    }

    public void phoneReloadWallpaper() {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (bg != null) bg.reloadWallpaper();
            }
        });
    }

    public boolean hasStoragePermission() {
        return checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    public void phoneRequestStoragePermission() {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (!hasStoragePermission()) {
                    requestPermissions(new String[]{
                            android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
                            android.Manifest.permission.READ_EXTERNAL_STORAGE}, 42);
                }
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 42) {
            boolean ok = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            Toast.makeText(this, ok ? "已获得存储权限，可再次上传 Kodi 列表"
                    : "未授予存储权限", Toast.LENGTH_LONG).show();
        }
    }

    public void phoneSystemAction(final String action) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if ("settings".equals(action)) openSettings();
                else if ("network".equals(action)) openNetwork();
                else if ("cast".equals(action)) openCast();
                else if ("power_off".equals(action)) powerOff();
                else if ("reboot".equals(action)) rebootDevice();
            }
        });
    }

    private void rebootDevice() {
        Toast.makeText(this, "正在重启…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                if (!rootCommand("reboot")) failPowerOff();
            }
        }, "reboot").start();
    }

    /* ================= power confirm dialog ================= */

    private void buildPowerOverlay() {
        powerOverlay = new FrameLayout(this);
        powerOverlay.setBackgroundColor(0x733E2B1E);
        powerOverlay.setVisibility(View.GONE);
        powerOverlay.setClickable(true);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setPadding(Math.round(px(60)), Math.round(px(60)), Math.round(px(60)), Math.round(px(52)));
        panel.setBackground(round(0xFFFFFBF4, 52));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                Math.round(px(880)), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        powerOverlay.addView(panel, plp);

        FrameLayout dico = new FrameLayout(this);
        dico.setBackground(circle(0xFFFFE9DF));
        ImageView di = new ImageView(this);
        di.setImageDrawable(new WarmIconDrawable(WarmIconDrawable.POWER, RED));
        dico.addView(di, new FrameLayout.LayoutParams(
                Math.round(px(72)), Math.round(px(72)), Gravity.CENTER));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                Math.round(px(130)), Math.round(px(130)));
        dlp.bottomMargin = Math.round(px(26));
        panel.addView(dico, dlp);

        TextView h2 = textView("要关机吗？", 54, BROWN, true);
        h2.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = Math.round(px(40));
        panel.addView(h2, hlp);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.CENTER);
        powerCancel = dialogButton("取消", false, new Runnable() {
            @Override public void run() { hidePowerDialog(); }
        });
        powerConfirm = dialogButton("关机", true, new Runnable() {
            @Override public void run() {
                hidePowerDialog();
                powerOff();
            }
        });
        LinearLayout.LayoutParams blp1 = new LinearLayout.LayoutParams(
                Math.round(px(320)), Math.round(px(110)));
        blp1.rightMargin = Math.round(px(34));
        btns.addView(powerCancel, blp1);
        btns.addView(powerConfirm, new LinearLayout.LayoutParams(
                Math.round(px(320)), Math.round(px(110))));
        panel.addView(btns);

        root.addView(powerOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private TextView dialogButton(String label, final boolean danger, final Runnable action) {
        final TextView b = textView(label, 38, danger ? RED : BROWN, true);
        b.setGravity(Gravity.CENTER);
        b.setFocusable(true);
        b.setClickable(true);
        b.setDefaultFocusHighlightEnabled(false);
        final Drawable normal = round(danger ? 0xFFFFE9DF : 0xFFF1E4D2, 32);
        final Drawable focus = danger
                ? gradStroke(0xFFE46255, 0xFFD94A3D, 32, 6, YELLOW)
                : gradStroke(0xFFFF8E2E, 0xFFFF6A0A, 32, 6, YELLOW);
        b.setBackground(normal);
        b.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                b.setBackground(focused ? focus : normal);
                b.setTextColor(focused ? 0xFFFFFFFF : (danger ? RED : BROWN));
                b.animate().scaleX(focused ? 1.05f : 1f).scaleY(focused ? 1.05f : 1f)
                        .setDuration(140).start();
                if (focused && sounds != null) sounds.playTick();
            }
        });
        b.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int keyCode, KeyEvent event) {
                return event.getAction() == KeyEvent.ACTION_DOWN
                        && (keyCode == KeyEvent.KEYCODE_DPAD_UP
                        || keyCode == KeyEvent.KEYCODE_DPAD_DOWN);
            }
        });
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        return b;
    }

    private void showPowerDialog() {
        if (powerOverlay == null) return;
        focusBeforePower = getCurrentFocus();
        setHomeFocusable(false);
        powerOverlay.setVisibility(View.VISIBLE);
        if (sounds != null) sounds.playPower();
        if (powerCancel != null) powerCancel.requestFocus();
    }

    private void hidePowerDialog() {
        if (powerOverlay == null) return;
        powerOverlay.setVisibility(View.GONE);
        setHomeFocusable(true);
        if (sounds != null) sounds.playPanel();
        focusHome();
    }

    private void powerOff() {
        Toast.makeText(this, "正在关机…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                if (!rootCommand("reboot -p")) failPowerOff();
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

    /* ================= app list + all-apps overlay ================= */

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
                        appsSnapshot = Collections.unmodifiableList(new ArrayList<>(found));
                        updateWheelMeta();
                        if (overlay != null && overlay.getVisibility() == View.VISIBLE) {
                            buildOverlayGrid();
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

    private List<String> defaultWheelOrder() {
        List<String> order = new ArrayList<>();
        for (String[] p : PRIORITY) if (!order.contains(p[0])) order.add(p[0]);
        for (AppEntry e : appsSnapshot) if (!order.contains(e.pkg)) order.add(e.pkg);
        return order;
    }

    private List<String> savedWheelOrder() {
        String s = getSharedPreferences(PREFS_WHEEL, MODE_PRIVATE).getString("order", null);
        if (s == null) return null;
        try {
            JSONArray a = new JSONArray(s);
            List<String> out = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    private Set<String> savedHidden() {
        Set<String> out = new HashSet<>();
        String s = getSharedPreferences(PREFS_WHEEL, MODE_PRIVATE).getString("hidden", null);
        if (s == null) return out;
        try {
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
        } catch (Exception ignored) {
        }
        return out;
    }

    /** Keeps the phone page's wheel metadata in sync (warm home uses a fixed 6-tile grid). */
    private void updateWheelMeta() {
        List<String> order = savedWheelOrder();
        if (order == null) order = defaultWheelOrder();
        Set<String> hidden = savedHidden();
        List<String> wheel = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (String pkg : order) {
            if (wheel.size() >= MAX_WHEEL) break;
            if (hidden.contains(pkg) || used.contains(pkg)) continue;
            if (findApp(pkg) != null) {
                wheel.add(pkg);
                used.add(pkg);
            }
        }
        wheelOrderList = Collections.unmodifiableList(wheel);
        wheelPkgs = new HashSet<>(wheel);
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

    private void ensureAppsOverlay() {
        if (overlay != null) return;
        overlay = new FrameLayout(this);
        overlay.setBackground(grad(0xFFFFF9EF, 0xFFFFEAD0, 0));
        overlay.setClickable(true);

        TextView title = textView("全部应用", 56, BROWN, true);
        title.setGravity(Gravity.CENTER);
        title.setLetterSpacing(0.08f);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        tlp.topMargin = Math.round(px(64));
        overlay.addView(title, tlp);

        ScrollView sc = new ScrollView(this);
        sc.setVerticalScrollBarEnabled(false);
        sc.setClipChildren(false);
        overlayGrid = new LinearLayout(this);
        overlayGrid.setOrientation(LinearLayout.VERTICAL);
        overlayGrid.setGravity(Gravity.CENTER_HORIZONTAL);
        sc.addView(overlayGrid, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        slp.topMargin = Math.round(px(200));
        slp.bottomMargin = Math.round(px(120));
        overlay.addView(sc, slp);

        TextView hint2 = textView("◀ ▶ ▲ ▼ 选择  ·  确定 打开  ·  返回 回到首页", 26, BROWN2, true);
        hint2.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        hlp.bottomMargin = Math.round(px(52));
        overlay.addView(hint2, hlp);

        overlayHost.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void buildOverlayGrid() {
        if (overlayGrid == null) return;
        overlayGrid.removeAllViews();
        if (allApps.isEmpty()) return;
        LinearLayout row = null;
        int col = 0;
        for (final AppEntry e : allApps) {
            if (col == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (overlayGrid.getChildCount() > 0) rlp.topMargin = Math.round(px(30));
                overlayGrid.addView(row, rlp);
            }
            row.addView(makeAppCell(e), cellLp(col < 3 ? 30 : 0));
            col++;
            if (col >= 4) col = 0;
        }
    }

    private LinearLayout.LayoutParams cellLp(int rightMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                Math.round(px(330)), Math.round(px(232)));
        if (rightMargin > 0) lp.rightMargin = Math.round(px(rightMargin));
        return lp;
    }

    private View makeAppCell(final AppEntry e) {
        final LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setFocusable(true);
        cell.setClickable(true);
        cell.setDefaultFocusHighlightEnabled(false);
        final Drawable normal = round(0xFFFFFFFF, 34);
        final Drawable focus = gradStroke(0xFFFF8E2E, 0xFFFF6A0A, 34, 8, YELLOW);
        cell.setBackground(normal);

        FrameLayout icoBox = new FrameLayout(this);
        final Drawable icoNormal = circle(0xFFFFF1DE);
        final Drawable icoFocus = circle(0x3DFFFFFF);
        icoBox.setBackground(icoNormal);
        ImageView iv = new ImageView(this);
        if (e.icon != null) {
            iv.setImageDrawable(new BitmapDrawable(getResources(), e.icon));
        } else {
            iv.setImageDrawable(new WarmIconDrawable(WarmIconDrawable.GRID, ORANGE));
        }
        icoBox.addView(iv, new FrameLayout.LayoutParams(
                Math.round(px(58)), Math.round(px(58)), Gravity.CENTER));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                Math.round(px(96)), Math.round(px(96)));
        ilp.bottomMargin = Math.round(px(12));
        cell.addView(icoBox, ilp);

        final TextView nm = textView(e.label, 34, BROWN, true);
        nm.setGravity(Gravity.CENTER);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nm.setMaxWidth(Math.round(px(300)));
        cell.addView(nm);

        final View[] holder = new View[]{icoBox, nm};
        cell.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                cell.setBackground(focused ? focus : normal);
                icoBox.setBackground(focused ? icoFocus : icoNormal);
                nm.setTextColor(focused ? 0xFFFFFFFF : BROWN);
                cell.animate().scaleX(focused ? 1.045f : 1f).scaleY(focused ? 1.045f : 1f)
                        .setDuration(150).start();
                if (focused && sounds != null) sounds.playTick();
            }
        });
        cell.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (sounds != null) sounds.playSelect();
                hideAllApps();
                launch(e.pkg);
            }
        });
        return cell;
    }

    private void showAllApps() {
        ensureAppsOverlay();
        setHomeFocusable(false);
        buildOverlayGrid();
        overlay.setVisibility(View.VISIBLE);
        if (overlayGrid.getChildCount() > 0) {
            View firstRow = overlayGrid.getChildAt(0);
            if (firstRow instanceof ViewGroup && ((ViewGroup) firstRow).getChildCount() > 0) {
                ((ViewGroup) firstRow).getChildAt(0).requestFocus();
            } else {
                overlay.requestFocus();
            }
        } else {
            overlay.requestFocus();
        }
        if (sounds != null) sounds.playSelect();
    }

    private void hideAllApps() {
        if (overlay == null || overlay.getVisibility() != View.VISIBLE) return;
        overlay.setVisibility(View.GONE);
        setHomeFocusable(true);
        focusHome();
    }

    /* ================= lifecycle / keys ================= */

    @Override
    public void onBackPressed() {
        if (phoneOverlay != null && phoneOverlay.getVisibility() == View.VISIBLE) {
            hidePhoneLink();
        } else if (powerOverlay != null && powerOverlay.getVisibility() == View.VISIBLE) {
            hidePowerDialog();
        } else if (mediaOverlay != null && mediaOverlay.getVisibility() == View.VISIBLE) {
            hideMediaOverlay();
        } else if (overlay != null && overlay.getVisibility() == View.VISIBLE) {
            hideAllApps();
        } else {
            showAllApps();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (saverOpen()) {
                hideSaver();
                return true;
            }
            resetIdleTimer();
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN
                && event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (phoneOverlay != null && phoneOverlay.getVisibility() == View.VISIBLE) {
                hidePhoneLink();
                return true;
            }
            if (powerOverlay != null && powerOverlay.getVisibility() == View.VISIBLE) {
                hidePowerDialog();
                return true;
            }
            if (mediaOverlay != null && mediaOverlay.getVisibility() == View.VISIBLE) {
                hideMediaOverlay();
                return true;
            }
            if (overlay != null && overlay.getVisibility() == View.VISIBLE) {
                hideAllApps();
                return true;
            }
            showAllApps();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    protected void onResume() {
        super.onResume();
        isForeground = true;
        lastLaunchedPkg = null;
        hideSystemUi();
        updateClock();
        if (bg != null) bg.resume();
        setHomeFocusable(true);
        focusHome();
        applyPrefs();
        if (phoneServer == null || !phoneServer.isRunning()) {
            phoneServer = PhoneServer.start(this);
        }
        updateIslandStatus();
        loadAppsAsync();
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, 10_000L);
        handler.removeCallbacks(mediaPoll);
        handler.post(mediaPoll);
        handler.removeCallbacks(weatherRunnable);
        handler.post(weatherRunnable);
        resetIdleTimer();
    }

    @Override
    protected void onPause() {
        super.onPause();
        isForeground = false;
        if (bg != null) bg.pause();
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(mediaPoll);
        handler.removeCallbacks(weatherRunnable);
        handler.removeCallbacks(saverIdleRunnable);
        if (saver != null && saver.getVisibility() == View.VISIBLE) {
            saver.onHidden();
            saver.setVisibility(View.GONE);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(mediaPoll);
        handler.removeCallbacks(weatherRunnable);
        handler.removeCallbacks(saverIdleRunnable);
        closeRootShell();
        PhoneServer.stop();
        phoneServer = null;
        if (sounds != null) sounds.release();
    }
}
