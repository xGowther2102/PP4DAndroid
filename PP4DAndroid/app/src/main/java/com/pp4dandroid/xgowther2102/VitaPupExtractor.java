package com.pp4dandroid.xgowther2102;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.zip.Inflater;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Pure-Java PS Vita firmware update extractor (PSVUPDAT.PUP / PSP2UPDAT.PUP).
 * Ports vitadecrypt's SPKG + FAT16 + SELF-to-ELF pipeline with zero native deps,
 * extracting only libgxm_es4.suprx.elf and libgpu_es4.suprx.elf into fw374/.
 */
public final class VitaPupExtractor {
    public interface ProgressListener {
        void onProgress(String stage, int pct);
    }

    public static final class ExtractResult {
        public boolean ok;
        public String fwVersion = "";
        public boolean isRecommended374;
        public String warningMsg = "";
        public long gxmBytes;
        public long gpuBytes;
        public String errorMsg = "";
    }

    private static final int SCE_MAGIC = 0x00454353;
    private static final int SCE_TYPE_SELF = 1;
    private static final int SCE_TYPE_SPKG = 3;
    private static final int SELF_TYPE_USER = 0x0D;
    private static final int HEADER_LEN = 0x1000;
    private static final int SCEUF_HDR_SIZE = 0x80;
    private static final int SCEUF_REC_SIZE = 0x20;
    private static final int FSTYPE_OS0 = 1;

    private static final byte[] SPKG_KEY = hex("2E6F4751D15B06C51F572A9306E52DD7007EA56A31D459EC6D3681AB08625501");
    private static final byte[] SPKG_IV  = hex("B3D541A568751DF8F4833BAB4EFE0537");

    private static final class UserKey {
        final long minVer, maxVer;
        final int rev;
        final byte[] key, iv;
        UserKey(int rev, String keyHex, String ivHex, long minVer, long maxVer) {
            this.rev = rev;
            this.key = hex(keyHex);
            this.iv = hex(ivHex);
            this.minVer = minVer;
            this.maxVer = maxVer;
        }
    }

    private static final UserKey[] USER_KEYS = new UserKey[] {
        new UserKey(0, "4769935C3B1CB248C3A88A406B1535D5DC2C0279D5901DE534DC4A11B8F60804", "0CE906F746D40105660456D827CEBD25", 0x10300000000L, 0x16920000000L),
        new UserKey(0, "4769935C3B1CB248C3A88A406B1535D5DC2C0279D5901DE534DC4A11B8F60804", "0CE906F746D40105660456D827CEBD25", 0x18000000000L, -1L),
        new UserKey(1, "613AD6EAC63D4E14F51A8C6AF18C66621968323B6F205B5E515C16D77BB06671", "ADBDAA5041B2094CF2B359301DE64171", 0x10300000000L, -1L),
        new UserKey(2, "0F2041269B26D6B7EF143E35E83E914629A92F50F3A4CEE14CDFF63AEC641117", "07EF64437F0CB6995E6D785E42796C83", 0x18000000000L, -1L),
        new UserKey(3, "3AFADA34660C6515B539EBBBC79C9C0ADA4337C32652CA03C6DD21A1D612D8F4", "7F98A137869B91B1EB9604F81FD74C50", 0x18000000000L, -1L),
        new UserKey(4, "8FF491B36713E8AA38DE30B303689657F07AE70A8A8B1D7867441C52DB39C806", "D9CC7E26CE99053E48F9BEF1CB93C184", 0x36300000000L, -1L),
        new UserKey(5, "4D71B2FB3D4359FB34445305C88A5E82FA12D34A8308F312AA34B58F6112253A", "04A27133FF0205C96B7F45A60D7D417B", 0x36300000000L, -1L),
    };

    private static final class PupRec {
        final long type, offset, length;
        PupRec(long type, long offset, long length) {
            this.type = type;
            this.offset = offset;
            this.length = length;
        }
    }

    private static final class SegMeta implements Comparable<SegMeta> {
        final long off, size;
        final int idx;
        final boolean compressed;
        final byte[] key, iv;
        SegMeta(long off, int idx, long size, boolean compressed, byte[] key, byte[] iv) {
            this.off = off; this.idx = idx; this.size = size;
            this.compressed = compressed; this.key = key; this.iv = iv;
        }
        @Override public int compareTo(SegMeta o) { return Integer.compare(this.idx, o.idx); }
    }

    private VitaPupExtractor() {}

    public static ExtractResult extract(File pupFile, File outFwDir, File cacheDir, ProgressListener listener) {
        ExtractResult res = new ExtractResult();
        if (pupFile == null || !pupFile.isFile()) {
            res.errorMsg = "Archivo PUP no encontrado.";
            return res;
        }
        if (cacheDir == null) cacheDir = outFwDir;
        File vs0Img = new File(cacheDir, "pp4d_os0_tmp.img");
        try (RandomAccessFile raf = new RandomAccessFile(pupFile, "r")) {
            report(listener, "Leyendo cabecera SCEUF...", 5);
            byte[] hdr = new byte[SCEUF_HDR_SIZE];
            raf.readFully(hdr);
            if (hdr[0] != 'S' || hdr[1] != 'C' || hdr[2] != 'E' || hdr[3] != 'U' || hdr[4] != 'F') {
                res.errorMsg = "No es un archivo PUP valido (falta firma SCEUF).";
                return res;
            }
            long fwRaw = u32le(hdr, 0x10);
            int count = (int) u32le(hdr, 0x18);
            if (count <= 0 || count > 256) {
                res.errorMsg = "Tabla PUP invalida (count=" + count + ").";
                return res;
            }
            List<PupRec> recs = new ArrayList<>();
            byte[] rb = new byte[SCEUF_REC_SIZE];
            for (int i = 0; i < count; i++) {
                raf.seek(SCEUF_HDR_SIZE + (long) i * SCEUF_REC_SIZE);
                raf.readFully(rb);
                recs.add(new PupRec(u64le(rb, 0), u64le(rb, 8), u64le(rb, 16)));
            }

            /* Parse version.txt (0x100) if present */
            for (PupRec r : recs) {
                if (r.type == 0x100 && r.length > 0 && r.length < 4096) {
                    byte[] vt = readAt(raf, r.offset, (int) r.length);
                    res.fwVersion = new String(vt, StandardCharsets.UTF_8).trim().replace("\r", "").replace("\n", " ");
                    break;
                }
            }
            if (res.fwVersion.isEmpty()) {
                long maj = (fwRaw >>> 24) & 0xFFL;
                long min = (fwRaw >>> 16) & 0xFFL;
                res.fwVersion = String.format(Locale.US, "%X.%02X", maj, min);
            }
            res.isRecommended374 = res.fwVersion.startsWith("3.74");
            if (!res.isRecommended374) {
                res.warningMsg = "Version detectada: FW " + res.fwVersion
                    + ". La recomendada y verificada para PP4DAndroid es FW 3.74 oficial.";
            }

            /* Find all os0 SPKG parts (contains us/libgxm_es4.suprx & us/libgpu_es4.suprx) */
            List<PupRec> os0Parts = new ArrayList<>();
            byte[] peek = new byte[HEADER_LEN];
            for (PupRec r : recs) {
                if (r.length < HEADER_LEN) continue;
                raf.seek(r.offset);
                raf.readFully(peek);
                int magic = (int) u32le(peek, 0);
                int flagsU32 = (int) u32le(peek, 8);
                long hdrLen = u64le(peek, 16);
                if (magic == SCE_MAGIC && flagsU32 == 0x30040 && hdrLen + 8 <= peek.length) {
                    int t = peek[(int) hdrLen + 4] & 0xFF;
                    if (t == FSTYPE_OS0) os0Parts.add(r);
                }
            }
            if (os0Parts.isEmpty()) {
                res.errorMsg = "No se encontro la particion os0 en el archivo PUP.";
                return res;
            }

            /* Stream-decrypt os0 SPKG parts into temp FAT16 image */
            if (cacheDir != null && !cacheDir.exists()) cacheDir.mkdirs();
            if (vs0Img.exists()) vs0Img.delete();
            try (FileOutputStream fos = new FileOutputStream(vs0Img)) {
                for (int i = 0; i < os0Parts.size(); i++) {
                    PupRec r = os0Parts.get(i);
                    int pct = 12 + Math.round((i * 58f) / os0Parts.size());
                    report(listener, "Descifrando os0 (" + (i + 1) + "/" + os0Parts.size() + ")...", pct);
                    byte[] spkg = readAt(raf, r.offset, (int) r.length);
                    decryptSpkgTo(spkg, fos);
                }
            }

            report(listener, "Leyendo FAT16 (os0/us)...", 74);
            byte[] gxmSelf;
            byte[] gpuSelf;
            try (RandomAccessFile img = new RandomAccessFile(vs0Img, "r")) {
                Fat16Reader fat = new Fat16Reader(img);
                gxmSelf = fat.readPath("us", "libgxm_es4.suprx");
                gpuSelf = fat.readPath("us", "libgpu_es4.suprx");
            }
            if (gxmSelf == null || gpuSelf == null) {
                res.errorMsg = "No se encontraron libgxm_es4.suprx / libgpu_es4.suprx en os0/us.";
                return res;
            }

            report(listener, "Descifrando libgxm_es4.suprx -> ELF...", 84);
            byte[] gxmElf = decryptSelf(gxmSelf);
            report(listener, "Descifrando libgpu_es4.suprx -> ELF...", 92);
            byte[] gpuElf = decryptSelf(gpuSelf);

            if (!outFwDir.exists() && !outFwDir.mkdirs()) {
                res.errorMsg = "No se pudo crear " + outFwDir.getAbsolutePath();
                return res;
            }
            writeAtomic(new File(outFwDir, "libgxm_es4.suprx.elf"), gxmElf);
            writeAtomic(new File(outFwDir, "libgpu_es4.suprx.elf"), gpuElf);

            res.gxmBytes = gxmElf.length;
            res.gpuBytes = gpuElf.length;
            res.ok = true;
            report(listener, "Listo (FW " + res.fwVersion + ")", 100);
        } catch (Throwable e) {
            res.ok = false;
            res.errorMsg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
        } finally {
            if (vs0Img.exists()) vs0Img.delete();
        }
        return res;
    }

    private static void report(ProgressListener l, String msg, int pct) {
        if (l != null) l.onProgress(msg, pct);
    }

    private static void decryptSpkgTo(byte[] data, FileOutputStream fos) throws Exception {
        if (data.length < 32 || u32le(data, 0) != SCE_MAGIC) throw new IllegalArgumentException("SPKG magic invalido");
        int ver = (int) u32le(data, 4);
        int sceType = u16le(data, 10);
        long metaOff = u32le(data, 12);
        long hdrLen = u64le(data, 16);
        if (ver != 3 || sceType != SCE_TYPE_SPKG) throw new IllegalArgumentException("SPKG no soportado");

        List<SegMeta> segs = parseMetaSegments(data, (int) hdrLen, (int) metaOff, SPKG_KEY, SPKG_IV);
        if (segs.isEmpty()) throw new IllegalArgumentException("SPKG sin segmentos AES128CTR");
        segs.sort(null);
        for (SegMeta s : segs) {
            byte[] pt = aesCtr(data, (int) s.off, (int) s.size, s.key, s.iv);
            if (s.compressed) pt = zlibInflate(pt);
            fos.write(pt);
        }
    }

    private static byte[] decryptSelf(byte[] data) throws Exception {
        if (data.length < 128 || u32le(data, 0) != SCE_MAGIC) throw new IllegalArgumentException("SELF magic invalido");
        int ver = (int) u32le(data, 4);
        int keyRev = data[9] & 0xFF;
        int sceType = u16le(data, 10);
        int metaOff = (int) u32le(data, 12);
        int hdrLen = (int) u64le(data, 16);
        int elfSize = (int) u64le(data, 24);
        if (ver != 3 || sceType != SCE_TYPE_SELF) throw new IllegalArgumentException("SELF no soportado");

        int appInfoOff = (int) u64le(data, 32 + 24);
        int elfOff     = (int) u64le(data, 32 + 32);
        int phdrOff    = (int) u64le(data, 32 + 40);
        int segInfoOff = (int) u64le(data, 32 + 56);
        int ctrlOff    = (int) u64le(data, 32 + 72);
        int ctrlLen    = (int) u64le(data, 32 + 80);

        int selfType = (int) u32le(data, appInfoOff + 12);
        long sysVer  = u64le(data, appInfoOff + 16);
        if (selfType != SELF_TYPE_USER) throw new IllegalArgumentException("SELF type no soportado: " + selfType);

        byte[] expectedSha = readControlDigestSha256(data, ctrlOff, ctrlLen);

        if (data[elfOff] != 0x7F || data[elfOff + 1] != 'E' || data[elfOff + 2] != 'L' || data[elfOff + 3] != 'F') {
            throw new IllegalArgumentException("Cabecera ELF embebida invalida");
        }
        int ePhoff = (int) u32le(data, elfOff + 28);
        int ePhentSize = u16le(data, elfOff + 42);
        int ePhnum = u16le(data, elfOff + 44);
        if (ePhentSize != 32) throw new IllegalArgumentException("e_phentsize inesperado: " + ePhentSize);

        boolean anyEnc = false;
        for (int i = 0; i < ePhnum; i++) {
            int plaintext = (int) u32le(data, segInfoOff + i * 32 + 24);
            if (plaintext == 1) anyEnc = true;
        }
        List<SegMeta> segs = new ArrayList<>();
        if (anyEnc) {
            UserKey uk = findUserKey(sysVer, keyRev);
            if (uk == null) throw new IllegalArgumentException("Sin clave para keyrev=" + keyRev + " sysVer=0x" + Long.toHexString(sysVer));
            segs = parseMetaSegments(data, hdrLen, metaOff, uk.key, uk.iv);
            if (segs.size() != ePhnum) throw new IllegalArgumentException("Desajuste segmentos SELF (" + segs.size() + " vs " + ePhnum + ")");
        }

        byte[] out = new byte[elfSize];
        System.arraycopy(data, elfOff, out, 0, 52);
        System.arraycopy(data, phdrOff, out, ePhoff, ePhnum * 32);

        for (int i = 0; i < ePhnum; i++) {
            int idx = segs.isEmpty() ? i : segs.get(i).idx;
            int ph = phdrOff + idx * 32;
            int pOff = (int) u32le(data, ph + 4);
            int pFilesz = (int) u32le(data, ph + 16);
            if (pFilesz == 0) continue;

            int si = segInfoOff + idx * 32;
            int sOff = (int) u64le(data, si);
            int sSize = (int) u64le(data, si + 8);
            int sComp = (int) u32le(data, si + 16);
            int sPlain = (int) u32le(data, si + 24);
            byte[] raw;
            if (sPlain == 1) {
                SegMeta sm = segs.get(i);
                raw = aesCtr(data, sOff, sSize, sm.key, sm.iv);
            } else {
                raw = Arrays.copyOfRange(data, sOff, sOff + sSize);
            }
            if (sComp == 2) raw = zlibInflate(raw);
            if (raw.length != pFilesz) throw new IllegalArgumentException("Tamano segmento " + idx + " invalido");
            System.arraycopy(raw, 0, out, pOff, pFilesz);
        }

        if (expectedSha != null) {
            byte[] got = MessageDigest.getInstance("SHA-256").digest(out);
            if (!Arrays.equals(got, expectedSha)) {
                throw new IllegalArgumentException("SHA-256 del ELF no coincide");
            }
        }
        return out;
    }

    private static UserKey findUserKey(long sysVer, int keyRev) {
        for (UserKey k : USER_KEYS) {
            if (k.rev != keyRev) continue;
            boolean geMin = Long.compareUnsigned(sysVer, k.minVer) >= 0;
            boolean leMax = k.maxVer == -1L || Long.compareUnsigned(sysVer, k.maxVer) <= 0;
            if (geMin && leMax) return k;
        }
        return null;
    }

    private static byte[] readControlDigestSha256(byte[] data, int off, int len) {
        int end = off + len;
        while (off + 16 <= end) {
            int ctype = (int) u32le(data, off);
            int csize = (int) u32le(data, off + 4);
            long more = u64le(data, off + 8);
            if (ctype == 4 && csize >= 16 + 52) {
                return Arrays.copyOfRange(data, off + 16 + 20, off + 16 + 52);
            }
            if (more == 0 || csize <= 0) break;
            off += csize;
        }
        return null;
    }

    private static List<SegMeta> parseMetaSegments(byte[] data, int hdrLen, int metaOff, byte[] metaKey, byte[] metaIv) throws Exception {
        int bodyStart = metaOff + 48;
        int bodyLen = hdrLen - bodyStart;
        if (bodyLen < 64) throw new IllegalArgumentException("Metadata block demasiado corto");

        byte[] infoPt = aesCbc(data, bodyStart, 64, metaKey, metaIv);
        for (int p : new int[] { 16, 24, 48, 56 }) {
            for (int j = 0; j < 8; j++) {
                if (infoPt[p + j] != 0) throw new IllegalArgumentException("Clave de firmware incorrecta (padding != 0)");
            }
        }
        byte[] segKey = Arrays.copyOfRange(infoPt, 0, 16);
        byte[] segIv  = Arrays.copyOfRange(infoPt, 32, 48);
        byte[] rest = aesCbc(data, bodyStart + 64, ((bodyLen - 64) / 16) * 16, segKey, segIv);

        int secCount = (int) u32le(rest, 12);
        int keyCount = (int) u32le(rest, 16);
        int secStart = 32;
        int vaultStart = secStart + secCount * 48;
        byte[][] vault = new byte[keyCount][];
        for (int i = 0; i < keyCount; i++) {
            vault[i] = Arrays.copyOfRange(rest, vaultStart + i * 16, vaultStart + (i + 1) * 16);
        }

        List<SegMeta> segs = new ArrayList<>();
        for (int i = 0; i < secCount; i++) {
            int o = secStart + i * 48;
            long soff = u64le(rest, o);
            long ssz  = u64le(rest, o + 8);
            int sidx  = (int) u32le(rest, o + 20);
            int enc   = (int) u32le(rest, o + 32);
            int kidx  = (int) u32le(rest, o + 36);
            int ividx = (int) u32le(rest, o + 40);
            int comp  = (int) u32le(rest, o + 44);
            if (enc == 3) segs.add(new SegMeta(soff, sidx, ssz, comp == 2, vault[kidx], vault[ividx]));
        }
        return segs;
    }

    private static byte[] aesCbc(byte[] src, int off, int len, byte[] key, byte[] iv) throws Exception {
        Cipher c = Cipher.getInstance("AES/CBC/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new IvParameterSpec(iv));
        return c.doFinal(src, off, len);
    }

    private static byte[] aesCtr(byte[] src, int off, int len, byte[] key, byte[] iv) throws Exception {
        Cipher c = Cipher.getInstance("AES/CTR/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new IvParameterSpec(iv));
        return c.doFinal(src, off, len);
    }

    private static byte[] zlibInflate(byte[] comp) throws Exception {
        Inflater inf = new Inflater();
        inf.setInput(comp);
        ByteArrayOutputStream bos = new ByteArrayOutputStream(comp.length * 2);
        byte[] buf = new byte[16384];
        try {
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n > 0) bos.write(buf, 0, n);
                else if (inf.needsInput() || inf.needsDictionary()) break;
            }
        } finally {
            inf.end();
        }
        return bos.toByteArray();
    }

    private static byte[] readAt(RandomAccessFile raf, long off, int len) throws Exception {
        byte[] b = new byte[len];
        raf.seek(off);
        raf.readFully(b);
        return b;
    }

    private static void writeAtomic(File dest, byte[] data) throws Exception {
        File tmp = new File(dest.getParentFile(), dest.getName() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(data);
            fos.getFD().sync();
        }
        if (dest.exists()) dest.delete();
        if (!tmp.renameTo(dest)) throw new IllegalStateException("No se pudo guardar " + dest.getName());
    }

    /* ---------------- Minimal RandomAccessFile FAT16 Reader ---------------- */
    private static final class FatEntry {
        final String name;
        final boolean isDir;
        final int startCluster;
        final int size;
        FatEntry(String n, boolean d, int c, int s) { name = n; isDir = d; startCluster = c; size = s; }
    }

    private static final class Fat16Reader {
        private final RandomAccessFile raf;
        private final int bps, spc, rsvd, nfats, rootEnt, spf;
        private final long fatStart, rootStart, dataStart;
        private final int clusterSize;

        Fat16Reader(RandomAccessFile raf) throws Exception {
            this.raf = raf;
            byte[] bs = readAt(raf, 0, 512);
            if ((bs[0x1FE] & 0xFF) != 0x55 || (bs[0x1FF] & 0xFF) != 0xAA) {
                throw new IllegalArgumentException("FAT16 boot signature invalida");
            }
            bps = u16le(bs, 11);
            spc = bs[13] & 0xFF;
            rsvd = u16le(bs, 14);
            nfats = bs[16] & 0xFF;
            rootEnt = u16le(bs, 17);
            spf = u16le(bs, 22);
            fatStart = (long) rsvd * bps;
            rootStart = fatStart + (long) nfats * spf * bps;
            dataStart = rootStart + (long) rootEnt * 32;
            clusterSize = bps * spc;
        }

        byte[] readPath(String... parts) throws Exception {
            byte[] dirBytes = readAt(raf, rootStart, rootEnt * 32);
            for (int i = 0; i < parts.length; i++) {
                FatEntry hit = null;
                for (FatEntry e : parseDir(dirBytes)) {
                    if (e.name.equalsIgnoreCase(parts[i])) { hit = e; break; }
                }
                if (hit == null) return null;
                byte[] content = readChain(hit.startCluster, hit.isDir ? -1 : hit.size);
                if (i == parts.length - 1) return hit.isDir ? null : content;
                if (!hit.isDir) return null;
                dirBytes = content;
            }
            return null;
        }

        private int fatNext(int cl) throws Exception {
            raf.seek(fatStart + (long) cl * 2L);
            int lo = raf.readUnsignedByte();
            int hi = raf.readUnsignedByte();
            return lo | (hi << 8);
        }

        private byte[] readChain(int startCluster, int maxSize) throws Exception {
            ByteArrayOutputStream bos = new ByteArrayOutputStream(maxSize > 0 ? maxSize : clusterSize * 4);
            int cl = startCluster;
            int guard = 0;
            while (cl >= 2 && cl < 0xFFF8 && guard++ < 65536) {
                long off = dataStart + (long) (cl - 2) * clusterSize;
                int want = clusterSize;
                if (maxSize >= 0) {
                    int rem = maxSize - bos.size();
                    if (rem <= 0) break;
                    if (rem < want) want = rem;
                }
                byte[] buf = readAt(raf, off, want);
                bos.write(buf);
                cl = fatNext(cl);
            }
            return bos.toByteArray();
        }

        private List<FatEntry> parseDir(byte[] region) {
            List<FatEntry> out = new ArrayList<>();
            String[] lfn = new String[64];
            boolean hasLfn = false;
            int n = region.length / 32;
            for (int i = 0; i < n; i++) {
                int o = i * 32;
                int first = region[o] & 0xFF;
                if (first == 0x00) break;
                int attr = region[o + 11] & 0xFF;
                if (attr == 0x0F) {
                    int ord = region[o] & 0xFF;
                    if ((ord & 0x40) != 0) Arrays.fill(lfn, null);
                    int idx = (ord & 0x3F);
                    if (idx >= 1 && idx < lfn.length) {
                        lfn[idx] = decodeLfn(region, o);
                        hasLfn = true;
                    }
                    continue;
                }
                if (first == 0xE5) {
                    Arrays.fill(lfn, null);
                    hasLfn = false;
                    continue;
                }
                String name;
                if (hasLfn) {
                    StringBuilder sb = new StringBuilder();
                    for (int k = 1; k < lfn.length; k++) if (lfn[k] != null) sb.append(lfn[k]);
                    name = sb.toString();
                    Arrays.fill(lfn, null);
                    hasLfn = false;
                } else {
                    name = decodeShort(region, o);
                }
                if ((attr & 0x08) != 0 || ".".equals(name) || "..".equals(name)) continue;
                boolean isDir = (attr & 0x10) != 0;
                int cl = u16le(region, o + 26);
                int sz = (int) u32le(region, o + 28);
                out.add(new FatEntry(name, isDir, cl, sz));
            }
            return out;
        }

        private String decodeLfn(byte[] r, int o) {
            int[] offs = { 1, 3, 5, 7, 9, 14, 16, 18, 20, 22, 24, 28, 30 };
            StringBuilder sb = new StringBuilder(13);
            for (int p : offs) {
                int ch = u16le(r, o + p);
                if (ch == 0 || ch == 0xFFFF) break;
                sb.append((char) ch);
            }
            return sb.toString();
        }

        private String decodeShort(byte[] r, int o) {
            byte[] n8 = Arrays.copyOfRange(r, o, o + 8);
            if ((n8[0] & 0xFF) == 0x05) n8[0] = (byte) 0xE5;
            String base = new String(n8, StandardCharsets.ISO_8859_1).trim();
            String ext = new String(r, o + 8, 3, StandardCharsets.ISO_8859_1).trim();
            return ext.isEmpty() ? base : (base + "." + ext);
        }
    }

    private static int u16le(byte[] b, int o) {
        return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8);
    }

    private static long u32le(byte[] b, int o) {
        return (b[o] & 0xFFL) | ((b[o + 1] & 0xFFL) << 8)
            | ((b[o + 2] & 0xFFL) << 16) | ((b[o + 3] & 0xFFL) << 24);
    }

    private static long u64le(byte[] b, int o) {
        return ByteBuffer.wrap(b, o, 8).order(ByteOrder.LITTLE_ENDIAN).getLong();
    }

    private static byte[] hex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    /* Standalone PC verification CLI: java VitaPupExtractor <PSVUPDAT.PUP> <outDir> */
    public static void main(String[] args) throws Exception {
        if (args.length < 2) { System.err.println("usage: VitaPupExtractor <pup> <outDir>"); System.exit(2); }
        File outDir = new File(args[1]);
        ExtractResult r = extract(new File(args[0]), outDir, outDir,
            (s, p) -> System.out.println("[" + p + "%] " + s));
        System.out.println("ok=" + r.ok + " fw=" + r.fwVersion + " rec374=" + r.isRecommended374
            + " gxm=" + r.gxmBytes + " gpu=" + r.gpuBytes + " err=" + r.errorMsg + " warn=" + r.warningMsg);
        if (!r.ok) System.exit(1);
        for (String fn : new String[] { "libgxm_es4.suprx.elf", "libgpu_es4.suprx.elf" }) {
            File f = new File(outDir, fn);
            byte[] buf = new byte[(int) f.length()];
            try (FileInputStream fis = new FileInputStream(f)) { fis.read(buf); }
            byte[] dig = MessageDigest.getInstance("SHA-256").digest(buf);
            System.out.println(fn + " sha256=" + String.format("%064x", new BigInteger(1, dig)));
        }
    }
}
