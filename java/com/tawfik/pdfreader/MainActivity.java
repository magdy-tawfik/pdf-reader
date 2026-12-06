package com.tawfik.pdfreader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final int COLUMNS = 2;
    private static final int[] SPINE_COLORS = {
            0xFF2F6A5E, 0xFF8A5A3B, 0xFF3D5A80, 0xFF7A4E68, 0xFF5C6B3F, 0xFF8C6239, 0xFF4E5B7A
    };

    private LinearLayout shelfBox;
    private TextView countChip;
    private int coverW;
    private final ExecutorService thumbExec = Executors.newFixedThreadPool(2);
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(buildUi());
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { thumbExec.shutdownNow(); } catch (Exception ignored) { }
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private int color(int id) {
        return getResources().getColor(id);
    }

    private int spineColor(String name) {
        int h = name == null ? 0 : Math.abs(name.hashCode());
        return SPINE_COLORS[h % SPINE_COLORS.length];
    }

    private String formatSize(long bytes) {
        if (bytes <= 0) return "";
        if (bytes < 1024) return bytes + " بايت";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.US, "%.0f ك.ب", kb);
        return String.format(Locale.US, "%.1f م.ب", kb / 1024.0);
    }

    private void handleIntent(Intent it) {
        if (it == null) return;
        Uri data = null;
        String action = it.getAction();
        if (Intent.ACTION_VIEW.equals(action)) {
            data = it.getData();
        } else if (Intent.ACTION_SEND.equals(action)) {
            Object extra = it.getParcelableExtra(Intent.EXTRA_STREAM);
            if (extra instanceof Uri) data = (Uri) extra;
        }
        if (data == null) return;
        String name = queryName(data);
        openReader(data, name);
        // Opened from another app (share / open with): leave the reader on top so
        // Back returns to that app instead of our shelf.
        finish();
    }

    private String queryName(Uri uri) {
        Cursor c = null;
        try {
            c = getContentResolver().query(uri, null, null, null, null);
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String n = c.getString(idx);
                    if (n != null && n.length() > 0) return n;
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) try { c.close(); } catch (Exception ignored) { }
        }
        String last = uri.getLastPathSegment();
        return last == null ? "PDF" : last;
    }

    private long querySize(Uri uri) {
        Cursor c = null;
        try {
            c = getContentResolver().query(uri, null, null, null, null);
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.SIZE);
                if (idx >= 0 && !c.isNull(idx)) return c.getLong(idx);
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) try { c.close(); } catch (Exception ignored) { }
        }
        return 0L;
    }

    private void openReader(Uri uri, String name) {
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }
        Intent i = new Intent(this, ReaderActivity.class);
        i.setData(uri);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.putExtra("uri", uri.toString());
        i.putExtra("name", name);
        i.putExtra("size", querySize(uri));
        startActivity(i);
    }

    private void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/pdf");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(i, 1001);
        } catch (Exception e) {
            Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
            fallback.setType("application/pdf");
            fallback.addCategory(Intent.CATEGORY_OPENABLE);
            try {
                startActivityForResult(fallback, 1002);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if ((requestCode == 1001 || requestCode == 1002) && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            openReader(uri, queryName(uri));
        }
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(color(R.color.bg));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int statusBar = 0;
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (id > 0) statusBar = getResources().getDimensionPixelSize(id);
        root.setPadding(0, statusBar, 0, 0);

        int pad = dp(20);
        int gap = dp(14);
        coverW = (getResources().getDisplayMetrics().widthPixels - 2 * pad - gap) / COLUMNS;

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(pad, dp(16), pad, dp(8));
        root.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        header.addView(titleRow);

        TextView title = new TextView(this);
        title.setText(getString(R.string.library_title));
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(color(R.color.onSurface));
        titleRow.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        countChip = new TextView(this);
        countChip.setTextSize(11);
        countChip.setTextColor(color(R.color.onSecondaryContainer));
        countChip.setGravity(Gravity.CENTER);
        countChip.setPadding(dp(10), dp(4), dp(10), dp(4));
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setColor(color(R.color.secondaryContainer));
        chipBg.setCornerRadius(dp(20));
        countChip.setBackground(chipBg);
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipLp.setMarginStart(dp(10));
        titleRow.addView(countChip, chipLp);

        TextView sub = new TextView(this);
        sub.setText(getString(R.string.library_sub));
        sub.setTextSize(12);
        sub.setTextColor(color(R.color.text_dim));
        sub.setPadding(0, dp(3), 0, 0);
        header.addView(sub);

        // Add book button
        LinearLayout add = new LinearLayout(this);
        add.setOrientation(LinearLayout.HORIZONTAL);
        add.setGravity(Gravity.CENTER);
        add.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        GradientDrawable addBg = new GradientDrawable();
        addBg.setColor(color(R.color.primaryContainer));
        addBg.setCornerRadius(dp(26));
        add.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), addBg, null));
        add.setElevation(dp(1));

        ImageView addIcon = new ImageView(this);
        addIcon.setImageResource(R.drawable.ic_add);
        addIcon.setColorFilter(color(R.color.onPrimaryContainer));
        LinearLayout.LayoutParams addIconLp = new LinearLayout.LayoutParams(dp(20), dp(20));
        addIconLp.setMarginEnd(dp(8));
        add.addView(addIcon, addIconLp);

        TextView addText = new TextView(this);
        addText.setText(getString(R.string.add_book));
        addText.setTextSize(15);
        addText.setTypeface(Typeface.DEFAULT_BOLD);
        addText.setTextColor(color(R.color.onPrimaryContainer));
        add.addView(addText);

        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickFile();
            }
        });
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        addLp.setMargins(pad, dp(12), pad, dp(4));
        root.addView(add, addLp);

        // Shelf
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        shelfBox = new LinearLayout(this);
        shelfBox.setOrientation(LinearLayout.VERTICAL);
        shelfBox.setPadding(0, dp(10), 0, dp(20));
        scroll.addView(shelfBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView tip = new TextView(this);
        tip.setText(getString(R.string.tip));
        tip.setTextSize(11);
        tip.setTextColor(color(R.color.text_dim));
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(dp(24), dp(4), dp(24), dp(12));
        root.addView(tip);

        return root;
    }

    private void refresh() {
        if (shelfBox == null) return;
        shelfBox.removeAllViews();
        List<Prefs.Entry> books = Prefs.getRecents(this);
        if (countChip != null) {
            countChip.setText(books.size() == 1 ? getString(R.string.books_count_one) : getString(R.string.books_count, books.size()));
        }
        if (books.isEmpty()) {
            shelfBox.addView(emptyState());
            return;
        }
        for (int i = 0; i < books.size(); i += COLUMNS) {
            List<Prefs.Entry> row = new ArrayList<Prefs.Entry>();
            for (int j = i; j < i + COLUMNS && j < books.size(); j++) row.add(books.get(j));
            shelfBox.addView(shelf(row));
        }
    }

    private View shelf(List<Prefs.Entry> books) {
        LinearLayout shelf = new LinearLayout(this);
        shelf.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams shelfLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        shelfLp.setMargins(dp(6), dp(10), dp(6), dp(6));
        shelf.setLayoutParams(shelfLp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.BOTTOM);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row.setPadding(dp(12), 0, dp(12), 0);
        shelf.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        for (Prefs.Entry e : books) {
            row.addView(book(e));
        }
        for (int i = books.size(); i < COLUMNS; i++) {
            View filler = new View(this);
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(0, 1, 1f);
            flp.setMargins(dp(7), 0, dp(7), 0);
            row.addView(filler, flp);
        }

        // The shelf plank the books stand on.
        View shadow = new View(this);
        GradientDrawable sh = new GradientDrawable();
        sh.setColor(0x1A000000);
        sh.setCornerRadius(dp(3));
        shadow.setBackground(sh);
        LinearLayout.LayoutParams shLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3));
        shLp.setMargins(dp(12), dp(6), dp(12), 0);
        shelf.addView(shadow, shLp);

        View plank = new View(this);
        GradientDrawable pg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{color(R.color.shelf), color(R.color.shelfDark)});
        pg.setCornerRadius(dp(6));
        plank.setBackground(pg);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(11));
        pLp.setMargins(dp(6), 0, dp(6), 0);
        shelf.addView(plank, pLp);

        return shelf;
    }

    private View book(final Prefs.Entry e) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        blp.setMargins(dp(7), 0, dp(7), 0);
        b.setLayoutParams(blp);

        int coverH = (int) (coverW * 1.36f);
        FrameLayout cover = new FrameLayout(this);
        b.addView(cover, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, coverH));

        final ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable cbg = new GradientDrawable();
        cbg.setColor(color(R.color.surfaceContainerHigh));
        cbg.setCornerRadius(dp(10));
        iv.setBackground(cbg);
        iv.setClipToOutline(true);
        iv.setElevation(dp(6));
        cover.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final ImageView placeholder = new ImageView(this);
        placeholder.setImageResource(R.drawable.ic_book);
        placeholder.setColorFilter(color(R.color.outline));
        FrameLayout.LayoutParams phLp = new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER);
        cover.addView(placeholder, phLp);

        View spine = new View(this);
        GradientDrawable sg = new GradientDrawable();
        sg.setColor(spineColor(e.name));
        sg.setCornerRadii(new float[]{0, 0, dp(10), dp(10), dp(10), dp(10), 0, 0});
        spine.setBackground(sg);
        FrameLayout.LayoutParams spineLp = new FrameLayout.LayoutParams(dp(7), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END);
        cover.addView(spine, spineLp);

        if (e.page > 0) {
            TextView chip = new TextView(this);
            chip.setText(getString(R.string.page_short, e.page));
            chip.setTextSize(9);
            chip.setTextColor(0xFFFFFFFF);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(6), dp(2), dp(6), dp(2));
            GradientDrawable chipBg = new GradientDrawable();
            chipBg.setColor(0xCC000000);
            chipBg.setCornerRadius(dp(20));
            chip.setBackground(chipBg);
            FrameLayout.LayoutParams chipLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.START);
            chipLp.setMargins(dp(6), 0, 0, dp(6));
            cover.addView(chip, chipLp);
        }

        TextView name = new TextView(this);
        name.setText(e.name);
        name.setTextSize(12.5f);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextColor(color(R.color.onSurface));
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setPadding(dp(2), dp(8), dp(2), 0);
        b.addView(name);

        StringBuilder meta = new StringBuilder();
        meta.append(e.totalPages > 0 ? getString(R.string.meta_pages, e.totalPages) : getString(R.string.meta_pdf));
        if (e.size > 0) meta.append(" · ").append(formatSize(e.size));
        TextView metaView = new TextView(this);
        metaView.setText(meta.toString());
        metaView.setTextSize(10.5f);
        metaView.setTextColor(color(R.color.text_dim));
        metaView.setPadding(dp(2), dp(2), dp(2), 0);
        metaView.setSingleLine(true);
        metaView.setEllipsize(TextUtils.TruncateAt.END);
        b.addView(metaView);

        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openReader(Uri.parse(e.uri), e.name);
            }
        });
        b.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                confirmRemove(e);
                return true;
            }
        });

        bindCover(iv, placeholder, e.uri);
        return b;
    }

    private void bindCover(final ImageView iv, final ImageView placeholder, final String uri) {
        Bitmap cached = Thumb.load(this, uri);
        if (cached != null) {
            iv.setImageBitmap(cached);
            placeholder.setVisibility(View.GONE);
            return;
        }
        try {
            thumbExec.execute(new Runnable() {
                @Override
                public void run() {
                    final Bitmap made = Thumb.make(MainActivity.this, uri);
                    if (made == null) return;
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            iv.setImageBitmap(made);
                            placeholder.setVisibility(View.GONE);
                        }
                    });
                }
            });
        } catch (Exception ignored) {
        }
    }

    private View emptyState() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(30), dp(50), dp(30), dp(50));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_book);
        icon.setColorFilter(color(R.color.outline));
        box.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));

        TextView t = new TextView(this);
        t.setText(getString(R.string.empty_title));
        t.setTextSize(17);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(color(R.color.onSurface));
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(12), 0, 0);
        box.addView(t);

        TextView h = new TextView(this);
        h.setText(getString(R.string.empty_hint));
        h.setTextSize(12.5f);
        h.setTextColor(color(R.color.text_dim));
        h.setGravity(Gravity.CENTER);
        h.setLineSpacing(dp(3), 1f);
        h.setPadding(0, dp(6), 0, 0);
        box.addView(h);
        return box;
    }

    private void confirmRemove(final Prefs.Entry e) {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.delete_confirm, e.name))
                .setPositiveButton(getString(R.string.delete), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        Prefs.removeRecent(MainActivity.this, e.uri);
                        Thumb.clear(MainActivity.this, e.uri);
                        refresh();
                    }
                })
                .setNegativeButton(getString(R.string.cancel), null)
                .show();
    }
}
