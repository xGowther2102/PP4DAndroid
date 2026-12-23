package com.pp4dandroid.xgowther2102;

import android.os.Environment;
import android.system.Os;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

public final class IniStore {
    public static final String BASE_DIR = new File(
        Environment.getExternalStorageDirectory(), "PP4DAndroid").getAbsolutePath();
    public static final File INI_FILE = new File(BASE_DIR, "pp4d.ini");

    private final LinkedHashMap<String, String> map = new LinkedHashMap<>();

    public static IniStore loadDefault() {
        IniStore s = new IniStore();
        s.applyDefaults();
        s.load(INI_FILE);
        return s;
    }

    public void applyDefaults() {
        map.put("render_scale", "1");
        map.put("aspect", "fit");
        map.put("post_aa", "0");
        map.put("sharpen", "0.0");
        map.put("anisotropy", "4");
        map.put("gpu_no_bc", "0");
        map.put("gpu_fetch_blit", "0");
        map.put("frame_rate", "60");
        map.put("movie_30", "1");
        map.put("frames_in_flight", "2");
        map.put("present_mode", "mailbox");
        map.put("gpu_async", "1");
        map.put("volume", "1.0");
        map.put("audio_buffers", "2");
        map.put("audio_sync_trim_ms", "0");
        map.put("pad_mode", "1");
        map.put("touch_opacity", "75");
        map.put("debug_hud", "1");
        map.put("perf_hud_style", "compact");
        map.put("perf_hud_pos", "0");
        map.put("perf_hud_bg", "80");
        map.put("perf_hud_size", "1");
        map.put("perf_show_frametime", "1");
        map.put("perf_show_cpu", "1");
        map.put("perf_show_gpu", "1");
        map.put("perf_show_ram", "1");
        map.put("perf_show_temp", "1");
        map.put("perf_show_audio", "1");
        map.put("hitch_log_ms", "45");
        map.put("stick_deadzone", "0.15");
        map.put("pad_autohide", "1");
        map.put("pad_hide_pill", "0");
        map.put("user_hide_hud", "0");
        map.put("pad_haptic", "0");
        map.put("pad_prompts", "auto");
        map.put("pad_ring_slop", "1.22");
        map.put("bgm_enabled", "1");
        map.put("bgm_vol", "60");
        map.put("ui_sfx", "1");
        map.put("upd_autocheck", "1");
        map.put("upd_notify", "1");
        map.put("notif_prompt_shown", "0");
        map.put("root_kernel_boost", "0");
        map.put("mods_enabled", "");
        map.put("fix_menu_30", "0");
        map.put("cheat_nofail", "0");
        map.put("cheat_max_hype", "0");
        map.put("cheat_fever", "0");
        map.put("cheat_good_combo", "0");
        map.put("cheat_all_perfect", "0");
        map.put("cheat_timing", "0");
        map.put("cheat_note_speed", "0");
        map.put("cheat_note_vis", "0");
        map.put("cheat_hide_game_hud", "0");
        map.put("cheat_debug_menu", "0");
        map.put("theme", "midnight");
        map.put("lang", "auto");
        map.put("home_style", "split");
        map.put("qm_side", "left");
        map.put("quick_onboard_ver", "0");
        map.put("quick_welcome_ver", "0");
    }

    public void resetDefaultsPreserveUi() {
        String lang = getStr("lang", "auto");
        String theme = getStr("theme", "midnight");
        String homeStyle = getStr("home_style", "split");
        String qmSide = getStr("qm_side", "left");
        String onboard = getStr("quick_onboard_ver", "0");
        String welcome = getStr("quick_welcome_ver", "0");
        String bgmEn = getStr("bgm_enabled", "1");
        String bgmVol = getStr("bgm_vol", "60");
        String sfx = getStr("ui_sfx", "1");
        String updAuto = getStr("upd_autocheck", "1");
        String updNotif = getStr("upd_notify", "1");
        String notifShown = getStr("notif_prompt_shown", "0");
        String modsEn = getStr("mods_enabled", "");
        map.clear();
        applyDefaults();
        map.put("lang", lang);
        map.put("theme", theme);
        map.put("home_style", homeStyle);
        map.put("qm_side", qmSide);
        map.put("quick_onboard_ver", onboard);
        map.put("quick_welcome_ver", welcome);
        map.put("bgm_enabled", bgmEn);
        map.put("bgm_vol", bgmVol);
        map.put("ui_sfx", sfx);
        map.put("upd_autocheck", updAuto);
        map.put("upd_notify", updNotif);
        map.put("notif_prompt_shown", notifShown);
        map.put("mods_enabled", modsEn);
        map.put("root_kernel_boost", "0");
        save();
    }

    public boolean isSpanish() {
        String l = getStr("lang", "auto").trim().toLowerCase(java.util.Locale.ROOT);
        if ("es".equals(l)) return true;
        if ("en".equals(l)) return false;
        String sys = java.util.Locale.getDefault().getLanguage();
        return sys != null && sys.toLowerCase(java.util.Locale.ROOT).startsWith("es");
    }

    public Map<String, String> snapshot() {
        return new LinkedHashMap<>(map);
    }

    public void load(File file) {
        if (file == null || !file.isFile() || !file.canRead()) return;
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#") || line.startsWith(";") || line.startsWith("[")) continue;
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                String k = line.substring(0, eq).trim();
                String v = line.substring(eq + 1).trim();
                if (!k.isEmpty()) map.put(k, v);
            }
        } catch (Exception ignored) {
        }
    }

    public boolean save() {
        try {
            File dir = INI_FILE.getParentFile();
            if (dir != null && !dir.exists()) dir.mkdirs();
            StringBuilder sb = new StringBuilder();
            sb.append("# PP4DAndroid configuration (flat INI for Engine settings.c)\n");
            for (Map.Entry<String, String> e : map.entrySet()) {
                sb.append(e.getKey()).append('=').append(e.getValue()).append('\n');
            }
            File tmp = new File(dir, "pp4d.ini.tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
                fos.getFD().sync();
            }
            if (INI_FILE.exists()) INI_FILE.delete();
            return tmp.renameTo(INI_FILE);
        } catch (Exception ignored) {
            return false;
        }
    }

    public String getStr(String k, String def) {
        String v = map.get(k);
        return (v != null && !v.isEmpty()) ? v : def;
    }

    public int getInt(String k, int def) {
        try {
            String v = map.get(k);
            return (v != null && !v.isEmpty()) ? Integer.parseInt(v.trim()) : def;
        } catch (Exception e) {
            return def;
        }
    }

    public float getFloat(String k, float def) {
        try {
            String v = map.get(k);
            return (v != null && !v.isEmpty()) ? Float.parseFloat(v.trim()) : def;
        } catch (Exception e) {
            return def;
        }
    }

    public void put(String k, String v) {
        map.put(k, v);
    }

    public void putInt(String k, int v) {
        map.put(k, String.valueOf(v));
    }

    public void putFloat(String k, float v) {
        map.put(k, String.format(java.util.Locale.US, "%.2f", v));
    }

    private static void setEnv(String k, String v) {
        try {
            Os.setenv(k, v, true);
        } catch (Exception ignored) {
        }
    }

    private static void unsetEnv(String k) {
        try {
            Os.unsetenv(k);
        } catch (Exception ignored) {
        }
    }

    public void applyToEnvironment() {
        setEnv("RECOMP_RENDER_SCALE", String.valueOf(getInt("render_scale", 1)));
        setEnv("RECOMP_POST_AA", String.valueOf(getInt("post_aa", 0)));
        setEnv("RECOMP_SHARPEN", getStr("sharpen", "0.0"));
        setEnv("RECOMP_ANISO", String.valueOf(getInt("anisotropy", 4)));
        setEnv("RECOMP_GPU_FETCH_BLIT", String.valueOf(getInt("gpu_fetch_blit", 0)));
        if (getInt("gpu_no_bc", 0) != 0) setEnv("RECOMP_GPU_NO_BC", "1");
        else unsetEnv("RECOMP_GPU_NO_BC");

        setEnv("RECOMP_FRAME_RATE", String.valueOf(getInt("frame_rate", 60)));
        if (getInt("movie_30", 1) != 0) setEnv("RECOMP_MOVIE_30", "1");
        else setEnv("RECOMP_MOVIE_30", "0");
        setEnv("RECOMP_FRAMES_IN_FLIGHT", String.valueOf(getInt("frames_in_flight", 2)));
        setEnv("RECOMP_PRESENT_MODE", getStr("present_mode", "mailbox"));
        setEnv("RECOMP_GPU_ASYNC", String.valueOf(getInt("gpu_async", 1)));

        setEnv("RECOMP_VOLUME", getStr("volume", "1.0"));
        setEnv("RECOMP_AUDIO_QUEUE", String.valueOf(getInt("audio_buffers", 2)));

        int hitch = getInt("hitch_log_ms", 45);
        if (hitch > 0) setEnv("RECOMP_HITCH_LOG", String.valueOf(hitch));
        else unsetEnv("RECOMP_HITCH_LOG");

        setEnv("RECOMP_FIX_MENU_30", String.valueOf(getInt("fix_menu_30", 0)));
        setEnv("RECOMP_CHEAT_NOFAIL", String.valueOf(getInt("cheat_nofail", 0)));
        setEnv("RECOMP_CHEAT_MAX_HYPE", String.valueOf(getInt("cheat_max_hype", 0)));
        setEnv("RECOMP_CHEAT_FEVER", String.valueOf(getInt("cheat_fever", 0)));
        setEnv("RECOMP_CHEAT_GOOD_COMBO", String.valueOf(getInt("cheat_good_combo", 0)));
        setEnv("RECOMP_CHEAT_ALL_PERFECT", String.valueOf(getInt("cheat_all_perfect", 0)));
        setEnv("RECOMP_CHEAT_TIMING", String.valueOf(getInt("cheat_timing", 0)));
        setEnv("RECOMP_CHEAT_NOTE_SPEED", String.valueOf(getInt("cheat_note_speed", 0)));
        setEnv("RECOMP_CHEAT_NOTE_VIS", String.valueOf(getInt("cheat_note_vis", 0)));
        setEnv("RECOMP_CHEAT_HIDE_HUD", String.valueOf(getInt("cheat_hide_game_hud", 0)));
        setEnv("RECOMP_CHEAT_DEBUG_MENU", String.valueOf(getInt("cheat_debug_menu", 0)));
    }

    public int[] cheatConfigArray() {
        return new int[] {
            getInt("fix_menu_30", 0),
            getInt("cheat_nofail", 0),
            getInt("cheat_max_hype", 0),
            getInt("cheat_fever", 0),
            getInt("cheat_good_combo", 0),
            getInt("cheat_all_perfect", 0),
            getInt("cheat_timing", 0),
            getInt("cheat_note_speed", 0),
            getInt("cheat_note_vis", 0),
            getInt("cheat_hide_game_hud", 0),
            getInt("cheat_debug_menu", 0)
        };
    }
}
