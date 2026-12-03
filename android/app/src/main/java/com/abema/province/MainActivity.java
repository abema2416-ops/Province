package com.abema.province;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.webkit.WebViewAssetLoader;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

// The whole game is one HTML page; this activity shows it full screen and keeps the saves (localStorage).
// The page is served from the app's own files at https://appassets.androidplatform.net/assets/ — so the game can
// load the small neural network of the residents (JavaScript modules, WebAssembly, the weights) from the APK.
public class MainActivity extends Activity {
  private WebView web;

  static String mime(String path) {
    String p = path.toLowerCase();
    if (p.endsWith(".html")) return "text/html";
    if (p.endsWith(".js") || p.endsWith(".mjs")) return "text/javascript";
    if (p.endsWith(".wasm")) return "application/wasm";
    if (p.endsWith(".json")) return "application/json";
    if (p.endsWith(".png")) return "image/png";
    return "application/octet-stream";
  }

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    final Activity self = this;
    final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
        .addPathHandler("/assets/", new WebViewAssetLoader.PathHandler() {
          @Override public WebResourceResponse handle(String path) {
            try {
              InputStream in = self.getAssets().open(path);
              Map<String, String> h = new HashMap<>();
              h.put("Access-Control-Allow-Origin", "*");
              h.put("Cache-Control", "no-cache");
              return new WebResourceResponse(mime(path), mime(path).startsWith("text") ? "utf-8" : null, 200, "OK", h, in);
            } catch (Exception e) { return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", new HashMap<String, String>(), null); }
          }
        }).build();
    web = new WebView(this);
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true);
    s.setDatabaseEnabled(true);
    s.setMediaPlaybackRequiresUserGesture(false);
    s.setUseWideViewPort(true);
    s.setLoadWithOverviewMode(true);
    s.setTextZoom(100);
    web.setWebViewClient(new WebViewClient() {
      @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) { return loader.shouldInterceptRequest(r.getUrl()); }
      // the phone ran out of memory and closed the page: start the game again instead of closing the app
      @Override public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail d) {
        try { if (web != null) { ((android.view.ViewGroup) web.getParent()).removeView(web); web.destroy(); web = null; } } catch (Throwable t) { }
        self.recreate(); return true;
      }
    });
    web.setWebChromeClient(new WebChromeClient());
    try { web.addJavascriptInterface(new Brain(this, web), "AndroidBrain"); } catch (Throwable t) { }
    setContentView(web);
    hideBars();
    if (b == null || web.restoreState(b) == null) web.loadUrl("https://appassets.androidplatform.net/assets/index.html");
  }

  private void hideBars() {
    View d = getWindow().getDecorView();
    d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    if (Build.VERSION.SDK_INT >= 28) getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
  }

  @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) hideBars(); }
  @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); if (web != null) web.saveState(o); }
  @Override protected void onPause() { super.onPause(); if (web != null) { web.evaluateJavascript("try{saveGame()}catch(e){}", null); web.onPause(); } }
  @Override protected void onResume() { super.onResume(); if (web != null) web.onResume(); }

  // «Назад» closes the open window in the game (like Esc), not the game itself
  @Override public void onBackPressed() {
    if (web == null) return;
    web.evaluateJavascript("(function(){try{document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape'}));window.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape'}));}catch(e){}return 1})()", null);
  }
}
