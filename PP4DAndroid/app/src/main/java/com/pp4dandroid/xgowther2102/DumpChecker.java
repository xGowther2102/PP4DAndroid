package com.pp4dandroid.xgowther2102;

import android.app.ActivityManager;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public final class DumpChecker {
    public static final class IntegrityItem {
        public static final int STATUS_OK = 0;
        public static final int STATUS_WARN = 1;
        public static final int STATUS_MISSING = 2;
        public static final int STATUS_OPTIONAL = 3;

        public final String name;
        public final String relPath;
        public final int status;
        public final String detail;

        public IntegrityItem(String name, String relPath, int status, String detail) {
            this.name = name;
            this.relPath = relPath;
            this.status = status;
            this.detail = detail;
        }
    }

    public final boolean hasStoragePerm;
    public final boolean hasEboot;
    public final boolean hasCpk;
    public final boolean hasParamSfo;
    public final boolean hasVitaCpk;
    public final boolean hasTrophyTrp;
    public final boolean hasGxm;
    public final boolean hasGpu;
    public final boolean allReady;
    public final long ebootBytes;
    public final long cpkBytes;
    public final long paramSfoBytes;
    public final long vitaCpkBytes;
    public final long trophyTrpBytes;
    public final long gxmBytes;
    public final long gpuBytes;
    public final int saveFiles;
    public final long saveBytes;
    public final int backupCount;
    public final int recipeLines;
    public final int shaderCacheFiles;
    public final long shaderCacheBytes;
    public final long perfLogBytes;
    public final long perfLogPrevBytes;
    public final long crashLogBytes;
    public final long crashLogPrevBytes;
    public final long crashLogMtime;
    public final List<String> misplacedNotes;

    private DumpChecker(boolean hasStoragePerm, File root) {
        this.hasStoragePerm = hasStoragePerm;
        File eboot = new File(root, "PCSE00764/eboot.bin");
        File cpk = new File(root, "PCSE00764/data/data.cpk");
        File sfo = new File(root, "PCSE00764/sce_sys/param.sfo");
        File vitaCpk = new File(root, "PCSE00764/data/vita.cpk");
        File trp = TrophyPackReader.findTrpFile(root);
        File gxm = new File(root, "fw374/libgxm_es4.suprx.elf");
        File gpu = new File(root, "fw374/libgpu_es4.suprx.elf");

        this.hasEboot = eboot.isFile();
        this.ebootBytes = this.hasEboot ? eboot.length() : 0L;
        this.hasCpk = cpk.isFile();
        this.cpkBytes = this.hasCpk ? cpk.length() : 0L;
        this.hasParamSfo = sfo.isFile();
        this.paramSfoBytes = this.hasParamSfo ? sfo.length() : 0L;
        this.hasVitaCpk = vitaCpk.isFile();
        this.vitaCpkBytes = this.hasVitaCpk ? vitaCpk.length() : 0L;
        this.hasTrophyTrp = trp != null && trp.isFile();
        this.trophyTrpBytes = this.hasTrophyTrp ? trp.length() : 0L;
        this.hasGxm = gxm.isFile();
        this.gxmBytes = this.hasGxm ? gxm.length() : 0L;
        this.hasGpu = gpu.isFile();
        this.gpuBytes = this.hasGpu ? gpu.length() : 0L;
        this.allReady = hasStoragePerm && hasEboot && hasCpk && hasVitaCpk && hasParamSfo && hasGxm && hasGpu;

        long[] saveStats = dirStats(new File(root, "save"));
        this.saveFiles = (int) saveStats[0];
        this.saveBytes = saveStats[1];

        File[] bks = listSaveBackups();
        this.backupCount = bks != null ? bks.length : 0;

        File shDir = new File(root, "shader_cache");
        long[] shStats = dirStats(shDir);
        this.shaderCacheFiles = (int) shStats[0];
        this.shaderCacheBytes = shStats[1];
        this.recipeLines = countLines(new File(shDir, "recipes.txt"));

        File perf = new File(root, "pp4d_perf.log");
        this.perfLogBytes = perf.isFile() ? perf.length() : 0L;
        File perfPrev = new File(root, "pp4d_perf.prev.log");
        this.perfLogPrevBytes = perfPrev.isFile() ? perfPrev.length() : 0L;
        File crash = new File(root, "pp4d_crash.log");
        this.crashLogBytes = crash.isFile() ? crash.length() : 0L;
        this.crashLogMtime = crash.isFile() ? crash.lastModified() : 0L;
        File crashPrev = new File(root, "pp4d_crash.prev.log");
        this.crashLogPrevBytes = crashPrev.isFile() ? crashPrev.length() : 0L;

        this.misplacedNotes = hasStoragePerm ? scanMisplaced(root) : new ArrayList<>();
    }

    public static DumpChecker inspect() {
        boolean perm = Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager();
        File root = new File(IniStore.BASE_DIR);
        return new DumpChecker(perm, root);
    }

    public static boolean ensureFolderTree() {
        String[] dirs = {
            "PCSE00764/data",
            "PCSE00764/sce_sys",
            "fw374",
            "save",
            "shader_cache",
            "backups"
        };
        boolean ok = true;
        File root = new File(IniStore.BASE_DIR);
        if (!root.exists() && !root.mkdirs()) ok = false;
        for (String rel : dirs) {
            File d = new File(root, rel);
            if (!d.exists() && !d.mkdirs()) ok = false;
        }
        return ok;
    }

    private static List<String> scanMisplaced(File root) {
        List<String> notes = new ArrayList<>();
        scanMisplacedDir(root, 0, notes);
        return notes;
    }

    private static void scanMisplacedDir(File dir, int depth, List<String> notes) {
        if (dir == null || !dir.isDirectory() || depth > 2 || notes.size() >= 8) return;
        File[] list = dir.listFiles();
        if (list == null) return;
        String base = new File(IniStore.BASE_DIR).getAbsolutePath();
        for (File f : list) {
            if (notes.size() >= 8) break;
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (f.isDirectory()) {
                if (n.equals("save") || n.equals("backups") || n.equals("shader_cache") || n.equals("sce_sys")) continue;
                scanMisplacedDir(f, depth + 1, notes);
                continue;
            }
            String rel = f.getAbsolutePath().substring(Math.min(f.getAbsolutePath().length(), base.length() + 1)).replace('\\', '/');
            if (n.equals("eboot.bin") && !rel.equalsIgnoreCase("PCSE00764/eboot.bin")) {
                notes.add("eboot.bin encontrado en '" + rel + "' -> mu\u00E9velo a PCSE00764/eboot.bin");
            } else if (n.equals("data.cpk") && !rel.equalsIgnoreCase("PCSE00764/data/data.cpk")) {
                notes.add("data.cpk encontrado en '" + rel + "' -> mu\u00E9velo a PCSE00764/data/data.cpk");
            } else if (n.equals("vita.cpk") && !rel.equalsIgnoreCase("PCSE00764/data/vita.cpk")) {
                notes.add("vita.cpk encontrado en '" + rel + "' -> mu\u00E9velo a PCSE00764/data/vita.cpk");
            } else if (n.equals("param.sfo") && !rel.equalsIgnoreCase("PCSE00764/sce_sys/param.sfo")) {
                notes.add("param.sfo encontrado en '" + rel + "' -> mu\u00E9velo a PCSE00764/sce_sys/param.sfo");
            } else if ((n.equals("libgxm_es4.suprx.elf") || n.equals("libgpu_es4.suprx.elf"))
                && !rel.toLowerCase(Locale.ROOT).startsWith("fw374/")) {
                notes.add(f.getName() + " encontrado en '" + rel + "' -> mu\u00E9velo a fw374/");
            } else if (n.equals("psvupdat.pup")) {
                notes.add("PSVUPDAT.PUP detectado en '" + rel + "' (extrae libgxm_es4/libgpu_es4.suprx.elf a fw374/)");
            }
        }
    }

    private static byte[] readHead(File f, int len) {
        byte[] buf = new byte[len];
        try (FileInputStream fis = new FileInputStream(f)) {
            int n = fis.read(buf);
            if (n < len) return n <= 0 ? new byte[0] : Arrays.copyOf(buf, n);
            return buf;
        } catch (Exception e) {
            return new byte[0];
        }
    }

    private static boolean matchBytes(byte[] data, int... magic) {
        if (data == null || data.length < magic.length) return false;
        for (int i = 0; i < magic.length; i++) {
            if ((data[i] & 0xFF) != magic[i]) return false;
        }
        return true;
    }

    private static String hexHead(byte[] b) {
        if (b == null || b.length == 0) return "empty";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(4, b.length); i++) {
            if (i > 0) sb.append(' ');
            sb.append(String.format(Locale.US, "%02X", b[i] & 0xFF));
        }
        return sb.toString();
    }

    public static List<IntegrityItem> runDeepVerify(boolean es) {
        List<IntegrityItem> out = new ArrayList<>();
        File root = new File(IniStore.BASE_DIR);
        boolean perm = Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager();
        out.add(new IntegrityItem(
            es ? "Permiso de almacenamiento" : "Storage permission",
            IniStore.BASE_DIR,
            perm ? IntegrityItem.STATUS_OK : IntegrityItem.STATUS_MISSING,
            perm ? (es ? "MANAGE_EXTERNAL_STORAGE concedido" : "MANAGE_EXTERNAL_STORAGE granted")
                 : (es ? "Sin acceso total a archivos" : "All-files access not granted")));

        /* eboot.bin (ELF or SCE FSELF) */
        File eboot = new File(root, "PCSE00764/eboot.bin");
        if (!eboot.isFile()) {
            out.add(new IntegrityItem("eboot.bin", "PCSE00764/eboot.bin", IntegrityItem.STATUS_MISSING,
                es ? "Archivo obligatorio no encontrado" : "Required file missing"));
        } else {
            byte[] h = readHead(eboot, 4);
            boolean isElf = matchBytes(h, 0x7F, 0x45, 0x4C, 0x46);
            boolean isSce = matchBytes(h, 0x53, 0x43, 0x45, 0x00);
            long sz = eboot.length();
            if ((isElf || isSce) && sz > 1024L * 1024L) {
                out.add(new IntegrityItem("eboot.bin", "PCSE00764/eboot.bin", IntegrityItem.STATUS_OK,
                    (isSce ? "SCE/FSELF" : "ELF") + " \u00B7 " + fmtBytes(sz)));
            } else {
                out.add(new IntegrityItem("eboot.bin", "PCSE00764/eboot.bin", IntegrityItem.STATUS_WARN,
                    (es ? "Cabecera/tama\u00F1o inesperado: " : "Unexpected header/size: ") + hexHead(h) + " \u00B7 " + fmtBytes(sz)));
            }
        }

        /* data.cpk (CPK magic) */
        File cpk = new File(root, "PCSE00764/data/data.cpk");
        if (!cpk.isFile()) {
            out.add(new IntegrityItem("data.cpk", "PCSE00764/data/data.cpk", IntegrityItem.STATUS_MISSING,
                es ? "Archivo obligatorio no encontrado" : "Required file missing"));
        } else {
            byte[] h = readHead(cpk, 4);
            boolean isCpk = matchBytes(h, 0x43, 0x50, 0x4B, 0x20);
            long sz = cpk.length();
            if (isCpk && sz > 50L * 1024L * 1024L) {
                out.add(new IntegrityItem("data.cpk", "PCSE00764/data/data.cpk", IntegrityItem.STATUS_OK,
                    "CRI CPK \u00B7 " + fmtBytes(sz)));
            } else {
                out.add(new IntegrityItem("data.cpk", "PCSE00764/data/data.cpk", IntegrityItem.STATUS_WARN,
                    (es ? "Cabecera/tama\u00F1o inesperado: " : "Unexpected header/size: ") + hexHead(h) + " \u00B7 " + fmtBytes(sz)));
            }
        }

        /* FW 3.74 ELF modules */
        String[] fwFiles = { "libgxm_es4.suprx.elf", "libgpu_es4.suprx.elf" };
        for (String fn : fwFiles) {
            File f = new File(root, "fw374/" + fn);
            if (!f.isFile()) {
                out.add(new IntegrityItem(fn, "fw374/" + fn, IntegrityItem.STATUS_MISSING,
                    es ? "Requerido (Firmware Vita 3.74)" : "Required (Vita 3.74 Firmware)"));
            } else {
                byte[] h = readHead(f, 4);
                boolean isElf = matchBytes(h, 0x7F, 0x45, 0x4C, 0x46);
                out.add(new IntegrityItem(fn, "fw374/" + fn,
                    isElf ? IntegrityItem.STATUS_OK : IntegrityItem.STATUS_WARN,
                    (isElf ? "ELF32" : ("Magic " + hexHead(h))) + " \u00B7 " + fmtBytes(f.length())));
            }
        }

        /* Required: param.sfo */
        File sfo = new File(root, "PCSE00764/sce_sys/param.sfo");
        if (!sfo.isFile()) {
            out.add(new IntegrityItem("param.sfo", "PCSE00764/sce_sys/param.sfo", IntegrityItem.STATUS_MISSING,
                es ? "Archivo obligatorio no encontrado" : "Required file missing"));
        } else {
            byte[] h = readHead(sfo, 4);
            boolean isPsf = matchBytes(h, 0x00, 0x50, 0x53, 0x46);
            out.add(new IntegrityItem("param.sfo", "PCSE00764/sce_sys/param.sfo",
                isPsf ? IntegrityItem.STATUS_OK : IntegrityItem.STATUS_WARN,
                (isPsf ? "PSF" : ("Magic " + hexHead(h))) + " \u00B7 " + fmtBytes(sfo.length())));
        }

        /* Required: vita.cpk */
        File vitaCpk = new File(root, "PCSE00764/data/vita.cpk");
        if (!vitaCpk.isFile()) {
            out.add(new IntegrityItem("vita.cpk", "PCSE00764/data/vita.cpk", IntegrityItem.STATUS_MISSING,
                es ? "Archivo obligatorio no encontrado" : "Required file missing"));
        } else {
            byte[] h = readHead(vitaCpk, 4);
            boolean isCpk = matchBytes(h, 0x43, 0x50, 0x4B, 0x20);
            long sz = vitaCpk.length();
            if (isCpk && sz > 50L * 1024L * 1024L) {
                out.add(new IntegrityItem("vita.cpk", "PCSE00764/data/vita.cpk", IntegrityItem.STATUS_OK,
                    "CRI CPK \u00B7 " + fmtBytes(sz)));
            } else {
                out.add(new IntegrityItem("vita.cpk", "PCSE00764/data/vita.cpk", IntegrityItem.STATUS_WARN,
                    (es ? "Cabecera/tama\u00F1o inesperado: " : "Unexpected header/size: ") + hexHead(h) + " \u00B7 " + fmtBytes(sz)));
            }
        }

        /* Required: TROPHY.TRP */
        File trp = TrophyPackReader.findTrpFile(root);
        if (trp == null || !trp.isFile()) {
            out.add(new IntegrityItem("TROPHY.TRP", "PCSE00764/sce_sys/trophy/NPWR09381_00/TROPHY.TRP",
                IntegrityItem.STATUS_MISSING,
                es ? "Archivo obligatorio no encontrado" : "Required file missing"));
        } else {
            byte[] h = readHead(trp, 4);
            boolean isTrp = matchBytes(h, 0xDC, 0xA2, 0x4D, 0x00);
            out.add(new IntegrityItem("TROPHY.TRP", "PCSE00764/sce_sys/trophy/NPWR09381_00/TROPHY.TRP",
                isTrp ? IntegrityItem.STATUS_OK : IntegrityItem.STATUS_WARN,
                (isTrp ? "TRP" : ("Magic " + hexHead(h))) + " \u00B7 " + fmtBytes(trp.length())));
        }

        return out;
    }

    private static long[] dirStats(File dir) {
        long[] out = new long[] { 0, 0 };
        if (dir == null || !dir.isDirectory()) return out;
        File[] list = dir.listFiles();
        if (list == null) return out;
        for (File f : list) {
            if (f.isDirectory()) {
                long[] sub = dirStats(f);
                out[0] += sub[0];
                out[1] += sub[1];
            } else if (f.isFile()) {
                out[0]++;
                out[1] += f.length();
            }
        }
        return out;
    }

    private static int countLines(File f) {
        if (f == null || !f.isFile() || !f.canRead()) return 0;
        int n = 0;
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            while (br.readLine() != null) n++;
        } catch (Exception ignored) {
        }
        return n;
    }

    private static String readLogTail(File f, int maxLines, String emptyMsg) {
        if (f == null || !f.isFile() || !f.canRead()) return emptyMsg;
        ArrayList<String> lines = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = br.readLine()) != null) {
                lines.add(line);
                if (lines.size() > maxLines) lines.remove(0);
            }
        } catch (Exception e) {
            return "Error: " + e.getMessage();
        }
        if (lines.isEmpty()) return emptyMsg;
        StringBuilder sb = new StringBuilder();
        for (String s : lines) sb.append(s).append('\n');
        return sb.toString();
    }

    public static String readPerfLogTail(int maxLines) {
        return readLogTail(new File(IniStore.BASE_DIR, "pp4d_perf.log"), maxLines,
            "(sin pp4d_perf.log todavia / no log yet)");
    }

    public static String readPerfLogPrevTail(int maxLines) {
        return readLogTail(new File(IniStore.BASE_DIR, "pp4d_perf.prev.log"), maxLines,
            "(sin pp4d_perf.prev.log todavia / no previous session log)");
    }

    public static String readCrashLogTail(int maxLines) {
        return readLogTail(new File(IniStore.BASE_DIR, "pp4d_crash.log"), maxLines,
            "(sin crashes registrados / no crashes recorded)");
    }

    private static volatile boolean sCrashInstalled = false;

    public static void installJavaCrashHandler(final Context ctx, final String procLabel) {
        if (sCrashInstalled) return;
        sCrashInstalled = true;
        final Context appCtx = ctx != null ? ctx.getApplicationContext() : null;
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                File root = new File(IniStore.BASE_DIR);
                if (!root.exists()) root.mkdirs();
                File crashFile = new File(root, "pp4d_crash.log");
                File crashPrev = new File(root, "pp4d_crash.prev.log");
                if (crashFile.isFile() && crashFile.length() > 0L) {
                    if (crashPrev.exists()) crashPrev.delete();
                    crashFile.renameTo(crashPrev);
                }
                String stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
                String ver = "unknown";
                if (appCtx != null) {
                    try {
                        ver = appCtx.getPackageManager().getPackageInfo(appCtx.getPackageName(), 0).versionName;
                    } catch (Throwable ignored) {}
                }
                StringWriter sw = new StringWriter();
                throwable.printStackTrace(new PrintWriter(sw));
                StringBuilder sb = new StringBuilder();
                sb.append("=== PP4DAndroid JAVA CRASH ===\n");
                sb.append("time: ").append(stamp).append('\n');
                sb.append("process: ").append(procLabel != null ? procLabel : "app").append('\n');
                sb.append("version: ").append(ver).append('\n');
                sb.append("thread: ").append(thread != null ? thread.getName() : "?").append('\n');
                sb.append("device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                  .append(" (API ").append(Build.VERSION.SDK_INT).append(" / ").append(Build.VERSION.RELEASE).append(")\n");
                if (appCtx != null) {
                    try {
                        ActivityManager am = (ActivityManager) appCtx.getSystemService(Context.ACTIVITY_SERVICE);
                        if (am != null) {
                            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                            am.getMemoryInfo(mi);
                            sb.append("ram: ").append(fmtBytes(mi.availMem)).append(" / ").append(fmtBytes(mi.totalMem))
                              .append(" low=").append(mi.lowMemory).append('\n');
                        }
                    } catch (Throwable ignored) {}
                }
                sb.append('\n').append(sw.toString()).append('\n');
                try (FileOutputStream fos = new FileOutputStream(crashFile)) {
                    fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
                }
                File perfFile = new File(root, "pp4d_perf.log");
                String summary = "[CRASH-JAVA] " + stamp + " proc=" + procLabel + " " + throwable.getClass().getSimpleName()
                    + ": " + String.valueOf(throwable.getMessage()) + "\n";
                try (FileOutputStream pfos = new FileOutputStream(perfFile, true)) {
                    pfos.write(summary.getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
            } finally {
                if (prev != null) prev.uncaughtException(thread, throwable);
            }
        });
    }

    public static String buildDiagnosticsReport(Context ctx, IniStore ini, boolean es) {
        File root = new File(IniStore.BASE_DIR);
        DumpChecker dc = inspect();
        String stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        String ver = "0.2.0-alpha";
        long verCode = 0L;
        if (ctx != null) {
            try {
                android.content.pm.PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
                if (pi.versionName != null) ver = pi.versionName;
                verCode = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
            } catch (Throwable ignored) {}
        }
        StringBuilder rep = new StringBuilder();
        rep.append("=== PP4DAndroid Diagnostics ===\n");
        rep.append("Timestamp: ").append(stamp).append('\n');
        rep.append("Package: ").append(ctx != null ? ctx.getPackageName() : "com.pp4dandroid.xgowther2102").append('\n');
        rep.append("Version: ").append(ver).append(" (code ").append(verCode).append(")\n");
        rep.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        rep.append("Board/HW: ").append(Build.BOARD).append(" / ").append(Build.HARDWARE).append('\n');
        if (Build.VERSION.SDK_INT >= 31) {
            rep.append("SoC: ").append(Build.SOC_MANUFACTURER).append(' ').append(Build.SOC_MODEL).append('\n');
        }
        rep.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        rep.append("ABIs: ").append(Arrays.toString(Build.SUPPORTED_ABIS)).append('\n');
        rep.append("Locale: ").append(Locale.getDefault().toString()).append('\n');
        if (ctx != null) {
            try {
                ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) {
                    ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                    am.getMemoryInfo(mi);
                    rep.append("RAM: ").append(fmtBytes(mi.availMem)).append(" free / ")
                       .append(fmtBytes(mi.totalMem)).append(" total (lowMem=").append(mi.lowMemory).append(")\n");
                }
            } catch (Throwable ignored) {}
        }
        try {
            File statDir = root.exists() ? root : Environment.getExternalStorageDirectory();
            StatFs sf = new StatFs(statDir.getAbsolutePath());
            rep.append("Storage: ").append(fmtBytes(sf.getAvailableBytes())).append(" free / ")
               .append(fmtBytes(sf.getTotalBytes())).append(" total\n");
        } catch (Throwable ignored) {}

        rep.append("\nLogs & Crashes:\n");
        rep.append("  pp4d_perf.log: ").append(fmtBytes(dc.perfLogBytes)).append('\n');
        rep.append("  pp4d_perf.prev.log: ").append(fmtBytes(dc.perfLogPrevBytes)).append('\n');
        rep.append("  pp4d_crash.log: ").append(fmtBytes(dc.crashLogBytes));
        if (dc.crashLogMtime > 0L) {
            rep.append(" (").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date(dc.crashLogMtime))).append(')');
        }
        rep.append('\n');
        rep.append("  pp4d_crash.prev.log: ").append(fmtBytes(dc.crashLogPrevBytes)).append('\n');

        rep.append("\nRuntime:\n");
        rep.append("  RootKernelBoost: active=").append(RootKernelBoost.isApplied())
           .append(" summary=").append(RootKernelBoost.getLastSummary()).append('\n');
        rep.append("  Saves: ").append(dc.saveFiles).append(" files (").append(fmtBytes(dc.saveBytes))
           .append("), backups=").append(dc.backupCount).append('\n');
        rep.append("  ShaderCache: ").append(dc.shaderCacheFiles).append(" files (")
           .append(fmtBytes(dc.shaderCacheBytes)).append("), recipes=").append(dc.recipeLines).append('\n');

        rep.append("\nConnected Gamepads:\n");
        List<String> pads = GamepadUtils.listConnectedControllers(es);
        if (pads.isEmpty()) rep.append("  (none)\n");
        else for (String p : pads) rep.append("  - ").append(p).append('\n');

        rep.append("\nIntegrity Check:\n");
        for (IntegrityItem it : runDeepVerify(es)) {
            String tag = it.status == IntegrityItem.STATUS_OK ? "OK"
                : (it.status == IntegrityItem.STATUS_WARN ? "WARN" : "MISS");
            rep.append("  [").append(tag).append("] ").append(it.relPath).append(" -> ").append(it.detail).append('\n');
        }

        if (ini != null) {
            rep.append("\npp4d.ini:\n");
            for (Map.Entry<String, String> e : ini.snapshot().entrySet()) {
                rep.append("  ").append(e.getKey()).append('=').append(e.getValue()).append('\n');
            }
        }
        return rep.toString();
    }

    public static String backupSavesZip() {
        File saveDir = new File(IniStore.BASE_DIR, "save");
        if (!saveDir.isDirectory()) return null;
        File bakDir = new File(IniStore.BASE_DIR, "backups");
        if (!bakDir.exists() && !bakDir.mkdirs()) return null;
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        File out = new File(bakDir, "save_" + stamp + ".zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(out))) {
            zipDir(saveDir, saveDir, zos);
            return out.getAbsolutePath();
        } catch (Exception e) {
            if (out.exists()) out.delete();
            return null;
        }
    }

    public static File[] listSaveBackups() {
        File bakDir = new File(IniStore.BASE_DIR, "backups");
        if (!bakDir.isDirectory()) return new File[0];
        File[] files = bakDir.listFiles((dir, name) -> {
            String low = name.toLowerCase(Locale.ROOT);
            return low.startsWith("save_") && low.endsWith(".zip");
        });
        if (files == null || files.length == 0) return new File[0];
        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
        return files;
    }

    public static boolean restoreSaveBackup(File zipFile) {
        if (zipFile == null || !zipFile.isFile()) return false;
        File saveDir = new File(IniStore.BASE_DIR, "save");
        if (!saveDir.exists() && !saveDir.mkdirs()) return false;
        try {
            String canonicalBase = saveDir.getCanonicalPath() + File.separator;
            byte[] buf = new byte[16384];
            try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipFile))) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    File dest = new File(saveDir, entry.getName());
                    String canonicalDest = dest.getCanonicalPath();
                    if (!canonicalDest.startsWith(canonicalBase)) {
                        continue; // zip-slip guard
                    }
                    if (entry.isDirectory()) {
                        dest.mkdirs();
                    } else {
                        File parent = dest.getParentFile();
                        if (parent != null && !parent.exists()) parent.mkdirs();
                        try (FileOutputStream fos = new FileOutputStream(dest)) {
                            int n;
                            while ((n = zis.read(buf)) > 0) fos.write(buf, 0, n);
                        }
                    }
                    zis.closeEntry();
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static String exportLogBundleZip(Context ctx) {
        File root = new File(IniStore.BASE_DIR);
        File bakDir = new File(root, "backups");
        if (!bakDir.exists() && !bakDir.mkdirs()) return null;
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        File out = new File(bakDir, "pp4d_logs_" + stamp + ".zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(out))) {
            addFileToZip(new File(root, "pp4d_perf.log"), "pp4d_perf.log", zos);
            addFileToZip(new File(root, "pp4d_perf.prev.log"), "pp4d_perf.prev.log", zos);
            addFileToZip(new File(root, "pp4d_crash.log"), "pp4d_crash.log", zos);
            addFileToZip(new File(root, "pp4d_crash.prev.log"), "pp4d_crash.prev.log", zos);
            addFileToZip(IniStore.INI_FILE, "pp4d.ini", zos);
            addFileToZip(new File(root, "shader_cache/recipes.txt"), "recipes.txt", zos);

            IniStore ini = IniStore.loadDefault();
            String rep = buildDiagnosticsReport(ctx, ini, false);
            zos.putNextEntry(new ZipEntry("pp4d_diagnostics.txt"));
            zos.write(rep.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            return out.getAbsolutePath();
        } catch (Exception e) {
            if (out.exists()) out.delete();
            return null;
        }
    }

    private static void addFileToZip(File f, String name, ZipOutputStream zos) throws Exception {
        if (f == null || !f.isFile() || !f.canRead()) return;
        zos.putNextEntry(new ZipEntry(name));
        byte[] buf = new byte[16384];
        try (FileInputStream fis = new FileInputStream(f)) {
            int n;
            while ((n = fis.read(buf)) > 0) zos.write(buf, 0, n);
        }
        zos.closeEntry();
    }

    public static String importUriToTarget(Context ctx, Uri uri, String targetRelPath) {
        if (ctx == null || uri == null || targetRelPath == null) return null;
        File dst = new File(IniStore.BASE_DIR, targetRelPath);
        File parent = dst.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) return null;
        File tmp = new File(parent, dst.getName() + ".part");
        long total = 0;
        byte[] buf = new byte[65536];
        try (InputStream is = ctx.getContentResolver().openInputStream(uri);
             FileOutputStream fos = new FileOutputStream(tmp)) {
            if (is == null) return null;
            int n;
            while ((n = is.read(buf)) > 0) {
                fos.write(buf, 0, n);
                total += n;
            }
            fos.getFD().sync();
        } catch (Exception e) {
            if (tmp.exists()) tmp.delete();
            return null;
        }
        if (dst.exists()) dst.delete();
        if (!tmp.renameTo(dst)) return null;
        return dst.getName() + " (" + fmtBytes(total) + ")";
    }

    private static void zipDir(File root, File cur, ZipOutputStream zos) throws Exception {
        File[] list = cur.listFiles();
        if (list == null) return;
        byte[] buf = new byte[16384];
        String rootPath = root.getAbsolutePath();
        for (File f : list) {
            if (f.isDirectory()) {
                zipDir(root, f, zos);
            } else if (f.isFile()) {
                String rel = f.getAbsolutePath().substring(rootPath.length() + 1).replace('\\', '/');
                zos.putNextEntry(new ZipEntry(rel));
                try (FileInputStream fis = new FileInputStream(f)) {
                    int n;
                    while ((n = fis.read(buf)) > 0) zos.write(buf, 0, n);
                }
                zos.closeEntry();
            }
        }
    }

    public static int clearShaderCache() {
        File dir = new File(IniStore.BASE_DIR, "shader_cache");
        if (!dir.isDirectory()) return 0;
        File[] list = dir.listFiles();
        if (list == null) return 0;
        int n = 0;
        for (File f : list) {
            if (f.isFile() && f.delete()) n++;
        }
        return n;
    }

    public static String fmtBytes(long b) {
        if (b < 1024L) return b + " B";
        if (b < 1024L * 1024L) return String.format(Locale.US, "%.1f KB", b / 1024.0);
        if (b < 1024L * 1024L * 1024L) return String.format(Locale.US, "%.2f MB", b / (1024.0 * 1024.0));
        return String.format(Locale.US, "%.2f GB", b / (1024.0 * 1024.0 * 1024.0));
    }
}
