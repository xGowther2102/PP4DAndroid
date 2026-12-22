package com.pp4dandroid.xgowther2102;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Queries GitHub Releases API for xGowther2102/PP4DAndroid.
 * Supports semver comparison, SHA-256 verification, and resumeless APK download.
 */
public final class UpdateChecker {
    public static final String REPO_URL = "https://github.com/xGowther2102/PP4DAndroid";
    public static final String RELEASES_URL = REPO_URL + "/releases";
    private static final String API_LATEST_URL = "https://api.github.com/repos/xGowther2102/PP4DAndroid/releases/latest";

    public static final class Result {
        public boolean ok;
        public boolean updateAvailable;
        public boolean hasApkAsset;
        public String latestTag = "";
        public String releaseTitle = "";
        public String notes = "";
        public String apkFileName = "";
        public String downloadUrl = "";
        public long apkSizeBytes = -1L;
        public String apkSha256 = "";
        public String pageUrl = RELEASES_URL;
        public String errorMsg = "";
    }

    public interface DownloadListener {
        void onProgress(long downloadedBytes, long totalBytes);
        boolean isCancelled();
    }

    private UpdateChecker() {}

    public static Result checkLatest(String currentVersion, boolean es) {
        Result res = new Result();
        HttpURLConnection conn = null;
        try {
            URL url = new URL(API_LATEST_URL);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "PP4DAndroid/" + (currentVersion != null ? currentVersion : "0.2.0"));

            int code = conn.getResponseCode();
            if (code == 404) {
                res.ok = false;
                res.errorMsg = es
                    ? "A\u00FAn no hay releases publicadas en GitHub."
                    : "No releases published on GitHub yet.";
                return res;
            }
            if (code < 200 || code >= 300) {
                res.ok = false;
                res.errorMsg = es
                    ? ("Error HTTP " + code + " al consultar GitHub.")
                    : ("HTTP " + code + " error while checking GitHub.");
                return res;
            }

            String jsonText;
            try (InputStream is = conn.getInputStream()) {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n, total = 0;
                while (total < 256 * 1024 && (n = is.read(buf)) > 0) {
                    baos.write(buf, 0, n);
                    total += n;
                }
                jsonText = baos.toString(StandardCharsets.UTF_8.name());
            }

            JSONObject obj = new JSONObject(jsonText);
            String tag = obj.optString("tag_name", "").trim();
            String name = obj.optString("name", "").trim();
            String body = obj.optString("body", "").trim();
            String htmlUrl = obj.optString("html_url", RELEASES_URL).trim();

            String apkUrl = "", apkName = "", apkSha = "";
            long apkSize = -1L;
            JSONArray assets = obj.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.optJSONObject(i);
                    if (a == null) continue;
                    String rawName = a.optString("name", "").trim();
                    String low = rawName.toLowerCase(Locale.ROOT);
                    String dl = a.optString("browser_download_url", "");
                    if (low.endsWith(".apk") && !dl.isEmpty()) {
                        apkUrl = dl;
                        apkName = rawName;
                        apkSize = a.optLong("size", -1L);
                        String dg = a.optString("digest", "").trim();
                        if (dg.toLowerCase(Locale.ROOT).startsWith("sha256:")) dg = dg.substring(7).trim();
                        if (dg.matches("[0-9a-fA-F]{64}")) apkSha = dg.toLowerCase(Locale.ROOT);
                        if (low.contains("release")) break;
                    }
                }
            }
            if (apkSha.isEmpty() && !body.isEmpty()) {
                Matcher sm = Pattern.compile("(?i)sha[-_]?256[^0-9a-fA-F]{0,24}([0-9a-fA-F]{64})").matcher(body);
                if (sm.find()) apkSha = sm.group(1).toLowerCase(Locale.ROOT);
            }

            res.ok = true;
            res.latestTag = tag.isEmpty() ? name : tag;
            res.releaseTitle = name.isEmpty() ? res.latestTag : name;
            res.notes = body;
            res.pageUrl = htmlUrl.isEmpty() ? RELEASES_URL : htmlUrl;
            res.hasApkAsset = !apkUrl.isEmpty();
            res.apkFileName = apkName;
            res.apkSizeBytes = apkSize;
            res.apkSha256 = apkSha;
            res.downloadUrl = apkUrl.isEmpty() ? res.pageUrl : apkUrl;
            res.updateAvailable = !res.latestTag.isEmpty() && compareVersions(res.latestTag, currentVersion) > 0;
            return res;
        } catch (Exception e) {
            res.ok = false;
            res.errorMsg = es
                ? "No se pudo conectar a GitHub para buscar actualizaciones."
                : "Could not connect to GitHub to check for updates.";
            return res;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public static File downloadApk(String urlStr, File destFile, long expectedSize,
                                   String expectedSha256, DownloadListener listener) throws Exception {
        if (urlStr == null || urlStr.isEmpty() || destFile == null) {
            throw new IllegalArgumentException("Invalid download target.");
        }
        File dir = destFile.getParentFile();
        if (dir != null) {
            if (!dir.exists() && !dir.mkdirs()) throw new IOException("Could not create cache dir.");
            File[] existing = dir.listFiles();
            if (existing != null) {
                for (File f : existing) {
                    String n = f.getName().toLowerCase(Locale.ROOT);
                    if (n.endsWith(".apk") || n.endsWith(".part")) f.delete();
                }
            }
        }

        File partFile = new File(dir, destFile.getName() + ".part");
        HttpURLConnection conn = null;
        try {
            URL currentUrl = new URL(urlStr);
            for (int hop = 0; hop <= 6; hop++) {
                HttpURLConnection nextConn = (HttpURLConnection) currentUrl.openConnection();
                nextConn.setInstanceFollowRedirects(false);
                nextConn.setConnectTimeout(15000);
                nextConn.setReadTimeout(30000);
                nextConn.setRequestMethod("GET");
                nextConn.setRequestProperty("Accept", "application/octet-stream");
                nextConn.setRequestProperty("User-Agent", "PP4DAndroid-Updater");
                int code = nextConn.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = nextConn.getHeaderField("Location");
                    nextConn.disconnect();
                    if (loc == null || loc.isEmpty()) throw new IOException("Empty redirect.");
                    currentUrl = new URL(currentUrl, loc);
                    if (hop == 6) throw new IOException("Too many redirects.");
                    continue;
                }
                conn = nextConn;
                break;
            }
            if (conn == null) throw new IOException("Connection failed.");
            int status = conn.getResponseCode();
            if (status < 200 || status >= 300) throw new IOException("HTTP " + status + " download error.");

            long totalBytes = conn.getContentLengthLong();
            long downloaded = 0L, lastNotifyMs = 0L;
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            try (InputStream is = conn.getInputStream();
                 FileOutputStream fos = new FileOutputStream(partFile)) {
                byte[] buf = new byte[32 * 1024];
                int read;
                while ((read = is.read(buf)) != -1) {
                    if (listener != null && listener.isCancelled()) {
                        partFile.delete();
                        return null;
                    }
                    fos.write(buf, 0, read);
                    sha.update(buf, 0, read);
                    downloaded += read;
                    if (listener != null) {
                        long now = System.currentTimeMillis();
                        if (now - lastNotifyMs >= 150L || (totalBytes > 0 && downloaded >= totalBytes)) {
                            lastNotifyMs = now;
                            listener.onProgress(downloaded, totalBytes);
                        }
                    }
                }
                fos.flush();
            }

            if (partFile.length() <= 1024L) throw new IOException("Downloaded file is incomplete.");
            if (expectedSize > 0L && partFile.length() != expectedSize) {
                partFile.delete();
                throw new IOException("APK size mismatch.");
            }
            if (expectedSha256 != null && expectedSha256.trim().matches("[0-9a-fA-F]{64}")) {
                byte[] dig = sha.digest();
                StringBuilder sb = new StringBuilder(64);
                for (byte b : dig) sb.append(String.format(Locale.US, "%02x", b & 0xFF));
                if (!expectedSha256.trim().equalsIgnoreCase(sb.toString())) {
                    partFile.delete();
                    throw new IOException("APK SHA-256 verification failed.");
                }
            }
            byte[] magic = new byte[4];
            try (FileInputStream fis = new FileInputStream(partFile)) {
                if (fis.read(magic) < 4 || magic[0] != 0x50 || magic[1] != 0x4B || magic[2] != 0x03 || magic[3] != 0x04) {
                    throw new IOException("Downloaded file is not a valid APK.");
                }
            }
            if (destFile.exists()) destFile.delete();
            if (!partFile.renameTo(destFile)) throw new IOException("Could not finalize APK.");
            return destFile;
        } finally {
            if (conn != null) conn.disconnect();
            if (!destFile.exists() && partFile.exists()) partFile.delete();
        }
    }

    public static boolean verifyApkSigningCert(Context ctx, File apkFile, String expectedSha256) {
        if (expectedSha256 == null || expectedSha256.trim().isEmpty()) return true;
        if (ctx == null || apkFile == null || !apkFile.isFile()) return false;
        String want = expectedSha256.trim().toLowerCase(Locale.ROOT);
        try {
            PackageManager pm = ctx.getPackageManager();
            PackageInfo pi = pm.getPackageArchiveInfo(apkFile.getAbsolutePath(),
                PackageManager.GET_SIGNING_CERTIFICATES);
            if (pi == null || pi.packageName == null || !pi.packageName.equals(ctx.getPackageName())) {
                return false;
            }
            SigningInfo si = pi.signingInfo;
            if (si == null) return false;
            Signature[] sigs = si.hasMultipleSigners()
                ? si.getApkContentsSigners()
                : si.getSigningCertificateHistory();
            if (sigs == null || sigs.length == 0) return false;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (Signature sig : sigs) {
                byte[] dig = md.digest(sig.toByteArray());
                StringBuilder sb = new StringBuilder(64);
                for (byte b : dig) sb.append(String.format(Locale.US, "%02x", b & 0xFF));
                if (want.equals(sb.toString())) return true;
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static int compareVersions(String remote, String local) {
        List<Integer> a = parseNumericParts(remote);
        List<Integer> b = parseNumericParts(local);
        int max = Math.max(a.size(), b.size());
        for (int i = 0; i < max; i++) {
            int va = i < a.size() ? a.get(i) : 0;
            int vb = i < b.size() ? b.get(i) : 0;
            if (va != vb) return Integer.compare(va, vb);
        }
        return 0;
    }

    private static List<Integer> parseNumericParts(String v) {
        List<Integer> out = new ArrayList<>();
        if (v == null) return out;
        Matcher m = Pattern.compile("(?:^|[^0-9])v?(\\d+(?:\\.\\d+)+)", Pattern.CASE_INSENSITIVE).matcher(v);
        if (m.find() && m.group(1) != null) {
            for (String p : m.group(1).split("\\.")) {
                try { out.add(Integer.parseInt(p)); } catch (NumberFormatException ignored) {}
            }
            return out;
        }
        String s = v.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        int dash = s.indexOf('-');
        if (dash >= 0) s = s.substring(0, dash);
        for (String p : s.split("\\.")) {
            String digits = p.replaceAll("[^0-9]", "");
            if (digits.isEmpty()) continue;
            try { out.add(Integer.parseInt(digits)); } catch (NumberFormatException ignored) {}
        }
        return out;
    }
}
