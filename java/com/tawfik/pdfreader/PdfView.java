package com.tawfik.pdfreader;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.OverScroller;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Vertical, zoomable page view. Pages are rendered lazily on a single worker
 * thread and kept in a small bitmap cache.
 */
public class PdfView extends View {

    public interface Listener {
        void onPageChanged(int index, int count);
        void onTap();
        void onZoomChanged(float zoom);
    }

    private static final float MIN_ZOOM = 1f;
    private static final float MAX_ZOOM = 5f;

    private PdfDocument doc;
    private int[] pageW;          // page widths in points
    private int[] pageH;          // page heights in points
    private float[] tops;         // y of each page in content space
    private float[] heights;      // height of each page in content space
    private float contentH = 0f;
    private float displayW = 0f;
    private float zoom = 1f;

    private float offsetY = 0f;
    private float offsetX = 0f;

    private int gap;
    private int pad;

    private LruCache<Integer, Bitmap> cache;
    private final Set<Integer> pending = new HashSet<Integer>();
    private final Set<Integer> failed = new HashSet<Integer>();
    private ExecutorService worker;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private GestureDetector tapDetector;
    private ScaleGestureDetector scaleDetector;
    private OverScroller scroller;
    private VelocityTracker velocity;
    private int touchSlop;

    private boolean dragging = false;
    private float downX, downY, lastX, lastY;
    private float scaleFocusX, scaleFocusY;

    private int current = 0;
    private int pendingPage = -1;
    private Listener listener;
    private int renderGen = 0;

    private final Paint pagePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint numPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmpRect = new RectF();
    private float d2 = 3f;

    public PdfView(Context context) {
        super(context);
        float d = getResources().getDisplayMetrics().density;
        gap = (int) (10 * d + 0.5f);
        pad = (int) (14 * d + 0.5f);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        d2 = Math.max(2f, 3 * d);

        pagePaint.setColor(0xFFFAF5E9);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Math.max(1f, d));
        borderPaint.setColor(0x22000000);
        numPaint.setColor(0xFFCDBDA1);
        numPaint.setTextSize(15 * d);
        numPaint.setTextAlign(Paint.Align.CENTER);
        shadowPaint.setColor(0x1F000000);

        int cacheSize = (int) Math.min(Integer.MAX_VALUE, Runtime.getRuntime().maxMemory() / 5);
        cache = new LruCache<Integer, Bitmap>(cacheSize) {
            @Override
            protected int sizeOf(Integer key, Bitmap value) {
                return value.getByteCount();
            }

            @Override
            protected void entryRemoved(boolean evicted, Integer key, Bitmap oldValue, Bitmap newValue) {
                if (oldValue != null && !oldValue.isRecycled()) {
                    try { oldValue.recycle(); } catch (Exception ignored) { }
                }
            }
        };
        worker = Executors.newSingleThreadExecutor();

        scroller = new OverScroller(context);

        tapDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (listener != null) listener.onTap();
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                toggleZoom(e.getX(), e.getY());
                return true;
            }

            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }
        });

        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.OnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                float target = zoom * detector.getScaleFactor();
                if (target < MIN_ZOOM) target = MIN_ZOOM;
                if (target > MAX_ZOOM) target = MAX_ZOOM;
                if (Math.abs(target - zoom) < 0.001f) return true;
                applyZoom(target, scaleFocusX, scaleFocusY);
                return true;
            }

            @Override
            public boolean onScaleBegin(ScaleGestureDetector detector) {
                scaleFocusX = detector.getFocusX();
                scaleFocusY = detector.getFocusY();
                scroller.forceFinished(true);
                return true;
            }

            @Override
            public void onScaleEnd(ScaleGestureDetector detector) {
                if (zoom < MIN_ZOOM + 0.03f) {
                    applyZoom(MIN_ZOOM, scaleFocusX, scaleFocusY);
                }
                invalidate();
            }
        });
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void setDocument(PdfDocument document, int[] widths, int[] heightsPts, int startPage) {
        doc = document;
        pageW = widths;
        pageH = heightsPts;
        int n = widths.length;
        tops = new float[n];
        heights = new float[n];
        cache.evictAll();
        pending.clear();
        failed.clear();
        current = 0;
        if (getWidth() > 0) {
            layoutPages(startPage < 0 ? 0 : startPage);
        } else {
            pendingPage = startPage < 0 ? 0 : startPage;
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (pageW == null) return;
        int target = pendingPage >= 0 ? pendingPage : current;
        pendingPage = -1;
        layoutPages(target);
    }

    private void layoutPages(int keepPage) {
        if (pageW == null || getWidth() == 0) return;
        int n = pageW.length;
        displayW = getWidth() * zoom;
        float y = pad;
        for (int i = 0; i < n; i++) {
            heights[i] = displayW * (float) pageH[i] / (float) pageW[i];
            tops[i] = y;
            y += heights[i] + gap;
        }
        contentH = n > 0 ? (y - gap + pad) : 0f;
        if (keepPage >= 0 && keepPage < n) {
            offsetY = tops[keepPage] - pad;
        }
        clampOffsets();
        invalidate();
    }

    private void clampOffsets() {
        float maxY = Math.max(0f, contentH - getHeight());
        if (offsetY < 0f) offsetY = 0f;
        if (offsetY > maxY) offsetY = maxY;
        float maxX = Math.max(0f, displayW - getWidth());
        if (offsetX < 0f) offsetX = 0f;
        if (offsetX > maxX) offsetX = maxX;
    }

    public void scrollToPage(int index) {
        if (pageW == null || tops == null) return;
        if (index < 0) index = 0;
        if (index >= pageW.length) index = pageW.length - 1;
        scroller.forceFinished(true);
        offsetY = tops[index] - pad;
        clampOffsets();
        invalidate();
        updateCurrent(true);
    }

    public float getZoom() {
        return zoom;
    }

    public void zoomBy(float factor) {
        applyZoom(Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom * factor)), getWidth() / 2f, getHeight() / 2f);
        invalidate();
    }

    public void setZoom(float z) {
        applyZoom(Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, z)), getWidth() / 2f, getHeight() / 2f);
        invalidate();
    }

    /** Slides to a page instead of jumping, used by the page buttons. */
    public void smoothScrollToPage(int index) {
        if (pageW == null || tops == null || pageW.length == 0) return;
        if (index < 0) index = 0;
        if (index >= pageW.length) index = pageW.length - 1;
        int maxY = (int) Math.max(0f, contentH - getHeight());
        int target = (int) (tops[index] - pad);
        if (target < 0) target = 0;
        if (target > maxY) target = maxY;
        scroller.forceFinished(true);
        scroller.startScroll(0, (int) offsetY, 0, target - (int) offsetY, 320);
        invalidate();
        updateCurrent(true);
    }

    public void resetZoom() {
        applyZoom(1f, getWidth() / 2f, getHeight() / 2f);
        invalidate();
    }

    private void toggleZoom(float fx, float fy) {
        if (zoom > 1.05f) {
            applyZoom(1f, fx, fy);
        } else {
            applyZoom(2.2f, fx, fy);
        }
        invalidate();
    }

    private void applyZoom(float target, float fx, float fy) {
        if (pageW == null || getHeight() == 0) return;
        float oldDisplayW = displayW;
        if (oldDisplayW <= 0f) return;
        float k = target / zoom;
        float cx = offsetX + fx;
        float cy = offsetY + fy;
        zoom = target;
        layoutPages(-1);
        // Keep the content point under the fingers exactly where it was.
        offsetX = cx * k - fx;
        offsetY = pad + (cy - pad) * k - fy;
        clampOffsets();
        if (listener != null) listener.onZoomChanged(zoom);
        // Rendered bitmaps at a very different width would look soft: redo them.
        if (oldDisplayW > 0f && Math.abs(displayW - oldDisplayW) / oldDisplayW > 0.35f) {
            renderGen++;
            cache.evictAll();
            pending.clear();
            failed.clear();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (pageW == null || tops == null) return;
        int vh = getHeight();
        int first = -1, last = -1;
        for (int i = 0; i < pageW.length; i++) {
            float top = tops[i] - offsetY;
            float bottom = top + heights[i];
            if (bottom < 0f) continue;
            if (top > vh) break;
            if (first < 0) first = i;
            last = i;
            float left = -offsetX;
            canvas.drawRect(left + d2, top + d2, left + displayW + d2, bottom + d2, shadowPaint);
            tmpRect.set(left, top, left + displayW, bottom);
            Bitmap bmp = cache.get(i);
            if (bmp != null && !bmp.isRecycled()) {
                canvas.drawBitmap(bmp, null, tmpRect, bmpPaint);
            } else {
                canvas.drawRect(tmpRect, pagePaint);
                canvas.drawRect(tmpRect, borderPaint);
                canvas.drawText(String.valueOf(i + 1),
                        tmpRect.centerX(), tmpRect.centerY(), numPaint);
                requestRender(i, (int) displayW);
            }
        }
        // Keep the neighbours ready so scrolling and page steps stay smooth.
        for (int k = 1; k <= 2; k++) {
            if (first - k >= 0) requestRender(first - k, (int) displayW);
            if (last >= 0 && last + k < pageW.length) requestRender(last + k, (int) displayW);
        }
    }

    private void requestRender(final int index, int targetWidth) {
        final PdfDocument document = doc;
        if (document == null || index < 0 || index >= pageW.length) return;
        if (cache.get(index) != null) return;
        if (pending.contains(index) || failed.contains(index)) return;
        pending.add(index);
        final int w = Math.max(700, Math.min(1800, (int) (targetWidth * 1.15f)));
        final int gen = renderGen;
        worker.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap bmp = document.render(index, w);
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        pending.remove(index);
                        if (bmp == null) { failed.add(index); return; }
                        if (gen != renderGen) {
                            if (!bmp.isRecycled()) bmp.recycle();
                            return;
                        }
                        cache.put(index, bmp);
                        invalidate();
                    }
                });
            }
        });
    }

    private void updateCurrent(boolean force) {
        if (pageW == null || tops == null) return;
        float center = offsetY + getHeight() / 2f;
        int idx = current;
        for (int i = 0; i < pageW.length; i++) {
            if (center >= tops[i] && center <= tops[i] + heights[i] + gap / 2f) {
                idx = i;
                break;
            }
        }
        if (idx < 0) idx = 0;
        if (idx >= pageW.length) idx = pageW.length - 1;
        if (force || idx != current) {
            current = idx;
            if (listener != null) listener.onPageChanged(current, pageW.length);
        }
    }

    public int getCurrentPage() {
        return current;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (pageW == null) return true;
        scaleDetector.onTouchEvent(ev);
        if (!scaleDetector.isInProgress()) tapDetector.onTouchEvent(ev);

        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                scroller.forceFinished(true);
                downX = ev.getX();
                downY = ev.getY();
                lastX = downX;
                lastY = downY;
                dragging = false;
                velocity = VelocityTracker.obtain();
                velocity.addMovement(ev);
                break;
            case MotionEvent.ACTION_MOVE:
                if (scaleDetector.isInProgress()) break;
                if (velocity != null) velocity.addMovement(ev);
                if (!dragging) {
                    if (Math.abs(ev.getX() - downX) > touchSlop || Math.abs(ev.getY() - downY) > touchSlop) {
                        dragging = true;
                        lastX = downX;
                        lastY = downY;
                    }
                }
                if (dragging) {
                    float dx = ev.getX() - lastX;
                    float dy = ev.getY() - lastY;
                    offsetX -= dx;
                    offsetY -= dy;
                    clampOffsets();
                    lastX = ev.getX();
                    lastY = ev.getY();
                    invalidate();
                }
                break;
            case MotionEvent.ACTION_UP:
                if (dragging && velocity != null) {
                    velocity.computeCurrentVelocity(1000);
                    float vy = velocity.getYVelocity();
                    if (Math.abs(vy) > 700) {
                        float maxY = Math.max(0f, contentH - getHeight());
                        scroller.fling(0, (int) offsetY, 0, (int) -vy, 0, 0, 0, (int) maxY);
                        invalidate();
                    }
                }
                if (velocity != null) {
                    velocity.recycle();
                    velocity = null;
                }
                dragging = false;
                updateCurrent(false);
                break;
            case MotionEvent.ACTION_CANCEL:
                if (velocity != null) {
                    velocity.recycle();
                    velocity = null;
                }
                dragging = false;
                break;
            default:
                break;
        }
        return true;
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            offsetY = scroller.getCurrY();
            clampOffsets();
            updateCurrent(false);
            invalidate();
        }
    }

    public void release() {
        doc = null;
        try { worker.shutdownNow(); } catch (Exception ignored) { }
        cache.evictAll();
        pending.clear();
        failed.clear();
    }
}
