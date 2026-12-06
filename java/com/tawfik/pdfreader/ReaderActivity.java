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
import android.widget.LinearLayout;
import android.widget.TextView;

public class ReaderActivity extends Activity implements PdfView.Listener {

    private PdfView pdfView;
    private TextView counterView;
    private TextView titleView;
    private TextView loadingView;
    private LinearLayout topBar;
    private LinearLayout bottomBar;
    private PdfDocument doc;
    private String uriStr;
    private String displayName = "PDF";
    private int pageCount = 0;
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
        String extraName = getIntent().getStringExtra("name");
        if (extraName != null && extraName.length() > 0) displayName = extraName;
        if (uriStr == null) {
            finish();
            return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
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

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(color(R.color.reader_bg));

        pdfView = new PdfView(this);
        pdfView.setListener(this);
        root.addView(pdfView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Top bar
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        topBar.setBackgroundColor(0xB3000000);
        topBar.setPadding(dp(6), systemBarHeight("status_bar_height") + dp(4), dp(14), dp(6));

        TextView back = new TextView(this);
        back.setText("\u2192");
        back.setTextSize(22);
        back.setTextColor(0xFFFFFFFF);
        back.setGravity(Gravity.CENTER);
        back.setPadding(dp(12), dp(6), dp(12), dp(6));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        topBar.addView(back);

        titleView = new TextView(this);
        titleView.setText(displayName);
        titleView.setTextSize(14);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setTextColor(0xFFFFFFFF);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setPadding(dp(6), 0, dp(6), 0);
        topBar.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        counterView = new TextView(this);
        counterView.setText("");
        counterView.setTextSize(12);
        counterView.setTextColor(0xCCFFFFFF);
        topBar.addView(counterView);

        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        topLp.gravity = Gravity.TOP;
        root.addView(topBar, topLp);

        // Bottom bar
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER);
        bottomBar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bottomBar.setBackgroundColor(0xB3000000);
        bottomBar.setPadding(dp(12), dp(8), dp(12), systemBarHeight("navigation_bar_height") + dp(8));

        bottomBar.addView(pill(getString(R.string.jump), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showJumpDialog();
            }
        }));
        View spacer = new View(this);
        bottomBar.addView(spacer, new LinearLayout.LayoutParams(dp(10), 1));
        bottomBar.addView(pill(getString(R.string.fit), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pdfView.resetZoom();
            }
        }));

        FrameLayout.LayoutParams bottomLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bottomLp.gravity = Gravity.BOTTOM;
        root.addView(bottomBar, bottomLp);

        // Loading overlay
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

    private View pill(String text, View.OnClickListener click) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(14);
        t.setTextColor(0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(22), dp(10), dp(22), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x33FFFFFF);
        bg.setCornerRadius(dp(22));
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), bg, null));
        t.setOnClickListener(click);
        return t;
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
        pdfView.setDocument(d, w, h, currentPage);
        counterView.setText(getString(R.string.page_of, startPage, pageCount));
        loadingView.setVisibility(View.GONE);
        Prefs.touchRecent(this, uriStr, displayName, startPage);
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
                            pdfView.scrollToPage(p - 1);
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
        Prefs.touchRecent(this, uriStr, displayName, page);
    }

    @Override
    public void onPageChanged(int index, int count) {
        currentPage = index;
        if (counterView != null) {
            counterView.setText(getString(R.string.page_of, index + 1, count));
        }
        if (saveRunnable != null) {
            handler.removeCallbacks(saveRunnable);
            handler.postDelayed(saveRunnable, 900);
        }
    }

    @Override
    public void onTap() {
        boolean show = topBar.getVisibility() != View.VISIBLE;
        topBar.setVisibility(show ? View.VISIBLE : View.GONE);
        bottomBar.setVisibility(show ? View.VISIBLE : View.GONE);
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
