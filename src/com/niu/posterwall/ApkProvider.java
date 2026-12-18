package com.niu.posterwall;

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

/**
 * Minimal FileProvider equivalent (no AndroidX): serves the downloaded
 * update APK from cacheDir/update to the system package installer.
 * Only files inside that directory are exposed, read-only.
 */
public class ApkProvider extends ContentProvider {
    public static final String AUTHORITY = "com.niu.posterwall.apkprovider";
    public static final String APK_MIME = "application/vnd.android.package-archive";

    public static File updateDir(Context ctx) {
        File d = new File(ctx.getCacheDir(), "update");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static Uri uriFor(File f) {
        return new Uri.Builder().scheme("content").authority(AUTHORITY)
                .appendPath(f.getName()).build();
    }

    private File resolve(Uri uri) throws FileNotFoundException {
        Context ctx = getContext();
        if (ctx == null) throw new FileNotFoundException("no context");
        String name = uri.getLastPathSegment();
        if (name == null || name.contains("/") || name.contains(".."))
            throw new FileNotFoundException("bad name");
        File dir = updateDir(ctx);
        File f = new File(dir, name);
        try {
            String canonDir = dir.getCanonicalPath();
            String canonFile = f.getCanonicalPath();
            if (!canonFile.startsWith(canonDir + File.separator))
                throw new FileNotFoundException("outside update dir");
        } catch (java.io.IOException e) {
            throw new FileNotFoundException(e.getMessage());
        }
        return f;
    }

    @Override public boolean onCreate() { return true; }

    @Override public String getType(Uri uri) { return APK_MIME; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode)
            throws FileNotFoundException {
        File f = resolve(uri);
        if (!f.isFile()) throw new FileNotFoundException(f.getName());
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        MatrixCursor c = new MatrixCursor(
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        try {
            File f = resolve(uri);
            c.addRow(new Object[]{f.getName(), f.isFile() ? f.length() : 0L});
        } catch (Exception ignored) { /* empty cursor */ }
        return c;
    }

    @Override public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("read-only");
    }
    @Override public int delete(Uri uri, String s, String[] a) {
        throw new UnsupportedOperationException("read-only");
    }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) {
        throw new UnsupportedOperationException("read-only");
    }
}
