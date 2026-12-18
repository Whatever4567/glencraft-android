package com.glencraft.full;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

public class MainActivity extends Activity implements View.OnClickListener, DialogInterface.OnClickListener {
    private static final int REQ_PICK_ZIP = 4101;

    private WebView web;
    private FrameLayout root;
    private LocalAssetServer server;
    private File updatesRoot;
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        updatesRoot = new File(getFilesDir(), "updates");
        updatesRoot.mkdirs();

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        web.setWebViewClient(new LocalClient(this));
        web.setWebChromeClient(new LocalChrome(this));
        root.addView(web, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(makeUpdatePill(), pillParams());
        setContentView(root);
        hideSystemBars();

        final AssetManager am = getAssets();
        try {
            server = new LocalAssetServer(new BundledAssets(am), new File(updatesRoot, "active"));
            server.start();
            web.loadUrl(server.baseUrl());
        } catch (IOException e) {
            Toast.makeText(this, "Could not start Glencraft: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** Keep the game's own pages inside the app; send outside links (e.g. the DS emulator CDN, other sites) to the browser/system. */
    private boolean handleUrl(String url) {
        if (url == null) return false;
        if (server != null && (url.startsWith("http://127.0.0.1:") || url.startsWith("http://localhost:"))) return false;
        if (url.startsWith("blob:") || url.startsWith("data:") || url.startsWith("about:")) return false;
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) {}
        return true;
    }

    private int dp(float v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    private TextView makeUpdatePill() {
        TextView t = new TextView(this);
        t.setText("UPD");
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        t.setGravity(Gravity.CENTER);
        t.setAlpha(0.45f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xAA101418);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), 0x66E6B649);
        t.setBackground(bg);
        t.setContentDescription("Update Glencraft");
        t.setOnClickListener(this);
        return t;
    }

    private FrameLayout.LayoutParams pillParams() {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(40), dp(24));
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.leftMargin = dp(150); // sits right of centre, away from the corner controls
        lp.topMargin = dp(4);
        return lp;
    }

    private void showUpdateMenu() {
        final boolean active = UpdatePack.hasActiveUpdate(updatesRoot);
        menuItems = active
                ? new String[]{"Install Update (.zip)", "Reset to Built-In", "Reload Game"}
                : new String[]{"Install Update (.zip)", "Reload Game"};
        final String[] items = active
                ? new String[]{"Install Update (.zip)", "Reset to Built-In", "Reload Game"}
                : new String[]{"Install Update (.zip)", "Reload Game"};
        new AlertDialog.Builder(this)
                .setTitle(active ? "Glencraft Update (update pack active)" : "Glencraft Update")
                .setItems(items, this)
                .setNegativeButton("Cancel", null)
                .show();
        hideSystemBars();
    }

    private void pickZip() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream", "*/*"});
        try { startActivityForResult(i, REQ_PICK_ZIP); }
        catch (Exception e) { Toast.makeText(this, "No file picker found on this phone", Toast.LENGTH_LONG).show(); }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK_ZIP || res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        Toast.makeText(this, "Installing update...", Toast.LENGTH_SHORT).show();
        new Thread(new InstallTask(this, uri), "glencraft-update").start();
    }

    private void reload() {
        if (web == null || server == null) return;
        web.clearCache(true);
        web.loadUrl(server.baseUrl() + "?upd=" + System.currentTimeMillis());
    }

    private void hideSystemBars() {
        View d = getWindow().getDecorView();
        d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
    }

    @Override
    public void onBackPressed() {
        if (customView != null) { web.evaluateJavascript("document.webkitExitFullscreen && document.webkitExitFullscreen()", null); return; }
        if (web != null && web.canGoBack()) { web.goBack(); return; }
        super.onBackPressed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
        hideSystemBars();
    }

    @Override
    protected void onPause() {
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (server != null) server.stop();
        if (web != null) { root.removeView(web); web.destroy(); }
        super.onDestroy();
    }

    private String[] menuItems;

    @Override
    public void onClick(View v) { showUpdateMenu(); }

    @Override
    public void onClick(DialogInterface d, int which) {
        String pick = menuItems[which];
        if (pick.startsWith("Install")) pickZip();
        else if (pick.startsWith("Reset")) {
            UpdatePack.reset(updatesRoot);
            Toast.makeText(this, "Back to built-in Glencraft. Reloading...", Toast.LENGTH_SHORT).show();
            reload();
        } else reload();
    }

    static final class LocalClient extends WebViewClient {
        private final MainActivity a;
        LocalClient(MainActivity a) { this.a = a; }
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, String url) { return a.handleUrl(url); }
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) { return a.handleUrl(req.getUrl().toString()); }
    }

    static final class LocalChrome extends WebChromeClient {
        private final MainActivity a;
        LocalChrome(MainActivity a) { this.a = a; }
        @Override
        public boolean onConsoleMessage(ConsoleMessage m) { return true; }
        @Override
        public void onShowCustomView(View view, CustomViewCallback cb) {
            if (a.customView != null) { cb.onCustomViewHidden(); return; }
            a.customView = view; a.customCallback = cb;
            a.root.addView(view, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            a.web.setVisibility(View.GONE);
        }
        @Override
        public void onHideCustomView() { a.hideCustom(); }
    }

    void hideCustom() {
        if (customView == null) return;
        root.removeView(customView);
        customView = null;
        web.setVisibility(View.VISIBLE);
        if (customCallback != null) customCallback.onCustomViewHidden();
        customCallback = null;
        hideSystemBars();
    }

    static final class BundledAssets implements LocalAssetServer.AssetSource {
        private final AssetManager am;
        BundledAssets(AssetManager am) { this.am = am; }
        public InputStream open(String path) throws IOException { return am.open("www/" + path, AssetManager.ACCESS_STREAMING); }
        public long length(String path) {
            AssetFileDescriptor fd = null;
            try { fd = am.openFd("www/" + path); return fd.getLength(); }
            catch (IOException e) { return -1; }
            finally { if (fd != null) try { fd.close(); } catch (IOException ignored) {} }
        }
    }

    static final class InstallTask implements Runnable {
        private final MainActivity a; private final Uri uri;
        InstallTask(MainActivity a, Uri uri) { this.a = a; this.uri = uri; }
        public void run() {
            String msg; boolean ok = false; InputStream in = null;
            try {
                in = a.getContentResolver().openInputStream(uri);
                UpdatePack.install(in, a.updatesRoot);
                ok = true;
                msg = "Update installed! Reloading Glencraft...";
            } catch (Exception e) {
                msg = "Update failed: " + e.getMessage();
            } finally {
                if (in != null) try { in.close(); } catch (IOException ignored) {}
            }
            a.runOnUiThread(new FinishTask(a, msg, ok));
        }
    }

    static final class FinishTask implements Runnable {
        private final MainActivity a; private final String msg; private final boolean ok;
        FinishTask(MainActivity a, String msg, boolean ok) { this.a = a; this.msg = msg; this.ok = ok; }
        public void run() {
            Toast.makeText(a, msg, Toast.LENGTH_LONG).show();
            if (ok) a.reload();
        }
    }
}
