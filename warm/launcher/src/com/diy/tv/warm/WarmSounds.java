package com.diy.tv.warm;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Small UI sound bank (same wav assets as ORBIT TV, gentler mix). */
public class WarmSounds {
    private final SoundPool pool;
    private final int tick, select, launch, panel, power;
    private boolean enabled = true;

    public WarmSounds(Context context) {
        pool = new SoundPool.Builder()
                .setMaxStreams(2)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .build();
        tick = load(context, "tick.wav");
        select = load(context, "select.wav");
        launch = load(context, "launch.wav");
        panel = load(context, "panel.wav");
        power = load(context, "power.wav");
    }

    private int load(Context context, String name) {
        try (InputStream in = context.getAssets().open(name)) {
            File f = new File(context.getCacheDir(), name);
            try (FileOutputStream out = new FileOutputStream(f)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            return pool.load(f.getAbsolutePath(), 1);
        } catch (Exception e) {
            return 0;
        }
    }

    public void setEnabled(boolean on) {
        enabled = on;
    }

    public void playTick() { play(tick, 0.45f); }
    public void playSelect() { play(select, 0.45f); }
    public void playLaunch() { play(launch, 0.55f); }
    public void playPanel() { play(panel, 0.45f); }
    public void playPower() { play(power, 0.5f); }

    private void play(int id, float vol) {
        if (!enabled || id == 0) return;
        try {
            pool.play(id, vol, vol, 1, 0, 1f);
        } catch (Exception ignored) {
        }
    }

    public void release() {
        try {
            pool.release();
        } catch (Exception ignored) {
        }
    }
}
