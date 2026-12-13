package com.diy.tv.launcher;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ORBIT TV live page: full-screen HLS playback from the local played list,
 * D-pad up/down zaps channels, ENTER toggles the channel list, BACK returns.
 */
public class LiveTvActivity extends Activity implements SurfaceHolder.Callback {

    private static final String PLAYLIST = "/sdcard/iptv/channels.m3u";
    private static final int GOLD = 0xFFC8AA6E;
    private static final int GOLD_BRIGHT = 0xFFF0E6D2;
    private static final int TEAL = 0xFF0AC8B9;
    private static final int TEXT = 0xFFE8F6FF;

    private static class Ch {
        final String name;
        final String url;
        Ch(String name, String url) { this.name = name; this.url = url; }
    }

    private final List<Ch> channels = new ArrayList<>();
    private int index = 0;

    private SurfaceView surfaceView;
    private MediaPlayer player;
    private boolean surfaceReady = false;

    private TextView numberView;
    private TextView nameView;
    private TextView statusView;
    private FrameLayout listOverlay;
    private LinearLayout listItems;
    private int listIndex = 0;

    private float designW;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideHint = new Runnable() {
        @Override public void run() {
            if (statusView != null) statusView.animate().alpha(0f).setDuration(600).start();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        designW = getResources().getDisplayMetrics().widthPixels / 1920f;

        loadPlaylist();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        surfaceView = new SurfaceView(this);
        root.addView(surfaceView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        surfaceView.getHolder().addCallback(this);

        // channel number + name overlay (top-left)
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.HORIZONTAL);
        info.setGravity(Gravity.CENTER_VERTICAL);
        info.setPadding(px(40), px(28), px(40), px(28));
        GradientDrawable infoBg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xE6050E18, 0x00050E18});
        info.setBackground(infoBg);

        numberView = new TextView(this);
        numberView.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(54));
        numberView.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        numberView.setTextColor(GOLD_BRIGHT);
        numberView.setShadowLayer(px(18), 0, 0, 0x59C8AA6E);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.rightMargin = px(22);
        info.addView(numberView, nlp);

        LinearLayout infoRight = new LinearLayout(this);
        infoRight.setOrientation(LinearLayout.VERTICAL);
        nameView = new TextView(this);
        nameView.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(34));
        nameView.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        nameView.setTextColor(GOLD_BRIGHT);
        TextView subView = new TextView(this);
        subView.setText("ORBIT TV  ·  LIVE");
        subView.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(13));
        subView.setLetterSpacing(0.3f);
        subView.setTextColor(0x990AC8B9);
        infoRight.addView(nameView);
        infoRight.addView(subView);
        info.addView(infoRight);

        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.gravity = Gravity.TOP | Gravity.LEFT;
        ilp.topMargin = px(28);
        ilp.leftMargin = px(28);
        root.addView(info, ilp);

        statusView = new TextView(this);
        statusView.setText("▲▼ 换台    ● 频道列表    返回 桌面");
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(15));
        statusView.setLetterSpacing(0.14f);
        statusView.setTextColor(0xCC8FB4C4);
        statusView.setPadding(px(28), px(14), px(28), px(14));
        GradientDrawable stBg = new GradientDrawable();
        stBg.setColor(0xB3050E18);
        stBg.setStroke(px(1), 0x66785A28);
        statusView.setBackground(stBg);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        slp.bottomMargin = px(30);
        root.addView(statusView, slp);
        handler.postDelayed(hideHint, 5000);

        setContentView(root);
        if (!channels.isEmpty()) {
            play(0);
        } else {
            Toast.makeText(this, "直播源为空: " + PLAYLIST, Toast.LENGTH_LONG).show();
        }
    }

    private void loadPlaylist() {
        BufferedReader r = null;
        try {
            r = new BufferedReader(new java.io.InputStreamReader(
                    getAssets().open("channels.m3u"), "UTF-8"));
        } catch (Exception e) {
            try {
                r = new BufferedReader(new FileReader(PLAYLIST));
            } catch (Exception ignored) {
                return;
            }
        }
        try {
            String line;
            String name = null;
            Pattern p = Pattern.compile("tvg-name=\"([^\"]+)\"");
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.startsWith("#EXTINF")) {
                    Matcher m = p.matcher(line);
                    if (m.find()) name = m.group(1);
                    else {
                        int c = line.lastIndexOf(',');
                        name = c >= 0 ? line.substring(c + 1).trim() : "频道";
                    }
                } else if (line.startsWith("http") && name != null) {
                    channels.add(new Ch(name, line));
                    name = null;
                }
            }
        } catch (Exception ignored) {
        } finally {
            try { r.close(); } catch (Exception ignored) { }
        }
    }

    private void play(int idx) {
        if (idx < 0 || idx >= channels.size()) return;
        index = idx;
        Ch ch = channels.get(index);
        numberView.setText(String.format("%02d", index + 1));
        nameView.setText(ch.name);

        releasePlayer();
        final MediaPlayer mp = new MediaPlayer();
        player = mp;
        try {
            mp.setDataSource(ch.url);
            if (surfaceReady) mp.setSurface(surfaceView.getHolder().getSurface());
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer mediaPlayer) {
                    if (player != mediaPlayer) return;
                    mediaPlayer.start();
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer mediaPlayer, int what, int extra) {
                    if (player == mediaPlayer) {
                        Toast.makeText(LiveTvActivity.this,
                                "「" + ch.name + "」信号中断，可切换其他频道", Toast.LENGTH_SHORT).show();
                    }
                    return true;
                }
            });
            mp.prepareAsync();
        } catch (Exception e) {
            Toast.makeText(this, "无法播放: " + ch.name, Toast.LENGTH_SHORT).show();
        }
        if (listOverlay != null && listOverlay.getVisibility() == View.VISIBLE) {
            refreshListSelection();
        }
    }

    private void releasePlayer() {
        if (player != null) {
            try { player.release(); } catch (Exception ignored) { }
            player = null;
        }
    }

    private void nextChannel(int dir) {
        if (channels.isEmpty()) return;
        play((index + dir + channels.size()) % channels.size());
        showStatus();
    }

    private void showStatus() {
        if (statusView != null) {
            statusView.animate().alpha(1f).setDuration(200).start();
            handler.removeCallbacks(hideHint);
            handler.postDelayed(hideHint, 5000);
        }
    }

    private void showList(boolean show) {
        if (show && listOverlay == null) {
            listOverlay = new FrameLayout(this);
            listOverlay.setBackgroundColor(0xE6050E18);
            LinearLayout panel = new LinearLayout(this);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setPadding(px(80), px(46), px(80), px(40));
            listOverlay.addView(panel, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            TextView title = new TextView(this);
            title.setText("频道列表 // LIVE");
            title.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(22));
            title.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
            title.setTextColor(GOLD_BRIGHT);
            title.setPadding(0, 0, 0, px(18));
            panel.addView(title);

            ScrollView sc = new ScrollView(this);
            listItems = new LinearLayout(this);
            listItems.setOrientation(LinearLayout.VERTICAL);
            sc.addView(listItems);
            panel.addView(sc, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            buildListItems();
            ((FrameLayout) findViewById(android.R.id.content)).addView(listOverlay,
                    new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        if (listOverlay == null) return;
        if (show) {
            listIndex = index;
            refreshListSelection();
            listOverlay.setVisibility(View.VISIBLE);
        } else {
            listOverlay.setVisibility(View.GONE);
        }
    }

    private void buildListItems() {
        listItems.removeAllViews();
        for (int i = 0; i < channels.size(); i++) {
            final int pos = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(px(18), px(12), px(18), px(12));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = px(8);
            row.setLayoutParams(rlp);
            row.setFocusable(true);
            row.setClickable(true);
            row.setDefaultFocusHighlightEnabled(false);

            TextView num = new TextView(this);
            num.setText(String.format("%02d", i + 1));
            num.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(18));
            num.setTypeface(Typeface.MONOSPACE);
            num.setTextColor(0x990AC8B9);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(px(64),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            row.addView(num, nlp);

            TextView tv = new TextView(this);
            tv.setText(channels.get(i).name);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(18));
            tv.setTextColor(TEXT);
            row.addView(tv);

            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    play(pos);
                    showList(false);
                }
            });
            row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View view, boolean focused) {
                    listIndex = pos;
                    GradientDrawable bg = new GradientDrawable();
                    bg.setCornerRadius(px(8));
                    if (focused) {
                        bg.setColor(0x33123A4E);
                        bg.setStroke(px(2), GOLD);
                    } else {
                        bg.setColor(0x1AFFFFFF);
                        bg.setStroke(px(1), 0x33785A28);
                    }
                    view.setBackground(bg);
                }
            });
            listItems.addView(row);
        }
    }

    private void refreshListSelection() {
        if (listItems == null) return;
        if (listIndex >= 0 && listIndex < listItems.getChildCount()) {
            listItems.getChildAt(listIndex).requestFocus();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(event);
        int key = event.getKeyCode();
        boolean listShown = listOverlay != null && listOverlay.getVisibility() == View.VISIBLE;

        if (key == KeyEvent.KEYCODE_BACK) {
            if (listShown) {
                showList(false);
            } else {
                finish();
            }
            return true;
        }
        if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER) {
            if (!listShown) showList(true);
            return true;
        }
        if (listShown) {
            if (key == KeyEvent.KEYCODE_DPAD_UP) {
                listIndex = (listIndex - 1 + channels.size()) % channels.size();
                refreshListSelection();
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_DOWN) {
                listIndex = (listIndex + 1) % channels.size();
                refreshListSelection();
                return true;
            }
            return true;
        }
        if (key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_CHANNEL_UP) {
            nextChannel(-1);
            return true;
        }
        if (key == KeyEvent.KEYCODE_DPAD_DOWN || key == KeyEvent.KEYCODE_CHANNEL_DOWN) {
            nextChannel(1);
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        surfaceReady = true;
        if (player != null) {
            try { player.setSurface(holder.getSurface()); } catch (Exception ignored) { }
        }
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) { }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceReady = false;
    }

    @Override
    protected void onPause() {
        super.onPause();
        releasePlayer();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (player == null && !channels.isEmpty()) {
            play(index);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        releasePlayer();
        handler.removeCallbacksAndMessages(null);
    }

    private int px(float designPx) {
        return Math.round(designPx * designW);
    }
}
