package com.tawfik.pdfreader;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Local store: the library shelf (recent files) and the last page read in each one. */
public class Prefs {

    private static final String FILE = "pdfreader";
    private static final String KEY_RECENTS = "recents";
    private static final String KEY_PREFIX_PAGE = "page_";
    private static final int MAX_RECENTS = 30;

    public static class Entry {
        public String uri = "";
        public String name = "";
        public int page = 0;        // 1-based page number, 0 = not opened yet
        public int totalPages = 0;  // 0 = unknown
        public long size = 0L;      // bytes, 0 = unknown
        public long ts = 0L;
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static List<Entry> getRecents(Context c) {
        List<Entry> out = new ArrayList<Entry>();
        String raw = sp(c).getString(KEY_RECENTS, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Entry e = new Entry();
                e.uri = o.optString("uri", "");
                e.name = o.optString("name", "");
                e.page = o.optInt("page", 0);
                e.totalPages = o.optInt("totalPages", 0);
                e.size = o.optLong("size", 0L);
                e.ts = o.optLong("ts", 0L);
                if (e.uri.length() > 0) out.add(e);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void touchRecent(Context c, String uri, String name, int page, int totalPages, long size) {
        if (uri == null || uri.length() == 0) return;
        List<Entry> list = getRecents(c);
        List<Entry> next = new ArrayList<Entry>();
        Entry found = null;
        for (Entry e : list) {
            if (e.uri.equals(uri)) {
                found = e;
            } else {
                next.add(e);
            }
        }
        if (found == null) {
            found = new Entry();
            found.uri = uri;
        }
        if (name != null && name.length() > 0) found.name = name;
        if (found.name == null || found.name.length() == 0) found.name = "PDF";
        if (page > 0) found.page = page;
        if (totalPages > 0) found.totalPages = totalPages;
        if (size > 0) found.size = size;
        found.ts = System.currentTimeMillis();
        next.add(0, found);
        while (next.size() > MAX_RECENTS) next.remove(next.size() - 1);
        save(c, next);
    }

    public static void removeRecent(Context c, String uri) {
        List<Entry> list = getRecents(c);
        List<Entry> next = new ArrayList<Entry>();
        for (Entry e : list) {
            if (!e.uri.equals(uri)) next.add(e);
        }
        save(c, next);
        sp(c).edit().remove(KEY_PREFIX_PAGE + uri.hashCode()).apply();
    }

    public static int lastPage(Context c, String uri) {
        if (uri == null) return 0;
        return sp(c).getInt(KEY_PREFIX_PAGE + uri.hashCode(), 0);
    }

    public static void savePage(Context c, String uri, int page) {
        if (uri == null || page <= 0) return;
        sp(c).edit().putInt(KEY_PREFIX_PAGE + uri.hashCode(), page).apply();
    }

    private static void save(Context c, List<Entry> list) {
        JSONArray arr = new JSONArray();
        for (Entry e : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("uri", e.uri);
                o.put("name", e.name);
                o.put("page", e.page);
                o.put("totalPages", e.totalPages);
                o.put("size", e.size);
                o.put("ts", e.ts);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        sp(c).edit().putString(KEY_RECENTS, arr.toString()).apply();
    }
}
