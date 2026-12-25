package com.pp4dandroid.xgowther2102;

import android.app.ActivityManager;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.provider.DocumentsContract;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.RandomAccessFile;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public final class DumpChecker {
    public enum ContentState {
        EN_CLARO,
        CIFRADO,
        AUSENTE
    }

    public static final class IntegrityItem {
        public static final int STATUS_OK = 0;
        public static final int STATUS_WARN = 1;
        public static final int STATUS_MISSING = 2;
        public static final int STATUS_OPTIONAL = 3;

        public final String name;
        public final String relPath;
        public final int status;
        public final ContentState state;
        public final String encryptionReason;
        public final String detail;

        public IntegrityItem(String name, String relPath, int status, String detail) {
            this(name, relPath, status,
                status == STATUS_MISSING ? ContentState.AUSENTE : ContentState.EN_CLARO,
                "", detail);
        }

        public IntegrityItem(String name, String relPath, int status,
                             ContentState state, String encryptionReason, String detail) {
            this.name = name;
            this.relPath = relPath;
            this.status = status;
            this.state = state == null
                ? (status == STATUS_MISSING ? ContentState.AUSENTE : ContentState.EN_CLARO)
                : state;
            this.encryptionReason = encryptionReason == null ? "" : encryptionReason;
            this.detail = detail == null ? "" : detail;
        }
    }

    public static final class DlcScanResult {
        public final int validCount;
        public final int encryptedCount;
        public final int v101OnlyCount;
        public final List<String> encryptedNames;
        public final List<String> v101OnlyNames;

        public DlcScanResult(int validCount, int encryptedCount, int v101OnlyCount,
                             List<String> encryptedNames, List<String> v101OnlyNames) {
            this.validCount = validCount;
            this.encryptedCount = encryptedCount;
            this.v101OnlyCount = v101OnlyCount;
            this.encryptedNames = encryptedNames;
            this.v101OnlyNames = v101OnlyNames;
        }
    }

    public static final class FolderImportResult {
        public static final class ImportFileStatus {
            public final String relPath;
            public final ContentState state;
            public final String detail;

            public ImportFileStatus(String relPath, ContentState state, String detail) {
                this.relPath = relPath;
                this.state = state;
                this.detail = detail == null ? "" : detail;
            }
        }

        public int copiedFiles;
        public int copiedDlcs;
        public int plaintextCount;
        public int skippedEncrypted;
        public int skippedUnrecognized;
        public boolean routedToPatch;
        public boolean hasPfsContainer;
        public String errorMsg = "";
        public final List<String> skippedNames = new ArrayList<>();
        public final List<ImportFileStatus> entries = new ArrayList<>();
    }

    private static final int ELF_ET_SCE_EXEC = 0xFE04;
    private static final int ELF_EM_ARM = 0x28;
    private static final long P4D_V100_E_ENTRY = 0x00222588L;
    private static final long P4D_V101_E_ENTRY = 0x002290BCL;
    private static final long P4D_V100_LOAD0_FS = 0x00276380L;
    private static final long P4D_V101_LOAD0_FS = 0x0027E874L;
    private static final String P4D_MOD_NAME = "xrd722_psp2_master";

    private static final long LIBC_E_ENTRY = 0x0003B4F8L;
    private static final long LIBC_LOAD0_FS = 0x0004FC54L;
    private static final String LIBC_MOD_NAME = "SceLibc";

    private static final long FIOS2_E_ENTRY = 0x00022878L;
    private static final long FIOS2_LOAD0_FS = 0x0002B33CL;
    private static final String FIOS2_MOD_NAME = "SceLibFios2";

    private static final long GXM_E_ENTRY = 0x000201F0L;
    private static final long GXM_LOAD0_FS = 0x00023D04L;
    private static final String GXM_MOD_NAME = "SceGxm";

    private static final long GPU_E_ENTRY = 0x00001A70L;
    private static final long GPU_LOAD0_FS = 0x00002804L;
    private static final String GPU_MOD_NAME = "SceGpuEs4User";

    private static final long MIN_DATA_CPK_BYTES = 1_800_000_000L;
    private static final long MIN_VITA_CPK_BYTES = 1_500_000_000L;
    private static final long MIN_PATCH_CPK_BYTES = 500_000_000L;
    private static final long MIN_TROPHY_TRP_BYTES = 3_000_000L;

    private static final Set<String> V101_ONLY_DLCS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        "ADDCONTDLCD00000", "ADDCONTDLCD00001", "ADDCONTDLCD00002", "ADDCONTDLCD00003",
        "ADDCONTDLCD00004", "ADDCONTDLCD00005", "ADDCONTDLCD00006", "ADDCONTDLCD00007",
        "ADDCONTDLCD00009", "ADDCONTDLCD0000A", "ADDCONTDLCD0000B",
        "ADDCONTDLCD00012", "ADDCONTDLCD00013", "ADDCONTDLCD00014",
        "ADDCONTDLCD00016", "ADDCONTDLCF00016"
    )));

    public final boolean hasStoragePerm;
    public final boolean isV101;
    public final boolean usesPatchDir;
    public final int dlcCount;
    public final int dlcEncryptedCount;
    public final int dlcV101OnlyCount;
    public final List<String> dlcEncryptedNames;
    public final boolean hasEboot;
    public final boolean hasCpk;
    public final boolean hasPatchCpk;
    public final boolean hasParamSfo;
    public final boolean hasVitaCpk;
    public final boolean hasLibc;
    public final boolean hasLibfios2;
    public final boolean hasTrophyTrp;
    public final boolean hasGxm;
    public final boolean hasGpu;
    public final int ebootStatus;
    public final int cpkStatus;
    public final int patchCpkStatus;
    public final int paramSfoStatus;
    public final int vitaCpkStatus;
    public final int libcStatus;
    public final int libfios2Status;
    public final int trophyTrpStatus;
    public final int gxmStatus;
    public final int gpuStatus;
    public final boolean hasAnyWarn;
    public final boolean hasEncryptedHint;
    public final boolean hasPfsContainer;
    public final boolean hasWrongEbootVersion;
    public final boolean hasTruncatedHint;
    public final boolean hasWrongModuleHint;
    public final int issueCount;
    public final List<String> encryptedFileDetails;
    public final boolean allReady;
    public final long ebootBytes;
    public final long cpkBytes;
    public final long patchCpkBytes;
    public final long paramSfoBytes;
    public final long vitaCpkBytes;
    public final long libcBytes;
    public final long libfios2Bytes;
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

    private static File resolveOverlayFile(File root, String rel) {
        File p = new File(root, "patch/PCSE00764/" + rel);
        if (p.isFile()) return p;
        return new File(root, "PCSE00764/" + rel);
    }

    private static String resolveOverlayRel(File root, String rel) {
        if (new File(root, "patch/PCSE00764/" + rel).isFile()) {
            return "patch/PCSE00764/" + rel;
        }
        return "PCSE00764/" + rel;
    }

    public static DlcScanResult scanDlcs(File root, boolean isV101) {
        int valid = 0;
        int encrypted = 0;
        int v101Only = 0;
        List<String> encNames = new ArrayList<>();
        List<String> v101Names = new ArrayList<>();
        String[] bases = { "addcont/PCSE00764", "PCSE00764/addcont0", "save/addcont0" };
        HashSet<String> seen = new HashSet<>();
        for (String b : bases) {
            File dir = new File(root, b);
            if (!dir.isDirectory()) continue;
            File[] subs = dir.listFiles();
            if (subs == null) continue;
            Arrays.sort(subs, Comparator.comparing(File::getName));
            for (File s : subs) {
                if (!s.isDirectory()) continue;
                String nm = s.getName().toUpperCase(Locale.ROOT);
                if (!nm.startsWith("ADDCONT") || seen.contains(nm)) continue;
                File[] files = s.listFiles();
                if (files == null) continue;
                boolean foundAnyCpk = false;
                boolean foundValid = false;
                String badName = "";
                for (File f : files) {
                    if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".cpk")) {
                        foundAnyCpk = true;
                        if (isValidCpkHeader(f, 32L)) {
                            foundValid = true;
                            break;
                        } else if (badName.isEmpty()) {
                            String reason = classifyEncryptedReason(f, nm + "/" + f.getName(), true);
                            badName = nm + "/" + f.getName() + (reason.isEmpty() ? "" : (" (" + reason + ")"));
                        }
                    }
                }
                if (foundValid) {
                    seen.add(nm);
                    valid++;
                    if (!isV101 && V101_ONLY_DLCS.contains(nm)) {
                        v101Only++;
                        v101Names.add(nm);
                    }
                } else if (foundAnyCpk) {
                    seen.add(nm);
                    encrypted++;
                    if (encNames.size() < 12) encNames.add(badName);
                }
            }
        }
        return new DlcScanResult(valid, encrypted, v101Only, encNames, v101Names);
    }

    private static boolean isValidCpkHeader(File f, long minBytes) {
        if (f == null || !f.isFile() || f.length() < minBytes) return false;
        byte[] h = readFileAt(f, 0L, 0x14);
        if (h.length < 0x14) return false;
        return matchBytes(h, 0x43, 0x50, 0x4B, 0x20)
            && (h[0x10] & 0xFF) == 0x40
            && (h[0x11] & 0xFF) == 0x55
            && (h[0x12] & 0xFF) == 0x54
            && (h[0x13] & 0xFF) == 0x46;
    }

    private static boolean isValidCpkHeaderBytes(byte[] h) {
        if (h == null || h.length < 0x14) return false;
        return matchBytes(h, 0x43, 0x50, 0x4B, 0x20)
            && (h[0x10] & 0xFF) == 0x40
            && (h[0x11] & 0xFF) == 0x55
            && (h[0x12] & 0xFF) == 0x54
            && (h[0x13] & 0xFF) == 0x46;
    }

    public static String detectEncryptedContainerMagic(byte[] h) {
        if (h == null || h.length < 8) return "";
        if (matchBytes(h, 0x53, 0x43, 0x45, 0x4E, 0x47, 0x50, 0x46, 0x53)) return "SCENGPFS";
        if (matchBytes(h, 0x53, 0x43, 0x45, 0x49, 0x52, 0x4F, 0x44, 0x42)) return "SCEIRODB";
        return "";
    }

    public static ContentState classifyFileState(File f, String targetRel) {
        if (f == null || !f.isFile()) return ContentState.AUSENTE;
        byte[] h = readFileAt(f, 0L, 0x20);
        if (!detectEncryptedContainerMagic(h).isEmpty()) return ContentState.CIFRADO;
        String l = targetRel == null ? f.getName().toLowerCase(Locale.ROOT) : targetRel.toLowerCase(Locale.ROOT);
        if (l.endsWith(".cpk")) return isValidCpkHeaderBytes(h) ? ContentState.EN_CLARO : ContentState.CIFRADO;
        if (l.endsWith(".trp")) return isValidTrpHeaderBytes(h) ? ContentState.EN_CLARO : ContentState.CIFRADO;
        if (l.endsWith(".sfo")) return matchBytes(h, 0x00, 0x50, 0x53, 0x46) ? ContentState.EN_CLARO : ContentState.CIFRADO;
        if (l.endsWith("eboot.bin") || l.endsWith(".suprx") || l.endsWith(".elf")) {
            return isPlaintextVitaElfFile(f) ? ContentState.EN_CLARO : ContentState.CIFRADO;
        }
        return ContentState.EN_CLARO;
    }

    private static String classifyEncryptedReasonBytes(String targetRel, byte[] h, long knownLen, boolean es) {
        String cont = detectEncryptedContainerMagic(h);
        if (!cont.isEmpty()) return cont;
        String l = targetRel == null ? "" : targetRel.toLowerCase(Locale.ROOT);
        if (l.endsWith(".cpk")) {
            if (matchBytes(h, 0x43, 0x50, 0x4B, 0x20)) {
                return es ? "CPK sin @UTF" : "CPK missing @UTF";
            }
            return "NoNpDrm/PFS (" + hexHead(h) + ")";
        }
        if (l.endsWith(".trp")) {
            return "NoNpDrm/PFS (" + hexHead(h) + ")";
        }
        if (l.endsWith(".sfo")) {
            return "NoNpDrm/PFS (" + hexHead(h) + ")";
        }
        if (l.endsWith("eboot.bin") || l.endsWith(".suprx") || l.endsWith(".elf")) {
            if (matchBytes(h, 0x53, 0x43, 0x45, 0x00)) {
                long hl = u32le(h, 0x10);
                if (knownLen > 0L && (hl < 0x40L || hl + 0x34L > knownLen)) {
                    return "SCE\\0 SELF";
                }
                return "SCE\\0 SELF";
            }
            return "NoNpDrm/PFS (" + hexHead(h) + ")";
        }
        return "";
    }

    public static String classifyEncryptedReason(File f, String targetRel, boolean es) {
        if (f == null || !f.isFile()) return "";
        byte[] h = readFileAt(f, 0L, 0x20);
        String cont = detectEncryptedContainerMagic(h);
        if (!cont.isEmpty()) return cont;
        String l = targetRel == null ? f.getName().toLowerCase(Locale.ROOT) : targetRel.toLowerCase(Locale.ROOT);
        if (l.endsWith("eboot.bin") || l.endsWith(".suprx") || l.endsWith(".elf")) {
            if (isPlaintextVitaElfFile(f)) return "";
            if (matchBytes(h, 0x53, 0x43, 0x45, 0x00)) return "SCE\\0 SELF";
            return "NoNpDrm/PFS (" + hexHead(h) + ")";
        }
        if (l.endsWith(".cpk")) {
            if (isValidCpkHeaderBytes(h)) return "";
            if (matchBytes(h, 0x43, 0x50, 0x4B, 0x20)) {
                return es ? "CPK sin @UTF" : "CPK missing @UTF";
            }
            return "NoNpDrm/PFS (" + hexHead(h) + ")";
        }
        if (l.endsWith(".trp")) {
            return isValidTrpHeaderBytes(h) ? "" : ("NoNpDrm/PFS (" + hexHead(h) + ")");
        }
        if (l.endsWith(".sfo")) {
            return matchBytes(h, 0x00, 0x50, 0x53, 0x46) ? "" : ("NoNpDrm/PFS (" + hexHead(h) + ")");
        }
        return "";
    }

    private static List<IntegrityItem> scanPfsMarkers(File root, boolean es) {
        List<IntegrityItem> out = new ArrayList<>();
        if (root == null) return out;
        String[] rels = {
            "PCSE00764/sce_pfs/files.db",
            "PCSE00764/sce_pfs/unicv.db",
            "PCSE00764/sce_pfs/icv.db",
            "patch/PCSE00764/sce_pfs/files.db",
            "patch/PCSE00764/sce_pfs/unicv.db",
            "patch/PCSE00764/sce_pfs/icv.db"
        };
        for (String rel : rels) {
            File f = new File(root, rel);
            if (!f.isFile()) continue;
            byte[] h = readFileAt(f, 0L, 0x10);
            String magic = detectEncryptedContainerMagic(h);
            if (!magic.isEmpty()) {
                out.add(new IntegrityItem(
                    es ? "Contenedor PFS" : "PFS container",
                    rel,
                    IntegrityItem.STATUS_WARN,
                    ContentState.CIFRADO,
                    magic,
                    (es ? "Contenedor cifrado detectado (" : "Encrypted container detected (")
                        + magic + ") \u00B7 " + fmtBytes(f.length())));
            }
        }
        return out;
    }

    public static String buildEncryptedGuideText(List<String> encryptedItems, boolean hasPfs, boolean es) {
        StringBuilder sb = new StringBuilder();
        if (es) {
            sb.append("PP4DAndroid requiere archivos EN_CLARO y NO descifra contenido DRM dentro del APK.");
            if (hasPfs) {
                sb.append(" Se detectaron metadatos cifrados PFS (SCENGPFS/SCEIRODB).");
            }
            if (encryptedItems != null && !encryptedItems.isEmpty()) {
                sb.append("\nArchivos CIFRADO:");
                int max = Math.min(encryptedItems.size(), 8);
                for (int i = 0; i < max; i++) {
                    sb.append("\n\u2022 ").append(encryptedItems.get(i));
                }
                if (encryptedItems.size() > max) {
                    sb.append("\n\u2022 ... (+").append(encryptedItems.size() - max).append(")");
                }
            }
            sb.append("\n\nPasos:");
            sb.append("\n1) Prepara tu copia legal en claro fuera del APK (ej. en PS Vita usa VitaShell \u2192 Open decrypted; Vita3K deja .cpk/.trp/DLCs en claro, pero eboot.bin y .suprx siguen como SCE\\0 cifrados).");
            sb.append("\n2) Re-importa la carpeta en claro con IMPORTAR CARPETA (o cada archivo por separado).");
            sb.append("\n3) Pulsa REVERIFICAR para confirmar estado EN_CLARO / OK.");
        } else {
            sb.append("PP4DAndroid requires plaintext (EN_CLARO) files and does NOT decrypt DRM inside the APK.");
            if (hasPfs) {
                sb.append(" Encrypted PFS metadata was detected (SCENGPFS/SCEIRODB).");
            }
            if (encryptedItems != null && !encryptedItems.isEmpty()) {
                sb.append("\nEncrypted files:");
                int max = Math.min(encryptedItems.size(), 8);
                for (int i = 0; i < max; i++) {
                    sb.append("\n\u2022 ").append(encryptedItems.get(i));
                }
                if (encryptedItems.size() > max) {
                    sb.append("\n\u2022 ... (+").append(encryptedItems.size() - max).append(")");
                }
            }
            sb.append("\n\nSteps:");
            sb.append("\n1) Prepare your legal plaintext copy outside the APK (e.g. on PS Vita use VitaShell \u2192 Open decrypted; Vita3K leaves .cpk/.trp/DLCs decrypted, while eboot.bin and .suprx remain encrypted SCE\\0).");
            sb.append("\n2) Re-import the decrypted folder via IMPORT FOLDER (or import each file).");
            sb.append("\n3) Tap RE-VERIFY to confirm EN_CLARO / OK status.");
        }
        return sb.toString();
    }

    private static boolean isValidTrpHeaderBytes(byte[] h) {
        if (h == null || h.length < 0x14) return false;
        return matchBytes(h, 0xDC, 0xA2, 0x4D, 0x00)
            && (h[0x10] & 0xFF) == 0x00
            && (h[0x11] & 0xFF) == 0x00
            && (h[0x12] & 0xFF) == 0x00
            && (h[0x13] & 0xFF) == 0x2B;
    }

    private static long detectEbootEntry(File f) {
        if (f == null || !f.isFile()) return -1L;
        byte[] h = readFileAt(f, 0L, 0x20);
        if (matchBytes(h, 0x7F, 0x45, 0x4C, 0x46)) {
            byte[] eh = readFileAt(f, 0L, 0x34);
            return eh.length >= 0x34 ? u32le(eh, 0x18) : -1L;
        }
        if (matchBytes(h, 0x53, 0x43, 0x45, 0x00)) {
            long hl = u32le(h, 0x10);
            if (hl >= 0x40L && hl + 0x34L <= f.length()) {
                byte[] eh = readFileAt(f, hl, 0x34);
                if (matchBytes(eh, 0x7F, 0x45, 0x4C, 0x46)) return u32le(eh, 0x18);
            }
        }
        return -1L;
    }

    private DumpChecker(boolean hasStoragePerm, File root) {
        this.hasStoragePerm = hasStoragePerm;
        File eboot = resolveOverlayFile(root, "eboot.bin");
        this.usesPatchDir = new File(root, "patch/PCSE00764/eboot.bin").isFile();
        File cpk = new File(root, "PCSE00764/data/data.cpk");
        File patchCpk = resolveOverlayFile(root, "data/patch.cpk");
        File sfo = resolveOverlayFile(root, "sce_sys/param.sfo");
        File vitaCpk = new File(root, "PCSE00764/data/vita.cpk");
        File libc = resolveOverlayFile(root, "sce_module/libc.suprx");
        File libfios2 = resolveOverlayFile(root, "sce_module/libfios2.suprx");
        File trp = TrophyPackReader.findTrpFile(root);
        File gxm = new File(root, "fw374/libgxm_es4.suprx.elf");
        File gpu = new File(root, "fw374/libgpu_es4.suprx.elf");

        this.hasEboot = eboot.isFile();
        this.ebootBytes = this.hasEboot ? eboot.length() : 0L;
        long ebootEntry = hasStoragePerm ? detectEbootEntry(eboot) : -1L;
        this.isV101 = hasStoragePerm && ebootEntry == P4D_V101_E_ENTRY;
        DlcScanResult dlcScan = hasStoragePerm ? scanDlcs(root, isV101)
            : new DlcScanResult(0, 0, 0, new ArrayList<>(), new ArrayList<>());
        this.dlcCount = dlcScan.validCount;
        this.dlcEncryptedCount = dlcScan.encryptedCount;
        this.dlcV101OnlyCount = dlcScan.v101OnlyCount;
        this.dlcEncryptedNames = dlcScan.encryptedNames;
        this.hasCpk = cpk.isFile();
        this.cpkBytes = this.hasCpk ? cpk.length() : 0L;
        this.hasPatchCpk = patchCpk.isFile();
        this.patchCpkBytes = this.hasPatchCpk ? patchCpk.length() : 0L;
        this.hasParamSfo = sfo.isFile();
        this.paramSfoBytes = this.hasParamSfo ? sfo.length() : 0L;
        this.hasVitaCpk = vitaCpk.isFile();
        this.vitaCpkBytes = this.hasVitaCpk ? vitaCpk.length() : 0L;
        this.hasLibc = libc.isFile();
        this.libcBytes = this.hasLibc ? libc.length() : 0L;
        this.hasLibfios2 = libfios2.isFile();
        this.libfios2Bytes = this.hasLibfios2 ? libfios2.length() : 0L;
        this.hasTrophyTrp = trp != null && trp.isFile();
        this.trophyTrpBytes = this.hasTrophyTrp ? trp.length() : 0L;
        this.hasGxm = gxm.isFile();
        this.gxmBytes = this.hasGxm ? gxm.length() : 0L;
        this.hasGpu = gpu.isFile();
        this.gpuBytes = this.hasGpu ? gpu.length() : 0L;

        String ebootRel = resolveOverlayRel(root, "eboot.bin");
        String patchCpkRel = resolveOverlayRel(root, "data/patch.cpk");
        String sfoRel = resolveOverlayRel(root, "sce_sys/param.sfo");
        String libcRel = resolveOverlayRel(root, "sce_module/libc.suprx");
        String fiosRel = resolveOverlayRel(root, "sce_module/libfios2.suprx");

        IntegrityItem itEboot = hasStoragePerm
            ? inspectVitaModuleExact(eboot, "eboot.bin", ebootRel, true, P4D_MOD_NAME, 0L, 0L, false)
            : new IntegrityItem("eboot.bin", ebootRel, IntegrityItem.STATUS_MISSING, "");
        IntegrityItem itCpk = hasStoragePerm
            ? inspectCpkExact(cpk, "data.cpk", "PCSE00764/data/data.cpk", MIN_DATA_CPK_BYTES, false)
            : new IntegrityItem("data.cpk", "PCSE00764/data/data.cpk", IntegrityItem.STATUS_MISSING, "");
        IntegrityItem itPatchCpk = (hasStoragePerm && (isV101 || hasPatchCpk))
            ? inspectCpkExact(patchCpk, "patch.cpk", patchCpkRel, MIN_PATCH_CPK_BYTES, false)
            : new IntegrityItem("patch.cpk", patchCpkRel, isV101 ? IntegrityItem.STATUS_MISSING : IntegrityItem.STATUS_OPTIONAL, "");
        IntegrityItem itVitaCpk = hasStoragePerm
            ? inspectCpkExact(vitaCpk, "vita.cpk", "PCSE00764/data/vita.cpk", MIN_VITA_CPK_BYTES, false)
            : new IntegrityItem("vita.cpk", "PCSE00764/data/vita.cpk", IntegrityItem.STATUS_MISSING, "");
        IntegrityItem itSfo = hasStoragePerm
            ? inspectParamSfoWithCrossCheck(sfo, sfoRel, ebootEntry, false)
            : new IntegrityItem("param.sfo", sfoRel, IntegrityItem.STATUS_MISSING, "");
        IntegrityItem itLibc = hasStoragePerm
            ? inspectVitaModuleExact(libc, "libc.suprx", libcRel, false, LIBC_MOD_NAME, LIBC_E_ENTRY, LIBC_LOAD0_FS, false)
            : new IntegrityItem("libc.suprx", libcRel, IntegrityItem.STATUS_MISSING, "");
        IntegrityItem itFios = hasStoragePerm
            ? inspectVitaModuleExact(libfios2, "libfios2.suprx", fiosRel, false, FIOS2_MOD_NAME, FIOS2_E_ENTRY, FIOS2_LOAD0_FS, false)
            : new IntegrityItem("libfios2.suprx", fiosRel, IntegrityItem.STATUS_MISSING, "");
        IntegrityItem itTrp = hasStoragePerm
            ? inspectTrophyTrpExact(trp, false)
            : new IntegrityItem("TROPHY.TRP", "PCSE00764/sce_sys/trophy/NPWR09381_00/TROPHY.TRP", IntegrityItem.STATUS_MISSING, "");
        IntegrityItem itGxm = hasStoragePerm
            ? inspectVitaModuleExact(gxm, "libgxm_es4.suprx.elf", "fw374/libgxm_es4.suprx.elf", false, GXM_MOD_NAME, GXM_E_ENTRY, GXM_LOAD0_FS, false)
            : new IntegrityItem("libgxm_es4.suprx.elf", "fw374/libgxm_es4.suprx.elf", IntegrityItem.STATUS_MISSING, "");
        IntegrityItem itGpu = hasStoragePerm
            ? inspectVitaModuleExact(gpu, "libgpu_es4.suprx.elf", "fw374/libgpu_es4.suprx.elf", false, GPU_MOD_NAME, GPU_E_ENTRY, GPU_LOAD0_FS, false)
            : new IntegrityItem("libgpu_es4.suprx.elf", "fw374/libgpu_es4.suprx.elf", IntegrityItem.STATUS_MISSING, "");

        this.ebootStatus = itEboot.status;
        this.cpkStatus = itCpk.status;
        this.patchCpkStatus = itPatchCpk.status;
        this.vitaCpkStatus = itVitaCpk.status;
        this.paramSfoStatus = itSfo.status;
        this.libcStatus = itLibc.status;
        this.libfios2Status = itFios.status;
        this.trophyTrpStatus = itTrp.status;
        this.gxmStatus = itGxm.status;
        this.gpuStatus = itGpu.status;

        List<IntegrityItem> pfsMarkers = hasStoragePerm ? scanPfsMarkers(root, false) : new ArrayList<>();
        this.hasPfsContainer = !pfsMarkers.isEmpty();

        this.hasAnyWarn =
            ebootStatus == IntegrityItem.STATUS_WARN
            || cpkStatus == IntegrityItem.STATUS_WARN
            || ((isV101 || hasPatchCpk) && patchCpkStatus == IntegrityItem.STATUS_WARN)
            || vitaCpkStatus == IntegrityItem.STATUS_WARN
            || paramSfoStatus == IntegrityItem.STATUS_WARN
            || libcStatus == IntegrityItem.STATUS_WARN
            || libfios2Status == IntegrityItem.STATUS_WARN
            || trophyTrpStatus == IntegrityItem.STATUS_WARN
            || gxmStatus == IntegrityItem.STATUS_WARN
            || gpuStatus == IntegrityItem.STATUS_WARN
            || dlcEncryptedCount > 0
            || dlcV101OnlyCount > 0
            || hasPfsContainer;
        this.hasWrongEbootVersion =
            (ebootStatus == IntegrityItem.STATUS_WARN && itEboot.state == ContentState.EN_CLARO && itEboot.detail.contains("e_entry="))
            || (paramSfoStatus == IntegrityItem.STATUS_WARN && itSfo.state == ContentState.EN_CLARO
                && (itSfo.detail.contains("PCSE00764") || itSfo.detail.contains("v01.")));

        IntegrityItem[] allItems = {
            itEboot, itCpk, itPatchCpk, itVitaCpk, itSfo, itLibc, itFios, itTrp, itGxm, itGpu
        };
        List<String> encDetails = new ArrayList<>();
        boolean enc = dlcEncryptedCount > 0 || hasPfsContainer;
        boolean trunc = false;
        boolean wrongMod = false;
        int issues = hasStoragePerm ? 0 : 1;
        for (IntegrityItem it : allItems) {
            if (it.state == ContentState.CIFRADO) {
                enc = true;
                String r = it.encryptionReason.isEmpty() ? "CIFRADO" : it.encryptionReason;
                encDetails.add(it.relPath + " (" + r + ")");
            } else if (it.status == IntegrityItem.STATUS_WARN) {
                String d = it.detail == null ? "" : it.detail;
                if (d.contains("truncad") || d.contains("Truncat")) trunc = true;
                if (d.contains("incorrect") || d.contains("Wrong") || d.contains("mismatch")
                    || d.contains("no soportad") || d.contains("Unsupported")) wrongMod = true;
            }
            if (it.status == IntegrityItem.STATUS_WARN || it.status == IntegrityItem.STATUS_MISSING) {
                issues++;
            }
        }
        for (IntegrityItem pm : pfsMarkers) {
            encDetails.add(pm.relPath + " (" + pm.encryptionReason + ")");
            issues++;
        }
        if (dlcEncryptedCount > 0) {
            for (String dn : dlcEncryptedNames) encDetails.add("addcont/" + dn);
            issues++;
        }
        if (dlcV101OnlyCount > 0) issues++;
        this.encryptedFileDetails = encDetails;
        this.hasEncryptedHint = enc;
        this.hasTruncatedHint = trunc;
        this.hasWrongModuleHint = wrongMod;
        this.issueCount = issues;

        this.allReady = hasStoragePerm
            && ebootStatus == IntegrityItem.STATUS_OK
            && cpkStatus == IntegrityItem.STATUS_OK
            && (!isV101 || patchCpkStatus == IntegrityItem.STATUS_OK)
            && vitaCpkStatus == IntegrityItem.STATUS_OK
            && paramSfoStatus == IntegrityItem.STATUS_OK
            && libcStatus == IntegrityItem.STATUS_OK
            && libfios2Status == IntegrityItem.STATUS_OK
            && gxmStatus == IntegrityItem.STATUS_OK
            && gpuStatus == IntegrityItem.STATUS_OK;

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
            "PCSE00764/sce_module",
            "PCSE00764/sce_sys",
            "addcont/PCSE00764",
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
        if (dir == null || !dir.isDirectory() || depth > 3 || notes.size() >= 10) return;
        File[] list = dir.listFiles();
        if (list == null) return;
        String base = new File(IniStore.BASE_DIR).getAbsolutePath();
        for (File f : list) {
            if (notes.size() >= 10) break;
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (f.isDirectory()) {
                if (n.equals("save") || n.equals("backups") || n.equals("shader_cache")
                    || n.equals("mods") || n.equals("sce_sys")) continue;
                scanMisplacedDir(f, depth + 1, notes);
                continue;
            }
            String rel = f.getAbsolutePath().substring(Math.min(f.getAbsolutePath().length(), base.length() + 1)).replace('\\', '/');
            if (n.equals("eboot.bin") && !rel.equalsIgnoreCase("PCSE00764/eboot.bin")
                && !rel.equalsIgnoreCase("patch/PCSE00764/eboot.bin")) {
                notes.add("eboot.bin encontrado en '" + rel + "' -> mu\u00E9velo a PCSE00764/eboot.bin");
            } else if (n.equals("data.cpk") && !rel.equalsIgnoreCase("PCSE00764/data/data.cpk")) {
                notes.add("data.cpk encontrado en '" + rel + "' -> mu\u00E9velo a PCSE00764/data/data.cpk");
            } else if (n.equals("patch.cpk") && !rel.equalsIgnoreCase("PCSE00764/data/patch.cpk")
                && !rel.equalsIgnoreCase("patch/PCSE00764/data/patch.cpk")) {
                notes.add("patch.cpk encontrado en '" + rel + "' -> mu\u00E9velo a PCSE00764/data/patch.cpk");
            } else if (n.equals("vita.cpk") && !rel.equalsIgnoreCase("PCSE00764/data/vita.cpk")) {
                notes.add("vita.cpk encontrado en '" + rel + "' -> mu\u00E9velo a PCSE00764/data/vita.cpk");
            } else if (n.equals("param.sfo") && !rel.equalsIgnoreCase("PCSE00764/sce_sys/param.sfo")
                && !rel.equalsIgnoreCase("patch/PCSE00764/sce_sys/param.sfo")) {
                notes.add("param.sfo encontrado en '" + rel + "' -> mu\u00E9velo a PCSE00764/sce_sys/param.sfo");
            } else if (n.equals("libc.suprx") && !rel.equalsIgnoreCase("PCSE00764/sce_module/libc.suprx")
                && !rel.equalsIgnoreCase("patch/PCSE00764/sce_module/libc.suprx")) {
                notes.add("libc.suprx encontrado en '" + rel + "' -> mu\u00E9velo a PCSE00764/sce_module/libc.suprx");
            } else if (n.equals("libfios2.suprx") && !rel.equalsIgnoreCase("PCSE00764/sce_module/libfios2.suprx")
                && !rel.equalsIgnoreCase("patch/PCSE00764/sce_module/libfios2.suprx")) {
                notes.add("libfios2.suprx encontrado en '" + rel + "' -> mu\u00E9velo a PCSE00764/sce_module/libfios2.suprx");
            } else if ((n.equals("libgxm_es4.suprx.elf") || n.equals("libgpu_es4.suprx.elf"))
                && !rel.toLowerCase(Locale.ROOT).startsWith("fw374/")) {
                notes.add(f.getName() + " encontrado en '" + rel + "' -> mu\u00E9velo a fw374/");
            } else if (n.equals("psvupdat.pup")) {
                notes.add("PSVUPDAT.PUP detectado en '" + rel + "' (extrae libgxm_es4/libgpu_es4.suprx.elf a fw374/)");
            }
        }
    }

    private static String targetRelForMisplaced(File root, File src, String relLower) {
        String n = src.getName().toLowerCase(Locale.ROOT);
        if (n.equals("eboot.bin")) {
            if (relLower.equals("pcse00764/eboot.bin") || relLower.equals("patch/pcse00764/eboot.bin")) return null;
            long srcEntry = detectEbootEntry(src);
            File baseEboot = new File(root, "PCSE00764/eboot.bin");
            if (srcEntry == P4D_V101_E_ENTRY && baseEboot.isFile() && detectEbootEntry(baseEboot) == P4D_V100_E_ENTRY) {
                return "patch/PCSE00764/eboot.bin";
            }
            return "PCSE00764/eboot.bin";
        }
        if (n.equals("data.cpk") && !relLower.equals("pcse00764/data/data.cpk")) return "PCSE00764/data/data.cpk";
        if (n.equals("patch.cpk") && !relLower.equals("pcse00764/data/patch.cpk")
            && !relLower.equals("patch/pcse00764/data/patch.cpk")) {
            return new File(root, "patch/PCSE00764/eboot.bin").isFile()
                ? "patch/PCSE00764/data/patch.cpk" : "PCSE00764/data/patch.cpk";
        }
        if (n.equals("vita.cpk") && !relLower.equals("pcse00764/data/vita.cpk")) return "PCSE00764/data/vita.cpk";
        if (n.equals("param.sfo") && !relLower.equals("pcse00764/sce_sys/param.sfo")
            && !relLower.equals("patch/pcse00764/sce_sys/param.sfo")) return "PCSE00764/sce_sys/param.sfo";
        if (n.equals("libc.suprx") && !relLower.equals("pcse00764/sce_module/libc.suprx")
            && !relLower.equals("patch/pcse00764/sce_module/libc.suprx")) return "PCSE00764/sce_module/libc.suprx";
        if (n.equals("libfios2.suprx") && !relLower.equals("pcse00764/sce_module/libfios2.suprx")
            && !relLower.equals("patch/pcse00764/sce_module/libfios2.suprx")) return "PCSE00764/sce_module/libfios2.suprx";
        if (n.equals("libgxm_es4.suprx.elf") && !relLower.startsWith("fw374/")) return "fw374/libgxm_es4.suprx.elf";
        if (n.equals("libgpu_es4.suprx.elf") && !relLower.startsWith("fw374/")) return "fw374/libgpu_es4.suprx.elf";
        return null;
    }

    public static int autoFixMisplacedFiles() {
        File root = new File(IniStore.BASE_DIR);
        if (!root.isDirectory()) return 0;
        ensureFolderTree();
        List<File> candidates = new ArrayList<>();
        collectMisplacedFiles(root, 0, candidates);
        String base = root.getAbsolutePath();
        int moved = 0;
        for (File src : candidates) {
            if (!src.isFile()) continue;
            String rel = src.getAbsolutePath().substring(Math.min(src.getAbsolutePath().length(), base.length() + 1)).replace('\\', '/');
            String dstRel = targetRelForMisplaced(root, src, rel.toLowerCase(Locale.ROOT));
            if (dstRel == null) continue;
            File dst = new File(root, dstRel);
            if (dst.isFile() && isTargetAlreadyValid(dst, dstRel)) continue;
            if (!isSourceHeaderPlausible(src, dstRel)) continue;
            File parent = dst.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) continue;
            if (dst.exists() && !dst.delete()) continue;
            if (src.renameTo(dst)) {
                moved++;
            } else if (copyFileFast(src, dst)) {
                //noinspection ResultOfMethodCallIgnored
                src.delete();
                moved++;
            }
        }
        return moved;
    }

    private static void collectMisplacedFiles(File dir, int depth, List<File> out) {
        if (dir == null || !dir.isDirectory() || depth > 3 || out.size() >= 32) return;
        File[] list = dir.listFiles();
        if (list == null) return;
        String base = new File(IniStore.BASE_DIR).getAbsolutePath();
        for (File f : list) {
            if (out.size() >= 32) break;
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (f.isDirectory()) {
                if (n.equals("save") || n.equals("backups") || n.equals("shader_cache")
                    || n.equals("mods") || n.equals("sce_sys")) continue;
                collectMisplacedFiles(f, depth + 1, out);
                continue;
            }
            String rel = f.getAbsolutePath().substring(Math.min(f.getAbsolutePath().length(), base.length() + 1)).replace('\\', '/');
            if (targetRelForMisplaced(new File(IniStore.BASE_DIR), f, rel.toLowerCase(Locale.ROOT)) != null) {
                out.add(f);
            }
        }
    }

    private static boolean isTargetAlreadyValid(File dst, String dstRel) {
        String l = dstRel.toLowerCase(Locale.ROOT);
        if (l.endsWith("eboot.bin")) {
            return inspectVitaModuleExact(dst, "eboot.bin", dstRel, true, P4D_MOD_NAME, 0L, 0L, false).status == IntegrityItem.STATUS_OK;
        }
        if (l.endsWith("data.cpk")) return isValidCpkHeader(dst, MIN_DATA_CPK_BYTES);
        if (l.endsWith("vita.cpk")) return isValidCpkHeader(dst, MIN_VITA_CPK_BYTES);
        if (l.endsWith("patch.cpk")) return isValidCpkHeader(dst, MIN_PATCH_CPK_BYTES);
        if (l.endsWith("param.sfo")) return inspectParamSfoWithCrossCheck(dst, dstRel, -1L, false).status == IntegrityItem.STATUS_OK;
        if (l.endsWith("libc.suprx")) {
            return inspectVitaModuleExact(dst, "libc.suprx", dstRel, false, LIBC_MOD_NAME, LIBC_E_ENTRY, LIBC_LOAD0_FS, false).status == IntegrityItem.STATUS_OK;
        }
        if (l.endsWith("libfios2.suprx")) {
            return inspectVitaModuleExact(dst, "libfios2.suprx", dstRel, false, FIOS2_MOD_NAME, FIOS2_E_ENTRY, FIOS2_LOAD0_FS, false).status == IntegrityItem.STATUS_OK;
        }
        if (l.endsWith("libgxm_es4.suprx.elf")) {
            return inspectVitaModuleExact(dst, "libgxm_es4.suprx.elf", dstRel, false, GXM_MOD_NAME, GXM_E_ENTRY, GXM_LOAD0_FS, false).status == IntegrityItem.STATUS_OK;
        }
        if (l.endsWith("libgpu_es4.suprx.elf")) {
            return inspectVitaModuleExact(dst, "libgpu_es4.suprx.elf", dstRel, false, GPU_MOD_NAME, GPU_E_ENTRY, GPU_LOAD0_FS, false).status == IntegrityItem.STATUS_OK;
        }
        return false;
    }

    private static boolean isSourceHeaderPlausible(File src, String dstRel) {
        String l = dstRel.toLowerCase(Locale.ROOT);
        byte[] h = readFileAt(src, 0L, 0x20);
        if (l.endsWith(".cpk")) return isValidCpkHeaderBytes(h);
        if (l.endsWith(".trp")) return isValidTrpHeaderBytes(h);
        if (l.endsWith(".sfo")) return matchBytes(h, 0x00, 0x50, 0x53, 0x46);
        if (l.endsWith("eboot.bin") || l.endsWith(".suprx") || l.endsWith(".elf")) {
            return isPlaintextVitaElfFile(src);
        }
        return false;
    }

    private static boolean isPlaintextVitaElfFile(File f) {
        byte[] h = readFileAt(f, 0L, 0x20);
        if (matchBytes(h, 0x7F, 0x45, 0x4C, 0x46)) return true;
        if (matchBytes(h, 0x53, 0x43, 0x45, 0x00)) {
            long hl = u32le(h, 0x10);
            if (hl >= 0x40L && hl + 0x34L <= f.length()) {
                return matchBytes(readFileAt(f, hl, 4), 0x7F, 0x45, 0x4C, 0x46);
            }
        }
        return false;
    }

    private static boolean copyFileFast(File src, File dst) {
        File tmp = new File(dst.getParentFile(), dst.getName() + ".part");
        byte[] buf = new byte[262144];
        try (FileInputStream fis = new FileInputStream(src);
             FileOutputStream fos = new FileOutputStream(tmp)) {
            int n;
            while ((n = fis.read(buf)) > 0) fos.write(buf, 0, n);
            fos.getFD().sync();
        } catch (Exception e) {
            if (tmp.exists()) tmp.delete();
            return false;
        }
        if (dst.exists()) dst.delete();
        return tmp.renameTo(dst);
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

    private static byte[] readFileAt(File f, long offset, int len) {
        if (f == null || !f.isFile() || offset < 0 || len <= 0) return new byte[0];
        byte[] buf = new byte[len];
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            if (offset >= raf.length()) return new byte[0];
            raf.seek(offset);
            int total = 0;
            while (total < len) {
                int n = raf.read(buf, total, len - total);
                if (n <= 0) break;
                total += n;
            }
            return total == len ? buf : Arrays.copyOf(buf, total);
        } catch (Exception e) {
            return new byte[0];
        }
    }

    private static int u16le(byte[] b, int off) {
        if (b == null || off < 0 || off + 2 > b.length) return -1;
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
    }

    private static String sha256Prefix(File f, int hexChars) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[32768];
            try (FileInputStream fis = new FileInputStream(f)) {
                int n;
                while ((n = fis.read(buf)) > 0) md.update(buf, 0, n);
            }
            byte[] dig = md.digest();
            StringBuilder sb = new StringBuilder(Math.min(hexChars, dig.length * 2));
            for (byte b : dig) {
                sb.append(String.format(Locale.US, "%02x", b & 0xFF));
                if (sb.length() >= hexChars) break;
            }
            return sb.length() > hexChars ? sb.substring(0, hexChars) : sb.toString();
        } catch (Exception e) {
            return "err";
        }
    }

    private static String[] parseParamSfoMeta(File sfo) {
        String titleId = "";
        String appVer = "";
        long len = sfo.length();
        if (len < 0x14L || len > 65536L) return new String[] { titleId, appVer };
        byte[] d = readFileAt(sfo, 0L, (int) len);
        if (d.length < 0x14 || !matchBytes(d, 0x00, 0x50, 0x53, 0x46)) {
            return new String[] { titleId, appVer };
        }
        long keyTableOff = u32le(d, 0x08);
        long dataTableOff = u32le(d, 0x0C);
        long count = u32le(d, 0x10);
        if (keyTableOff < 0x14L || keyTableOff >= d.length || dataTableOff < keyTableOff || dataTableOff > d.length) {
            return new String[] { titleId, appVer };
        }
        int n = (int) Math.min(Math.max(count, 0L), 128L);
        for (int i = 0; i < n; i++) {
            int pos = 0x14 + i * 16;
            if (pos + 16 > d.length) break;
            int keyOff = u16le(d, pos);
            int fmt = u16le(d, pos + 2);
            long dataLen = u32le(d, pos + 4);
            long dataOff = u32le(d, pos + 12);
            if (keyOff < 0 || dataLen < 0 || dataOff < 0) continue;
            if (fmt != 0x0204 && fmt != 0x0004) continue;
            int kStart = (int) keyTableOff + keyOff;
            if (kStart < 0 || kStart >= d.length) continue;
            int kEnd = kStart;
            while (kEnd < d.length && d[kEnd] != 0) kEnd++;
            String key = new String(d, kStart, kEnd - kStart, StandardCharsets.UTF_8);
            if (!"TITLE_ID".equals(key) && !"APP_VER".equals(key)) continue;
            long vStart = dataTableOff + dataOff;
            if (vStart < 0L || vStart >= d.length) continue;
            int vLen = (int) Math.min(dataLen, d.length - vStart);
            while (vLen > 0 && d[(int) vStart + vLen - 1] == 0) vLen--;
            String val = new String(d, (int) vStart, vLen, StandardCharsets.UTF_8).trim();
            if ("TITLE_ID".equals(key)) titleId = val;
            else if ("APP_VER".equals(key)) appVer = val;
        }
        return new String[] { titleId, appVer };
    }

    private static long u32le(byte[] b, int off) {
        if (b == null || off < 0 || off + 4 > b.length) return -1L;
        return (b[off] & 0xFFL)
            | ((b[off + 1] & 0xFFL) << 8)
            | ((b[off + 2] & 0xFFL) << 16)
            | ((b[off + 3] & 0xFFL) << 24);
    }

    private static IntegrityItem inspectVitaModuleExact(File f, String name, String relPath,
                                                        boolean isEboot, String expectedMod,
                                                        long expectedEntry, long expectedLoad0Fs, boolean es) {
        if (f == null || !f.isFile()) {
            return new IntegrityItem(name, relPath, IntegrityItem.STATUS_MISSING, ContentState.AUSENTE, "",
                es ? "Archivo obligatorio no encontrado" : "Required file missing");
        }
        long sz = f.length();
        byte[] h = readFileAt(f, 0L, 0x20);
        String cont = detectEncryptedContainerMagic(h);
        if (!cont.isEmpty()) {
            return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN, ContentState.CIFRADO, cont,
                (es ? "Contenedor cifrado (" : "Encrypted container (") + cont + ") \u00B7 " + fmtBytes(sz));
        }
        boolean isElf = matchBytes(h, 0x7F, 0x45, 0x4C, 0x46);
        boolean isSce = matchBytes(h, 0x53, 0x43, 0x45, 0x00);
        String kind;
        long elfBase;
        if (isElf) {
            kind = "ELF32";
            elfBase = 0L;
        } else if (isSce) {
            long hdrLen = u32le(h, 0x10);
            if (sz < 0x100L || hdrLen < 0x40L || hdrLen + 0x34L > sz) {
                return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN, ContentState.CIFRADO, "SCE\\0 SELF",
                    (es ? "SELF cifrado (SCE\\0) — prepara copia en claro antes de re-importar \u00B7 "
                        : "Encrypted SELF (SCE\\0) — prepare a plaintext copy before re-importing \u00B7 ")
                    + fmtBytes(sz));
            }
            if (!matchBytes(readFileAt(f, hdrLen, 4), 0x7F, 0x45, 0x4C, 0x46)) {
                return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN, ContentState.CIFRADO, "SCE\\0 SELF",
                    (es ? "SELF cifrado (SCE\\0) — Vita3K deja eboot/.suprx cifrados; requiere ELF/FSELF en claro \u00B7 "
                        : "Encrypted SELF (SCE\\0) — Vita3K leaves eboot/.suprx encrypted; needs plaintext ELF/FSELF \u00B7 ")
                    + fmtBytes(sz));
            }
            kind = "FSELF";
            elfBase = hdrLen;
        } else {
            String reason = "NoNpDrm/PFS (" + hexHead(h) + ")";
            return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN, ContentState.CIFRADO, reason,
                (es ? "Archivo cifrado (NoNpDrm/PFS) — requiere copia en claro: "
                    : "Encrypted file (NoNpDrm/PFS) — requires plaintext copy: ")
                + hexHead(h) + " \u00B7 " + fmtBytes(sz));
        }

        byte[] elfHdr = readFileAt(f, elfBase, 0x34);
        if (elfHdr.length < 0x34) {
            return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN,
                (es ? "Cabecera ELF truncada \u00B7 " : "Truncated ELF header \u00B7 ") + fmtBytes(sz));
        }
        int eType = u16le(elfHdr, 0x10);
        int eMach = u16le(elfHdr, 0x12);
        long eEntry = u32le(elfHdr, 0x18);
        long ePhoff = u32le(elfHdr, 0x1C);
        int ePhentsz = u16le(elfHdr, 0x2A);
        int ePhnum = u16le(elfHdr, 0x2C);
        if (eType != ELF_ET_SCE_EXEC || eMach != ELF_EM_ARM) {
            return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN,
                String.format(Locale.US,
                    es ? "Cabecera ELF incompatible (e_type=0x%04x, e_machine=0x%02x) \u00B7 %s"
                       : "Incompatible ELF header (e_type=0x%04x, e_machine=0x%02x) \u00B7 %s",
                    eType, eMach, fmtBytes(sz)));
        }
        if (ePhentsz < 32 || ePhnum <= 0 || ePhnum > 32
            || elfBase + ePhoff + ((long) ePhnum * ePhentsz) > sz) {
            return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN,
                (es ? "Tabla PT_LOAD truncada o inv\u00E1lida \u00B7 " : "Truncated or invalid PT_LOAD table \u00B7 ") + fmtBytes(sz));
        }

        long[] loadOffs = new long[32];
        long[] loadFilesz = new long[32];
        int loadCount = 0;
        for (int i = 0; i < ePhnum; i++) {
            byte[] ph = readFileAt(f, elfBase + ePhoff + ((long) i * ePhentsz), 32);
            if (ph.length < 32) {
                return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN,
                    (es ? "Segmento ELF truncado \u00B7 " : "Truncated ELF segment \u00B7 ") + fmtBytes(sz));
            }
            long pType = u32le(ph, 0);
            if (pType == 1L) {
                long pOff = u32le(ph, 4);
                long pFilesz = u32le(ph, 16);
                if (pOff < 0L || pFilesz < 0L || elfBase + pOff + pFilesz > sz) {
                    return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN,
                        String.format(Locale.US,
                            es ? "Archivo truncado en PT_LOAD[%d] (req=%s, real=%s)"
                               : "File truncated at PT_LOAD[%d] (need=%s, actual=%s)",
                            loadCount, fmtBytes(elfBase + pOff + pFilesz), fmtBytes(sz)));
                }
                loadOffs[loadCount] = pOff;
                loadFilesz[loadCount] = pFilesz;
                loadCount++;
            }
        }
        if (loadCount == 0) {
            return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN,
                (es ? "ELF sin segmentos PT_LOAD \u00B7 " : "ELF missing PT_LOAD segments \u00B7 ") + fmtBytes(sz));
        }

        int modSeg = (int) ((eEntry >>> 30) & 3L);
        long modOff = eEntry & 0x3FFFFFFFL;
        String modName = "";
        if (modSeg >= 0 && modSeg < loadCount && modOff + 31L <= loadFilesz[modSeg]) {
            byte[] mi = readFileAt(f, elfBase + loadOffs[modSeg] + modOff + 4L, 27);
            int z = 0;
            while (z < mi.length && mi[z] != 0) z++;
            modName = new String(mi, 0, z, StandardCharsets.US_ASCII).trim();
        }
        if (!expectedMod.equals(modName)) {
            String sha12 = sha256Prefix(f, 12);
            return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN,
                String.format(Locale.US,
                    es ? "M\u00F3dulo incorrecto (%s, esperado %s, sha=%s) \u00B7 %s"
                       : "Wrong module (%s, expected %s, sha=%s) \u00B7 %s",
                    modName.isEmpty() ? "?" : modName, expectedMod, sha12, fmtBytes(sz)));
        }

        long load0Fs = loadFilesz[0];
        if (isEboot) {
            if (eEntry == P4D_V100_E_ENTRY && load0Fs == P4D_V100_LOAD0_FS) {
                return new IntegrityItem(name, relPath, IntegrityItem.STATUS_OK,
                    kind + " \u00B7 " + modName + " \u00B7 v1.00 \u00B7 " + fmtBytes(sz));
            }
            if (eEntry == P4D_V101_E_ENTRY && load0Fs == P4D_V101_LOAD0_FS) {
                return new IntegrityItem(name, relPath, IntegrityItem.STATUS_OK,
                    kind + " \u00B7 " + modName + " \u00B7 v1.01 \u00B7 " + fmtBytes(sz));
            }
            String sha12 = sha256Prefix(f, 12);
            return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN,
                String.format(Locale.US,
                    es ? "Versi\u00F3n no soportada (e_entry=0x%08x, load0=0x%x, sha=%s) — requiere PCSE00764 US v1.00 o v1.01 \u00B7 %s"
                       : "Unsupported version (e_entry=0x%08x, load0=0x%x, sha=%s) — requires PCSE00764 US v1.00 or v1.01 \u00B7 %s",
                    eEntry, load0Fs, sha12, fmtBytes(sz)));
        }

        if (eEntry != expectedEntry || load0Fs != expectedLoad0Fs) {
            String sha12 = sha256Prefix(f, 12);
            return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN,
                String.format(Locale.US,
                    es ? "M\u00F3dulo %s no coincide (e_entry=0x%08x, load0=0x%x, sha=%s) \u00B7 %s"
                       : "Module %s mismatch (e_entry=0x%08x, load0=0x%x, sha=%s) \u00B7 %s",
                    modName, eEntry, load0Fs, sha12, fmtBytes(sz)));
        }
        return new IntegrityItem(name, relPath, IntegrityItem.STATUS_OK,
            kind + " \u00B7 " + modName + " \u00B7 " + fmtBytes(sz));
    }

    private static IntegrityItem inspectCpkExact(File f, String name, String relPath, long minBytes, boolean es) {
        if (f == null || !f.isFile()) {
            return new IntegrityItem(name, relPath, IntegrityItem.STATUS_MISSING, ContentState.AUSENTE, "",
                es ? "Archivo obligatorio no encontrado" : "Required file missing");
        }
        byte[] h = readFileAt(f, 0L, 0x14);
        String cont = detectEncryptedContainerMagic(h);
        long sz = f.length();
        if (!cont.isEmpty()) {
            return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN, ContentState.CIFRADO, cont,
                (es ? "Contenedor cifrado (" : "Encrypted container (") + cont + ") \u00B7 " + fmtBytes(sz));
        }
        boolean isCpk = matchBytes(h, 0x43, 0x50, 0x4B, 0x20);
        boolean isUtf = isValidCpkHeaderBytes(h);
        if (isUtf && sz >= minBytes) {
            return new IntegrityItem(name, relPath, IntegrityItem.STATUS_OK, ContentState.EN_CLARO, "",
                "CPK+@UTF \u00B7 " + fmtBytes(sz));
        }
        if (isUtf) {
            return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN, ContentState.EN_CLARO, "",
                String.format(Locale.US,
                    es ? "Archivo truncado (%s < min %s)" : "Truncated file (%s < min %s)",
                    fmtBytes(sz), fmtBytes(minBytes)));
        }
        if (isCpk) {
            String reason = es ? "CPK sin @UTF" : "CPK missing @UTF";
            return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN, ContentState.CIFRADO, reason,
                (es ? "CPK sin cabecera @UTF (cifrado o corrupto) \u00B7 "
                    : "CPK missing @UTF header (encrypted or corrupt) \u00B7 ")
                    + fmtBytes(sz));
        }
        String reason = "NoNpDrm/PFS (" + hexHead(h) + ")";
        return new IntegrityItem(name, relPath, IntegrityItem.STATUS_WARN, ContentState.CIFRADO, reason,
            (es ? "Archivo cifrado (NoNpDrm/PFS) — magic " : "Encrypted file (NoNpDrm/PFS) — magic ")
                + hexHead(h) + " \u00B7 " + fmtBytes(sz));
    }

    private static IntegrityItem inspectParamSfoWithCrossCheck(File sfo, String relPath, long ebootEntry, boolean es) {
        if (sfo == null || !sfo.isFile()) {
            return new IntegrityItem("param.sfo", relPath, IntegrityItem.STATUS_MISSING, ContentState.AUSENTE, "",
                es ? "Archivo obligatorio no encontrado" : "Required file missing");
        }
        byte[] h = readFileAt(sfo, 0L, 0x10);
        String cont = detectEncryptedContainerMagic(h);
        if (!cont.isEmpty()) {
            return new IntegrityItem("param.sfo", relPath, IntegrityItem.STATUS_WARN, ContentState.CIFRADO, cont,
                (es ? "Contenedor cifrado (" : "Encrypted container (") + cont + ") \u00B7 " + fmtBytes(sfo.length()));
        }
        boolean isPsf = matchBytes(h, 0x00, 0x50, 0x53, 0x46);
        if (!isPsf) {
            String reason = "NoNpDrm/PFS (" + hexHead(h) + ")";
            return new IntegrityItem("param.sfo", relPath,
                IntegrityItem.STATUS_WARN, ContentState.CIFRADO, reason,
                (es ? "Archivo cifrado (NoNpDrm/PFS) — magic " : "Encrypted file (NoNpDrm/PFS) — magic ")
                    + hexHead(h) + " \u00B7 " + fmtBytes(sfo.length()));
        }
        String[] meta = parseParamSfoMeta(sfo);
        String titleId = meta[0];
        String appVer = meta[1];
        String szStr = fmtBytes(sfo.length());
        String verDisp = appVer.isEmpty() ? "?" : appVer;
        if (!titleId.isEmpty() && !"PCSE00764".equalsIgnoreCase(titleId)) {
            return new IntegrityItem("param.sfo", relPath,
                IntegrityItem.STATUS_WARN,
                String.format(Locale.US,
                    es ? "Regi\u00F3n/ID no soportado (%s v%s) — requiere PCSE00764 US (v1.00 o v1.01) \u00B7 %s"
                       : "Unsupported region/ID (%s v%s) — requires PCSE00764 US (v1.00 or v1.01) \u00B7 %s",
                    titleId, verDisp, szStr));
        }
        if (!appVer.isEmpty() && !"01.00".equals(appVer) && !"01.01".equals(appVer)) {
            return new IntegrityItem("param.sfo", relPath,
                IntegrityItem.STATUS_WARN,
                String.format(Locale.US,
                    es ? "Versi\u00F3n no soportada (%s v%s) — requiere v01.00 o v01.01 \u00B7 %s"
                       : "Unsupported version (%s v%s) — requires v01.00 or v01.01 \u00B7 %s",
                    titleId.isEmpty() ? "PCSE00764" : titleId, appVer, szStr));
        }
        if ("01.01".equals(appVer) && ebootEntry == P4D_V100_E_ENTRY) {
            return new IntegrityItem("param.sfo", relPath,
                IntegrityItem.STATUS_WARN,
                (es ? "Desfase: param.sfo es v01.01 pero eboot.bin es v1.00 \u00B7 "
                    : "Mismatch: param.sfo is v01.01 while eboot.bin is v1.00 \u00B7 ") + szStr);
        }
        String extra = ("01.00".equals(appVer) && ebootEntry == P4D_V101_E_ENTRY)
            ? " (eboot v1.01 overlay)" : "";
        String info = (!titleId.isEmpty() || !appVer.isEmpty())
            ? ("PSF \u00B7 " + (titleId.isEmpty() ? "PCSE00764" : titleId)
                + (appVer.isEmpty() ? "" : (" v" + appVer)) + extra + " \u00B7 " + szStr)
            : ("PSF \u00B7 " + szStr);
        return new IntegrityItem("param.sfo", relPath,
            IntegrityItem.STATUS_OK, info);
    }

    private static IntegrityItem inspectTrophyTrpExact(File trp, boolean es) {
        if (trp == null || !trp.isFile()) {
            return new IntegrityItem("TROPHY.TRP", "PCSE00764/sce_sys/trophy/NPWR09381_00/TROPHY.TRP",
                IntegrityItem.STATUS_MISSING, ContentState.AUSENTE, "",
                es ? "Archivo obligatorio no encontrado" : "Required file missing");
        }
        long sz = trp.length();
        byte[] h = readFileAt(trp, 0L, 0x14);
        String cont = detectEncryptedContainerMagic(h);
        if (!cont.isEmpty()) {
            return new IntegrityItem("TROPHY.TRP", "PCSE00764/sce_sys/trophy/NPWR09381_00/TROPHY.TRP",
                IntegrityItem.STATUS_WARN, ContentState.CIFRADO, cont,
                (es ? "Contenedor cifrado (" : "Encrypted container (") + cont + ") \u00B7 " + fmtBytes(sz));
        }
        boolean isTrp = isValidTrpHeaderBytes(h);
        if (isTrp && sz >= MIN_TROPHY_TRP_BYTES) {
            return new IntegrityItem("TROPHY.TRP", "PCSE00764/sce_sys/trophy/NPWR09381_00/TROPHY.TRP",
                IntegrityItem.STATUS_OK, ContentState.EN_CLARO, "", "TRP \u00B7 " + fmtBytes(sz));
        }
        if (matchBytes(h, 0xDC, 0xA2, 0x4D, 0x00) && sz < MIN_TROPHY_TRP_BYTES) {
            return new IntegrityItem("TROPHY.TRP", "PCSE00764/sce_sys/trophy/NPWR09381_00/TROPHY.TRP",
                IntegrityItem.STATUS_WARN, ContentState.EN_CLARO, "",
                String.format(Locale.US,
                    es ? "Archivo truncado (%s < min %s)" : "Truncated file (%s < min %s)",
                    fmtBytes(sz), fmtBytes(MIN_TROPHY_TRP_BYTES)));
        }
        String reason = "NoNpDrm/PFS (" + hexHead(h) + ")";
        return new IntegrityItem("TROPHY.TRP", "PCSE00764/sce_sys/trophy/NPWR09381_00/TROPHY.TRP",
            IntegrityItem.STATUS_WARN, ContentState.CIFRADO, reason,
            (es ? "Archivo cifrado (NoNpDrm/PFS) — magic " : "Encrypted file (NoNpDrm/PFS) — magic ")
                + hexHead(h) + " \u00B7 " + fmtBytes(sz));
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

        File eboot = resolveOverlayFile(root, "eboot.bin");
        long ebootEntry = perm ? detectEbootEntry(eboot) : -1L;
        boolean is101 = ebootEntry == P4D_V101_E_ENTRY;
        String ebootRel = resolveOverlayRel(root, "eboot.bin");
        File patchCpk = resolveOverlayFile(root, "data/patch.cpk");
        String patchCpkRel = resolveOverlayRel(root, "data/patch.cpk");
        String sfoRel = resolveOverlayRel(root, "sce_sys/param.sfo");
        String libcRel = resolveOverlayRel(root, "sce_module/libc.suprx");
        String fiosRel = resolveOverlayRel(root, "sce_module/libfios2.suprx");

        out.add(inspectVitaModuleExact(eboot, "eboot.bin", ebootRel, true, P4D_MOD_NAME, 0L, 0L, es));
        out.add(inspectCpkExact(new File(root, "PCSE00764/data/data.cpk"), "data.cpk", "PCSE00764/data/data.cpk", MIN_DATA_CPK_BYTES, es));
        if (is101 || patchCpk.isFile()) {
            out.add(inspectCpkExact(patchCpk, "patch.cpk", patchCpkRel, MIN_PATCH_CPK_BYTES, es));
        }
        out.add(inspectCpkExact(new File(root, "PCSE00764/data/vita.cpk"), "vita.cpk", "PCSE00764/data/vita.cpk", MIN_VITA_CPK_BYTES, es));
        out.add(inspectParamSfoWithCrossCheck(resolveOverlayFile(root, "sce_sys/param.sfo"), sfoRel, ebootEntry, es));
        out.add(inspectVitaModuleExact(resolveOverlayFile(root, "sce_module/libc.suprx"), "libc.suprx", libcRel, false, LIBC_MOD_NAME, LIBC_E_ENTRY, LIBC_LOAD0_FS, es));
        out.add(inspectVitaModuleExact(resolveOverlayFile(root, "sce_module/libfios2.suprx"), "libfios2.suprx", fiosRel, false, FIOS2_MOD_NAME, FIOS2_E_ENTRY, FIOS2_LOAD0_FS, es));
        out.add(inspectVitaModuleExact(new File(root, "fw374/libgxm_es4.suprx.elf"), "libgxm_es4.suprx.elf", "fw374/libgxm_es4.suprx.elf", false, GXM_MOD_NAME, GXM_E_ENTRY, GXM_LOAD0_FS, es));
        out.add(inspectVitaModuleExact(new File(root, "fw374/libgpu_es4.suprx.elf"), "libgpu_es4.suprx.elf", "fw374/libgpu_es4.suprx.elf", false, GPU_MOD_NAME, GPU_E_ENTRY, GPU_LOAD0_FS, es));
        out.add(inspectTrophyTrpExact(TrophyPackReader.findTrpFile(root), es));
        if (perm) {
            out.addAll(scanPfsMarkers(root, es));
        }

        DlcScanResult dlc = perm ? scanDlcs(root, is101)
            : new DlcScanResult(0, 0, 0, new ArrayList<>(), new ArrayList<>());
        int dlcStatus;
        ContentState dlcState;
        String dlcReason = "";
        String dlcDetail;
        if (dlc.encryptedCount > 0) {
            dlcStatus = IntegrityItem.STATUS_WARN;
            dlcState = ContentState.CIFRADO;
            dlcReason = "CPK cifrado";
            dlcDetail = dlc.validCount + " OK \u00B7 " + dlc.encryptedCount
                + (es ? " DLC(s) cifrado(s)" : " encrypted DLC(s)")
                + (dlc.encryptedNames.isEmpty() ? "" : (": " + String.join(", ", dlc.encryptedNames)));
        } else if (dlc.v101OnlyCount > 0) {
            dlcStatus = IntegrityItem.STATUS_WARN;
            dlcState = ContentState.EN_CLARO;
            dlcDetail = dlc.validCount + " OK \u00B7 " + dlc.v101OnlyCount
                + (es ? " DLC(s) requieren v1.01 (+ patch.cpk)" : " DLC(s) require v1.01 (+ patch.cpk)");
        } else if (dlc.validCount > 0) {
            dlcStatus = IntegrityItem.STATUS_OK;
            dlcState = ContentState.EN_CLARO;
            dlcDetail = dlc.validCount + (es ? " DLCs en claro (CPK+@UTF)" : " plaintext DLCs (CPK+@UTF)")
                + (is101 ? " (v1.01)" : " (v1.00: max 25)");
        } else {
            dlcStatus = IntegrityItem.STATUS_OPTIONAL;
            dlcState = ContentState.AUSENTE;
            dlcDetail = es ? "Ninguno (opcional)" : "None (optional)";
        }
        out.add(new IntegrityItem("DLCs (addcont)", "addcont/PCSE00764/", dlcStatus, dlcState, dlcReason, dlcDetail));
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

    public static FolderImportResult importFolderFromDir(File srcDir, boolean es) {
        FolderImportResult res = new FolderImportResult();
        if (srcDir == null || !srcDir.isDirectory() || !srcDir.canRead()) {
            res.errorMsg = es ? "Carpeta no accesible" : "Folder not readable";
            return res;
        }
        ensureFolderTree();
        walkFileImport(srcDir, "", new File(IniStore.BASE_DIR), res, 0, es);
        return res;
    }

    public static FolderImportResult importFolderFromTreeUri(Context ctx, Uri treeUri, boolean es) {
        FolderImportResult res = new FolderImportResult();
        if (ctx == null || treeUri == null) {
            res.errorMsg = es ? "URI inv\u00E1lida" : "Invalid URI";
            return res;
        }
        ensureFolderTree();
        File root = new File(IniStore.BASE_DIR);
        File fastDir = tryResolveTreeToFile(treeUri);
        if (fastDir != null && fastDir.isDirectory() && fastDir.canRead()) {
            walkFileImport(fastDir, "", root, res, 0, es);
            return res;
        }
        try {
            String docId = DocumentsContract.getTreeDocumentId(treeUri);
            walkSafImport(ctx, treeUri, docId, "", root, res, 0, es);
        } catch (Exception e) {
            res.errorMsg = e.getMessage() != null ? e.getMessage() : "SAF error";
        }
        return res;
    }

    private static File tryResolveTreeToFile(Uri treeUri) {
        try {
            if (!"com.android.externalstorage.documents".equals(treeUri.getAuthority())) return null;
            String docId = DocumentsContract.getTreeDocumentId(treeUri);
            if (docId == null) return null;
            int idx = docId.indexOf(':');
            if (idx < 0) return null;
            String vol = docId.substring(0, idx);
            String rel = docId.substring(idx + 1);
            if ("primary".equalsIgnoreCase(vol)) {
                return rel.isEmpty() ? Environment.getExternalStorageDirectory()
                    : new File(Environment.getExternalStorageDirectory(), rel);
            }
            File cand = new File("/storage/" + vol + (rel.isEmpty() ? "" : ("/" + rel)));
            return cand.isDirectory() ? cand : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String classifyImportRel(String relPathLower, String fileName, boolean isPatchCtx,
                                            long ebootEntryIfKnown, File root) {
        String nameL = fileName.toLowerCase(Locale.ROOT);
        if (nameL.endsWith(".cpk")) {
            String[] parts = relPathLower.split("/");
            for (int i = 0; i < parts.length - 1; i++) {
                String seg = parts[i].toUpperCase(Locale.ROOT);
                if (seg.startsWith("ADDCONT")) {
                    return "addcont/PCSE00764/" + seg + "/" + fileName;
                }
            }
        }
        if (nameL.equals("eboot.bin")) {
            File baseEboot = new File(root, "PCSE00764/eboot.bin");
            if (isPatchCtx || (ebootEntryIfKnown == P4D_V101_E_ENTRY
                && baseEboot.isFile() && detectEbootEntry(baseEboot) == P4D_V100_E_ENTRY)) {
                return "patch/PCSE00764/eboot.bin";
            }
            return "PCSE00764/eboot.bin";
        }
        if (nameL.equals("data.cpk")) return "PCSE00764/data/data.cpk";
        if (nameL.equals("vita.cpk")) return "PCSE00764/data/vita.cpk";
        if (nameL.equals("patch.cpk")) {
            return (isPatchCtx || new File(root, "patch/PCSE00764/eboot.bin").isFile())
                ? "patch/PCSE00764/data/patch.cpk" : "PCSE00764/data/patch.cpk";
        }
        if (nameL.equals("param.sfo")) {
            return isPatchCtx ? "patch/PCSE00764/sce_sys/param.sfo" : "PCSE00764/sce_sys/param.sfo";
        }
        if (nameL.equals("libc.suprx")) {
            return isPatchCtx ? "patch/PCSE00764/sce_module/libc.suprx" : "PCSE00764/sce_module/libc.suprx";
        }
        if (nameL.equals("libfios2.suprx")) {
            return isPatchCtx ? "patch/PCSE00764/sce_module/libfios2.suprx" : "PCSE00764/sce_module/libfios2.suprx";
        }
        if (nameL.equals("libgxm_es4.suprx.elf")) return "fw374/libgxm_es4.suprx.elf";
        if (nameL.equals("libgpu_es4.suprx.elf")) return "fw374/libgpu_es4.suprx.elf";
        if (nameL.equals("trophy.trp")) return "PCSE00764/sce_sys/trophy/NPWR09381_00/TROPHY.TRP";
        return null;
    }

    private static boolean precheckHeaderBytes(String targetRel, byte[] h, long knownLen) {
        String l = targetRel.toLowerCase(Locale.ROOT);
        if (l.endsWith(".cpk")) return isValidCpkHeaderBytes(h);
        if (l.endsWith(".trp")) return isValidTrpHeaderBytes(h);
        if (l.endsWith(".sfo")) return matchBytes(h, 0x00, 0x50, 0x53, 0x46);
        if (l.endsWith("eboot.bin") || l.endsWith(".suprx") || l.endsWith(".elf")) {
            if (matchBytes(h, 0x7F, 0x45, 0x4C, 0x46)) return true;
            if (matchBytes(h, 0x53, 0x43, 0x45, 0x00)) {
                long hl = u32le(h, 0x10);
                return knownLen <= 0L ? hl >= 0x40L : (hl >= 0x40L && hl + 0x34L <= knownLen);
            }
            return false;
        }
        return false;
    }

    private static void walkFileImport(File dir, String relPrefix, File root, FolderImportResult res, int depth, boolean es) {
        if (depth > 5 || dir == null || !dir.isDirectory()) return;
        File[] list = dir.listFiles();
        if (list == null) return;
        Arrays.sort(list, Comparator.comparing(File::getName));
        for (File f : list) {
            String rel = relPrefix.isEmpty() ? f.getName() : (relPrefix + "/" + f.getName());
            String relL = rel.toLowerCase(Locale.ROOT);
            if (f.isDirectory()) {
                String n = f.getName().toLowerCase(Locale.ROOT);
                if (n.equals("save") || n.equals("backups") || n.equals("shader_cache") || n.equals("mods")) continue;
                walkFileImport(f, rel, root, res, depth + 1, es);
                continue;
            }
            byte[] head = readFileAt(f, 0L, 0x10);
            String contMagic = detectEncryptedContainerMagic(head);
            if (!contMagic.isEmpty()) {
                res.hasPfsContainer = true;
                res.skippedEncrypted++;
                res.entries.add(new FolderImportResult.ImportFileStatus(rel, ContentState.CIFRADO, contMagic));
                if (res.skippedNames.size() < 12) res.skippedNames.add(rel + " (" + contMagic + ")");
                continue;
            }
            boolean isPatchCtx = relL.startsWith("patch/") || relL.contains("/patch/");
            String nameL = f.getName().toLowerCase(Locale.ROOT);
            long ebootEntry = nameL.equals("eboot.bin") ? detectEbootEntry(f) : -1L;
            String dstRel = classifyImportRel(relL, f.getName(), isPatchCtx, ebootEntry, root);
            if (dstRel == null) {
                res.skippedUnrecognized++;
                continue;
            }
            ContentState state = classifyFileState(f, dstRel);
            if (state != ContentState.EN_CLARO) {
                String reason = classifyEncryptedReason(f, dstRel, es);
                res.skippedEncrypted++;
                res.entries.add(new FolderImportResult.ImportFileStatus(rel, ContentState.CIFRADO, reason));
                if (res.skippedNames.size() < 12) {
                    res.skippedNames.add(rel + (reason.isEmpty() ? "" : (" (" + reason + ")")));
                }
                continue;
            }
            File dst = new File(root, dstRel);
            try {
                if (f.getCanonicalPath().equals(dst.getCanonicalPath())) {
                    res.plaintextCount++;
                    res.entries.add(new FolderImportResult.ImportFileStatus(rel, ContentState.EN_CLARO, dstRel));
                    continue;
                }
            } catch (Exception ignored) {
            }
            File parent = dst.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) continue;
            if (copyFileFast(f, dst)) {
                res.copiedFiles++;
                res.plaintextCount++;
                res.entries.add(new FolderImportResult.ImportFileStatus(rel, ContentState.EN_CLARO, dstRel));
                if (dstRel.startsWith("addcont/")) res.copiedDlcs++;
                if (dstRel.startsWith("patch/")) res.routedToPatch = true;
            }
        }
    }

    private static void walkSafImport(Context ctx, Uri treeUri, String parentDocId, String relPrefix,
                                      File root, FolderImportResult res, int depth, boolean es) {
        if (depth > 5) return;
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId);
        String[] cols = {
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        };
        try (android.database.Cursor cur = ctx.getContentResolver().query(childrenUri, cols, null, null, null)) {
            if (cur == null) return;
            while (cur.moveToNext()) {
                String docId = cur.getString(0);
                String name = cur.getString(1);
                String mime = cur.getString(2);
                long size = cur.isNull(3) ? -1L : cur.getLong(3);
                if (name == null || name.isEmpty()) continue;
                String rel = relPrefix.isEmpty() ? name : (relPrefix + "/" + name);
                String relL = rel.toLowerCase(Locale.ROOT);
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    String n = name.toLowerCase(Locale.ROOT);
                    if (n.equals("save") || n.equals("backups") || n.equals("shader_cache") || n.equals("mods")) continue;
                    walkSafImport(ctx, treeUri, docId, rel, root, res, depth + 1, es);
                    continue;
                }
                Uri docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId);
                byte[] head = new byte[0x20];
                int hRead = 0;
                try (InputStream is = ctx.getContentResolver().openInputStream(docUri)) {
                    if (is == null) continue;
                    while (hRead < head.length) {
                        int n = is.read(head, hRead, head.length - hRead);
                        if (n <= 0) break;
                        hRead += n;
                    }
                } catch (Exception e) {
                    continue;
                }
                byte[] hTrim = hRead == head.length ? head : Arrays.copyOf(head, hRead);
                String contMagic = detectEncryptedContainerMagic(hTrim);
                if (!contMagic.isEmpty()) {
                    res.hasPfsContainer = true;
                    res.skippedEncrypted++;
                    res.entries.add(new FolderImportResult.ImportFileStatus(rel, ContentState.CIFRADO, contMagic));
                    if (res.skippedNames.size() < 12) res.skippedNames.add(rel + " (" + contMagic + ")");
                    continue;
                }
                boolean isPatchCtx = relL.startsWith("patch/") || relL.contains("/patch/");
                String prelimRel = classifyImportRel(relL, name, isPatchCtx, -1L, root);
                if (prelimRel == null) {
                    res.skippedUnrecognized++;
                    continue;
                }
                if (!precheckHeaderBytes(prelimRel, hTrim, size)) {
                    String reason = classifyEncryptedReasonBytes(prelimRel, hTrim, size, es);
                    res.skippedEncrypted++;
                    res.entries.add(new FolderImportResult.ImportFileStatus(rel, ContentState.CIFRADO, reason));
                    if (res.skippedNames.size() < 12) {
                        res.skippedNames.add(rel + (reason.isEmpty() ? "" : (" (" + reason + ")")));
                    }
                    continue;
                }
                File dst = new File(root, prelimRel);
                File parent = dst.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) continue;
                File tmp = new File(parent, dst.getName() + ".part");
                byte[] buf = new byte[262144];
                boolean ok = false;
                try (InputStream is = ctx.getContentResolver().openInputStream(docUri);
                     FileOutputStream fos = new FileOutputStream(tmp)) {
                    if (is == null) continue;
                    int n;
                    while ((n = is.read(buf)) > 0) fos.write(buf, 0, n);
                    fos.getFD().sync();
                    ok = true;
                } catch (Exception e) {
                    if (tmp.exists()) tmp.delete();
                }
                if (!ok) continue;
                if (prelimRel.endsWith("eboot.bin") || prelimRel.endsWith(".suprx") || prelimRel.endsWith(".elf")) {
                    if (!isPlaintextVitaElfFile(tmp)) {
                        String reason = classifyEncryptedReason(tmp, prelimRel, es);
                        tmp.delete();
                        res.skippedEncrypted++;
                        res.entries.add(new FolderImportResult.ImportFileStatus(rel, ContentState.CIFRADO, reason));
                        if (res.skippedNames.size() < 12) {
                            res.skippedNames.add(rel + (reason.isEmpty() ? "" : (" (" + reason + ")")));
                        }
                        continue;
                    }
                    if (prelimRel.endsWith("eboot.bin")) {
                        long entry = detectEbootEntry(tmp);
                        String finalRel = classifyImportRel(relL, name, isPatchCtx, entry, root);
                        if (finalRel != null && !finalRel.equals(prelimRel)) {
                            dst = new File(root, finalRel);
                            File fp = dst.getParentFile();
                            if (fp != null && !fp.exists()) fp.mkdirs();
                            prelimRel = finalRel;
                        }
                    }
                }
                if (dst.exists()) dst.delete();
                if (tmp.renameTo(dst)) {
                    res.copiedFiles++;
                    res.plaintextCount++;
                    res.entries.add(new FolderImportResult.ImportFileStatus(rel, ContentState.EN_CLARO, prelimRel));
                    if (prelimRel.startsWith("addcont/")) res.copiedDlcs++;
                    if (prelimRel.startsWith("patch/")) res.routedToPatch = true;
                } else {
                    tmp.delete();
                }
            }
        } catch (Exception e) {
            if (res.errorMsg.isEmpty() && e.getMessage() != null) res.errorMsg = e.getMessage();
        }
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

    public static String consumeLastLaunchError() {
        File f = new File(IniStore.BASE_DIR, "pp4d_last_error.txt");
        if (!f.isFile() || f.length() <= 0L) return null;
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(line);
                if (sb.length() > 2048) break;
            }
        } catch (Exception ignored) {
            return null;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
        String res = sb.toString().trim();
        return res.isEmpty() ? null : res;
    }

    public static String fmtBytes(long b) {
        if (b < 1024L) return b + " B";
        if (b < 1024L * 1024L) return String.format(Locale.US, "%.1f KB", b / 1024.0);
        if (b < 1024L * 1024L * 1024L) return String.format(Locale.US, "%.2f MB", b / (1024.0 * 1024.0));
        return String.format(Locale.US, "%.2f GB", b / (1024.0 * 1024.0 * 1024.0));
    }
}
