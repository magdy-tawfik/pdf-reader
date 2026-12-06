package com.tawfik.pdfreader;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;

/** Renders and caches the first page of a file, used as its cover on the shelf. */
public class Thumb {

    private static File fileFor(Context c, String uri) {
        File dir = new File(c.getCacheDir(), "covers");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, Integer.toHexString(uri.hashCode()) + ".jpg");
    }

    public static Bitmap load(Context c, String uri) {
        try {
            File f = fileFor(c, uri);
            if (!f.exists() || f.length() == 0) return null;
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (b == null) f.delete();
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    public static Bitmap make(Context c, String uri) {
        PdfDocument doc = null;
        try {
            doc = PdfDocument.open(c, Uri.parse(uri));
            Bitmap bmp = doc.render(0, 360);
            if (bmp != null) {
                FileOutputStream out = null;
                try {
                    out = new FileOutputStream(fileFor(c, uri));
                    bmp.compress(Bitmap.CompressFormat.JPEG, 85, out);
                } catch (Throwable ignored) {
                } finally {
                    if (out != null) try { out.close(); } catch (Exception ignored) { }
                }
            }
            return bmp;
        } catch (Throwable t) {
            return null;
        } finally {
            if (doc != null) doc.close();
        }
    }

    public static void clear(Context c, String uri) {
        try {
            File f = fileFor(c, uri);
            if (f.exists()) f.delete();
        } catch (Throwable ignored) {
        }
    }
}
