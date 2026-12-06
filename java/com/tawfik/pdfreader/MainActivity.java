package com.tawfik.pdfreader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

public class MainActivity extends Activity {

    private LinearLayout listBox;
    private TextView emptyView;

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

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private int color(int id) {
        return getResources().getColor(id);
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
        // Back returns to that app instead of our home screen.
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

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(22), dp(18), dp(22), dp(10));
        root.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText(getString(R.string.app_name));
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(color(R.color.primary));
        header.addView(title);

        TextView tagline = new TextView(this);
        tagline.setText(getString(R.string.tagline));
        tagline.setTextSize(13);
        tagline.setTextColor(color(R.color.text_dim));
        tagline.setPadding(0, dp(4), 0, 0);
        header.addView(tagline);

        // Open button
        TextView open = new TextView(this);
        open.setText("\uff0b   " + getString(R.string.open_file));
        open.setTextSize(18);
        open.setTypeface(Typeface.DEFAULT_BOLD);
        open.setTextColor(0xFFFFFFFF);
        open.setGravity(Gravity.CENTER);
        open.setPadding(dp(16), dp(26), dp(16), dp(26));
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setColor(color(R.color.primary));
        btnBg.setCornerRadius(dp(20));
        open.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), btnBg, null));
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickFile();
            }
        });
        LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        openLp.setMargins(dp(22), dp(10), dp(22), dp(14));
        root.addView(open, openLp);

        // Section title
        TextView section = new TextView(this);
        section.setText(getString(R.string.recents));
        section.setTextSize(12);
        section.setTypeface(Typeface.DEFAULT_BOLD);
        section.setTextColor(color(R.color.text_dim));
        section.setPadding(dp(26), dp(6), dp(26), dp(6));
        root.addView(section);

        // List
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(scroll, scrollLp);

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(0, dp(4), 0, dp(18));
        scroll.addView(listBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        emptyView = new TextView(this);
        emptyView.setText(getString(R.string.empty_hint));
        emptyView.setTextSize(13);
        emptyView.setTextColor(color(R.color.text_dim));
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(dp(34), dp(30), dp(34), dp(30));
        emptyView.setLineSpacing(dp(3), 1f);

        TextView tip = new TextView(this);
        tip.setText(getString(R.string.tip));
        tip.setTextSize(11);
        tip.setTextColor(color(R.color.text_dim));
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(dp(24), dp(6), dp(24), dp(14));
        root.addView(tip);

        return root;
    }

    private void refresh() {
        if (listBox == null) return;
        listBox.removeAllViews();
        List<Prefs.Entry> recents = Prefs.getRecents(this);
        if (recents.isEmpty()) {
            listBox.addView(emptyView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return;
        }
        for (Prefs.Entry e : recents) {
            listBox.addView(row(e));
        }
    }

    private View row(final Prefs.Entry e) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color(R.color.surface));
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), color(R.color.stroke));
        row.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(18), dp(5), dp(18), dp(5));
        row.setLayoutParams(lp);

        TextView icon = new TextView(this);
        icon.setText("PDF");
        icon.setTextSize(10);
        icon.setTypeface(Typeface.DEFAULT_BOLD);
        icon.setTextColor(0xFFFFFFFF);
        icon.setGravity(Gravity.CENTER);
        GradientDrawable iconBg = new GradientDrawable();
        iconBg.setColor(color(R.color.accent));
        iconBg.setCornerRadius(dp(10));
        icon.setBackground(iconBg);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(42), dp(46));
        iconLp.setMarginEnd(dp(12));
        row.addView(icon, iconLp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this);
        name.setText(e.name);
        name.setTextSize(15);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextColor(color(R.color.text));
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(name);

        TextView sub = new TextView(this);
        sub.setText(e.page > 0 ? getString(R.string.resume_at, e.page) : getString(R.string.not_opened));
        sub.setTextSize(12);
        sub.setTextColor(color(R.color.text_dim));
        sub.setPadding(0, dp(3), 0, 0);
        texts.addView(sub);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView del = new TextView(this);
        del.setText("\u2715");
        del.setTextSize(15);
        del.setTextColor(color(R.color.text_dim));
        del.setGravity(Gravity.CENTER);
        del.setPadding(dp(10), dp(10), dp(10), dp(10));
        row.addView(del);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openReader(Uri.parse(e.uri), e.name);
            }
        });
        row.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                confirmRemove(e);
                return true;
            }
        });
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmRemove(e);
            }
        });
        return row;
    }

    private void confirmRemove(final Prefs.Entry e) {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.delete_confirm, e.name))
                .setPositiveButton(getString(R.string.delete), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        Prefs.removeRecent(MainActivity.this, e.uri);
                        refresh();
                    }
                })
                .setNegativeButton(getString(R.string.cancel), null)
                .show();
    }
}
