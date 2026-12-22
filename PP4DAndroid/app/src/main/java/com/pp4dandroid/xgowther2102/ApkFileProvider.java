package com.pp4dandroid.xgowther2102;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * Zero-dependency read-only ContentProvider for handing downloaded APKs to Android's installer.
 * Uses dynamic packageName authority (no BuildConfig needed).
 */
public final class ApkFileProvider extends ContentProvider {
    private static final String APK_MIME = "application/vnd.android.package-archive";
    private static final String ZIP_MIME = "application/zip";

    public static File getUpdatesDir(Context ctx) {
        File dir = new File(ctx.getCacheDir(), "updates");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static File getExportsDir(Context ctx) {
        File dir = new File(ctx.getCacheDir(), "exports");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static Uri getUriForFile(Context ctx, File file) {
        return Uri.parse("content://" + ctx.getPackageName() + ".apkprovider/" + Uri.encode(file.getName()));
    }

    @Override public boolean onCreate() { return true; }

    @Override
    public String getType(Uri uri) {
        if (uri != null && uri.getPath() != null && uri.getPath().toLowerCase(Locale.ROOT).endsWith(".zip")) {
            return ZIP_MIME;
        }
        return APK_MIME;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File file = resolveSafeFile(uri);
        if (file == null) {
            return new MatrixCursor(new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE }, 0);
        }
        String[] cols = (projection != null && projection.length > 0)
            ? projection : new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE };
        MatrixCursor cursor = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = file.getName();
            else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = file.length();
            else row[i] = null;
        }
        cursor.addRow(row);
        return cursor;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode != null && mode.contains("w")) throw new SecurityException("Read-only provider");
        File file = resolveSafeFile(uri);
        if (file == null) throw new FileNotFoundException("File not found for URI: " + uri);
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { throw new UnsupportedOperationException(); }

    private File resolveSafeFile(Uri uri) {
        Context ctx = getContext();
        if (ctx == null || uri == null) return null;
        List<String> segments = uri.getPathSegments();
        if (segments == null || segments.isEmpty() || segments.size() > 2) return null;
        try {
            if (segments.size() == 2) {
                if (!"exports".equals(segments.get(0))) return null;
                String seg = segments.get(1);
                if (seg == null || seg.isEmpty() || seg.contains("/") || seg.contains("\\") || seg.contains("..")) return null;
                if (!seg.toLowerCase(Locale.ROOT).endsWith(".zip")) return null;
                File dir = getExportsDir(ctx);
                String base = dir.getCanonicalPath() + File.separator;
                File cand = new File(dir, seg);
                return cand.getCanonicalPath().startsWith(base) && cand.isFile() ? cand : null;
            }
            String seg = segments.get(0);
            if (seg == null || seg.isEmpty() || seg.contains("/") || seg.contains("\\") || seg.contains("..")) return null;
            if (!seg.toLowerCase(Locale.ROOT).endsWith(".apk")) return null;
            File dir = getUpdatesDir(ctx);
            String base = dir.getCanonicalPath() + File.separator;
            File cand = new File(dir, seg);
            return cand.getCanonicalPath().startsWith(base) && cand.isFile() ? cand : null;
        } catch (IOException e) {
            return null;
        }
    }
}
