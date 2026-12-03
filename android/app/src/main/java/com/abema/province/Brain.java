package com.abema.province;

import android.app.Activity;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

// The bridge between the game (JavaScript) and the residents' neural network (llama.cpp, C++).
// window.AndroidBrain in the page: status(), prepare(), ask(id, messagesJson). Answers come back piece by piece.
public class Brain {
  static { try { System.loadLibrary("brain"); } catch (Throwable t) { } }
  static native boolean nLoad(String path, int threads);
  static native String nGenerate(String[] roles, String[] contents, int maxTokens, float temp, Object cb);

  static final String ASSET = "brain/model.gguf";
  private final Activity act; private final WebView web;
  private final ExecutorService ex = Executors.newSingleThreadExecutor();
  private volatile String status = "none";

  Brain(Activity a, WebView w) { act = a; web = w; }

  private void js(final String code) { act.runOnUiThread(new Runnable() { public void run() { web.evaluateJavascript(code, null); } }); }

  @JavascriptInterface public String status() { return status; }
  // the network runs only on a 64-bit ARM phone with enough memory (about 1.2 GB for it alone); elsewhere the rules talk
  static boolean canRun(Activity a) {
    try {
      if (android.os.Build.SUPPORTED_ABIS.length == 0 || !"arm64-v8a".equals(android.os.Build.SUPPORTED_ABIS[0])) return false;
      android.app.ActivityManager am = (android.app.ActivityManager) a.getSystemService(android.content.Context.ACTIVITY_SERVICE);
      android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo(); am.getMemoryInfo(mi);
      return mi.totalMem >= 2600L * 1024 * 1024;
    } catch (Throwable t) { return false; }
  }

  @JavascriptInterface public boolean present() { if (!canRun(act)) return false; try { act.getAssets().openFd(ASSET).close(); return true; } catch (Exception e) { try { act.getAssets().open(ASSET).close(); return true; } catch (Exception e2) { return false; } } }

  // the weights are copied out of the APK once (llama.cpp reads a real file), then loaded
  @JavascriptInterface public void prepare() {
    if (!"none".equals(status) && !"error".equals(status)) return;
    status = "copying";
    ex.execute(new Runnable() { public void run() {
      try {
        File f = new File(act.getFilesDir(), "model.gguf"), part = new File(act.getFilesDir(), "model.gguf.part");
        long size; try { size = act.getAssets().openFd(ASSET).getLength(); } catch (Exception e) { size = -1; }
        if (!f.exists() || (size > 0 && f.length() != size)) {
          InputStream in = act.getAssets().open(ASSET); OutputStream out = new FileOutputStream(part);
          byte[] b = new byte[1 << 20]; int r; long done = 0, last = 0;
          while ((r = in.read(b)) > 0) { out.write(b, 0, r); done += r; if (size > 0 && done - last > size / 50) { last = done; js("window.brainStatus&&brainStatus('copy'," + (done * 100 / size) + ")"); } }
          out.close(); in.close(); part.renameTo(f);
        }
        status = "loading"; js("window.brainStatus&&brainStatus('loading',0)");
        int th = Math.max(2, Math.min(6, Runtime.getRuntime().availableProcessors() - 2));
        status = nLoad(f.getAbsolutePath(), th) ? "ready" : "error";
        js("window.brainStatus&&brainStatus('" + status + "',100)");
      } catch (Throwable t) { status = "error"; js("window.brainStatus&&brainStatus('error',0)"); }
    } });
  }

  public interface Piece { void onPiece(String s); }

  @JavascriptInterface public void ask(final int id, final String msgsJson, final int maxTokens) {
    ex.execute(new Runnable() { public void run() {
      try {
        JSONArray a = new JSONArray(msgsJson); String[] roles = new String[a.length()], cont = new String[a.length()];
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); roles[i] = o.getString("role"); cont[i] = o.getString("content"); }
        String all = nGenerate(roles, cont, maxTokens > 0 ? maxTokens : 80, 0.5f, new Piece() { public void onPiece(String s) { js("window.brainPiece&&brainPiece(" + id + "," + JSONObject.quote(s) + ")"); } });
        js("window.brainDone&&brainDone(" + id + "," + JSONObject.quote(all) + ")");
      } catch (Throwable t) { js("window.brainDone&&brainDone(" + id + ",null)"); }
    } });
  }
}
