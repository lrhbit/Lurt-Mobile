package com.lurt.mobile;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.net.URLEncoder;
import java.util.ArrayList;

/**
 * Lurt for a phone: one window, a bar at the top, a page underneath.
 *
 * The chrome is itself a web page (assets/ui), so it is the same interface the desktop build
 * draws, and the browser underneath it is the platform's WebView. Everything the chrome asks
 * for arrives as JSON on {@link Bridge}; everything it is told goes back as JSON into
 * {@code Lurt.on}.
 */
public class MainActivity extends Activity {
    private static final String UI = "file:///android_asset/ui/index.html";
    private static final String START = "file:///android_asset/ui/start.html";

    private FrameLayout root;
    private WebView ui;
    private final ArrayList<Tab> tabs = new ArrayList<>();
    private Tab active;
    private int nextId = 1;
    private int chromePx = 0;
    private boolean sheet = false;

    private Store store;
    private Blocker blocker;
    private Scripts scripts;
    private final Handler main = new Handler(Looper.getMainLooper());
    private String bg = "";

    static final class Tab {
        int id;
        WebView view;
        String url = "";
        String title = "";
        boolean start = true;
        int blocked = 0;
        final ArrayList<String> hits = new ArrayList<>();
    }

    // ---- lifecycle ----------------------------------------------------------------

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        blocker = new Blocker(this);
        scripts = new Scripts(this);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) WebView.setWebContentsDebuggingEnabled(false);

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#080a0e"));
        setContentView(root);

        // The first page goes in first, so the chrome can be laid over it.
        openTab(START, true);

        ui = new WebView(this);
        ui.setBackgroundColor(Color.TRANSPARENT);
        ui.setVerticalScrollBarEnabled(false);
        ui.setHorizontalScrollBarEnabled(false);
        WebSettings us = ui.getSettings();
        us.setJavaScriptEnabled(true);
        us.setDomStorageEnabled(true);
        us.setSupportZoom(false);
        us.setAllowFileAccess(true);
        us.setAllowContentAccess(true);
        us.setCacheMode(WebSettings.LOAD_DEFAULT);
        ui.addJavascriptInterface(new Bridge(0), "LurtBridge");
        root.addView(ui, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(96), Gravity.TOP));
        ui.loadUrl(UI);

        applyStatusBar();
        fetchBackground();

        Intent i = getIntent();
        if (i != null && i.getData() != null) openTab(i.getData().toString(), false);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null && intent.getData() != null) navigate(intent.getData().toString());
    }

    @Override
    public void onBackPressed() {
        if (sheet) {
            closeSheet();
            return;
        }
        if (active != null && active.view.canGoBack()) {
            active.view.goBack();
            return;
        }
        if (tabs.size() > 1) {
            closeTab(active.id);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        for (Tab t : tabs) {
            t.view.destroy();
        }
        if (ui != null) ui.destroy();
        super.onDestroy();
    }

    // ---- tabs ---------------------------------------------------------------------

    private Tab byId(int id) {
        for (Tab t : tabs) {
            if (t.id == id) return t;
        }
        return null;
    }

    @SuppressLint("SetJavaScriptEnabled")
    private Tab openTab(String url, boolean activate) {
        Tab t = new Tab();
        t.id = nextId++;
        t.start = url == null || START.equals(url);
        t.url = t.start ? "" : url;

        WebView v = new WebView(this);
        v.setBackgroundColor(Color.WHITE);
        v.setVerticalScrollBarEnabled(true);
        WebSettings s = v.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setLoadsImagesAutomatically(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setUserAgentString(s.getUserAgentString() + " Lurt/1.0");
        s.setTextZoom(100);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(v, true);

        v.addJavascriptInterface(new Bridge(t.id), "LurtBridge");
        v.setWebViewClient(new Page(t));
        v.setWebChromeClient(new Chrome(t));
        v.setDownloadListener(new Downloads());

        t.view = v;
        tabs.add(t);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        root.addView(v, 0, lp);
        if (activate) activate(t);
        else v.setVisibility(View.GONE);

        v.loadUrl(t.start ? START : url);
        sendState();
        return t;
    }

    private void activate(Tab t) {
        active = t;
        for (Tab x : tabs) x.view.setVisibility(x == t ? View.VISIBLE : View.GONE);
        if (sheet) closeSheet();
        sendState();
    }

    private void closeTab(int id) {
        Tab t = byId(id);
        if (t == null) return;
        tabs.remove(t);
        root.removeView(t.view);
        t.view.destroy();
        if (tabs.isEmpty()) {
            openTab(START, true);
            return;
        }
        if (active == t) activate(tabs.get(tabs.size() - 1));
        else sendState();
    }

    // ---- navigation ---------------------------------------------------------------

    private String searchUrl(String q) {
        String engine = store.text("search", "bing");
        String e;
        try {
            e = URLEncoder.encode(q, "UTF-8");
        } catch (Exception ex) {
            e = q;
        }
        switch (engine) {
            case "google":
                return "https://www.google.com/search?q=" + e;
            case "baidu":
                return "https://www.baidu.com/s?wd=" + e;
            case "ddg":
                return "https://duckduckgo.com/?q=" + e;
            case "sogou":
                return "https://www.sogou.com/web?query=" + e;
            default:
                return "https://www.bing.com/search?q=" + e;
        }
    }

    /** A typed line: an address if it looks like one, a search if it does not. */
    static boolean looksLikeAddress(String q) {
        if (q.isEmpty() || q.indexOf(' ') >= 0) return false;
        if (q.contains("://")) return true;
        return q.matches("[\\w-]+(\\.[\\w-]+)*\\.[a-zA-Z]{2,}(:\\d+)?(/.*)?") || q.startsWith("localhost");
    }

    private void navigate(String url) {
        if (url == null) return;
        String u = url.trim();
        if (u.isEmpty()) return;
        if (!looksLikeAddress(u) && !u.contains("://")) u = searchUrl(u);
        else if (!u.contains("://")) u = "https://" + u;
        if (active == null) openTab(u, true);
        else {
            active.start = false;
            active.view.loadUrl(u);
        }
        sendState();
    }

    // ---- what the chrome is told ---------------------------------------------------

    private void sendState() {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "state");
            JSONArray arr = new JSONArray();
            for (Tab t : tabs) {
                JSONObject j = new JSONObject();
                j.put("id", t.id);
                j.put("title", t.start ? "新标签页" : (t.title.isEmpty() ? Blocker.site(t.url) : t.title));
                j.put("url", t.url);
                j.put("start", t.start);
                j.put("blocked", t.blocked);
                arr.put(j);
            }
            o.put("tabs", arr);
            if (active != null) {
                o.put("active", active.id);
                o.put("back", active.view.canGoBack());
                o.put("fwd", active.view.canGoForward());
                o.put("start", active.start);
                o.put("blocked", active.blocked);
                o.put("star", !active.url.isEmpty() && store.starred(active.url));
                o.put("title", active.title);
            }
            o.put("sheet", sheet);
            toUi(o.toString());
        } catch (JSONException ignored) {
        }
    }

    private void sendSettings() {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "settings");
            o.put("s", store.settings());
            o.put("bg", bg);
            o.put("scripts", scripts.count());
            o.put("blocklist", blocker.ready());
            o.put("dir", scripts.dir().getAbsolutePath());
            toUi(o.toString());
        } catch (JSONException ignored) {
        }
    }

    private void toast(String text) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "toast");
            o.put("text", text);
            toUi(o.toString());
        } catch (JSONException ignored) {
        }
    }

    private void sendPanel(String kind) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "panel");
            o.put("p", kind);
            if ("bookmarks".equals(kind)) o.put("items", store.bookmarks());
            else if ("history".equals(kind)) o.put("items", store.history());
            else if ("downloads".equals(kind)) o.put("items", store.downloads());
            else if ("scripts".equals(kind)) {
                JSONArray a = new JSONArray();
                for (Scripts.Script s : scripts.all()) {
                    JSONObject j = new JSONObject();
                    j.put("n", s.name);
                    j.put("v", s.version);
                    j.put("m", s.matches.isEmpty() ? "" : s.matches.get(0));
                    a.put(j);
                }
                o.put("items", a);
                o.put("dir", scripts.dir().getAbsolutePath());
            } else if ("shield".equals(kind)) {
                String url = active == null ? "" : active.url;
                o.put("site", Blocker.site(url));
                o.put("blocked", active == null ? 0 : active.blocked);
                JSONArray a = new JSONArray();
                if (active != null) for (String h : active.hits) a.put(h);
                o.put("items", a);
                o.put("on", store.flag("adblock", true));
            }
            toUi(o.toString());
        } catch (JSONException ignored) {
        }
    }

    private void toUi(String json) {
        if (ui == null) return;
        ui.evaluateJavascript("window.Lurt&&Lurt.on(" + json + ")", null);
    }

    private void toPage(Tab t, String json) {
        if (t == null || t.view == null) return;
        t.view.evaluateJavascript("window.LurtPage&&LurtPage.on(" + json + ")", null);
    }

    private void setChrome(int px) {
        if (px <= 0) return;
        chromePx = px;
        ViewGroup.LayoutParams lp = ui.getLayoutParams();
        lp.height = px;
        ui.setLayoutParams(lp);
    }

    private void openSheet(String kind) {
        sheet = true;
        ViewGroup.LayoutParams lp = ui.getLayoutParams();
        lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
        ui.setLayoutParams(lp);
        sendPanel(kind);
        sendState();
    }

    private void closeSheet() {
        sheet = false;
        ViewGroup.LayoutParams lp = ui.getLayoutParams();
        lp.height = chromePx > 0 ? chromePx : dp(96);
        ui.setLayoutParams(lp);
        sendState();
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private void applyStatusBar() {
        boolean dark = !"light".equals(store.text("theme", "dark"));
        Window w = getWindow();
        w.setStatusBarColor(Color.parseColor(dark ? "#080a0e" : "#e8ecf2"));
        w.setNavigationBarColor(Color.parseColor(dark ? "#080a0e" : "#e8ecf2"));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            View d = w.getDecorView();
            int f = d.getSystemUiVisibility();
            if (dark) f &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            d.setSystemUiVisibility(f);
        }
    }

    // ---- the start page's picture --------------------------------------------------

    /** Bing's picture of the day, fetched off the main thread; the address alone is passed on. */
    private void fetchBackground() {
        new Thread(() -> {
            String url = "";
            try {
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
                        "https://www.bing.com/HPImageArchive.aspx?format=js&idx=0&n=1&mkt=zh-CN").openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                c.setRequestProperty("User-Agent", "Mozilla/5.0");
                java.io.InputStream in = c.getInputStream();
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                in.close();
                JSONObject o = new JSONObject(bo.toString("UTF-8"));
                JSONArray images = o.optJSONArray("images");
                if (images != null && images.length() > 0) {
                    String u = images.optJSONObject(0).optString("urlbase");
                    if (!u.isEmpty()) {
                        url = "https://www.bing.com" + u + "_1920x1080.jpg";
                    }
                }
            } catch (Exception ignored) {
            }
            final String found = url;
            if (found.isEmpty()) return;
            main.post(() -> {
                bg = found;
                JSONObject o = new JSONObject();
                try {
                    o.put("t", "bg");
                    o.put("url", found);
                } catch (JSONException ignored) {
                }
                toUi(o.toString());
                if (active != null) toPage(active, o.toString());
            });
        }).start();
    }

    // ---- the bridge ----------------------------------------------------------------

    /** One object per view: the chrome posts as 0, a page posts as its tab. */
    final class Bridge {
        private final int tab;

        Bridge(int tab) {
            this.tab = tab;
        }

        @JavascriptInterface
        public void post(String json) {
            main.post(() -> onMessage(tab, json));
        }
    }

    private void onMessage(int tab, String json) {
        try {
            JSONObject m = new JSONObject(json == null ? "{}" : json);
            String t = m.optString("t");
            switch (t) {
                case "ready":
                    sendState();
                    sendSettings();
                    break;
                case "chrome":
                    setChrome((int) Math.round(m.optDouble("h", 0) * m.optDouble("d", 1)));
                    break;
                case "nav":
                    navigate(m.optString("u"));
                    break;
                case "search":
                    navigate(searchUrl(m.optString("q")));
                    break;
                case "back":
                    if (active != null && active.view.canGoBack()) active.view.goBack();
                    break;
                case "fwd":
                    if (active != null && active.view.canGoForward()) active.view.goForward();
                    break;
                case "reload":
                    if (active != null) active.view.reload();
                    break;
                case "stop":
                    if (active != null) active.view.stopLoading();
                    break;
                case "newTab":
                    openTab(START, true);
                    break;
                case "tab":
                    {
                        Tab x = byId(m.optInt("id", 0));
                        if (x != null) activate(x);
                        break;
                    }
                case "tabClose":
                    closeTab(m.optInt("id", 0));
                    break;
                case "star":
                    if (active != null && !active.url.isEmpty()) {
                        boolean on = store.toggleBookmark(active.url, active.title);
                        toast(on ? "已收藏" : "已取消收藏");
                        sendState();
                    }
                    break;
                case "panel":
                    openSheet(m.optString("p"));
                    break;
                case "close":
                    closeSheet();
                    break;
                case "bmDel":
                    store.removeBookmark(m.optString("u"));
                    sendPanel("bookmarks");
                    break;
                case "histClear":
                    store.clearHistory();
                    sendPanel("history");
                    toast("历史记录已清空");
                    break;
                case "dlClear":
                    store.clearDownloads();
                    sendPanel("downloads");
                    break;
                case "obey":
                    // "把这一页也这样处理" is not offered yet; the message is harmless.
                    break;
                case "set":
                    store.set(m.optString("k"), m.opt("v"));
                    applyStatusBar();
                    sendSettings();
                    for (Tab x : tabs) {
                        if (!x.start) x.view.reload();
                    }
                    break;
                case "startReady":
                    {
                        Tab x = byId(tab);
                        if (x != null) {
                            JSONObject o = new JSONObject();
                            o.put("t", "start");
                            o.put("theme", store.text("theme", "dark"));
                            o.put("tiles", new JSONArray(store.text("tiles", "[]")));
                            o.put("bg", bg);
                            o.put("engine", store.text("search", "bing"));
                            toPage(x, o.toString());
                        }
                        break;
                    }
                case "toast":
                    toast(m.optString("text"));
                    break;
                default:
                    break;
            }
        } catch (JSONException ignored) {
        }
    }

    // ---- page plumbing -------------------------------------------------------------

    final class Page extends WebViewClient {
        private final Tab tab;

        Page(Tab tab) {
            this.tab = tab;
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            Uri u = r.getUrl();
            String s = u == null ? "" : u.toString();
            if (s.startsWith("http://") || s.startsWith("https://") || s.startsWith("file:")) return false;
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, u));
            } catch (Exception ignored) {
            }
            return true;
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            // The page itself is never blocked: only what it pulls in.
            if (r.isForMainFrame() || !store.flag("adblock", true)) return super.shouldInterceptRequest(v, r);
            String url = r.getUrl().toString();
            if (!blocker.hit(url)) return super.shouldInterceptRequest(v, r);
            tab.blocked += 1;
            String h = Blocker.host(url);
            if (!h.isEmpty() && tab.hits.size() < 20 && !tab.hits.contains(h)) tab.hits.add(h);
            if (tab == active) main.post(MainActivity.this::sendState);
            return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
        }

        @Override
        public void onPageStarted(WebView v, String url, android.graphics.Bitmap icon) {
            tab.start = START.equals(url);
            tab.url = tab.start ? "" : url;
            tab.blocked = 0;
            tab.hits.clear();
            if (tab == active) sendState();
            if (url != null && !tab.start && store.flag("scripts", true)) {
                String js = scripts.injection(url, "start");
                if (!js.isEmpty()) v.evaluateJavascript(js, null);
            }
        }

        @Override
        public void onPageFinished(WebView v, String url) {
            tab.url = START.equals(url) ? "" : url;
            tab.start = START.equals(url);
            if (tab.title.isEmpty() || !tab.start) tab.title = v.getTitle() == null ? "" : v.getTitle();
            if (!tab.start) store.remember(url, tab.title);
            if (!tab.start && store.flag("scripts", true)) {
                String js = scripts.injection(url, "end");
                if (!js.isEmpty()) v.evaluateJavascript(js, null);
            }
            if (tab == active) sendState();
            if (tab.start) {
                JSONObject o = new JSONObject();
                try {
                    o.put("t", "start");
                    o.put("theme", store.text("theme", "dark"));
                    o.put("tiles", new JSONArray(store.text("tiles", "[]")));
                    o.put("bg", bg);
                    o.put("engine", store.text("search", "bing"));
                } catch (JSONException ignored) {
                }
                toPage(tab, o.toString());
            }
        }
    }

    final class Chrome extends WebChromeClient {
        private final Tab tab;

        Chrome(Tab tab) {
            this.tab = tab;
        }

        @Override
        public void onReceivedTitle(WebView v, String title) {
            if (title != null && !title.isEmpty()) {
                tab.title = title;
                if (tab == active) sendState();
            }
        }

        @Override
        public void onProgressChanged(WebView v, int p) {
            if (tab != active) return;
            try {
                JSONObject o = new JSONObject();
                o.put("t", "progress");
                o.put("n", p);
                toUi(o.toString());
            } catch (JSONException ignored) {
            }
        }
    }

    final class Downloads implements DownloadListener {
        @Override
        public void onDownloadStart(String url, String ua, String cd, String mime, long len) {
            try {
                String name = android.webkit.URLUtil.guessFileName(url, cd, mime);
                DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
                r.setMimeType(mime);
                r.addRequestHeader("User-Agent", ua);
                r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                r.setDestinationInExternalFilesDir(MainActivity.this, Environment.DIRECTORY_DOWNLOADS, name);
                DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
                if (dm != null) dm.enqueue(r);
                store.download(name, url, "下载/" + name);
                toast("开始下载：" + name);
            } catch (Exception e) {
                Toast.makeText(MainActivity.this, "下载失败", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
