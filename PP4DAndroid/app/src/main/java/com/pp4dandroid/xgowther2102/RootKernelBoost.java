package com.pp4dandroid.xgowther2102;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * EXPERIMENTAL opt-in, strictly reversible root kernel boost helper via standard {@code su -c}.
 * Ported from PREO. Only modifies nodes that exist and were successfully read into
 * {@link #sSavedValues}, and restores every saved original value on pause or exit.
 */
public final class RootKernelBoost {
    public static final String TAG = "PP4D-RootBoost";

    public interface Callback {
        void onDone(ApplyResult result);
    }

    public static final class Result {
        public final boolean available;
        public final String summary;

        Result(boolean available, String summary) {
            this.available = available;
            this.summary = summary;
        }
    }

    public static final class ApplyResult {
        public final boolean applied;
        public final String summary;

        ApplyResult(boolean applied, String summary) {
            this.applied = applied;
            this.summary = summary;
        }
    }

    private static final long CMD_TIMEOUT_MS = 2500L;

    private static final String NODE_UCLAMP_MIN = "/dev/cpuctl/top-app/cpu.uclamp.min";
    private static final String NODE_UCLAMP_MAX = "/dev/cpuctl/top-app/cpu.uclamp.max";
    private static final String NODE_SCHEDTUNE_BOOST = "/dev/stune/top-app/schedtune.boost";
    private static final String NODE_CPU4_RESP = "/sys/devices/system/cpu/cpu4/cpufreq/schedutil/response_time_ms";
    private static final String NODE_CPU4_RATE = "/sys/devices/system/cpu/cpu4/cpufreq/schedutil/rate_limit_us";
    private static final String NODE_CPU7_RESP = "/sys/devices/system/cpu/cpu7/cpufreq/schedutil/response_time_ms";
    private static final String NODE_CPU7_RATE = "/sys/devices/system/cpu/cpu7/cpufreq/schedutil/rate_limit_us";
    private static final String NODE_THERMAL_SCONFIG = "/sys/class/thermal/thermal_message/sconfig";
    private static final String NODE_GPU_MIN_FREQ = "/sys/class/kgsl/kgsl-3d0/devfreq/min_freq";
    private static final String NODE_GPU_AVAIL_FREQS = "/sys/class/kgsl/kgsl-3d0/gpu_available_frequencies";

    private static final String[] READ_NODES = new String[] {
            NODE_UCLAMP_MIN,
            NODE_UCLAMP_MAX,
            NODE_SCHEDTUNE_BOOST,
            NODE_CPU4_RESP,
            NODE_CPU4_RATE,
            NODE_CPU7_RESP,
            NODE_CPU7_RATE,
            NODE_THERMAL_SCONFIG,
            NODE_GPU_MIN_FREQ,
    };

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "pp4d-root-boost");
        t.setDaemon(true);
        return t;
    });

    private static volatile boolean sActive = false;
    private static volatile String sLastSummary = "idle";
    private static final Map<String, String> sSavedValues = new LinkedHashMap<>();

    private RootKernelBoost() {}

    public static boolean isApplied() {
        return sActive;
    }

    public static String getLastSummary() {
        return sLastSummary;
    }

    public static Result probeRoot() {
        ExecOut out = runSu("id; cat /proc/version | head -n 1");
        if (!out.ok || !out.stdout.contains("uid=0")) {
            return new Result(false, "no_root");
        }
        String[] lines = out.stdout.trim().split("\\r?\\n");
        String ver = lines.length >= 2 ? lines[1].trim() : lines[0].trim();
        if (ver.length() > 80) ver = ver.substring(0, 80);
        return new Result(true, ver);
    }

    public static synchronized ApplyResult apply() {
        if (sActive) return new ApplyResult(true, "already_active (" + sLastSummary + ")");
        StringBuilder readCmd = new StringBuilder();
        for (String p : READ_NODES) {
            readCmd.append("[ -r ").append(p).append(" ] && printf '").append(p)
                   .append("=%s\\n' \"$(cat ").append(p).append(" 2>/dev/null)\"; ");
        }
        readCmd.append("[ -r ").append(NODE_GPU_AVAIL_FREQS)
               .append(" ] && printf 'AVAIL_GPU=%s\\n' \"$(cat ").append(NODE_GPU_AVAIL_FREQS)
               .append(" 2>/dev/null)\"; ");
        ExecOut readOut = runSu(readCmd.toString());
        if (!readOut.ok) {
            sLastSummary = "su_unavailable";
            return new ApplyResult(false, sLastSummary);
        }
        sSavedValues.clear();
        String availGpu = "";
        for (String line : readOut.stdout.split("\\r?\\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String k = line.substring(0, eq).trim();
            String v = line.substring(eq + 1).trim();
            if ("AVAIL_GPU".equals(k)) {
                availGpu = v;
            } else if (!v.isEmpty()) {
                sSavedValues.put(k, v);
            }
        }
        if (sSavedValues.isEmpty()) {
            sLastSummary = "no_nodes";
            return new ApplyResult(false, sLastSummary);
        }

        Map<String, String> targets = new LinkedHashMap<>();
        if (sSavedValues.containsKey(NODE_UCLAMP_MIN)) {
            targets.put(NODE_UCLAMP_MIN, "35");
            if (sSavedValues.containsKey(NODE_UCLAMP_MAX)) {
                targets.put(NODE_UCLAMP_MAX, "100");
            }
        } else if (sSavedValues.containsKey(NODE_SCHEDTUNE_BOOST)) {
            targets.put(NODE_SCHEDTUNE_BOOST, "35");
        }
        if (sSavedValues.containsKey(NODE_CPU4_RESP)) targets.put(NODE_CPU4_RESP, "4");
        if (sSavedValues.containsKey(NODE_CPU7_RESP)) targets.put(NODE_CPU7_RESP, "3");
        if (sSavedValues.containsKey(NODE_CPU4_RATE)) targets.put(NODE_CPU4_RATE, "500");
        if (sSavedValues.containsKey(NODE_CPU7_RATE)) targets.put(NODE_CPU7_RATE, "500");
        if ("0".equals(sSavedValues.get(NODE_THERMAL_SCONFIG))) {
            targets.put(NODE_THERMAL_SCONFIG, "9");
        }
        if (sSavedValues.containsKey(NODE_GPU_MIN_FREQ) && hasFreqToken(availGpu, "490000000")) {
            targets.put(NODE_GPU_MIN_FREQ, "490000000");
        }

        if (targets.isEmpty()) {
            sSavedValues.clear();
            sLastSummary = "no_targets";
            return new ApplyResult(false, sLastSummary);
        }

        StringBuilder writeCmd = new StringBuilder();
        StringBuilder applied = new StringBuilder();
        sSavedValues.keySet().retainAll(targets.keySet());
        for (Map.Entry<String, String> e : targets.entrySet()) {
            writeCmd.append("printf '%s' ").append(shellQuote(e.getValue()))
                    .append(" > ").append(e.getKey()).append(" 2>/dev/null; ");
            if (applied.length() > 0) applied.append(',');
            String shortName = e.getKey().substring(e.getKey().lastIndexOf('/') + 1);
            applied.append(shortName).append('=').append(e.getValue());
        }
        ExecOut writeOut = runSu(writeCmd.toString());
        if (!writeOut.ok) {
            sSavedValues.clear();
            sLastSummary = "write_failed";
            return new ApplyResult(false, sLastSummary);
        }
        sActive = true;
        sLastSummary = applied.toString();
        return new ApplyResult(true, sLastSummary);
    }

    public static synchronized void restore() {
        if (!sActive || sSavedValues.isEmpty()) {
            sActive = false;
            sSavedValues.clear();
            return;
        }
        StringBuilder cmd = new StringBuilder();
        for (Map.Entry<String, String> e : sSavedValues.entrySet()) {
            cmd.append("printf '%s' ").append(shellQuote(e.getValue()))
               .append(" > ").append(e.getKey()).append(" 2>/dev/null; ");
        }
        runSu(cmd.toString());
        sSavedValues.clear();
        sActive = false;
        sLastSummary = "restored";
    }

    public static void applyAsync(Callback cb) {
        EXEC.execute(() -> {
            ApplyResult res = apply();
            if (cb != null) cb.onDone(res);
        });
    }

    public static void restoreAsync() {
        EXEC.execute(RootKernelBoost::restore);
    }

    private static boolean hasFreqToken(String list, String token) {
        if (list == null || list.isEmpty()) return false;
        for (String t : list.trim().split("\\s+")) {
            if (token.equals(t)) return true;
        }
        return false;
    }

    private static String shellQuote(String s) {
        return "'" + s.replace("'", "'\"'\"'") + "'";
    }

    private static final class ExecOut {
        final boolean ok;
        final String stdout;

        ExecOut(boolean ok, String stdout) {
            this.ok = ok;
            this.stdout = stdout;
        }
    }

    private static ExecOut runSu(String script) {
        Process p = null;
        try {
            p = new ProcessBuilder("su", "-c", script)
                    .redirectErrorStream(false)
                    .start();
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            InputStream in = p.getInputStream();
            Thread reader = new Thread(() -> {
                try {
                    byte[] tmp = new byte[1024];
                    int n;
                    while ((n = in.read(tmp)) != -1) {
                        buf.write(tmp, 0, n);
                    }
                } catch (Throwable ignored) {}
            }, "pp4d-su-read");
            reader.setDaemon(true);
            reader.start();
            boolean finished = p.waitFor(CMD_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            if (!finished) {
                p.destroyForcibly();
                return new ExecOut(false, "");
            }
            reader.join(300L);
            return new ExecOut(p.exitValue() == 0, buf.toString(StandardCharsets.UTF_8.name()));
        } catch (Throwable t) {
            if (p != null) p.destroyForcibly();
            return new ExecOut(false, "");
        }
    }
}
