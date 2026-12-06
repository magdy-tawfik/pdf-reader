package com.tawfik.pdfreader;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Thin wrapper over the platform PDF renderer (PDFium inside Android).
 * All calls are serialized because the renderer is not thread safe.
 */
public class PdfDocument {

    private PdfRenderer renderer;
    private ParcelFileDescriptor pfd;
    private File tempFile;
    public final int pageCount;

    private PdfDocument(Context ctx, Uri uri) throws Exception {
        ParcelFileDescriptor fd = null;
        PdfRenderer r = null;
        try {
            fd = ctx.getContentResolver().openFileDescriptor(uri, "r");
            if (fd == null) throw new IOException("no file descriptor");
            r = new PdfRenderer(fd);
        } catch (Exception first) {
            // Some providers hand out non seekable streams; copy once to a cache file and retry.
            if (fd != null) {
                try { fd.close(); } catch (Exception ignored) { }
                fd = null;
            }
            tempFile = new File(ctx.getCacheDir(), "pdf_" + System.currentTimeMillis() + ".pdf");
            InputStream in = ctx.getContentResolver().openInputStream(uri);
            if (in == null) throw first;
            OutputStream out = new FileOutputStream(tempFile);
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.close();
            in.close();
            fd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY);
            r = new PdfRenderer(fd);
        }
        this.pfd = fd;
        this.renderer = r;
        this.pageCount = r.getPageCount();
        if (pageCount <= 0) throw new IOException("document has no pages");
    }

    public static PdfDocument open(Context ctx, Uri uri) throws Exception {
        return new PdfDocument(ctx, uri);
    }

    /** Fills arrays with each page's size in PDF points. */
    public synchronized void pageSizes(int[] widths, int[] heights) {
        if (renderer == null) return;
        for (int i = 0; i < pageCount; i++) {
            PdfRenderer.Page p = null;
            try {
                p = renderer.openPage(i);
                widths[i] = Math.max(1, p.getWidth());
                heights[i] = Math.max(1, p.getHeight());
            } catch (Exception e) {
                widths[i] = 595;
                heights[i] = 842;
            } finally {
                if (p != null) try { p.close(); } catch (Exception ignored) { }
            }
        }
    }

    /** Renders one page to a bitmap of the requested width, white background. */
    public synchronized Bitmap render(int index, int width) {
        if (renderer == null) return null;
        PdfRenderer.Page page = null;
        try {
            page = renderer.openPage(index);
            int w = Math.max(120, width);
            float ratio = page.getHeight() / (float) page.getWidth();
            int h = Math.max(1, Math.round(w * ratio));
            // Guard against absurd allocations on broken files.
            if ((long) w * (long) h > 40L * 1000L * 1000L) {
                w = 1200;
                h = Math.max(1, Math.round(w * ratio));
            }
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            bmp.eraseColor(Color.WHITE);
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            return bmp;
        } catch (Throwable t) {
            return null;
        } finally {
            if (page != null) try { page.close(); } catch (Exception ignored) { }
        }
    }

    public synchronized void close() {
        if (renderer != null) {
            try { renderer.close(); } catch (Exception ignored) { }
            renderer = null;
        }
        if (pfd != null) {
            try { pfd.close(); } catch (Exception ignored) { }
            pfd = null;
        }
        if (tempFile != null) {
            try { tempFile.delete(); } catch (Exception ignored) { }
            tempFile = null;
        }
    }
}
