package com.pp4dandroid.xgowther2102;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.SoundPool;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * Low-latency console UI sound effects player backed by SoundPool + res/raw/sfx_*.wav.
 * Ported from PDG3Android for PP4DAndroid.
 */
final class UiSfxPlayer {
    private static final String PREFS_NAME = "pp4d_ui_audio";
    private static final String KEY_SFX = "ui_sfx_enabled";

    enum Sfx {
        TAB(R.raw.sfx_tab),
        MOVE(R.raw.sfx_move),
        CONFIRM(R.raw.sfx_confirm),
        TOGGLE_ON(R.raw.sfx_toggle_on),
        TOGGLE_OFF(R.raw.sfx_toggle_off),
        BACK(R.raw.sfx_back),
        LAUNCH(R.raw.sfx_launch),
        ALERT(R.raw.sfx_alert),
        SHUTTER(R.raw.sfx_shutter),
        TROPHY(R.raw.sfx_trophy);

        final int resId;
        Sfx(int resId) { this.resId = resId; }
    }

    private static SoundPool sPool;
    private static final Map<Sfx, Integer> sSampleIds = new EnumMap<>(Sfx.class);
    private static final Map<Integer, Boolean> sLoaded = new HashMap<>();
    private static volatile int sPendingPlaySampleId = 0;

    private UiSfxPlayer() {}

    static boolean isEnabled(Context ctx) {
        if (ctx == null) return true;
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_SFX, true);
    }

    static void setEnabled(Context ctx, boolean enabled) {
        if (ctx == null) return;
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SFX, enabled).apply();
    }

    static synchronized void init(Context ctx) {
        if (ctx == null) return;
        try {
            if (sPool == null) {
                Context appCtx = ctx.getApplicationContext();
                AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
                sPool = new SoundPool.Builder()
                    .setMaxStreams(6)
                    .setAudioAttributes(attrs)
                    .build();
                sPool.setOnLoadCompleteListener((pool, sampleId, status) -> {
                    if (status == 0) {
                        synchronized (sLoaded) {
                            sLoaded.put(sampleId, Boolean.TRUE);
                        }
                        if (sPendingPlaySampleId == sampleId) {
                            sPendingPlaySampleId = 0;
                            try { pool.play(sampleId, 0.85f, 0.85f, 1, 0, 1.0f); } catch (Throwable ignored) {}
                        }
                    }
                });
                for (Sfx s : Sfx.values()) {
                    sSampleIds.put(s, sPool.load(appCtx, s.resId, 1));
                }
            }
        } catch (Throwable ignored) {}
    }

    static void play(Context ctx, Sfx sfx) {
        if (ctx == null || sfx == null || !isEnabled(ctx)) return;
        try {
            init(ctx);
            SoundPool pool = sPool;
            Integer idObj = sSampleIds.get(sfx);
            if (pool == null || idObj == null || idObj <= 0) return;
            int id = idObj;
            boolean ready;
            synchronized (sLoaded) {
                ready = Boolean.TRUE.equals(sLoaded.get(id));
            }
            if (ready) {
                pool.play(id, 0.85f, 0.85f, 1, 0, 1.0f);
            } else {
                sPendingPlaySampleId = id;
            }
        } catch (Throwable ignored) {}
    }
}
