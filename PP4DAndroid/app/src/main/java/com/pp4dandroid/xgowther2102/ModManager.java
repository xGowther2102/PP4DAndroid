package com.pp4dandroid.xgowther2102;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.json.JSONArray;
import org.json.JSONObject;

public final class ModManager {
    public static final File MODS_DIR = new File(IniStore.BASE_DIR, "mods");
    public static final File CACHE_DIR = new File(IniStore.BASE_DIR, "cache");
    public static final File MERGED_CPK = new File(CACHE_DIR, "mods_merged.cpk");
    public static final File MERGED_STRINGS = new File(CACHE_DIR, "mods_strings.tsv");
    public static final File CACHE_SIG = new File(CACHE_DIR, "mods_cache.sig");

    private static final int CPK_ALIGN = 2048;
    private static final long TOC_OFFSET = 0x800L;
    private static final String CPK_TVERS = "CPKFBSTD1.49.10, DLL3.20.00";
    private static final int STREAM_BUF = 64 * 1024;
    private static final Set<String> V101_PATCH_SENSITIVE_FILES = Collections.unmodifiableSet(
        new HashSet<>(Arrays.asList(
            "mainmenu/common.bin",
            "mainmenu/custom.spr4",
            "mainmenu/freedance.spr4",
            "data/msg.bin"
        )));

    public static final class ModInfo {
        public final File zipFile;
        public final String fileName;
        public final long zipSizeBytes;
        public String name;
        public String id;
        public String version;
        public String author;
        public String description;
        public int fileCount;
        public int fileCountV101;
        public boolean supportsV100 = true;
        public boolean supportsV101 = false;
        public boolean hasV101PatchConflict = false;
        public boolean hasStrings;
        public boolean hasPatchCpk;
        public boolean enabled;
        public int priorityIndex = -1; // 0 = highest priority

        ModInfo(File zipFile) {
            this.zipFile = zipFile;
            this.fileName = zipFile.getName();
            this.zipSizeBytes = zipFile.length();
            this.name = fileName.endsWith(".zip")
                ? fileName.substring(0, fileName.length() - 4) : fileName;
            this.id = this.name;
            this.version = "1.0";
            this.author = "";
            this.description = "";
        }
    }

    public static final class PreparedMods {
        public String cpkPath;
        public String stringsPath;
        public int activeCount;
        public int fileCount;
        public int stringCount;
    }

    private static final class ZipSource {
        final File zipFile;
        final String entryName;
        final long size;
        ZipSource(File zipFile, String entryName, long size) {
            this.zipFile = zipFile;
            this.entryName = entryName;
            this.size = size;
        }
    }

    private ModManager() {}

    /** Returns ordered list of enabled mod filenames (index 0 = highest priority). */
    public static List<String> getEnabledOrder(IniStore ini) {
        List<String> list = new ArrayList<>();
        if (ini == null) return list;
        String raw = ini.getStr("mods_enabled", "");
        if (raw.isEmpty()) return list;
        for (String part : raw.split("\\|")) {
            String t = part.trim();
            if (!t.isEmpty() && !list.contains(t)) list.add(t);
        }
        return list;
    }

    private static void saveEnabledOrder(IniStore ini, List<String> order) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < order.size(); i++) {
            if (i > 0) sb.append('|');
            sb.append(order.get(i));
        }
        ini.put("mods_enabled", sb.toString());
        ini.save();
        if (order.isEmpty()) clearCache();
    }

    public static void setModEnabled(IniStore ini, String fileName, boolean enabled) {
        if (ini == null || fileName == null || fileName.isEmpty()) return;
        List<String> order = getEnabledOrder(ini);
        order.remove(fileName);
        if (enabled) order.add(fileName);
        saveEnabledOrder(ini, order);
    }

    /** Moves an enabled mod up (delta=-1, higher priority) or down (delta=+1, lower priority). */
    public static boolean moveModPriority(IniStore ini, String fileName, int delta) {
        if (ini == null || fileName == null || delta == 0) return false;
        List<String> order = getEnabledOrder(ini);
        int idx = order.indexOf(fileName);
        if (idx < 0) return false;
        int dst = idx + delta;
        if (dst < 0 || dst >= order.size()) return false;
        Collections.swap(order, idx, dst);
        saveEnabledOrder(ini, order);
        return true;
    }

    public static boolean deleteMod(IniStore ini, String fileName) {
        if (fileName == null || fileName.isEmpty()) return false;
        setModEnabled(ini, fileName, false);
        File f = new File(MODS_DIR, fileName);
        boolean ok = !f.exists() || f.delete();
        clearCache();
        return ok;
    }

    public static long getCacheSizeBytes() {
        long total = 0L;
        if (MERGED_CPK.isFile()) total += MERGED_CPK.length();
        if (MERGED_STRINGS.isFile()) total += MERGED_STRINGS.length();
        return total;
    }

    public static void clearCache() {
        if (MERGED_CPK.exists()) MERGED_CPK.delete();
        if (MERGED_STRINGS.exists()) MERGED_STRINGS.delete();
        if (CACHE_SIG.exists()) CACHE_SIG.delete();
    }

    public static List<ModInfo> listMods(IniStore ini) {
        List<ModInfo> out = new ArrayList<>();
        if (!MODS_DIR.exists()) MODS_DIR.mkdirs();
        File[] files = MODS_DIR.listFiles();
        if (files == null) return out;
        List<String> order = getEnabledOrder(ini);
        for (File f : files) {
            if (!f.isFile() || !f.getName().toLowerCase(Locale.ROOT).endsWith(".zip")) continue;
            ModInfo info = readModInfo(f);
            int p = order.indexOf(info.fileName);
            info.enabled = p >= 0;
            info.priorityIndex = p;
            out.add(info);
        }
        // Enabled mods first (in priority order), then disabled alphabetically
        out.sort((a, b) -> {
            if (a.enabled != b.enabled) return a.enabled ? -1 : 1;
            if (a.enabled && b.enabled) return Integer.compare(a.priorityIndex, b.priorityIndex);
            return a.fileName.compareToIgnoreCase(b.fileName);
        });
        return out;
    }

    private static ModInfo readModInfo(File zipFile) {
        ModInfo info = new ModInfo(zipFile);
        boolean declaresV101 = false;
        Set<String> v100Sens = new HashSet<>();
        Set<String> v101Sens = new HashSet<>();
        try (ZipFile zf = new ZipFile(zipFile)) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry ze = en.nextElement();
                if (ze.isDirectory()) continue;
                String n = ze.getName().replace('\\', '/');
                if (isUnsafeZipPath(n)) continue;
                if ("mod.json".equalsIgnoreCase(n)) {
                    byte[] raw = readEntryBytes(zf, ze, 256 * 1024);
                    if (raw != null) {
                        JSONObject o = new JSONObject(new String(raw, StandardCharsets.UTF_8));
                        info.name = o.optString("name", info.name);
                        info.id = o.optString("id", info.id);
                        info.version = o.optString("version", info.version);
                        info.author = o.optString("author", "");
                        info.description = o.optString("description", "");
                        JSONArray gvs = o.optJSONArray("game_versions");
                        if (gvs != null && gvs.length() > 0) {
                            boolean saw100 = false;
                            for (int i = 0; i < gvs.length(); i++) {
                                String gv = gvs.optString(i, "").trim();
                                if ("1.00".equals(gv)) saw100 = true;
                                if ("1.01".equals(gv)) declaresV101 = true;
                            }
                            info.supportsV100 = saw100 || !declaresV101;
                            if (declaresV101) info.supportsV101 = true;
                        }
                    }
                } else if ("strings_eboot.tsv".equalsIgnoreCase(n) || "strings_eboot_v101.tsv".equalsIgnoreCase(n)) {
                    info.hasStrings = true;
                } else if ("patch.cpk".equalsIgnoreCase(n)) {
                    info.hasPatchCpk = true;
                } else if (n.startsWith("files_v101/") && n.length() > 11) {
                    info.fileCountV101++;
                    info.supportsV101 = true;
                    String relL = n.substring(11).toLowerCase(Locale.ROOT);
                    if (V101_PATCH_SENSITIVE_FILES.contains(relL)) v101Sens.add(relL);
                } else if (n.startsWith("files/") && n.length() > 6) {
                    info.fileCount++;
                    String relL = n.substring(6).toLowerCase(Locale.ROOT);
                    if (V101_PATCH_SENSITIVE_FILES.contains(relL)) v100Sens.add(relL);
                }
            }
            if (!declaresV101) {
                for (String s : v100Sens) {
                    if (!v101Sens.contains(s)) {
                        info.hasV101PatchConflict = true;
                        break;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return info;
    }

    private static boolean isUnsafeZipPath(String p) {
        if (p == null || p.isEmpty()) return true;
        return p.startsWith("/") || p.contains("..") || p.contains(":");
    }

    private static byte[] readEntryBytes(ZipFile zf, ZipEntry ze, int maxBytes) throws IOException {
        try (InputStream is = zf.getInputStream(ze);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16384];
            int total = 0, r;
            while ((r = is.read(buf)) >= 0) {
                total += r;
                if (maxBytes > 0 && total > maxBytes) return null;
                bos.write(buf, 0, r);
            }
            return bos.toByteArray();
        }
    }

    private static long computeEntrySize(ZipFile zf, ZipEntry ze) throws IOException {
        long sz = ze.getSize();
        if (sz >= 0) return sz;
        try (InputStream is = zf.getInputStream(ze)) {
            byte[] buf = new byte[STREAM_BUF];
            long total = 0;
            int r;
            while ((r = is.read(buf)) >= 0) total += r;
            return total;
        }
    }

    private static String queryDisplayName(Context ctx, Uri uri) {
        try (Cursor c = ctx.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && !n.trim().isEmpty()) return n.trim();
            }
        } catch (Exception ignored) {}
        String last = uri.getLastPathSegment();
        return (last != null && !last.trim().isEmpty()) ? last.trim() : "mod.zip";
    }

    public static String importModZip(Context ctx, Uri uri, IniStore ini) {
        if (!MODS_DIR.exists()) MODS_DIR.mkdirs();
        String name = queryDisplayName(ctx, uri);
        int sl = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (sl >= 0) name = name.substring(sl + 1);
        name = name.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (!name.toLowerCase(Locale.ROOT).endsWith(".zip")) name += ".zip";
        File dst = new File(MODS_DIR, name);
        File tmp = new File(MODS_DIR, name + ".tmp");
        try (InputStream is = ctx.getContentResolver().openInputStream(uri);
             FileOutputStream fos = new FileOutputStream(tmp)) {
            if (is == null) return null;
            byte[] buf = new byte[STREAM_BUF];
            int r;
            while ((r = is.read(buf)) >= 0) fos.write(buf, 0, r);
            fos.getFD().sync();
        } catch (Exception e) {
            if (tmp.exists()) tmp.delete();
            return null;
        }
        try (ZipFile zf = new ZipFile(tmp)) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            int valid = 0;
            while (en.hasMoreElements()) {
                ZipEntry ze = en.nextElement();
                String zn = ze.getName().replace('\\', '/');
                if (isUnsafeZipPath(zn)) {
                    tmp.delete();
                    return null;
                }
                if (!ze.isDirectory()) valid++;
            }
            if (valid == 0) {
                tmp.delete();
                return null;
            }
        } catch (Exception e) {
            tmp.delete();
            return null;
        }
        if (dst.exists()) dst.delete();
        if (!tmp.renameTo(dst)) {
            tmp.delete();
            return null;
        }
        if (ini != null) setModEnabled(ini, dst.getName(), true);
        clearCache();
        return dst.getName();
    }

    public static PreparedMods prepareMergedCache(IniStore ini) {
        List<ModInfo> all = listMods(ini);
        List<ModInfo> active = new ArrayList<>();
        for (ModInfo m : all) {
            if (m.enabled) active.add(m);
        }
        if (active.isEmpty()) {
            clearCache();
            return null;
        }
        if (!CACHE_DIR.exists()) CACHE_DIR.mkdirs();

        final boolean isV101 = DumpChecker.inspect().isV101;
        StringBuilder sigSb = new StringBuilder();
        sigSb.append("v3|").append(isV101 ? "v101|" : "v100|");
        for (ModInfo m : active) {
            sigSb.append(m.fileName).append(':').append(m.zipSizeBytes)
                 .append(':').append(m.zipFile.lastModified()).append('|');
        }
        String sig = sigSb.toString();

        PreparedMods out = new PreparedMods();
        out.activeCount = active.size();

        if (CACHE_SIG.isFile() && readSmallString(CACHE_SIG).equals(sig)) {
            if (MERGED_CPK.isFile() && MERGED_CPK.length() > 0) out.cpkPath = MERGED_CPK.getAbsolutePath();
            if (MERGED_STRINGS.isFile() && MERGED_STRINGS.length() > 0) out.stringsPath = MERGED_STRINGS.getAbsolutePath();
            if (out.cpkPath != null || out.stringsPath != null) return out;
        }

        // Index entries without buffering file payloads in RAM (index 0 = highest priority)
        LinkedHashMap<String, ZipSource> mergedFiles = new LinkedHashMap<>();
        ZipSource directPatchCpk = null;

        for (ModInfo m : active) {
            LinkedHashMap<String, ZipSource> modV101 = new LinkedHashMap<>();
            LinkedHashMap<String, ZipSource> modBase = new LinkedHashMap<>();
            try (ZipFile zf = new ZipFile(m.zipFile)) {
                Enumeration<? extends ZipEntry> en = zf.entries();
                while (en.hasMoreElements()) {
                    ZipEntry ze = en.nextElement();
                    if (ze.isDirectory()) continue;
                    String n = ze.getName().replace('\\', '/');
                    if (isUnsafeZipPath(n)) continue;
                    if (isV101 && n.startsWith("files_v101/") && n.length() > 11) {
                        String rel = n.substring(11);
                        if (!modV101.containsKey(rel)) {
                            long sz = computeEntrySize(zf, ze);
                            modV101.put(rel, new ZipSource(m.zipFile, ze.getName(), sz));
                        }
                    } else if (n.startsWith("files/") && n.length() > 6) {
                        String rel = n.substring(6);
                        if (!modBase.containsKey(rel)) {
                            long sz = computeEntrySize(zf, ze);
                            modBase.put(rel, new ZipSource(m.zipFile, ze.getName(), sz));
                        }
                    } else if ("patch.cpk".equalsIgnoreCase(n) && active.size() == 1 && directPatchCpk == null) {
                        long sz = computeEntrySize(zf, ze);
                        directPatchCpk = new ZipSource(m.zipFile, ze.getName(), sz);
                    }
                }
            } catch (Exception ignored) {
            }
            for (Map.Entry<String, ZipSource> e : modV101.entrySet()) {
                if (!mergedFiles.containsKey(e.getKey())) {
                    mergedFiles.put(e.getKey(), e.getValue());
                }
            }
            for (Map.Entry<String, ZipSource> e : modBase.entrySet()) {
                String rel = e.getKey();
                if (modV101.containsKey(rel)) continue;
                if (isV101 && !m.supportsV101 && V101_PATCH_SENSITIVE_FILES.contains(rel.toLowerCase(Locale.ROOT))) {
                    continue;
                }
                if (!mergedFiles.containsKey(rel)) {
                    mergedFiles.put(rel, e.getValue());
                }
            }
        }

        // Merge strings_eboot.tsv from lowest -> highest priority so index 0 overrides duplicates in mods.c
        StringBuilder mergedTsv = new StringBuilder();
        int strLines = 0;
        for (int i = active.size() - 1; i >= 0; i--) {
            ModInfo m = active.get(i);
            try (ZipFile zf = new ZipFile(m.zipFile)) {
                ZipEntry ze = null;
                if (isV101) {
                    ZipEntry z101 = zf.getEntry("strings_eboot_v101.tsv");
                    if (z101 != null && !z101.isDirectory()) ze = z101;
                }
                if (ze == null) ze = zf.getEntry("strings_eboot.tsv");
                if (ze != null && !ze.isDirectory()) {
                    byte[] data = readEntryBytes(zf, ze, 8 * 1024 * 1024);
                    if (data != null) {
                        String txt = new String(data, StandardCharsets.UTF_8);
                        for (String line : txt.split("\\r?\\n")) {
                            if (line.isEmpty() || line.startsWith("#")) continue;
                            if (line.indexOf('\t') > 0) {
                                mergedTsv.append(line).append('\n');
                                strLines++;
                            }
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }

        clearCache();
        if (!mergedFiles.isEmpty()) {
            try {
                writeMiniCpkStreaming(mergedFiles, MERGED_CPK);
                out.cpkPath = MERGED_CPK.getAbsolutePath();
                out.fileCount = mergedFiles.size();
            } catch (Exception ignored) {
                if (MERGED_CPK.exists()) MERGED_CPK.delete();
            }
        } else if (directPatchCpk != null && directPatchCpk.size > CPK_ALIGN) {
            if (streamSingleZipEntry(directPatchCpk, MERGED_CPK)) {
                out.cpkPath = MERGED_CPK.getAbsolutePath();
                out.fileCount = 1;
            }
        }

        if (strLines > 0) {
            byte[] tsvBytes = mergedTsv.toString().getBytes(StandardCharsets.UTF_8);
            if (writeAtomic(MERGED_STRINGS, tsvBytes)) {
                out.stringsPath = MERGED_STRINGS.getAbsolutePath();
                out.stringCount = strLines;
            }
        }

        if (out.cpkPath != null || out.stringsPath != null) {
            writeAtomic(CACHE_SIG, sig.getBytes(StandardCharsets.UTF_8));
            return out;
        }
        return null;
    }

    private static boolean streamSingleZipEntry(ZipSource src, File outFile) {
        File tmp = new File(outFile.getParentFile(), outFile.getName() + ".tmp");
        try (ZipFile zf = new ZipFile(src.zipFile)) {
            ZipEntry ze = zf.getEntry(src.entryName);
            if (ze == null) return false;
            try (InputStream is = zf.getInputStream(ze);
                 FileOutputStream fos = new FileOutputStream(tmp)) {
                byte[] buf = new byte[STREAM_BUF];
                int r;
                while ((r = is.read(buf)) >= 0) fos.write(buf, 0, r);
                fos.getFD().sync();
            }
            if (outFile.exists()) outFile.delete();
            return tmp.renameTo(outFile);
        } catch (Exception e) {
            if (tmp.exists()) tmp.delete();
            return false;
        }
    }

    private static String readSmallString(File f) {
        try (FileInputStream fis = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int r;
            while ((r = fis.read(buf)) >= 0) bos.write(buf, 0, r);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private static boolean writeAtomic(File target, byte[] data) {
        File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(data);
            fos.getFD().sync();
        } catch (Exception e) {
            if (tmp.exists()) tmp.delete();
            return false;
        }
        if (target.exists()) target.delete();
        return tmp.renameTo(target);
    }

    /* ---------- Minimal CRIWARE CPK v7 rev13 streaming builder (CpkMode=1, Align=2048, Sorted=0) ---------- */
    private static final class UtfCol {
        final String name;
        final int flags;
        final Object constVal;
        UtfCol(String name, int flags, Object constVal) {
            this.name = name;
            this.flags = flags;
            this.constVal = constVal;
        }
        int type() { return flags & 0x0F; }
        boolean perRow() { return (flags & 0x40) != 0; }
        boolean hasConst() { return (flags & 0x20) != 0; }
        int fieldSize() {
            switch (type()) {
                case 0: case 1: return 1;
                case 2: case 3: return 2;
                case 4: case 5: case 8: case 10: return 4;
                case 6: case 7: case 11: return 8;
                default: throw new IllegalArgumentException("Bad UTF type " + type());
            }
        }
    }

    private static int addUtfStr(ByteArrayOutputStream pool, Map<String, Integer> cache, String s) {
        Integer ex = cache.get(s);
        if (ex != null) return ex;
        int off = pool.size();
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        pool.write(b, 0, b.length);
        pool.write(0);
        cache.put(s, off);
        return off;
    }

    private static void writeUtfValue(ByteBuffer bb, int type, Object val, ByteArrayOutputStream strPool, Map<String, Integer> strCache) {
        switch (type) {
            case 0: case 1: bb.put((byte) ((Number) val).intValue()); break;
            case 2: case 3: bb.putShort((short) ((Number) val).intValue()); break;
            case 4: case 5: bb.putInt(((Number) val).intValue()); break;
            case 6: case 7: bb.putLong(((Number) val).longValue()); break;
            case 10: bb.putInt(addUtfStr(strPool, strCache, (String) val)); break;
            case 11: bb.putInt(0); bb.putInt(0); break;
            default: throw new IllegalArgumentException("Unsupported UTF type " + type);
        }
    }

    private static byte[] buildUtfTable(String tableName, List<UtfCol> cols, List<Map<String, Object>> rows) throws IOException {
        ByteArrayOutputStream strPool = new ByteArrayOutputStream();
        Map<String, Integer> strCache = new LinkedHashMap<>();
        int tableNameOff = addUtfStr(strPool, strCache, tableName);

        int rowLen = 0;
        for (UtfCol c : cols) {
            if (c.perRow()) rowLen += c.fieldSize();
        }
        ByteArrayOutputStream schemaBos = new ByteArrayOutputStream();
        ByteBuffer sb = ByteBuffer.allocate(512).order(ByteOrder.BIG_ENDIAN);
        for (UtfCol c : cols) {
            sb.clear();
            int nameOff = addUtfStr(strPool, strCache, c.name);
            sb.put((byte) c.flags);
            sb.putInt(nameOff);
            if (c.hasConst() && !c.perRow()) {
                writeUtfValue(sb, c.type(), c.constVal, strPool, strCache);
            }
            schemaBos.write(sb.array(), 0, sb.position());
        }

        ByteArrayOutputStream rowsBos = new ByteArrayOutputStream();
        ByteBuffer rb = ByteBuffer.allocate(Math.max(16, rowLen)).order(ByteOrder.BIG_ENDIAN);
        for (Map<String, Object> row : rows) {
            rb.clear();
            for (UtfCol c : cols) {
                if (!c.perRow()) continue;
                writeUtfValue(rb, c.type(), row.get(c.name), strPool, strCache);
            }
            rowsBos.write(rb.array(), 0, rb.position());
        }

        byte[] schema = schemaBos.toByteArray();
        byte[] rowsBytes = rowsBos.toByteArray();
        byte[] strBytes = strPool.toByteArray();

        int rowsOff = 24 + schema.length;
        int strsOff = rowsOff + rowsBytes.length;
        int dataOff = strsOff + strBytes.length;

        ByteBuffer hdr = ByteBuffer.allocate(8 + 24).order(ByteOrder.BIG_ENDIAN);
        hdr.put((byte) '@').put((byte) 'U').put((byte) 'T').put((byte) 'F');
        hdr.putInt(dataOff);
        hdr.putInt(rowsOff);
        hdr.putInt(strsOff);
        hdr.putInt(dataOff);
        hdr.putInt(tableNameOff);
        hdr.putShort((short) cols.size());
        hdr.putShort((short) rowLen);
        hdr.putInt(rows.size());

        ByteArrayOutputStream out = new ByteArrayOutputStream(8 + dataOff);
        out.write(hdr.array());
        out.write(schema);
        out.write(rowsBytes);
        out.write(strBytes);
        return out.toByteArray();
    }

    private static byte[] buildCpkChunk(byte[] magic4, byte[] utfBytes) throws IOException {
        ByteBuffer pref = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
        pref.put(magic4);
        pref.putInt(0xff);
        pref.putLong(utfBytes.length);
        ByteArrayOutputStream out = new ByteArrayOutputStream(16 + utfBytes.length);
        out.write(pref.array());
        out.write(utfBytes);
        return out.toByteArray();
    }

    private static long alignUp(long v, long align) {
        long r = v % align;
        return r == 0 ? v : v + (align - r);
    }

    private static void writeMiniCpkStreaming(Map<String, ZipSource> filesMap, File outFile) throws IOException {
        List<String> keys = new ArrayList<>(filesMap.keySet());
        Collections.sort(keys);

        long[] sizes = new long[keys.size()];
        long totalRaw = 0;
        for (int i = 0; i < keys.size(); i++) {
            sizes[i] = filesMap.get(keys.get(i)).size;
            totalRaw += sizes[i];
        }

        List<UtfCol> tocCols = Arrays.asList(
            new UtfCol("DirName", 0x5A, null),
            new UtfCol("FileName", 0x5A, null),
            new UtfCol("FileSize", 0x54, null),
            new UtfCol("ExtractSize", 0x54, null),
            new UtfCol("FileOffset", 0x56, null),
            new UtfCol("ID", 0x54, null),
            new UtfCol("UserString", 0x3A, "<NULL>")
        );

        long contentOffset = 0x1000L;
        byte[] tocChunk = null;
        for (int pass = 0; pass < 3; pass++) {
            long cur = contentOffset;
            List<Map<String, Object>> tocRows = new ArrayList<>(keys.size());
            for (int i = 0; i < keys.size(); i++) {
                String rel = keys.get(i);
                int sl = rel.lastIndexOf('/');
                String dir = sl >= 0 ? rel.substring(0, sl) : "";
                String fn = sl >= 0 ? rel.substring(sl + 1) : rel;
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("DirName", dir);
                row.put("FileName", fn);
                row.put("FileSize", sizes[i]);
                row.put("ExtractSize", sizes[i]);
                row.put("FileOffset", cur - TOC_OFFSET);
                row.put("ID", i);
                tocRows.add(row);
                cur = alignUp(cur + sizes[i], CPK_ALIGN);
            }
            tocChunk = buildCpkChunk("TOC ".getBytes(StandardCharsets.US_ASCII), buildUtfTable("CpkTocInfo", tocCols, tocRows));
            long neededContent = alignUp(TOC_OFFSET + tocChunk.length, CPK_ALIGN);
            if (neededContent == contentOffset) break;
            contentOffset = neededContent;
        }

        long curEnd = contentOffset;
        for (int i = 0; i < keys.size(); i++) curEnd = alignUp(curEnd + sizes[i], CPK_ALIGN);
        long contentSize = curEnd - contentOffset;

        List<UtfCol> hdrCols = Arrays.asList(
            new UtfCol("UpdateDateTime", 0x56, null),
            new UtfCol("FileSize", 0x16, 0L),
            new UtfCol("ContentOffset", 0x56, null),
            new UtfCol("ContentSize", 0x56, null),
            new UtfCol("TocOffset", 0x56, null),
            new UtfCol("TocSize", 0x56, null),
            new UtfCol("TocCrc", 0x14, 0L),
            new UtfCol("HtocOffset", 0x16, 0L),
            new UtfCol("HtocSize", 0x16, 0L),
            new UtfCol("EtocOffset", 0x16, 0L),
            new UtfCol("EtocSize", 0x16, 0L),
            new UtfCol("ItocOffset", 0x16, 0L),
            new UtfCol("ItocSize", 0x16, 0L),
            new UtfCol("ItocCrc", 0x14, 0L),
            new UtfCol("GtocOffset", 0x16, 0L),
            new UtfCol("GtocSize", 0x16, 0L),
            new UtfCol("GtocCrc", 0x14, 0L),
            new UtfCol("HgtocOffset", 0x16, 0L),
            new UtfCol("HgtocSize", 0x16, 0L),
            new UtfCol("EnabledPackedSize", 0x56, null),
            new UtfCol("EnabledDataSize", 0x56, null),
            new UtfCol("TotalDataSize", 0x16, 0L),
            new UtfCol("Tocs", 0x14, 0L),
            new UtfCol("Files", 0x54, null),
            new UtfCol("Groups", 0x54, null),
            new UtfCol("Attrs", 0x54, null),
            new UtfCol("TotalFiles", 0x14, 0L),
            new UtfCol("Directories", 0x14, 0L),
            new UtfCol("Updates", 0x14, 0L),
            new UtfCol("Version", 0x52, null),
            new UtfCol("Revision", 0x52, null),
            new UtfCol("Align", 0x52, null),
            new UtfCol("Sorted", 0x52, null),
            new UtfCol("EnableFileName", 0x52, null),
            new UtfCol("EID", 0x12, 0),
            new UtfCol("CpkMode", 0x54, null),
            new UtfCol("Tvers", 0x5A, null),
            new UtfCol("Comment", 0x1A, 0),
            new UtfCol("Codec", 0x54, null),
            new UtfCol("DpkItoc", 0x54, null),
            new UtfCol("EnableTocCrc", 0x52, null),
            new UtfCol("EnableFileCrc", 0x52, null),
            new UtfCol("CrcMode", 0x54, null),
            new UtfCol("CrcTable", 0x5B, null)
        );
        Map<String, Object> hdrRow = new LinkedHashMap<>();
        hdrRow.put("UpdateDateTime", 1L);
        hdrRow.put("ContentOffset", contentOffset);
        hdrRow.put("ContentSize", contentSize);
        hdrRow.put("TocOffset", TOC_OFFSET);
        hdrRow.put("TocSize", (long) tocChunk.length);
        hdrRow.put("EnabledPackedSize", totalRaw);
        hdrRow.put("EnabledDataSize", totalRaw);
        hdrRow.put("Files", (long) keys.size());
        hdrRow.put("Groups", 0L);
        hdrRow.put("Attrs", 0L);
        hdrRow.put("Version", 7);
        hdrRow.put("Revision", 13);
        hdrRow.put("Align", CPK_ALIGN);
        hdrRow.put("Sorted", 0);
        hdrRow.put("EnableFileName", 1);
        hdrRow.put("CpkMode", 1);
        hdrRow.put("Tvers", CPK_TVERS);
        hdrRow.put("Codec", 0L);
        hdrRow.put("DpkItoc", 0L);
        hdrRow.put("EnableTocCrc", 0);
        hdrRow.put("EnableFileCrc", 0);
        hdrRow.put("CrcMode", 0L);
        hdrRow.put("CrcTable", null);

        byte[] cpkChunk = buildCpkChunk("CPK ".getBytes(StandardCharsets.US_ASCII),
            buildUtfTable("CpkHeader", hdrCols, Collections.singletonList(hdrRow)));
        if (cpkChunk.length > TOC_OFFSET - 6) {
            throw new IOException("CPK header overflow: " + cpkChunk.length);
        }

        File tmp = new File(outFile.getParentFile(), outFile.getName() + ".tmp");
        Map<File, ZipFile> openZips = new HashMap<>();
        byte[] buf = new byte[STREAM_BUF];
        byte[] zeroPad = new byte[CPK_ALIGN];
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(cpkChunk);
            fos.write(new byte[(int) (TOC_OFFSET - 6 - cpkChunk.length)]);
            fos.write("(c)CRI".getBytes(StandardCharsets.US_ASCII));

            fos.write(tocChunk);
            long afterToc = TOC_OFFSET + tocChunk.length;
            if (afterToc < contentOffset) {
                fos.write(new byte[(int) (contentOffset - afterToc)]);
            }

            for (String k : keys) {
                ZipSource src = filesMap.get(k);
                ZipFile zf = openZips.get(src.zipFile);
                if (zf == null) {
                    zf = new ZipFile(src.zipFile);
                    openZips.put(src.zipFile, zf);
                }
                ZipEntry ze = zf.getEntry(src.entryName);
                if (ze == null) throw new IOException("Missing zip entry: " + src.entryName);
                long written = 0;
                try (InputStream is = zf.getInputStream(ze)) {
                    int r;
                    while ((r = is.read(buf)) >= 0) {
                        fos.write(buf, 0, r);
                        written += r;
                    }
                }
                if (written != src.size) {
                    throw new IOException("Size mismatch for " + k + ": " + written + " != " + src.size);
                }
                int pad = (int) (alignUp(written, CPK_ALIGN) - written);
                if (pad > 0) fos.write(zeroPad, 0, pad);
            }
            fos.getFD().sync();
        } catch (IOException e) {
            if (tmp.exists()) tmp.delete();
            throw e;
        } finally {
            for (ZipFile zf : openZips.values()) {
                try { zf.close(); } catch (Exception ignored) {}
            }
        }
        if (outFile.exists()) outFile.delete();
        if (!tmp.renameTo(outFile)) {
            tmp.delete();
            throw new IOException("Rename failed for " + outFile.getAbsolutePath());
        }
    }
}
