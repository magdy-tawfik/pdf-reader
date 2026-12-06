package com.tawfik.pdfreader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

public class ReaderActivity extends Activity implements PdfView.Listener {

    private PdfView pdfView;
    private TextView counterView;
    private TextView titleView;
    private TextView zoomLabel;
    private TextView loadingView;
    private LinearLayout topBar;
    private LinearLayout bottomBar;
    private LinearLayout zoomPill;
    private SeekBar seek;
    private PdfDocument doc;
    private String uriStr;
    private String displayName = "PDF";
    private int pageCount = 0;
    private long fileSize = 0L;
    private int currentPage = 0;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable saveRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        uriStr = getIntent().getStringExtra("uri");
        if (uriStr == null && getIntent().getData() != null) {
            uriStr = getIntent().getData().toString();
        }
        fileSize = getIntent().getLongExtra("size", 0L);
        String extraName = getIntent().getStringExtra("name");
        if (extraName != null && extraName.length() > 0) displayName = extraName;
        if (uriStr == null) {
            finish();
            return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(getResources().getColor(R.color.creamTop));
        getWindow().setNavigationBarColor(getResources().getColor(R.color.creamBottom));
        int bars = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (android.os.Build.VERSION.SDK_INT >= 26) bars |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(bars);
        buildUi();
        load();
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private int color(int id) {
        return getResources().getColor(id);
    }

    private int systemBarHeight(String name) {
        int id = getResources().getIdentifier(name, "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
    }

    private GradientDrawable rounded(int fill, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private GradientDrawable roundedBottom(int fill, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        float r = dp(radius);
        g.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        return g;
    }

    private GradientDrawable roundedTop(int fill, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        float r = dp(radius);
        g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        return g;
    }

    private View iconButton(int res, String desc, View.OnClickListener click) {
        ImageView v = new ImageView(this);
        v.setImageResource(res);
        v.setColorFilter(color(R.color.onSurface));
        v.setContentDescription(desc);
        v.setPadding(dp(10), dp(10), dp(10), dp(10));
        v.setOnClickListener(click);
        GradientDrawable bg = rounded(color(R.color.reader_chip), 21);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), bg, null));
        return v;
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(color(R.color.reader_bg));

        pdfView = new PdfView(this);
        pdfView.setListener(this);
        root.addView(pdfView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ---- Top bar ----
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        topBar.setBackground(roundedBottom(color(R.color.reader_bar), 22));
        topBar.setElevation(dp(8));
        topBar.setPadding(dp(8), systemBarHeight("status_bar_height") + dp(8), dp(8), dp(8));

        topBar.addView(iconButton(R.drawable.ic_back, getString(R.string.back), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        }), new LinearLayout.LayoutParams(dp(44), dp(44)));

        titleView = new TextView(this);
        titleView.setText(displayName);
        titleView.setTextSize(15);
        titleView.setTypeface(Typeface.createFromAsset(getAssets(), "Amiri-Bold.ttf"));
        titleView.setTextColor(color(R.color.onSurface));
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setPadding(dp(10), 0, dp(10), 0);
        topBar.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        topBar.addView(iconButton(R.drawable.ic_more, getString(R.string.menu), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showMenu();
            }
        }), new LinearLayout.LayoutParams(dp(44), dp(44)));

        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        topLp.gravity = Gravity.TOP;
        root.addView(topBar, topLp);

        // ---- Zoom pill (fixed, easy to reach) ----
        zoomPill = new LinearLayout(this);
        zoomPill.setOrientation(LinearLayout.VERTICAL);
        zoomPill.setGravity(Gravity.CENTER);
        zoomPill.setBackground(rounded(color(R.color.reader_bar), 26));
        zoomPill.setElevation(dp(10));
        zoomPill.setPadding(dp(2), dp(6), dp(2), dp(6));

        ImageView zoomIn = new ImageView(this);
        zoomIn.setImageResource(R.drawable.ic_zoom_in);
        zoomIn.setColorFilter(color(R.color.onSurface));
        zoomIn.setContentDescription(getString(R.string.zoom_in));
        zoomIn.setPadding(dp(10), dp(10), dp(10), dp(10));
        zoomIn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pdfView.zoomBy(1.25f);
            }
        });
        zoomPill.addView(zoomIn, new LinearLayout.LayoutParams(dp(42), dp(42)));

        zoomLabel = new TextView(this);
        zoomLabel.setTextSize(11);
        zoomLabel.setTypeface(Typeface.DEFAULT_BOLD);
        zoomLabel.setTextColor(color(R.color.gold));
        zoomLabel.setTypeface(Typeface.createFromAsset(getAssets(), "Tajawal-Bold.ttf"));
        zoomLabel.setGravity(Gravity.CENTER);
        zoomLabel.setText("100%");
        zoomLabel.setPadding(dp(2), dp(4), dp(2), dp(4));
        zoomLabel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pdfView.setZoom(1f);
            }
        });
        zoomPill.addView(zoomLabel, new LinearLayout.LayoutParams(dp(42), ViewGroup.LayoutParams.WRAP_CONTENT));

        ImageView zoomOut = new ImageView(this);
        zoomOut.setImageResource(R.drawable.ic_zoom_out);
        zoomOut.setColorFilter(color(R.color.onSurface));
        zoomOut.setContentDescription(getString(R.string.zoom_out));
        zoomOut.setPadding(dp(10), dp(10), dp(10), dp(10));
        zoomOut.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pdfView.zoomBy(0.8f);
            }
        });
        zoomPill.addView(zoomOut, new LinearLayout.LayoutParams(dp(42), dp(42)));

        FrameLayout.LayoutParams zoomLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        zoomLp.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        zoomLp.setMargins(dp(8), 0, 0, 0);
        root.addView(zoomPill, zoomLp);

        // ---- Bottom bar: progress + page stepping ----
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setBackground(roundedTop(color(R.color.reader_bar), 22));
        bottomBar.setElevation(dp(12));
        bottomBar.setPadding(dp(16), dp(6), dp(16), systemBarHeight("navigation_bar_height") + dp(8));

        seek = new SeekBar(this);
        seek.setMax(1);
        seek.setProgressTintList(ColorStateList.valueOf(color(R.color.gold)));
        seek.setThumbTintList(ColorStateList.valueOf(color(R.color.gold)));
        seek.setProgressBackgroundTintList(ColorStateList.valueOf(0xFFD6C6AA));
        seek.setPadding(0, 0, 0, 0);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) pdfView.scrollToPage(progress);
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
            }
        });
        bottomBar.addView(seek, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bottomBar.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        row.addView(iconButton(R.drawable.ic_up, getString(R.string.prev_page), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pdfView.smoothScrollToPage(currentPage - 1);
            }
        }), new LinearLayout.LayoutParams(dp(44), dp(44)));

        counterView = new TextView(this);
        counterView.setText("");
        counterView.setTextSize(13);
        counterView.setTypeface(Typeface.createFromAsset(getAssets(), "Tajawal-Bold.ttf"));
        counterView.setTextColor(color(R.color.onSurface));
        counterView.setGravity(Gravity.CENTER);
        row.addView(counterView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.addView(iconButton(R.drawable.ic_down, getString(R.string.next_page), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pdfView.smoothScrollToPage(currentPage + 1);
            }
        }), new LinearLayout.LayoutParams(dp(44), dp(44)));

        FrameLayout.LayoutParams bottomLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bottomLp.gravity = Gravity.BOTTOM;
        root.addView(bottomBar, bottomLp);

        // ---- Loading overlay ----
        loadingView = new TextView(this);
        loadingView.setText(getString(R.string.loading));
        loadingView.setTextSize(15);
        loadingView.setTextColor(0xFFFFFFFF);
        loadingView.setGravity(Gravity.CENTER);
        loadingView.setBackgroundColor(color(R.color.reader_bg));
        root.addView(loadingView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
    }

    private void load() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final PdfDocument d = PdfDocument.open(ReaderActivity.this, Uri.parse(uriStr));
                    final int n = d.pageCount;
                    final int[] w = new int[n];
                    final int[] h = new int[n];
                    d.pageSizes(w, h);
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            onLoaded(d, w, h);
                        }
                    });
                } catch (final Throwable t) {
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            showOpenError();
                        }
                    });
                }
            }
        }).start();
    }

    private void onLoaded(PdfDocument d, int[] w, int[] h) {
        if (isFinishing()) {
            d.close();
            return;
        }
        doc = d;
        pageCount = w.length;
        int startPage = Prefs.lastPage(this, uriStr);
        if (startPage < 1) startPage = 1;
        if (startPage > pageCount) startPage = pageCount;
        currentPage = startPage - 1;
        seek.setMax(Math.max(1, pageCount - 1));
        seek.setProgress(currentPage);
        pdfView.setDocument(d, w, h, currentPage);
        counterView.setText(getString(R.string.page_of, startPage, pageCount));
        loadingView.setVisibility(View.GONE);
        Prefs.touchRecent(this, uriStr, displayName, startPage, pageCount, fileSize);
        saveRunnable = new Runnable() {
            @Override
            public void run() {
                persistPosition();
            }
        };
    }

    private void showOpenError() {
        loadingView.setVisibility(View.GONE);
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.open_failed))
                .setCancelable(false)
                .setPositiveButton(getString(R.string.back), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        finish();
                    }
                })
                .show();
    }

    private void showMenu() {
        final String[] items = new String[]{getString(R.string.jump), getString(R.string.fit)};
        new AlertDialog.Builder(this)
                .setTitle(displayName)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            showJumpDialog();
                        } else {
                            pdfView.setZoom(1f);
                        }
                    }
                })
                .setNegativeButton(getString(R.string.cancel), null)
                .show();
    }

    private void showJumpDialog() {
        if (pageCount <= 0) return;
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint(getString(R.string.jump_hint));
        input.setText(String.valueOf(currentPage + 1));
        input.setSelectAllOnFocus(true);
        input.setTextDirection(View.TEXT_DIRECTION_LTR);
        input.setGravity(Gravity.CENTER);
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.jump_title, pageCount))
                .setView(input)
                .setPositiveButton(getString(R.string.go), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        try {
                            int p = Integer.parseInt(input.getText().toString().trim());
                            if (p < 1) p = 1;
                            if (p > pageCount) p = pageCount;
                            pdfView.smoothScrollToPage(p - 1);
                        } catch (Exception ignored) {
                        }
                    }
                })
                .setNegativeButton(getString(R.string.cancel), null)
                .show();
    }

    private void persistPosition() {
        if (uriStr == null || pageCount <= 0) return;
        int page = currentPage + 1;
        Prefs.savePage(this, uriStr, page);
        Prefs.touchRecent(this, uriStr, displayName, page, pageCount, fileSize);
    }

    @Override
    public void onPageChanged(int index, int count) {
        currentPage = index;
        if (counterView != null) {
            counterView.setText(getString(R.string.page_of, index + 1, count));
        }
        if (seek != null && seek.getProgress() != index) {
            seek.setProgress(index);
        }
        if (saveRunnable != null) {
            handler.removeCallbacks(saveRunnable);
            handler.postDelayed(saveRunnable, 900);
        }
    }

    @Override
    public void onZoomChanged(float zoom) {
        if (zoomLabel != null) {
            zoomLabel.setText(Math.round(zoom * 100f) + "%");
        }
    }

    @Override
    public void onTap() {
        boolean show = topBar.getVisibility() != View.VISIBLE;
        int vis = show ? View.VISIBLE : View.GONE;
        topBar.setVisibility(vis);
        bottomBar.setVisibility(vis);
        zoomPill.setVisibility(vis);
    }

    @Override
    protected void onPause() {
        super.onPause();
        persistPosition();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        if (pdfView != null) pdfView.release();
        if (doc != null) {
            doc.close();
            doc = null;
        }
    }
}
