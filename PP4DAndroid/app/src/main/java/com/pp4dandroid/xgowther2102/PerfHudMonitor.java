package com.pp4dandroid.xgowther2102;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * PDG3-style hardware performance metrics monitor.
 * Samples CPU/GPU clocks & load, RAM, temperature and engine FPS/audio stats
 * strictly on a single background daemon thread (~1 Hz) only while enabled.
 */
public final class PerfHudMonitor {
    public static final int STYLE_OFF      = 0;
    public static final int STYLE_FPS      = 1;
    public static final int STYLE_COMPACT  = 2;
    public static final int STYLE_DETAILED = 3;

    public static final int POS_LEFT   = 0;
    public static final int POS_CENTER = 1;
    public static final int POS_RIGHT  = 2;

    public interface Listener {
        void onBarUpdated(CharSequence bar);
    }

    private static final class Sample {
        int cpuMaxMhz = -1;
        int cpuLoadPct = -1;
        int gpuMhz = -1;
        int gpuLoadPct = -1;
        int appRamMb = -1;
        long sysUsedMb = -1L;
        long sysTotalMb = -1L;
        float tempC = -1f;
    }

    private static final Pattern PAT_FPS = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)\\s*FPS", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAT_AMS = Pattern.compile("([0-9]+)\\s*ms", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAT_UR  = Pattern.compile("([0-9]+)\\s*UR", Pattern.CASE_INSENSITIVE);

    private final Context appCtx;
    private final Listener listener;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private ExecutorService exec;
    private volatile boolean running = false;
    private volatile boolean busy = false;

    private volatile int style = STYLE_COMPACT;
    private volatile boolean showFrametime = true;
    private volatile boolean showCpu = true;
    private volatile boolean showGpu = true;
    private volatile boolean showRam = true;
    private volatile boolean showTemp = true;
    private volatile boolean showAudio = true;

    private volatile String engineDebugRaw = "";
    private long prevProcTicks = -1L;
    private long prevSampleNs = -1L;

    private final Runnable tickTask = new Runnable() {
        @Override
        public void run() {
            if (!running || style == STYLE_OFF) return;
            sampleAsync();
            uiHandler.postDelayed(this, 1000L);
        }
    };

    public PerfHudMonitor(Context ctx, Listener listener) {
        this.appCtx = ctx.getApplicationContext();
        this.listener = listener;
    }

    public static int parseStyle(String s) {
        if (s == null) return STYLE_COMPACT;
        String low = s.trim().toLowerCase(Locale.ROOT);
        if ("off".equals(low) || "0".equals(low)) return STYLE_OFF;
        if ("fps".equals(low) || "1".equals(low)) return STYLE_FPS;
        if ("detailed".equals(low) || "full".equals(low) || "3".equals(low)) return STYLE_DETAILED;
        return STYLE_COMPACT;
    }

    public static String styleKey(int st) {
        if (st == STYLE_OFF) return "off";
        if (st == STYLE_FPS) return "fps";
        if (st == STYLE_DETAILED) return "detailed";
        return "compact";
    }

    public void configure(IniStore ini) {
        if (ini == null) return;
        boolean masterOn = ini.getInt("debug_hud", 1) != 0;
        int st = parseStyle(ini.getStr("perf_hud_style", "compact"));
        this.style = masterOn ? st : STYLE_OFF;
        this.showFrametime = ini.getInt("perf_show_frametime", 1) != 0;
        this.showCpu = ini.getInt("perf_show_cpu", 1) != 0;
        this.showGpu = ini.getInt("perf_show_gpu", 1) != 0;
        this.showRam = ini.getInt("perf_show_ram", 1) != 0;
        this.showTemp = ini.getInt("perf_show_temp", 1) != 0;
        this.showAudio = ini.getInt("perf_show_audio", 1) != 0;
    }

    public int getStyle() {
        return style;
    }

    public void setEngineDebugText(String raw) {
        engineDebugRaw = (raw != null) ? raw : "";
    }

    public void start() {
        if (style == STYLE_OFF) {
            stop();
            return;
        }
        if (exec == null || exec.isShutdown()) {
            exec = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "pp4d-perf-hud");
                t.setDaemon(true);
                return t;
            });
        }
        if (running) {
            sampleAsync();
            return;
        }
        running = true;
        uiHandler.removeCallbacks(tickTask);
        sampleAsync();
        uiHandler.postDelayed(tickTask, 1000L);
    }

    public void stop() {
        running = false;
        uiHandler.removeCallbacks(tickTask);
    }

    public void shutdown() {
        stop();
        if (exec != null) {
            exec.shutdownNow();
            exec = null;
        }
    }

    private void sampleAsync() {
        if (busy || exec == null || exec.isShutdown() || style == STYLE_OFF) return;
        final int curStyle = style;
        final String eng = engineDebugRaw;
        busy = true;
        try {
            exec.execute(() -> {
                try {
                    Sample s = (curStyle != STYLE_FPS) ? sampleHardware() : null;
                    final CharSequence bar = formatBar(curStyle, eng, s);
                    uiHandler.post(() -> {
                        busy = false;
                        if (running && listener != null) listener.onBarUpdated(bar);
                    });
                } catch (Throwable ignored) {
                    busy = false;
                }
            });
        } catch (Throwable ignored) {
            busy = false;
        }
    }

    private CharSequence formatBar(int st, String eng, Sample perf) {
        double fps = -1.0;
        int audioMs = -1;
        int ur = -1;
        if (eng != null && !eng.isEmpty()) {
            Matcher mf = PAT_FPS.matcher(eng);
            if (mf.find()) {
                try { fps = Double.parseDouble(mf.group(1)); } catch (Throwable ignored) {}
            }
            Matcher ma = PAT_AMS.matcher(eng);
            if (ma.find()) {
                try { audioMs = Integer.parseInt(ma.group(1)); } catch (Throwable ignored) {}
            }
            Matcher mu = PAT_UR.matcher(eng);
            if (mu.find()) {
                try { ur = Integer.parseInt(mu.group(1)); } catch (Throwable ignored) {}
            }
        }

        SpannableStringBuilder bar = new SpannableStringBuilder();
        if (fps > 0.05) {
            int col = fps >= 45.0 ? 0xFF5CE68C : (fps >= 25.0 ? 0xFFFFC857 : 0xFFFF6B6B);
            appendColored(bar, String.format(Locale.US, "%.1f FPS", fps), col);
        } else {
            appendColored(bar, "-- FPS", 0xFF5CE68C);
        }

        if (st != STYLE_FPS) {
            boolean detailed = (st == STYLE_DETAILED);
            if ((showFrametime || detailed) && fps > 0.1) {
                double frameMs = 1000.0 / fps;
                appendColored(bar, String.format(Locale.US, " | %.1fms", frameMs), 0xFFD6D1C9);
            }
            if (perf != null) {
                if (showCpu && (perf.cpuMaxMhz > 0 || perf.cpuLoadPct >= 0)) {
                    appendColored(bar, " | CPU ", 0xFFF2ECE1);
                    StringBuilder v = new StringBuilder();
                    if (perf.cpuMaxMhz >= 1000) v.append(String.format(Locale.US, "%.2fG", perf.cpuMaxMhz / 1000.0));
                    else if (perf.cpuMaxMhz > 0) v.append(perf.cpuMaxMhz).append('M');
                    if (perf.cpuLoadPct >= 0) {
                        if (v.length() > 0) v.append(' ');
                        v.append(perf.cpuLoadPct).append('%');
                    }
                    appendColored(bar, v.toString(), 0xFFE6EDF7);
                }
                if (showGpu && (perf.gpuMhz > 0 || perf.gpuLoadPct >= 0)) {
                    appendColored(bar, " | GPU ", 0xFFF2ECE1);
                    StringBuilder v = new StringBuilder();
                    if (perf.gpuMhz > 0) v.append(perf.gpuMhz).append('M');
                    if (perf.gpuLoadPct >= 0) {
                        if (v.length() > 0) v.append(' ');
                        v.append(perf.gpuLoadPct).append('%');
                    }
                    appendColored(bar, v.toString(), 0xFFE6EDF7);
                }
                if (showRam && (perf.appRamMb > 0 || perf.sysTotalMb > 0)) {
                    appendColored(bar, " | RAM ", 0xFFF2ECE1);
                    String ramStr;
                    if (detailed && perf.appRamMb > 0 && perf.sysTotalMb > 0) {
                        ramStr = perf.appRamMb + "M ("
                            + String.format(Locale.US, "%.1f/%.1fG", perf.sysUsedMb / 1024.0, perf.sysTotalMb / 1024.0) + ")";
                    } else if (perf.appRamMb > 0 && perf.sysTotalMb > 0) {
                        ramStr = perf.appRamMb + "M/" + String.format(Locale.US, "%.1fG", perf.sysTotalMb / 1024.0);
                    } else if (perf.appRamMb > 0) {
                        ramStr = perf.appRamMb + "M";
                    } else {
                        ramStr = String.format(Locale.US, "%.1f/%.1fG", perf.sysUsedMb / 1024.0, perf.sysTotalMb / 1024.0);
                    }
                    appendColored(bar, ramStr, 0xFFE6EDF7);
                }
                if ((showTemp || detailed) && perf.tempC > 0f) {
                    int tc = perf.tempC >= 43f ? 0xFFFF6B6B : (perf.tempC >= 38f ? 0xFFFFC857 : 0xFFE6EDF7);
                    appendColored(bar, String.format(Locale.US, " | %.0f\u00B0C", perf.tempC), tc);
                }
            }
            if ((showAudio || detailed) && audioMs >= 0) {
                appendColored(bar, " | AUD ", 0xFFF2ECE1);
                appendColored(bar, audioMs + "ms", 0xFFE6EDF7);
                if (ur >= 0) {
                    appendColored(bar, " " + ur + "UR", ur > 0 ? 0xFFFF6B6B : 0xFF5CE68C);
                }
            }
        }
        return bar;
    }

    private static void appendColored(SpannableStringBuilder sb, String txt, int col) {
        int s = sb.length();
        sb.append(txt);
        sb.setSpan(new ForegroundColorSpan(col), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private Sample sampleHardware() {
        Sample p = new Sample();
        int peakKhz = -1;
        for (int i = 0; i < 16; i++) {
            long khz = readSysLong("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq");
            if (khz > peakKhz) peakKhz = (int) khz;
        }
        if (peakKhz > 0) p.cpuMaxMhz = peakKhz / 1000;

        long nowNs = System.nanoTime();
        long procTicks = readSelfCpuTicks();
        if (procTicks >= 0 && prevProcTicks >= 0 && prevSampleNs > 0) {
            double dtSec = (nowNs - prevSampleNs) / 1_000_000_000.0;
            if (dtSec > 0.05) {
                int cores = Math.max(1, Runtime.getRuntime().availableProcessors());
                double pct = ((procTicks - prevProcTicks) / 100.0) / (dtSec * cores) * 100.0;
                p.cpuLoadPct = Math.max(0, Math.min(100, (int) Math.round(pct)));
            }
        }
        if (procTicks >= 0) {
            prevProcTicks = procTicks;
            prevSampleNs = nowNs;
        }

        long gpuClkMhz = readSysLong("/sys/class/kgsl/kgsl-3d0/clock_mhz");
        if (gpuClkMhz > 0) {
            p.gpuMhz = (int) gpuClkMhz;
        } else {
            long hz = readSysLong("/sys/class/kgsl/kgsl-3d0/gpuclk");
            if (hz <= 0) hz = readSysLong("/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq");
            if (hz <= 0) hz = readSysLong("/sys/kernel/gpu/gpu_clock");
            if (hz <= 0) hz = readSysLong("/sys/class/misc/mali0/device/clock");
            if (hz <= 0) hz = readSysLong("/sys/class/misc/mali0/device/devfreq/devfreq0/cur_freq");
            if (hz <= 0) hz = readSysLong("/sys/module/ged/parameters/gpu_cur_freq");
            if (hz <= 0) hz = readDevfreqGpuFreqHz();
            if (hz > 1_000_000L) p.gpuMhz = (int) (hz / 1_000_000L);
            else if (hz > 10_000L) p.gpuMhz = (int) (hz / 1_000L);
            else if (hz > 0L) p.gpuMhz = (int) hz;
        }
        p.gpuLoadPct = readGpuBusyPct();

        long rssPages = readSelfRssPages();
        if (rssPages > 0) p.appRamMb = (int) ((rssPages * 4096L) / (1024L * 1024L));
        try {
            ActivityManager am = (ActivityManager) appCtx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                p.sysTotalMb = mi.totalMem / (1024L * 1024L);
                p.sysUsedMb = Math.max(0L, (mi.totalMem - mi.availMem) / (1024L * 1024L));
            }
        } catch (Throwable ignored) {}
        try {
            Intent bat = appCtx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bat != null) {
                int tTenths = bat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
                if (tTenths > 0) p.tempC = tTenths / 10f;
            }
        } catch (Throwable ignored) {}
        return p;
    }

    private static long readDevfreqGpuFreqHz() {
        try {
            File devfreq = new File("/sys/class/devfreq");
            File[] dirs = devfreq.listFiles();
            if (dirs == null) return -1L;
            for (File d : dirs) {
                String n = d.getName().toLowerCase(Locale.ROOT);
                if (n.contains("mali") || n.contains("gpu") || n.contains("kgsl")) {
                    long v = readSysLong(new File(d, "cur_freq").getAbsolutePath());
                    if (v > 0L) return v;
                }
            }
        } catch (Throwable ignored) {}
        return -1L;
    }

    private static int readGpuBusyPct() {
        int pct = readFirstInt("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage");
        if (pct >= 0) return Math.max(0, Math.min(100, pct));
        try (BufferedReader br = new BufferedReader(new FileReader("/sys/class/kgsl/kgsl-3d0/gpubusy"))) {
            String line = br.readLine();
            if (line != null) {
                String[] parts = line.trim().split("\\s+");
                if (parts.length >= 2) {
                    long busy = Long.parseLong(parts[0]);
                    long total = Long.parseLong(parts[1]);
                    if (total > 0) return Math.max(0, Math.min(100, (int) Math.round((busy * 100.0) / total)));
                }
            }
        } catch (Throwable ignored) {}
        String[] maliPaths = {
            "/sys/module/ged/parameters/gpu_loading",
            "/sys/kernel/gpu/gpu_busy",
            "/sys/class/misc/mali0/device/utilization",
            "/proc/mali/utilization"
        };
        for (String path : maliPaths) {
            int val = readFirstInt(path);
            if (val >= 0) return Math.max(0, Math.min(100, val));
        }
        return -1;
    }

    private static long readSysLong(String path) {
        try (BufferedReader br = new BufferedReader(new FileReader(path))) {
            String line = br.readLine();
            if (line == null) return -1L;
            return Long.parseLong(line.trim());
        } catch (Throwable ignored) {
            return -1L;
        }
    }

    private static int readFirstInt(String path) {
        try (BufferedReader br = new BufferedReader(new FileReader(path))) {
            String line = br.readLine();
            if (line == null) return -1;
            Matcher m = Pattern.compile("(\\d+)").matcher(line);
            if (m.find()) return Integer.parseInt(m.group(1));
        } catch (Throwable ignored) {}
        return -1;
    }

    private static long readSelfCpuTicks() {
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/self/stat"))) {
            String line = br.readLine();
            if (line == null) return -1L;
            int rp = line.lastIndexOf(')');
            if (rp < 0 || rp + 2 >= line.length()) return -1L;
            String[] fields = line.substring(rp + 2).trim().split("\\s+");
            if (fields.length > 13) {
                return Long.parseLong(fields[11]) + Long.parseLong(fields[12]);
            }
        } catch (Throwable ignored) {}
        return -1L;
    }

    private static long readSelfRssPages() {
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/self/statm"))) {
            String line = br.readLine();
            if (line == null) return -1L;
            String[] parts = line.trim().split("\\s+");
            if (parts.length >= 2) return Long.parseLong(parts[1]);
        } catch (Throwable ignored) {}
        return -1L;
    }
}
