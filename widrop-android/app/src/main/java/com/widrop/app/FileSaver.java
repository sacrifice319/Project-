package com.widrop.app;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.webkit.MimeTypeMap;

import java.io.EOFException;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Gelen dosyaları "İndirilenler/WiDrop" klasörüne yazar. */
final class FileSaver {
    private FileSaver() {}

    static final String FOLDER = "WiDrop";

    interface Progress { void on(long done, long total); }

    static String sanitize(String name) {
        if (name == null) name = "";
        name = name.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) name = name.substring(slash + 1);
        name = name.replaceAll("[\\x00-\\x1f:*?\"<>|]", "_").trim();
        while (name.startsWith(".")) name = name.substring(1);
        if (name.isEmpty()) name = "dosya_" + System.currentTimeMillis();
        if (name.length() > 150) {
            int dot = name.lastIndexOf('.');
            String ext = dot > 0 && name.length() - dot <= 10 ? name.substring(dot) : "";
            name = name.substring(0, 150 - ext.length()) + ext;
        }
        return name;
    }

    static String guessMime(String name, String given) {
        if (given != null && !given.isEmpty() && !given.equals("application/octet-stream")) return given;
        int dot = name.lastIndexOf('.');
        if (dot >= 0) {
            String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(dot + 1).toLowerCase());
            if (m != null) return m;
        }
        return "application/octet-stream";
    }

    static void save(Context ctx, String rawName, String mime, InputStream in, long len, Progress p)
            throws IOException {
        String name = sanitize(rawName);
        mime = guessMime(name, mime);
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver cr = ctx.getContentResolver();
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER);
            v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IOException("MediaStore kaydı oluşturulamadı");
            boolean ok = false;
            try (OutputStream os = cr.openOutputStream(uri)) {
                if (os == null) throw new IOException("Dosya açılamadı");
                copy(in, os, len, p);
                ok = true;
            } finally {
                if (ok) {
                    v.clear();
                    v.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    cr.update(uri, v, null, null);
                } else {
                    cr.delete(uri, null, null);
                }
            }
            Store.get().addReceived(name, len, uri, "İndirilenler/" + FOLDER);
        } else {
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FOLDER);
            if (!dir.isDirectory() && !dir.mkdirs()) {
                dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            }
            File out = unique(dir, name);
            boolean ok = false;
            try (OutputStream os = new FileOutputStream(out)) {
                copy(in, os, len, p);
                ok = true;
            } finally {
                if (!ok) //noinspection ResultOfMethodCallIgnored
                    out.delete();
            }
            MediaScannerConnection.scanFile(ctx, new String[]{out.getAbsolutePath()}, new String[]{mime}, null);
            Store.get().addReceived(out.getName(), len, null, out.getParent());
        }
    }

    private static File unique(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return f;
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 1; ; i++) {
            f = new File(dir, base + " (" + i + ")" + ext);
            if (!f.exists()) return f;
        }
    }

    /** Tam olarak len bayt kopyalar. */
    static void copy(InputStream in, OutputStream os, long len, Progress p) throws IOException {
        byte[] buf = new byte[64 * 1024];
        long done = 0;
        long lastReport = 0;
        while (done < len) {
            int n = in.read(buf, 0, (int) Math.min(buf.length, len - done));
            if (n < 0) throw new EOFException("Bağlantı yarıda kesildi");
            os.write(buf, 0, n);
            done += n;
            if (p != null && (done - lastReport > 512 * 1024 || done == len)) {
                lastReport = done;
                p.on(done, len);
            }
        }
    }
}
