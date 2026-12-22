package com.pp4dandroid.xgowther2102;

import android.util.Xml;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileReader;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.xmlpull.v1.XmlPullParser;

/**
 * Pure-Java reader for PS Vita TROPHY.TRP archives and Engine trophy.c unlock logs
 * (save/ux0/user/00/trophy/data/<NPWRnnnnn_nn>/nativ_trophies.txt).
 */
final class TrophyPackReader {
    static final class TrophyItem {
        int id;
        String grade = "B"; // P, G, S, B
        boolean hidden;
        int group = -1;
        String name = "";
        String detail = "";
        boolean unlocked;
        long unlockedAtSec;
    }

    static final class PackSummary {
        boolean loaded;
        String title = "Persona 4: Dancing All Night";
        String npCommId = "NPWR09381_00";
        final List<TrophyItem> items = new ArrayList<>();
        final Map<Integer, String> groupNames = new LinkedHashMap<>();
        int unlockedCount;
        int platUnlocked, goldUnlocked, silverUnlocked, bronzeUnlocked;
        int platTotal, goldTotal, silverTotal, bronzeTotal;
        File trpFile;

        int completionPct() {
            int maxPts = platTotal * 300 + goldTotal * 90 + silverTotal * 30 + bronzeTotal * 15;
            if (maxPts <= 0) return 0;
            int gotPts = platUnlocked * 300 + goldUnlocked * 90 + silverUnlocked * 30 + bronzeUnlocked * 15;
            return Math.min(100, Math.round((gotPts * 100f) / maxPts));
        }
    }

    private static final class TocEntry {
        final String name;
        final long offset, size;
        TocEntry(String n, long o, long s) { name = n; offset = o; size = s; }
    }

    private static final long RTC_EPOCH_DELTA_SEC = 62135596800L;

    private TrophyPackReader() {}

    static File findTrpFile(File baseDir) {
        if (baseDir == null) return null;
        File def = new File(baseDir, "PCSE00764/sce_sys/trophy/NPWR09381_00/TROPHY.TRP");
        if (def.isFile()) return def;
        File root = new File(baseDir, "PCSE00764/sce_sys/trophy");
        if (root.isDirectory()) {
            File[] dirs = root.listFiles();
            if (dirs != null) {
                for (File d : dirs) {
                    File cand = new File(d, "TROPHY.TRP");
                    if (cand.isFile()) return cand;
                }
            }
        }
        return null;
    }

    static File findUnlocksFile(File baseDir, String commId) {
        if (baseDir == null || commId == null || commId.isEmpty()) return null;
        return new File(baseDir, "save/ux0/user/00/trophy/data/" + commId + "/nativ_trophies.txt");
    }

    static PackSummary load(File baseDir) {
        PackSummary out = new PackSummary();
        File trp = findTrpFile(baseDir);
        out.trpFile = trp;
        if (trp != null && trp.getParentFile() != null) {
            out.npCommId = trp.getParentFile().getName();
        }
        Map<Integer, Long> unlocks = readUnlocks(findUnlocksFile(baseDir, out.npCommId));
        if (trp == null || !trp.isFile()) {
            out.unlockedCount = unlocks.size();
            return out;
        }
        try (RandomAccessFile raf = new RandomAccessFile(trp, "r")) {
            Map<String, TocEntry> toc = readToc(raf);
            if (toc.isEmpty()) return out;
            String[] wantSfm = { "TROP_03.SFM", "TROP_01.SFM", "TROP_18.SFM", "TROP.SFM", "TROPCONF.SFM" };
            byte[] xmlBytes = null;
            for (String w : wantSfm) {
                TocEntry te = toc.get(w);
                if (te != null && te.size > 0 && te.size < 4 * 1024 * 1024) {
                    xmlBytes = readEntry(raf, te);
                    break;
                }
            }
            if (xmlBytes == null) return out;
            parseSfm(xmlBytes, out, unlocks);
            out.loaded = !out.items.isEmpty();
        } catch (Throwable ignored) {}
        return out;
    }

    static byte[] readIconPng(File trpFile, int trophyId) {
        return readEntryByName(trpFile, String.format(Locale.US, "TROP%03d.PNG", trophyId));
    }

    static byte[] readGameIconPng(File trpFile) {
        return readEntryByName(trpFile, "ICON0.PNG");
    }

    private static byte[] readEntryByName(File trpFile, String targetName) {
        if (trpFile == null || !trpFile.isFile()) return null;
        try (RandomAccessFile raf = new RandomAccessFile(trpFile, "r")) {
            Map<String, TocEntry> toc = readToc(raf);
            TocEntry te = toc.get(targetName.toUpperCase(Locale.US));
            if (te == null || te.size <= 0 || te.size > 4 * 1024 * 1024) return null;
            return readEntry(raf, te);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Map<String, TocEntry> readToc(RandomAccessFile raf) throws Exception {
        Map<String, TocEntry> toc = new LinkedHashMap<>();
        byte[] hdr = new byte[0x40];
        if (raf.read(hdr) != 0x40 || be32(hdr, 0) != 0xDCA24D00L) return toc;
        int count = (int) be32(hdr, 0x10);
        int esize = (int) be32(hdr, 0x14);
        if (esize < 0x30 || esize > 0x1000 || count <= 0 || count > 2048) return toc;
        byte[] rec = new byte[esize];
        for (int i = 0; i < count; i++) {
            raf.seek(0x40 + (long) i * esize);
            if (raf.read(rec) != esize) break;
            int len = 0;
            while (len < 32 && rec[len] != 0) len++;
            String name = new String(rec, 0, len, StandardCharsets.UTF_8).toUpperCase(Locale.US);
            long off = be64(rec, 0x20);
            long sz = be64(rec, 0x28);
            if (!name.isEmpty() && sz >= 0) toc.put(name, new TocEntry(name, off, sz));
        }
        return toc;
    }

    private static byte[] readEntry(RandomAccessFile raf, TocEntry te) throws Exception {
        byte[] buf = new byte[(int) te.size];
        raf.seek(te.offset);
        raf.readFully(buf);
        return buf;
    }

    private static Map<Integer, Long> readUnlocks(File txtFile) {
        Map<Integer, Long> map = new HashMap<>();
        if (txtFile == null || !txtFile.isFile()) return map;
        try (BufferedReader br = new BufferedReader(new FileReader(txtFile))) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] parts = line.trim().split("\\s+");
                if (parts.length < 2) continue;
                int id = Integer.parseInt(parts[0]);
                long rtcTick = Long.parseLong(parts[1]);
                long unixSec = Math.max(0L, (rtcTick / 1_000_000L) - RTC_EPOCH_DELTA_SEC);
                map.put(id, unixSec);
            }
        } catch (Throwable ignored) {}
        return map;
    }

    private static void parseSfm(byte[] xmlBytes, PackSummary out, Map<Integer, Long> unlocks) throws Exception {
        XmlPullParser p = Xml.newPullParser();
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
        p.setInput(new ByteArrayInputStream(xmlBytes), "UTF-8");

        TrophyItem cur = null;
        int curGroupId = -1;
        boolean inGroup = false;
        StringBuilder text = new StringBuilder();
        int ev = p.getEventType();
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                text.setLength(0);
                String tag = p.getName();
                if ("group".equals(tag)) {
                    inGroup = true;
                    curGroupId = parseIntSafe(p.getAttributeValue(null, "id"), -1);
                } else if ("trophy".equals(tag)) {
                    cur = new TrophyItem();
                    cur.id = parseIntSafe(p.getAttributeValue(null, "id"), -1);
                    String hid = p.getAttributeValue(null, "hidden");
                    cur.hidden = hid != null && (hid.equalsIgnoreCase("yes") || hid.equalsIgnoreCase("true"));
                    String tt = p.getAttributeValue(null, "ttype");
                    if (tt != null && !tt.isEmpty()) cur.grade = tt.substring(0, 1).toUpperCase(Locale.US);
                    cur.group = parseIntSafe(p.getAttributeValue(null, "gid"), -1);
                    Long ts = unlocks.get(cur.id);
                    if (ts != null) {
                        cur.unlocked = true;
                        cur.unlockedAtSec = ts;
                    }
                }
            } else if (ev == XmlPullParser.TEXT) {
                text.append(p.getText());
            } else if (ev == XmlPullParser.END_TAG) {
                String tag = p.getName();
                String val = text.toString().trim();
                if (cur != null) {
                    if ("name".equals(tag)) cur.name = val;
                    else if ("detail".equals(tag)) cur.detail = val;
                    else if ("trophy".equals(tag)) {
                        if (cur.id >= 0) {
                            out.items.add(cur);
                            switch (cur.grade) {
                                case "P": out.platTotal++; if (cur.unlocked) out.platUnlocked++; break;
                                case "G": out.goldTotal++; if (cur.unlocked) out.goldUnlocked++; break;
                                case "S": out.silverTotal++; if (cur.unlocked) out.silverUnlocked++; break;
                                default:  out.bronzeTotal++; if (cur.unlocked) out.bronzeUnlocked++; break;
                            }
                            if (cur.unlocked) out.unlockedCount++;
                        }
                        cur = null;
                    }
                } else if (inGroup) {
                    if ("name".equals(tag) && curGroupId >= 0) out.groupNames.put(curGroupId, val);
                    else if ("group".equals(tag)) inGroup = false;
                } else {
                    if ("title-name".equals(tag) && !val.isEmpty()) out.title = val;
                    else if ("npcommid".equals(tag) && !val.isEmpty()) out.npCommId = val;
                }
            }
            ev = p.next();
        }
        Collections.sort(out.items, (a, b) -> Integer.compare(a.id, b.id));
    }

    private static int parseIntSafe(String s, int def) {
        if (s == null) return def;
        try { return Integer.parseInt(s.trim()); } catch (Throwable t) { return def; }
    }

    private static long be32(byte[] b, int o) {
        return ((b[o] & 0xFFL) << 24) | ((b[o + 1] & 0xFFL) << 16)
            | ((b[o + 2] & 0xFFL) << 8) | (b[o + 3] & 0xFFL);
    }

    private static long be64(byte[] b, int o) {
        return (be32(b, o) << 32) | be32(b, o + 4);
    }
}
