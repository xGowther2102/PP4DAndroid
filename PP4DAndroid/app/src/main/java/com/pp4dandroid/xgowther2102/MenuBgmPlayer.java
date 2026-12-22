package com.pp4dandroid.xgowther2102;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

/**
 * Singleton launcher background music player (SNOWFLAKES - Narasaki Remix).
 * Supports master enable/disable, live volume (0..100%), mini-player play/pause,
 * smooth fade-in ramp, and automatic pause on app background / game launch.
 */
final class MenuBgmPlayer {
    interface PlaybackListener {
        void onPlaybackChanged(boolean playing);
    }

    private static final String PREFS_NAME = "pp4d_ui_audio";
    private static final String KEY_ENABLED = "bgm_enabled";
    private static final String KEY_VOL = "bgm_vol_pct";
    private static final float MAX_SCALE = 0.78f;

    private static MediaPlayer sPlayer;
    private static boolean sPrepared = false;
    private static boolean sUserPaused = false;
    private static Context sAppCtx;
    private static PlaybackListener sListener;
    private static final Handler sHandler = new Handler(Looper.getMainLooper());
    private static Runnable sRampTask;

    private MenuBgmPlayer() {}

    static void setListener(PlaybackListener listener) {
        sListener = listener;
    }

    private static void notifyListener() {
        PlaybackListener l = sListener;
        if (l != null) {
            final boolean playing = isPlaying();
            sHandler.post(() -> l.onPlaybackChanged(playing));
        }
    }

    static void syncFromIni(Context ctx, IniStore ini) {
        if (ctx == null || ini == null) return;
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        p.edit()
            .putBoolean(KEY_ENABLED, ini.getInt("bgm_enabled", 1) != 0)
            .putInt(KEY_VOL, Math.max(0, Math.min(100, ini.getInt("bgm_vol", 60))))
            .apply();
    }

    static boolean isEnabled(Context ctx) {
        if (ctx == null) return true;
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true);
    }

    static synchronized void setEnabled(Context ctx, boolean enabled) {
        if (ctx == null) return;
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply();
        if (!enabled) {
            sUserPaused = false;
            stopAndRelease();
        } else {
            sUserPaused = false;
            startOrResume(ctx);
        }
        notifyListener();
    }

    static int getVolumePercent(Context ctx) {
        if (ctx == null) return 60;
        int pct = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_VOL, 60);
        return Math.max(0, Math.min(100, pct));
    }

    static synchronized void setVolumePercent(Context ctx, int pct) {
        if (ctx == null) return;
        int clean = Math.max(0, Math.min(100, pct));
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_VOL, clean).apply();
        sAppCtx = ctx.getApplicationContext();
        cancelRamp();
        applyVolume(clean);
    }

    static boolean isPlaying() {
        try {
            return sPlayer != null && sPrepared && sPlayer.isPlaying();
        } catch (Throwable ignored) {
            return false;
        }
    }

    static synchronized void togglePlayPause(Context ctx) {
        if (ctx == null) return;
        if (!isEnabled(ctx)) {
            setEnabled(ctx, true);
            return;
        }
        if (isPlaying()) {
            sUserPaused = true;
            pauseInternal();
        } else {
            sUserPaused = false;
            startOrResume(ctx);
        }
        notifyListener();
    }

    static synchronized void startOrResume(Context ctx) {
        if (ctx == null) return;
        sAppCtx = ctx.getApplicationContext();
        if (!isEnabled(sAppCtx) || sUserPaused) {
            if (!isEnabled(sAppCtx)) stopAndRelease();
            return;
        }
        try {
            if (sPlayer != null && sPrepared) {
                if (!sPlayer.isPlaying()) {
                    sPlayer.setVolume(0f, 0f);
                    sPlayer.start();
                    rampToTargetVolume(320L);
                } else {
                    applyVolume(getVolumePercent(sAppCtx));
                }
                notifyListener();
                return;
            }
            stopAndRelease();
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build());
            AssetFileDescriptor afd = sAppCtx.getResources().openRawResourceFd(R.raw.bgm_snowflakes);
            if (afd == null) {
                mp.release();
                return;
            }
            try {
                mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            } finally {
                try { afd.close(); } catch (Throwable ignored) {}
            }
            mp.setLooping(true);
            mp.setVolume(0f, 0f);
            mp.setOnErrorListener((player, what, extra) -> {
                stopAndRelease();
                notifyListener();
                return true;
            });
            mp.prepare();
            sPlayer = mp;
            sPrepared = true;
            mp.start();
            rampToTargetVolume(350L);
            notifyListener();
        } catch (Throwable ignored) {
            stopAndRelease();
            notifyListener();
        }
    }

    static synchronized void pause() {
        pauseInternal();
        notifyListener();
    }

    private static void pauseInternal() {
        cancelRamp();
        try {
            if (sPlayer != null && sPrepared && sPlayer.isPlaying()) {
                sPlayer.pause();
            }
        } catch (Throwable ignored) {}
    }

    static synchronized void stopAndRelease() {
        cancelRamp();
        MediaPlayer mp = sPlayer;
        sPlayer = null;
        sPrepared = false;
        if (mp != null) {
            try { if (mp.isPlaying()) mp.stop(); } catch (Throwable ignored) {}
            try { mp.reset(); } catch (Throwable ignored) {}
            try { mp.release(); } catch (Throwable ignored) {}
        }
    }

    private static void applyVolume(int pct) {
        try {
            if (sPlayer != null && sPrepared) {
                float v = (pct / 100f) * MAX_SCALE;
                sPlayer.setVolume(v, v);
            }
        } catch (Throwable ignored) {}
    }

    private static void cancelRamp() {
        if (sRampTask != null) {
            sHandler.removeCallbacks(sRampTask);
            sRampTask = null;
        }
    }

    private static void rampToTargetVolume(long durationMs) {
        cancelRamp();
        final Context ctx = sAppCtx;
        if (ctx == null || sPlayer == null || !sPrepared) return;
        final float target = (getVolumePercent(ctx) / 100f) * MAX_SCALE;
        final int steps = Math.max(1, (int) (durationMs / 30L));
        final int[] step = { 0 };
        sRampTask = new Runnable() {
            @Override
            public void run() {
                synchronized (MenuBgmPlayer.class) {
                    if (sPlayer == null || !sPrepared || sRampTask != this) return;
                    step[0]++;
                    float v = target * Math.min(1f, step[0] / (float) steps);
                    try { sPlayer.setVolume(v, v); } catch (Throwable ignored) { return; }
                    if (step[0] < steps) sHandler.postDelayed(this, 30L);
                    else sRampTask = null;
                }
            }
        };
        sHandler.post(sRampTask);
    }
}
