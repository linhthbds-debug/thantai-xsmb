package vn.thantai.xsmb;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    private WebView web;
    static final String WEB_URL = "https://raw.githubusercontent.com/linhthbds-debug/thantai-xsmb/main/app/src/main/assets/index.html";
    static final String MARK = "<!--thantai-web-->";
    private String current = "";

    private File cacheFile() { return new File(getFilesDir(), "web-index.html"); }

    private String loadHtml() {
        try {
            File f = cacheFile();
            if (f.exists()) {
                String c = readAll(new java.io.FileInputStream(f));
                if (c.contains(MARK) && c.length() > 20000) return c;
            }
        } catch (Exception e) { }
        try { return readAll(getAssets().open("index.html")); } catch (Exception e) { return "<p>Lỗi tải giao diện</p>"; }
    }

    private void show(String html) {
        current = html;
        web.loadDataWithBaseURL("file:///android_asset/", html, "text/html", "UTF-8", null);
    }

    private void checkWebUpdate() { checkWebUpdate(0); }

    private void checkWebUpdate(final int cb) {
        new Thread(new Runnable() { public void run() {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(WEB_URL + "?t=" + System.currentTimeMillis()).openConnection();
                c.setConnectTimeout(10000); c.setReadTimeout(20000);
                c.setUseCaches(false);
                if (c.getResponseCode() != 200) { if (cb > 0) reply(cb, false, "http " + c.getResponseCode()); return; }
                final String html = readAll(c.getInputStream());
                if (!html.contains(MARK) || html.length() < 20000) { if (cb > 0) reply(cb, false, "bad"); return; }
                if (html.equals(current)) { if (cb > 0) reply(cb, true, "latest"); return; }
                FileOutputStream o = new FileOutputStream(cacheFile());
                o.write(html.getBytes("UTF-8")); o.close();
                runOnUiThread(new Runnable() { public void run() { show(html); } });
            } catch (Exception e) { if (cb > 0) reply(cb, false, String.valueOf(e.getMessage())); }
        } }).start();
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.parseColor("#A00D24"));
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if ("file".equals(u.getScheme()) || "about".equals(u.getScheme())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { }
                return true;
            }
        });
        setContentView(web);
        show(loadHtml());
        checkWebUpdate();
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }

    private void reply(final int id, final boolean ok, final String text) {
        final String js = "window.__nf&&window.__nf(" + id + "," + ok + "," + JSONObject.quote(text) + ")";
        runOnUiThread(new Runnable() { public void run() { web.evaluateJavascript(js, null); } });
    }

    class Bridge {
        @JavascriptInterface
        public void checkUpdate(int cb) { checkWebUpdate(cb); }

        @JavascriptInterface
        public String versionName() {
            try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
        }

        @JavascriptInterface
        public int versionCode() {
            try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode; } catch (Exception e) { return 0; }
        }

        @JavascriptInterface
        public String readAsset(String name) {
            try { return readAll(getAssets().open(name)); } catch (Exception e) { return ""; }
        }

        @JavascriptInterface
        public void httpGet(final int id, final String url) {
            new Thread(new Runnable() {
                public void run() {
                    try {
                        String u = url;
                        for (int hop = 0; hop < 5; hop++) {
                            HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
                            c.setConnectTimeout(15000);
                            c.setReadTimeout(30000);
                            c.setInstanceFollowRedirects(false);
                            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
                            c.setRequestProperty("Accept-Language", "vi-VN,vi;q=0.9");
                            int code = c.getResponseCode();
                            if (code >= 300 && code < 400 && c.getHeaderField("Location") != null) {
                                u = new URL(new URL(u), c.getHeaderField("Location")).toString();
                                continue;
                            }
                            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
                            ByteArrayOutputStream out = new ByteArrayOutputStream();
                            byte[] buf = new byte[16384];
                            int n;
                            while (in != null && (n = in.read(buf)) > 0) out.write(buf, 0, n);
                            String cs = "UTF-8";
                            String ct = c.getContentType();
                            if (ct != null) {
                                Matcher m = Pattern.compile("charset=([\\w-]+)", Pattern.CASE_INSENSITIVE).matcher(ct);
                                if (m.find()) cs = m.group(1);
                            }
                            String body;
                            try { body = new String(out.toByteArray(), Charset.forName(cs)); } catch (Exception e) { body = new String(out.toByteArray(), "UTF-8"); }
                            reply(id, code < 400, body);
                            return;
                        }
                        reply(id, false, "Quá nhiều chuyển hướng");
                    } catch (Exception e) {
                        reply(id, false, String.valueOf(e.getMessage()));
                    }
                }
            }).start();
        }
    }
}
