package id.rolinknet.github2apk;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.Manifest;
import android.content.pm.PackageManager;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.webkit.PermissionRequest;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.SafeBrowsingResponse;
import android.webkit.SslErrorHandler;
import android.net.http.SslError;
import android.webkit.WebChromeClient;
import android.webkit.ValueCallback;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceError;
import android.widget.Toast;
import android.graphics.Bitmap;
import android.content.Intent;
import android.content.ContentValues;
import android.provider.MediaStore;
import android.net.Uri;
import android.app.DownloadManager;
import android.os.Environment;
import android.webkit.DownloadListener;
import android.webkit.MimeTypeMap;
import android.webkit.JavascriptInterface;
import android.util.Base64;
import android.media.MediaScannerConnection;
import java.io.File;
import java.io.FileOutputStream;

import java.net.URI;

public class MainActivity extends Activity {
    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private static final int FILE_CHOOSER_REQUEST = 1001;
    private static final int MEDIA_PERMISSION_REQUEST = 1002;
    private PermissionRequest pendingWebPermission;
    private ProgressBar refreshIndicator;
    private float touchStartY;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        webView = new WebView(this);
        refreshIndicator = new ProgressBar(this);
        FrameLayout.LayoutParams indicatorParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL);
        indicatorParams.topMargin = (int) (12 * getResources().getDisplayMetrics().density);
        refreshIndicator.setVisibility(View.GONE);
        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(refreshIndicator, indicatorParams);
        setContentView(root);

        // Tarik ke bawah saat posisi halaman paling atas untuk memuat ulang.
        webView.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                touchStartY = event.getY();
            } else if (event.getAction() == MotionEvent.ACTION_UP) {
                float deltaY = event.getY() - touchStartY;
                if (deltaY > 140 * getResources().getDisplayMetrics().density && webView.getScrollY() == 0) {
                    webView.reload();
                    return false;
                }
            }
            return false;
        });

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSupportMultipleWindows(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);


        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            WebView.startSafeBrowsing(this, null);
        }

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> {
                    String origin = request.getOrigin() != null ? request.getOrigin().getScheme() : null;
                    if (origin == null || !"https".equalsIgnoreCase(origin)) {
                        request.deny();
                        return;
                    }
                    boolean needsCamera = false;
                    boolean needsMic = false;
                    for (String resource : request.getResources()) {
                        if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) needsCamera = true;
                        if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) needsMic = true;
                    }
                    if (!needsCamera && !needsMic) {
                        request.deny();
                        return;
                    }
                    boolean cameraGranted = !needsCamera || checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
                    boolean micGranted = !needsMic || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
                    if (cameraGranted && micGranted) {
                        request.grant(request.getResources());
                    } else {
                        if (pendingWebPermission != null) pendingWebPermission.deny();
                        pendingWebPermission = request;
                        java.util.ArrayList<String> permissions = new java.util.ArrayList<>();
                        if (needsCamera && !cameraGranted) permissions.add(Manifest.permission.CAMERA);
                        if (needsMic && !micGranted) permissions.add(Manifest.permission.RECORD_AUDIO);
                        requestPermissions(permissions.toArray(new String[0]), MEDIA_PERMISSION_REQUEST);
                    }
                });
            }
            @Override
            public boolean onShowFileChooser(WebView view,
                    ValueCallback<Uri[]> filePath,
                    FileChooserParams fileChooserParams) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = filePath;
                try {
                    Intent intent = fileChooserParams.createIntent();
                    startActivityForResult(intent, FILE_CHOOSER_REQUEST);
                    return true;
                } catch (Exception e) {
                    try {
                        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("*/*");
                        startActivityForResult(Intent.createChooser(intent, "Pilih file"), FILE_CHOOSER_REQUEST);
                        return true;
                    } catch (Exception ignored) {
                        filePathCallback = null;
                        Toast.makeText(MainActivity.this, "Tidak dapat membuka pemilih file.", Toast.LENGTH_SHORT).show();
                        return false;
                    }
                }
            }
        });
        webView.addJavascriptInterface(new BlobDownloadBridge(), "AndroidDownload");
        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            try {
                Uri downloadUri = Uri.parse(url);
                if ("blob".equalsIgnoreCase(downloadUri.getScheme())) {
                    String safeUrl = url.replace("\\", "\\\\").replace("'", "\\'");
                    webView.evaluateJavascript("(function(){var u='" + safeUrl + "';var a=Array.from(document.querySelectorAll('a')).find(function(x){return x.href===u});var name=a&&a.download?a.download:'rolinknet.apk';fetch(u).then(function(r){return r.blob()}).then(function(b){var fr=new FileReader();fr.onloadend=function(){AndroidDownload.save(fr.result.split(',')[1], 'application/vnd.android.package-archive', name)};fr.readAsDataURL(b)}).catch(function(e){AndroidDownload.fail(String(e))})})()", null);
                    return;
                }
                if (downloadUri.getScheme() == null || !downloadUri.getScheme().equalsIgnoreCase("https")) {
                    Toast.makeText(MainActivity.this, "Unduhan hanya diizinkan melalui HTTPS.", Toast.LENGTH_LONG).show();
                    return;
                }
                DownloadManager.Request request = new DownloadManager.Request(downloadUri);
                request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                request.setTitle(android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType));
                request.setDescription("Mengunduh file…");
                request.setAllowedOverMetered(true);
                request.setAllowedOverRoaming(false);
                String fileName = android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType);
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
                String cookiesHeader = CookieManager.getInstance().getCookie(url);
                if (cookiesHeader != null) request.addRequestHeader("Cookie", cookiesHeader);
                if (userAgent != null) request.addRequestHeader("User-Agent", userAgent);
                DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                if (manager == null) throw new IllegalStateException("Download manager tidak tersedia.");
                manager.enqueue(request);
                Toast.makeText(MainActivity.this, "Unduhan dimulai. Periksa notifikasi atau folder Download.", Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                Toast.makeText(MainActivity.this, "Gagal memulai unduhan: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleNavigation(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleNavigation(Uri.parse(url));
            }

            private boolean handleNavigation(Uri uri) {
                if (uri == null) return true;
                String scheme = uri.getScheme();
                String host = uri.getHost();

                // Lynk memiliki tautan/form lama yang kadang menghasilkan http://lynk.id.
                // Host yang sama sudah mendukung HTTPS, jadi naikkan skema ke HTTPS
                // sebelum navigasi. Jangan mengaktifkan cleartext HTTP secara global.
                if ("http".equalsIgnoreCase(scheme) && host != null) {
                    String h = host.toLowerCase(java.util.Locale.ROOT);
                    if (h.equals("lynk.id") || h.endsWith(".lynk.id")) {
                        Uri secureUri = uri.buildUpon().scheme("https").build();
                        webView.loadUrl(secureUri.toString());
                        return true;
                    }
                }

                // OAuth Google harus dimulai dari halaman situs asal di browser,
                // bukan mengirim endpoint /auth/google atau accounts.google.com
                // yang state/cookie awalnya dibuat di WebView. Pengguna lalu menekan
                // tombol Google sekali lagi di Chrome agar state dibuat di sesi Chrome.
                if ("https".equalsIgnoreCase(scheme) && host != null) {
                    String h = host.toLowerCase(java.util.Locale.ROOT);
                    String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(java.util.Locale.ROOT);
                    boolean lynkOAuthEntry = (h.equals("lynk.id") || h.endsWith(".lynk.id"))
                            && path.startsWith("/auth/google");
                    boolean googleIdentityPage = h.equals("accounts.google.com")
                            || h.equals("oauth2.googleapis.com")
                            || h.equals("myaccount.google.com")
                            || (h.equals("www.google.com") && (path.startsWith("/signin") || path.startsWith("/accounts")));
                    if (lynkOAuthEntry || googleIdentityPage) {
                        try {
                            String sourcePage = webView.getUrl();
                            Uri launchUri = sourcePage != null
                                    && "https".equalsIgnoreCase(Uri.parse(sourcePage).getScheme())
                                    ? Uri.parse(sourcePage) : uri;
                            startActivity(new Intent(Intent.ACTION_VIEW, launchUri));
                            Toast.makeText(MainActivity.this,
                                    "Halaman login dibuka di Chrome. Tekan tombol Google kembali di Chrome.",
                                    Toast.LENGTH_LONG).show();
                        } catch (Exception e) {
                            Toast.makeText(MainActivity.this, "Browser untuk login Google tidak tersedia.", Toast.LENGTH_LONG).show();
                        }
                        return true;
                    }
                    return false;
                }

                // Skema eksternal yang umum dan memiliki tujuan Android yang jelas.
                if ("tel".equalsIgnoreCase(scheme) || "mailto".equalsIgnoreCase(scheme)
                        || "sms".equalsIgnoreCase(scheme) || "smsto".equalsIgnoreCase(scheme)
                        || "geo".equalsIgnoreCase(scheme)
                        || "whatsapp".equalsIgnoreCase(scheme)) {
                    try {
                        Intent external = new Intent(Intent.ACTION_VIEW, uri);
                        startActivity(external);
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "Aplikasi untuk tautan ini tidak tersedia.", Toast.LENGTH_SHORT).show();
                    }
                    return true;
                }

                // Dukungan intent:// dibatasi: hanya boleh meluncurkan intent ACTION_VIEW
                // yang valid; fallback HTTP/HTTPS tidak dimuat di WebView jika bukan HTTPS.
                if ("intent".equalsIgnoreCase(scheme)) {
                    try {
                        Intent external = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME);
                        if (external.getPackage() != null
                                && getPackageManager().getLaunchIntentForPackage(external.getPackage()) != null) {
                            startActivity(external);
                        } else if (external.getData() != null
                                && "https".equalsIgnoreCase(external.getData().getScheme())) {
                            startActivity(new Intent(Intent.ACTION_VIEW, external.getData()));
                        } else {
                            Toast.makeText(MainActivity.this, "Tujuan tautan tidak diizinkan atau tidak tersedia.", Toast.LENGTH_SHORT).show();
                        }
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "Tidak dapat membuka tautan aplikasi.", Toast.LENGTH_SHORT).show();
                    }
                    return true;
                }

                String blockedScheme = scheme == null ? "(kosong)" : scheme;
                String blockedHost = host == null ? "(tanpa-host)" : host;
                String blockedPath = uri.getPath() == null ? "" : uri.getPath();
                // Diagnostik aman: tampilkan skema/host/path saja, tanpa query atau token OAuth.
                Toast.makeText(MainActivity.this,
                        "Tautan diblokir: " + blockedScheme + "://" + blockedHost + blockedPath,
                        Toast.LENGTH_LONG).show();
                return true;
            }

            @Override
            public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
                Toast.makeText(MainActivity.this, "Sertifikat keamanan situs tidak valid.", Toast.LENGTH_LONG).show();
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                refreshIndicator.setVisibility(View.VISIBLE);
                super.onPageStarted(view, url, favicon);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                refreshIndicator.setVisibility(View.GONE);
                super.onPageFinished(view, url);
            }
        });

        if (savedInstanceState == null) {
            webView.loadUrl(BuildConfig.START_URL);
        } else {
            webView.restoreState(savedInstanceState);
        }
    }


    private class BlobDownloadBridge {
        @JavascriptInterface
        public void save(String base64, String mimeType, String fileName) {
            runOnUiThread(() -> {
                try {
                    Uri current = Uri.parse(webView.getUrl());
                    if (!"https".equalsIgnoreCase(current.getScheme())
                            || !"giatnoamd-code.github.io".equalsIgnoreCase(current.getHost())
                            || current.getPath() == null || !current.getPath().startsWith("/rolinknet")) {
                        Toast.makeText(MainActivity.this, "Sumber unduhan tidak diizinkan.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    byte[] data = Base64.decode(base64, Base64.DEFAULT);
                    if (data.length > 100 * 1024 * 1024) {
                        Toast.makeText(MainActivity.this, "Ukuran file melebihi batas 100 MB.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    String cleanName = (fileName == null ? "unduhan.zip" : fileName).replaceAll("[^A-Za-z0-9._-]", "_");
                    if (android.os.Build.VERSION.SDK_INT >= 29) {
                        ContentValues values = new ContentValues();
                        values.put(MediaStore.MediaColumns.DISPLAY_NAME, cleanName);
                        values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
                        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                        Uri savedUri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                        if (savedUri == null) throw new IllegalStateException("Tidak dapat membuat file di folder Download.");
                        try (java.io.OutputStream stream = getContentResolver().openOutputStream(savedUri)) {
                            if (stream == null) throw new IllegalStateException("Tidak dapat membuka file tujuan.");
                            stream.write(data);
                        }
                    } else {
                        File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                        if (!dir.exists()) dir.mkdirs();
                        File out = new File(dir, cleanName);
                        try (FileOutputStream stream = new FileOutputStream(out)) {
                            stream.write(data);
                        }
                        MediaScannerConnection.scanFile(MainActivity.this,
                                new String[]{out.getAbsolutePath()}, new String[]{mimeType}, null);
                    }
                    Toast.makeText(MainActivity.this, "File tersimpan di folder Download.", Toast.LENGTH_LONG).show();
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Gagal menyimpan file: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
        }

        @JavascriptInterface
        public void fail(String error) {
            runOnUiThread(() -> Toast.makeText(MainActivity.this,
                    "Unduhan blob gagal: " + error, Toast.LENGTH_LONG).show());
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == MEDIA_PERMISSION_REQUEST && pendingWebPermission != null) {
            boolean granted = grantResults.length > 0;
            for (int result : grantResults) granted &= result == PackageManager.PERMISSION_GRANTED;
            if (granted) pendingWebPermission.grant(pendingWebPermission.getResources());
            else pendingWebPermission.deny();
            pendingWebPermission = null;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQUEST && filePathCallback != null) {
            Uri[] results = null;
            if (resultCode == Activity.RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int count = data.getClipData().getItemCount();
                    results = new Uri[count];
                    for (int i = 0; i < count; i++) {
                        results[i] = data.getClipData().getItemAt(i).getUri();
                    }
                } else if (data.getData() != null) {
                    results = new Uri[]{data.getData()};
                }
            }
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (webView != null) webView.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
