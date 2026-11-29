package com.cart3r.chess;

import android.app.Activity;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private WebView web;
    private Process engine;
    private BufferedWriter engineInput;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.setBackgroundColor(0xFF080808);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true); // Required only for bundled app assets.
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settings.setSafeBrowsingEnabled(true);
        }
        WebView.setWebContentsDebuggingEnabled(false);
        web.addJavascriptInterface(new EngineBridge(), "NativeEngine");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, android.webkit.WebResourceRequest request) {
                Uri uri = request.getUrl();
                return !"file".equals(uri.getScheme())
                    || uri.getPath() == null
                    || !uri.getPath().startsWith("/android_asset/");
            }
        });
        web.setWebChromeClient(new WebChromeClient());
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    private synchronized boolean startEngine() {
        try {
            if (engine != null && engine.isAlive()) return true;
            String executable = getApplicationInfo().nativeLibraryDir + "/libstockfish.so";
            engine = new ProcessBuilder(executable).redirectErrorStream(true).start();
            final Process active = engine;
            engineInput = new BufferedWriter(new OutputStreamWriter(active.getOutputStream()));
            io.execute(() -> {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(active.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        final String message = line;
                        runOnUiThread(() -> {
                            if (web != null) web.evaluateJavascript(
                                "window.onEngineLine && window.onEngineLine(" +
                                JSONObject.quote(message) + ")", null);
                        });
                    }
                } catch (Exception ignored) { }
            });
            send("uci");
            send("isready");
            return true;
        } catch (Exception error) {
            postError("Could not start Stockfish: " + error.getMessage());
            return false;
        }
    }

    private synchronized void send(String command) {
        try {
            if (engineInput != null) {
                engineInput.write(command);
                engineInput.newLine();
                engineInput.flush();
            }
        } catch (Exception error) {
            postError("Engine communication failed: " + error.getMessage());
        }
    }

    private void postError(String message) {
        runOnUiThread(() -> {
            if (web != null) web.evaluateJavascript(
                "window.onEngineError && window.onEngineError(" + JSONObject.quote(message) + ")", null);
        });
    }

    public final class EngineBridge {
        @android.webkit.JavascriptInterface
        public boolean engineAvailable() {
            return new java.io.File(getApplicationInfo().nativeLibraryDir, "libstockfish.so").canExecute();
        }

        @android.webkit.JavascriptInterface
        public void analyze(String fen, int depth, int multiPv, int threads, int hashMb) {
            if (!startEngine()) return;
            send("stop");
            send("setoption name Threads value " + clamp(threads, 1, 4));
            send("setoption name Hash value " + clamp(hashMb, 16, 256));
            send("setoption name MultiPV value " + clamp(multiPv, 1, 5));
            send("isready");
            send("position fen " + fen);
            send("go depth " + clamp(depth, 1, 30));
        }

        @android.webkit.JavascriptInterface
        public void playBestMove(String fen, int depth) {
            if (!startEngine()) return;
            send("stop");
            send("position fen " + fen);
            send("go depth " + clamp(depth, 1, 24));
        }

        @android.webkit.JavascriptInterface
        public void stop() { send("stop"); }

        @android.webkit.JavascriptInterface
        public void newGame() { send("stop"); send("ucinewgame"); send("isready"); }
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    @Override public void onDestroy() {
        send("quit");
        if (engine != null) engine.destroy();
        io.shutdownNow();
        if (web != null) { web.destroy(); web = null; }
        super.onDestroy();
    }
}
