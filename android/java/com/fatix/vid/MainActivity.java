package com.fatix.vid;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Fati-X Vid: antarmuka editor ada di folder web/ (HTML + JavaScript) dan
 * dijalankan di dalam WebView. Kelas ini hanya mengurus hal-hal native:
 * memuat aset, memilih file, dan menyimpan hasil ekspor ke Galeri.
 */
public class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final String HOME = "https://" + HOST + "/index.html";
    private static final int REQ_PICK = 1;
    private static final int REQ_SAVE_AS = 2;

    private WebView web;
    private ValueCallback<Uri[]> pickCallback;
    private String pendingName = "Fati-X Vid.mp4";
    private String pendingMime = "video/mp4";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            pendingName = state.getString("name", pendingName);
            pendingMime = state.getString("mime", pendingMime);
        }

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0b101c"));
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setSupportZoom(false);
        s.setTextZoom(100);

        web.addJavascriptInterface(new Bridge(), "FatiXAndroid");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                String scheme = u.getScheme();
                if (!"https".equals(scheme) && !"http".equals(scheme)) return null;
                if (!HOST.equals(u.getHost())) return empty();
                String path = u.getPath();
                if (path == null || path.length() <= 1) path = "/index.html";
                path = path.substring(1);
                try {
                    InputStream in = getAssets().open(path);
                    String mime = mimeOf(path);
                    boolean text = mime.startsWith("text/");
                    return new WebResourceResponse(mime, text ? "utf-8" : null, in);
                } catch (IOException e) {
                    return empty();
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return !url.startsWith("https://" + HOST + "/");
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (pickCallback != null) pickCallback.onReceiveValue(null);
                pickCallback = callback;

                StringBuilder accept = new StringBuilder();
                String[] types = params.getAcceptTypes();
                if (types != null) {
                    for (String t : types) accept.append(t).append(',');
                }
                String a = accept.toString();
                boolean audioOnly = a.contains("audio/") && !a.contains("video/") && !a.contains("image/");

                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_MIME_TYPES, audioOnly
                        ? new String[]{"audio/*", "application/ogg"}
                        : new String[]{"video/*", "image/*", "audio/*", "application/ogg"});
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try {
                    startActivityForResult(i, REQ_PICK);
                } catch (ActivityNotFoundException e) {
                    pickCallback = null;
                    return false;
                }
                return true;
            }
        });

        web.loadUrl(HOME);
    }

    private static WebResourceResponse empty() {
        return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
    }

    private static String mimeOf(String path) {
        if (path.endsWith(".html")) return "text/html";
        if (path.endsWith(".js") || path.endsWith(".mjs")) return "text/javascript";
        if (path.endsWith(".css")) return "text/css";
        if (path.endsWith(".woff2")) return "font/woff2";
        if (path.endsWith(".wasm")) return "application/wasm";
        return "text/plain";
    }

    private File tempFile() {
        return new File(getCacheDir(), "ekspor.tmp");
    }

    private void copyTo(Uri target) throws IOException {
        InputStream in = new FileInputStream(tempFile());
        try {
            OutputStream out = getContentResolver().openOutputStream(target);
            if (out == null) throw new IOException("tujuan tidak bisa dibuka");
            try {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            } finally {
                out.close();
            }
        } finally {
            in.close();
        }
        tempFile().delete();
    }

    /** Android 10 ke atas: simpan langsung ke Galeri, tanpa izin penyimpanan. */
    private void saveToGallery() {
        Uri uri = null;
        try {
            ContentValues v = new ContentValues();
            v.put("_display_name", pendingName);
            v.put("mime_type", pendingMime);
            v.put("relative_path", "Movies/Fati-X Vid");
            v.put("is_pending", 1);
            uri = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IOException("Galeri menolak file");
            copyTo(uri);
            ContentValues done = new ContentValues();
            done.put("is_pending", 0);
            getContentResolver().update(uri, done, null, null);
            report(true, "Video tersimpan di Galeri, folder Movies/Fati-X Vid");
        } catch (Exception e) {
            if (uri != null) {
                try { getContentResolver().delete(uri, null, null); } catch (Exception ignored) { }
            }
            report(false, "Gagal menyimpan: " + e.getMessage());
        }
    }

    /** Android 7 sampai 9: biarkan pengguna memilih lokasi simpan. */
    private void saveWithPicker() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType(pendingMime);
                i.putExtra(Intent.EXTRA_TITLE, pendingName);
                try {
                    startActivityForResult(i, REQ_SAVE_AS);
                } catch (ActivityNotFoundException e) {
                    report(false, "HP ini tidak punya pengelola file untuk menyimpan video.");
                }
            }
        });
    }

    private void report(final boolean ok, final String message) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (web == null) return;
                web.evaluateJavascript("window.fatixSaved && window.fatixSaved("
                        + ok + "," + JSONObject.quote(message) + ")", null);
            }
        });
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == REQ_PICK) {
            if (pickCallback == null) return;
            Uri[] out = null;
            if (result == RESULT_OK && data != null) {
                ClipData clip = data.getClipData();
                if (clip != null && clip.getItemCount() > 0) {
                    out = new Uri[clip.getItemCount()];
                    for (int i = 0; i < out.length; i++) out[i] = clip.getItemAt(i).getUri();
                } else if (data.getData() != null) {
                    out = new Uri[]{data.getData()};
                }
            }
            pickCallback.onReceiveValue(out);
            pickCallback = null;
        } else if (request == REQ_SAVE_AS) {
            if (result == RESULT_OK && data != null && data.getData() != null) {
                final Uri target = data.getData();
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            copyTo(target);
                            report(true, "Video tersimpan");
                        } catch (Exception e) {
                            report(false, "Gagal menyimpan: " + e.getMessage());
                        }
                    }
                }).start();
            } else {
                report(false, "Penyimpanan dibatalkan.");
            }
        }
    }

    /** Dipanggil dari JavaScript: hasil ekspor dikirim per potongan base64. */
    public class Bridge {
        private OutputStream out;

        @JavascriptInterface
        public synchronized boolean begin(String name, String mime) {
            closeQuietly();
            pendingName = name.replaceAll("[\\\\/:*?\"<>|]", "_");
            pendingMime = "video/webm".equals(mime) ? "video/webm" : "video/mp4";
            try {
                out = new BufferedOutputStream(new FileOutputStream(tempFile()));
                return true;
            } catch (IOException e) {
                return false;
            }
        }

        @JavascriptInterface
        public synchronized boolean write(String base64) {
            if (out == null) return false;
            try {
                out.write(Base64.decode(base64, Base64.DEFAULT));
                return true;
            } catch (Exception e) {
                closeQuietly();
                tempFile().delete();
                return false;
            }
        }

        @JavascriptInterface
        public synchronized void finish() {
            if (out == null) {
                report(false, "Gagal menyimpan: data video kosong.");
                return;
            }
            try {
                out.close();
            } catch (IOException e) {
                out = null;
                report(false, "Gagal menyimpan: " + e.getMessage());
                return;
            }
            out = null;
            if (Build.VERSION.SDK_INT >= 29) {
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        saveToGallery();
                    }
                }).start();
            } else {
                saveWithPicker();
            }
        }

        @JavascriptInterface
        public void keepAwake(final boolean on) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                }
            });
        }

        private void closeQuietly() {
            if (out == null) return;
            try { out.close(); } catch (IOException ignored) { }
            out = null;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("name", pendingName);
        state.putString("mime", pendingMime);
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("(window.fatixBack && window.fatixBack()) ? 1 : 0",
                new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        if (!"1".equals(value)) moveTaskToBack(true);
                    }
                });
    }

    @Override
    protected void onPause() {
        if (web != null) web.evaluateJavascript("window.fatixPause && window.fatixPause()", null);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
