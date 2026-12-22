package com.lurt.mobile;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Everything the browser remembers: settings, bookmarks, history, downloads. */
final class Store {
    private final SharedPreferences p;
    /** Parsed once and kept: the block list asks for settings on every request. */
    private JSONObject cache;

    Store(Context c) {
        p = c.getSharedPreferences("lurt", Context.MODE_PRIVATE);
    }

    // ---- settings -----------------------------------------------------------------

    /** Settings as stored, with the defaults filled in. */
    JSONObject settings() {
        if (cache != null) return cache;
        JSONObject s = obj("settings");
        put(s, "theme", "dark");
        put(s, "search", "bing");
        put(s, "adblock", true);
        put(s, "scripts", true);
        put(s, "reader", false);
        if (!s.has("tiles")) {
            try {
                s.put("tiles", defaultTiles());
            } catch (JSONException ignored) {
            }
        }
        cache = s;
        return s;
    }

    private static void put(JSONObject o, String k, Object v) {
        if (o.has(k)) return;
        try {
            o.put(k, v);
        } catch (JSONException ignored) {
        }
    }

    boolean flag(String k, boolean d) {
        return settings().optBoolean(k, d);
    }

    String text(String k, String d) {
        String v = settings().optString(k, d);
        return v.isEmpty() ? d : v;
    }

    void set(String k, Object v) {
        JSONObject s = settings();
        try {
            s.put(k, v);
        } catch (JSONException ignored) {
            return;
        }
        p.edit().putString("settings", s.toString()).apply();
    }

    private static String defaultTiles() {
        return "[{\"u\":\"https://www.doubao.com\",\"t\":\"豆包\"},"
                + "{\"u\":\"https://www.bilibili.com\",\"t\":\"哔哩哔哩\"},"
                + "{\"u\":\"https://www.zhihu.com\",\"t\":\"知乎\"},"
                + "{\"u\":\"https://www.taobao.com\",\"t\":\"淘宝\"},"
                + "{\"u\":\"https://github.com\",\"t\":\"GitHub\"},"
                + "{\"u\":\"https://www.bing.com\",\"t\":\"Bing\"},"
                + "{\"u\":\"https://music.163.com\",\"t\":\"网易云\"},"
                + "{\"u\":\"https://weibo.com\",\"t\":\"微博\"}]";
    }

    // ---- bookmarks ----------------------------------------------------------------

    JSONArray bookmarks() {
        return arr("bookmarks");
    }

    boolean starred(String url) {
        JSONArray a = bookmarks();
        for (int i = 0; i < a.length(); i++) {
            if (url.equals(a.optJSONObject(i).optString("u"))) return true;
        }
        return false;
    }

    /** Adds or removes a bookmark; true when it is now there. */
    boolean toggleBookmark(String url, String title) {
        JSONArray a = bookmarks();
        for (int i = 0; i < a.length(); i++) {
            if (url.equals(a.optJSONObject(i).optString("u"))) {
                a.remove(i);
                save("bookmarks", a);
                return false;
            }
        }
        JSONObject b = new JSONObject();
        try {
            b.put("u", url);
            b.put("t", title == null || title.isEmpty() ? url : title);
            b.put("ts", System.currentTimeMillis());
        } catch (JSONException ignored) {
        }
        JSONArray out = new JSONArray();
        out.put(b);
        for (int i = 0; i < a.length(); i++) out.put(a.opt(i));
        save("bookmarks", out);
        return true;
    }

    void removeBookmark(String url) {
        JSONArray a = bookmarks();
        JSONArray out = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (!url.equals(o.optString("u"))) out.put(o);
        }
        save("bookmarks", out);
    }

    // ---- history ------------------------------------------------------------------

    JSONArray history() {
        return arr("history");
    }

    void remember(String url, String title) {
        if (url == null || url.isEmpty() || url.startsWith("file:") || url.startsWith("about:")) return;
        JSONArray a = history();
        // One entry per address: the newest visit moves it to the top.
        JSONArray out = new JSONArray();
        JSONObject e = new JSONObject();
        try {
            e.put("u", url);
            e.put("t", title == null || title.isEmpty() ? url : title);
            e.put("ts", System.currentTimeMillis());
        } catch (JSONException ignored) {
        }
        out.put(e);
        int keep = 0;
        for (int i = 0; i < a.length() && keep < 400; i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && !url.equals(o.optString("u"))) {
                out.put(o);
                keep += 1;
            }
        }
        save("history", out);
    }

    void clearHistory() {
        save("history", new JSONArray());
    }

    // ---- downloads ----------------------------------------------------------------

    JSONArray downloads() {
        return arr("downloads");
    }

    void download(String name, String url, String file) {
        JSONArray a = downloads();
        JSONObject d = new JSONObject();
        try {
            d.put("n", name);
            d.put("u", url);
            d.put("f", file);
            d.put("ts", System.currentTimeMillis());
        } catch (JSONException ignored) {
        }
        JSONArray out = new JSONArray();
        out.put(d);
        for (int i = 0; i < a.length() && i < 199; i++) out.put(a.opt(i));
        save("downloads", out);
    }

    void clearDownloads() {
        save("downloads", new JSONArray());
    }

    // ---- plumbing -----------------------------------------------------------------

    private JSONArray arr(String k) {
        try {
            return new JSONArray(p.getString(k, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private JSONObject obj(String k) {
        try {
            return new JSONObject(p.getString(k, "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private void save(String k, JSONArray a) {
        p.edit().putString(k, a.toString()).apply();
    }
}
