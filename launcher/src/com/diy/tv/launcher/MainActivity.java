package com.diy.tv.launcher;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.os.SystemClock;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;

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
    private static final String PREFS_UI = "ui_prefs";
    private static final String PREFS_WHEEL = "wheel_cfg";

    private static MainActivity sInstance;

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

    private PhoneServer phoneServer;
    private FrameLayout phoneOverlay;
    private ImageView phoneQrView;
    private TextView phoneUrlView;
    private TextView phoneStatusView;
    private View phoneRotateBtn;
    private View focusBeforePhone;

    private IslandView island;
    private ScreensaverView saver;
    private volatile boolean mediaFetching = false;
    private volatile String mediaTitle = "未在播放";
    private volatile String mediaArtist = "ORBIT TV";
    private volatile float mediaProgress = 0f;
    private volatile boolean mediaPlaying = false;
    private volatile boolean mediaHas = false;
    private volatile int mediaPlayerId = -1;
    private volatile String mediaTime = "--:--";
    private volatile String mediaTotal = "--:--";
    private volatile String weatherLabel = "--°C";
    private volatile long weatherAt = 0L;

    private volatile boolean isForeground = false;
    private volatile String lastLaunchedPkg;
    private volatile String keyEventDev;
    private volatile List<AppEntry> appsSnapshot = Collections.emptyList();
    private volatile Set<String> wheelPkgs = Collections.emptySet();
    private volatile List<String> wheelOrderList = Collections.emptyList();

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
        sInstance = this;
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
            @Override public void onRequestIsland() {
                if (island != null && island.getVisibility() == View.VISIBLE) {
                    island.requestFocus();
                }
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

        island = new IslandView(this);
        island.setVisibility(prefBool("island", true) ? View.VISIBLE : View.GONE);
        island.setListener(new IslandView.Listener() {
            @Override public void onAction(String action) { mediaAction(action); }
            @Override public void onExit() {
                if (carousel != null) carousel.requestFocus();
            }
            @Override public void onExpandChanged(boolean expanded) { updateIslandHints(); }
        });
        island.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) updateIslandHints();
            }
        });
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(px(680), px(176));
        ilp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        ilp.topMargin = px(46);
        root.addView(island, ilp);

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
        footer.setText("ORBIT TV  //  BUILD-11  //  HEXTECH CAROUSEL");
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
        buildPhoneOverlay();
        saver = new ScreensaverView(this);
        saver.setVisibility(View.GONE);
        saver.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hideSaver(); }
        });
        root.addView(saver, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        phoneServer = PhoneServer.start(this);
        applyPrefs();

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
        side.addView(statBox("BUILD", "11"));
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
        updateIslandStatus();
    }

    /* ================= island / screensaver / media ================= */

    private final Runnable saverIdleRunnable = new Runnable() {
        @Override public void run() {
            if (!isForeground || saverOpen()) return;
            if (!prefBool("saver", true)) return;
            if (phoneOverlay != null && phoneOverlay.getVisibility() == View.VISIBLE) return;
            if (powerOverlay != null && powerOverlay.getVisibility() == View.VISIBLE) return;
            if (overlay != null && overlay.getVisibility() == View.VISIBLE) return;
            if (island != null && island.hasFocus()) return;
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
        if (island != null) island.collapse();
        saver.setMedia(mediaTitle, mediaArtist, mediaProgress, mediaPlaying, mediaHas,
                mediaTime, mediaTotal);
        saver.setStatus(weatherLabel, socTemp());
        saver.setVisibility(View.VISIBLE);
        saver.requestFocus();
        saver.onShown();
        handler.removeCallbacks(saverIdleRunnable);
        if (carousel != null) carousel.playUiSelect();
    }

    private void hideSaver() {
        if (!saverOpen()) return;
        saver.onHidden();
        saver.setVisibility(View.GONE);
        if (carousel != null) carousel.requestFocus();
        resetIdleTimer();
    }

    private void updateIslandHints() {
        if (island == null) return;
        if (island.isExpanded()) setHints("◀ ▶ 选择    ● 执行    返回 收起");
        else if (island.hasFocus()) setHints("● 展开    返回 轮盘");
        else setHints(WHEEL_HINT);
    }

    private void updateIslandStatus() {
        String temp = socTemp();
        String vol = volumePct();
        if (island != null) island.setStatus(weatherLabel, temp, vol);
        if (saver != null) saver.setStatus(weatherLabel, temp);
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

    private void applyMediaToViews() {
        if (island != null) {
            island.setMedia(mediaTitle, mediaArtist, mediaProgress, mediaPlaying, mediaHas,
                    mediaTime, mediaTotal);
        }
        if (saver != null && saverOpen()) {
            saver.setMedia(mediaTitle, mediaArtist, mediaProgress, mediaPlaying, mediaHas,
                    mediaTime, mediaTotal);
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
                String title = "未在播放", artist = "ORBIT TV";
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
                    if (weatherAt > 0 && now - weatherAt < 30 * 60 * 1000L) return;
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
                            "https://api.open-meteo.com/v1/forecast?latitude=39.9042&longitude=116.4074"
                                    + "&current=temperature_2m,weather_code&timezone=Asia%2FShanghai").openConnection();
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
                            weatherLabel = weatherText(code) + " " + Math.round(t) + "°C";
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

    /* ================= phone control ================= */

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

        addQuickItem("手", "手机", "扫码控制 · 局域网", new Runnable() {
            @Override public void run() { showPhoneLink(); }
        });
        addQuickItem("设", "设置", "系统设置", new Runnable() {
            @Override public void run() { openSettings(); }
        });
        networkSub = addQuickItem("网", "网络", networkStatus(), new Runnable() {
            @Override public void run() { openNetwork(); }
        });
        addQuickItem("投", "投屏", "无线显示", new Runnable() {
            @Override public void run() { openCast(); }
        });
        addQuickItem("屏", "屏保", "翻页时钟", new Runnable() {
            @Override public void run() { showSaver(); }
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

    /* ================= phone control ================= */

    private boolean prefBool(String key, boolean def) {
        return getSharedPreferences(PREFS_UI, MODE_PRIVATE).getBoolean(key, def);
    }

    private void applyPrefs() {
        boolean sounds = prefBool("sounds", true);
        boolean effects = prefBool("effects", true);
        boolean glowOn = prefBool("glow", true);
        if (carousel != null) {
            carousel.setUiSoundsEnabled(sounds);
            carousel.setEffectsEnabled(effects);
        }
        if (glow != null) {
            if (glowOn) glow.startBreathing();
            else glow.stopBreathing();
        }
        boolean islandOn = prefBool("island", true);
        if (island != null) {
            island.setVisibility(islandOn ? View.VISIBLE : View.GONE);
            if (!islandOn && island.hasFocus() && carousel != null) carousel.requestFocus();
        }
        if (!prefBool("saver", true)) {
            handler.removeCallbacks(saverIdleRunnable);
        }
    }

    private void buildPhoneOverlay() {
        phoneOverlay = new FrameLayout(this);
        phoneOverlay.setBackgroundColor(0xCC010810);
        phoneOverlay.setVisibility(View.GONE);
        phoneOverlay.setClickable(true);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.HORIZONTAL);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setPadding(px(42), px(40), px(42), px(36));
        panel.setBackground(new BevelDrawable(px(24), 0xF50A182A, 0xF5040A14,
                0x8CC8AA6E, 0x330AC8B9));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                px(1120), ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.gravity = Gravity.CENTER;
        phoneOverlay.addView(panel, plp);

        phoneQrView = new ImageView(this);
        phoneQrView.setBackgroundColor(0xFFFFFFFF);
        phoneQrView.setPadding(px(14), px(14), px(14), px(14));
        phoneQrView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(px(320), px(320));
        qlp.rightMargin = px(42);
        panel.addView(phoneQrView, qlp);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        panel.addView(right, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tag = new TextView(this);
        tag.setText("PHONE LINK // 手机控制");
        tag.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(11));
        tag.setLetterSpacing(0.3f);
        tag.setTextColor(0xCC0AC8B9);
        right.addView(tag);

        TextView head = new TextView(this);
        head.setText("用手机控制 ORBIT TV");
        head.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(30));
        head.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        head.setTextColor(GOLD_BRIGHT);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = px(12);
        hlp.bottomMargin = px(6);
        right.addView(head, hlp);

        TextView desc = new TextView(this);
        desc.setText("电视自带控制页，无需安装 App；也可以安装「ORBIT 遥控」App 扫码连接。");
        desc.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(14));
        desc.setTextColor(MUTED);
        desc.setLetterSpacing(0.04f);
        right.addView(desc);

        phoneUrlView = new TextView(this);
        phoneUrlView.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(17));
        phoneUrlView.setTypeface(Typeface.MONOSPACE);
        phoneUrlView.setTextColor(TEAL);
        phoneUrlView.setPadding(px(14), px(11), px(14), px(11));
        GradientDrawable urlBg = new GradientDrawable();
        urlBg.setColor(0xCC05141E);
        urlBg.setStroke(px(1), 0x660AC8B9);
        urlBg.setCornerRadius(px(8));
        phoneUrlView.setBackground(urlBg);
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ulp.topMargin = px(16);
        right.addView(phoneUrlView, ulp);

        TextView features = new TextView(this);
        features.setText("◈ 虚拟遥控    ▦ 应用管理    ▧ 更换壁纸    ◉ 设备状态    ↑ 上传 Kodi 列表");
        features.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(13));
        features.setTextColor(GOLD_BRIGHT);
        features.setLetterSpacing(0.06f);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = px(16);
        right.addView(features, flp);

        TextView steps = new TextView(this);
        steps.setText("1  手机扫码，或在浏览器输入上面的地址\n"
                + "2  首次连接后可「添加到主屏幕」当 App 用\n"
                + "3  也可以安装 ORBIT 遥控 App 扫码连接");
        steps.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(15));
        steps.setTextColor(0xFFC7D3E0);
        steps.setLineSpacing(px(6), 1f);
        steps.setLetterSpacing(0.04f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = px(14);
        right.addView(steps, slp);

        phoneStatusView = new TextView(this);
        phoneStatusView.setText("● 服务已就绪 · 仅局域网可用");
        phoneStatusView.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(12));
        phoneStatusView.setTextColor(0xCC0AC8B9);
        phoneStatusView.setLetterSpacing(0.12f);
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stp.topMargin = px(14);
        right.addView(phoneStatusView, stp);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);
        phoneRotateBtn = powerButton("更换令牌");
        phoneRotateBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { rotatePhoneToken(); }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                px(160), ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = px(18);
        blp.rightMargin = px(16);
        btnRow.addView(phoneRotateBtn, blp);

        TextView closeHint = new TextView(this);
        closeHint.setText("返回 关闭");
        closeHint.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(12));
        closeHint.setTextColor(0xB38C97A8);
        closeHint.setLetterSpacing(0.14f);
        btnRow.addView(closeHint, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        right.addView(btnRow);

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
        Bitmap qr = PhoneServer.qrBitmap(url, px(292));
        phoneQrView.setImageBitmap(qr);
        phoneUrlView.setText(url);
        String addr = phoneServer.addressText();
        phoneStatusView.setText("● 服务已就绪 · " + addr + " · 仅局域网可用");
    }

    private void showPhoneLink() {
        if (phoneOverlay == null) return;
        if (phoneServer == null || !phoneServer.isRunning()) {
            phoneServer = PhoneServer.start(this);
        }
        focusBeforePhone = getCurrentFocus();
        updatePhoneQr();
        phoneOverlay.setVisibility(View.VISIBLE);
        if (carousel != null) carousel.playUiSelect();
        if (phoneRotateBtn != null) phoneRotateBtn.requestFocus();
    }

    private void hidePhoneLink() {
        if (phoneOverlay == null) return;
        phoneOverlay.setVisibility(View.GONE);
        if (carousel != null) carousel.playPanelTick();
        if (focusBeforePhone != null) focusBeforePhone.requestFocus();
        else if (carousel != null) carousel.requestFocus();
    }

    private void rotatePhoneToken() {
        if (phoneServer == null) return;
        phoneServer.rotateToken();
        updatePhoneQr();
        Toast.makeText(this, "已更换连接令牌，旧二维码失效", Toast.LENGTH_SHORT).show();
    }

    /** State JSON for the phone page. Safe to call from the HTTP worker thread. */
    public JSONObject phoneState() {
        JSONObject o = new JSONObject();
        try {
            o.put("name", "书房电视");
            o.put("model", android.os.Build.MODEL);
            String ip = PhoneServer.lanAddress();
            o.put("ip", ip != null ? ip : "");
            o.put("port", phoneServer != null ? phoneServer.port() : 0);
            o.put("url", phoneServer != null ? phoneServer.url() : "");
            o.put("state", isForeground ? "桌面" : "运行中");
            o.put("temp", socTemp());
            o.put("mem", memoryPct());
            o.put("storage", storagePct());
            o.put("version", "0.7");
            o.put("build", "11");
            o.put("wallpaper", new File(getFilesDir(), "wallpaper.img").exists());
            JSONObject prefs = new JSONObject();
            prefs.put("sounds", prefBool("sounds", true));
            prefs.put("effects", prefBool("effects", true));
            prefs.put("glow", prefBool("glow", true));
            prefs.put("island", prefBool("island", true));
            prefs.put("saver", prefBool("saver", true));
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

    /** Linux input key code for the aml_keypad device (0 if unknown). */
    private static int linuxKeyCode(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP: return 103;     // KEY_UP
            case KeyEvent.KEYCODE_DPAD_DOWN: return 108;   // KEY_DOWN
            case KeyEvent.KEYCODE_DPAD_LEFT: return 105;   // KEY_LEFT
            case KeyEvent.KEYCODE_DPAD_RIGHT: return 106;  // KEY_RIGHT
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER: return 28;        // KEY_ENTER
            case KeyEvent.KEYCODE_BACK: return 158;        // KEY_BACK
            case KeyEvent.KEYCODE_HOME: return 102;        // KEY_HOME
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
                                // denied or exited: back off so a held key does not spam prompts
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
            @Override public void run() { buildWheel(); }
        });
    }

    public void phoneSetPrefs(JSONObject o) {
        SharedPreferences.Editor ed = getSharedPreferences(PREFS_UI, MODE_PRIVATE).edit();
        if (o.has("sounds")) ed.putBoolean("sounds", o.optBoolean("sounds", true));
        if (o.has("effects")) ed.putBoolean("effects", o.optBoolean("effects", true));
        if (o.has("glow")) ed.putBoolean("glow", o.optBoolean("glow", true));
        if (o.has("island")) ed.putBoolean("island", o.optBoolean("island", true));
        if (o.has("saver")) ed.putBoolean("saver", o.optBoolean("saver", true));
        ed.apply();
        runOnUiThread(new Runnable() {
            @Override public void run() { applyPrefs(); }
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
                        appsSnapshot = Collections.unmodifiableList(new ArrayList<>(found));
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

    private void buildWheel() {
        List<AppEntry> apps = appsSnapshot;
        LinkedHashMap<String, AppEntry> map = new LinkedHashMap<>();
        for (AppEntry e : apps) map.put(e.pkg, e);
        Set<String> hidden = savedHidden();
        List<String> order = savedWheelOrder();
        if (order == null) order = defaultWheelOrder();

        List<CarouselView.Item> items = new ArrayList<>();
        CarouselView.Item all = new CarouselView.Item("全部应用", null, null, "▦", true);
        all.type = "应用库";
        items.add(all);
        List<String> wheel = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (String pkg : order) {
            if (items.size() >= MAX_WHEEL) break;
            AppEntry e = map.get(pkg);
            if (e == null || hidden.contains(pkg) || used.contains(pkg)) continue;
            CarouselView.Item it = new CarouselView.Item(e.label, e.pkg, e.icon, null, false);
            it.type = typeFor(e.pkg);
            items.add(it);
            wheel.add(pkg);
            used.add(pkg);
        }
        for (AppEntry e : apps) {
            if (items.size() >= MAX_WHEEL) break;
            if (hidden.contains(e.pkg) || used.contains(e.pkg)) continue;
            CarouselView.Item it = new CarouselView.Item(e.label, e.pkg, e.icon, null, false);
            it.type = typeFor(e.pkg);
            items.add(it);
            wheel.add(e.pkg);
            used.add(e.pkg);
        }
        wheelOrderList = Collections.unmodifiableList(wheel);
        wheelPkgs = new HashSet<>(wheel);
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
        if (phoneOverlay != null && phoneOverlay.getVisibility() == View.VISIBLE) {
            hidePhoneLink();
        } else if (powerOverlay != null && powerOverlay.getVisibility() == View.VISIBLE) {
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
        isForeground = true;
        lastLaunchedPkg = null;
        hideSystemUi();
        updateClock();
        if (bg != null) bg.resume();
        if (carousel != null) {
            carousel.resume();
            carousel.requestFocus();
        }
        applyPrefs();
        if (phoneServer == null || !phoneServer.isRunning()) {
            phoneServer = PhoneServer.start(this);
        }
        updateStats();
        // Re-scan installed apps so installs/uninstalls show up without a full restart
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
        if (carousel != null) carousel.pause();
        if (glow != null) glow.stopBreathing();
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
        if (sInstance == this) sInstance = null;
    }
}
