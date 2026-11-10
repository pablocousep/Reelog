package io.github.pablocousep.cinevault;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

/** Envoltorio: muestra la app web (incluida en assets) a pantalla completa y le da notificaciones del sistema. */
public class MainActivity extends Activity {

    private static final String HOME = "file:///android_asset/index.html";
    private static final int PICK_FILE = 1;
    private static final int REQ_NOTIF = 7;

    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private boolean pageReady = false;
    private String pendingOpen = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        installCrashLog();

        // Barra de estado transparente, sin velo, con la app dibujada debajo (pantalla completa por arriba)
        Window w = getWindow();
        w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);

        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        setContentView(web);

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);   // localStorage: listas, puntuaciones y episodios
        settings.setDatabaseEnabled(true);
        web.addJavascriptInterface(new Bridge(), "CinevaultNative");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                if (url.toString().startsWith("file:///android_asset/")) {
                    return false;
                }
                // Enlaces externos (tráilers, TMDB): se abren en el navegador o en su app.
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, url));
                } catch (Exception ignored) {
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                pageReady = true;
                deliverOpen();
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (fileCallback != null) {
                    fileCallback.onReceiveValue(null);
                }
                fileCallback = callback;
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                pick.setType("*/*");
                try {
                    startActivityForResult(Intent.createChooser(pick, "Elegir archivo"), PICK_FILE);
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });

        if (savedInstanceState == null) {
            web.loadUrl(HOME);
        } else {
            web.restoreState(savedInstanceState);
        }
        handleIntent(getIntent());
        try {
            Notifier.schedule(this);
        } catch (Throwable e) {
            Notifier.error(this, e);
        }
    }

    /** Si la app se cierra por un fallo, guarda el motivo para enseñarlo en Ajustes al volver a abrirla. */
    private void installCrashLog() {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    StringBuilder sb = new StringBuilder(e.toString());
                    StackTraceElement[] st = e.getStackTrace();
                    for (int i = 0; i < st.length && i < 6; i++) {
                        sb.append("\n  at ").append(st[i]);
                    }
                    Notifier.prefs(getApplicationContext()).edit().putString("crash", sb.toString()).commit();
                } catch (Throwable ignored) {
                }
                if (prev != null) {
                    prev.uncaughtException(t, e);
                }
            }
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        pushState();   // por si vuelve de los ajustes de Android con el permiso cambiado
    }

    /** Al tocar una notificación: abre la ficha de ese título. */
    private void handleIntent(Intent i) {
        if (i != null && i.hasExtra("open")) {
            pendingOpen = i.getStringExtra("open");
            i.removeExtra("open");
            deliverOpen();
        }
    }

    private void deliverOpen() {
        if (!pageReady || pendingOpen == null) {
            return;
        }
        String k = pendingOpen.replaceAll("[^a-z0-9]", "");
        pendingOpen = null;
        web.evaluateJavascript("window.__openFromNotif&&window.__openFromNotif('" + k + "')", null);
    }

    private void pushState() {
        if (web != null && pageReady) {
            web.evaluateJavascript("window.__notifState&&window.__notifState()", null);
        }
    }

    private boolean needsPermission() {
        return Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Notifier.PERM) != PackageManager.PERMISSION_GRANTED;
    }

    private void checkNowInBackground() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Notifier.check(getApplicationContext());   // la primera vez solo guarda cómo está cada título
                } catch (Throwable e) {
                    Notifier.error(getApplicationContext(), e);
                }
            }
        }, "cinevault-check-now").start();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIF) {
            pushState();
        }
    }

    /** Puente con la app web: window.CinevaultNative */
    final class Bridge {

        /** Lo que sigues (títulos) y la clave de TMDB, para comprobarlo en segundo plano. */
        @JavascriptInterface
        public void sync(String json) {
            Notifier.prefs(MainActivity.this).edit().putString("follow", json).apply();
        }

        @JavascriptInterface
        public String state() {
            try {
                JSONObject o = new JSONObject();
                o.put("enabled", Notifier.enabled(MainActivity.this));
                o.put("permitted", Notifier.permitted(MainActivity.this));
                o.put("last", Notifier.prefs(MainActivity.this).getLong("last", 0));
                o.put("err", Notifier.prefs(MainActivity.this).getString("err", ""));
                o.put("crash", Notifier.prefs(MainActivity.this).getString("crash", ""));
                return o.toString();
            } catch (Exception e) {
                return "{}";
            }
        }

        @JavascriptInterface
        public void clearErrors() {
            Notifier.prefs(MainActivity.this).edit().remove("err").remove("crash").apply();
        }

        @JavascriptInterface
        public void setEnabled(final boolean on) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Notifier.prefs(MainActivity.this).edit().putBoolean("enabled", on).remove("err").apply();
                        if (on && needsPermission()) {
                            requestPermissions(new String[]{Notifier.PERM}, REQ_NOTIF);   // primero el permiso
                        }
                        Notifier.channel(MainActivity.this);
                        Notifier.schedule(MainActivity.this);
                        if (on) {
                            checkNowInBackground();
                        }
                    } catch (Throwable e) {
                        Notifier.error(MainActivity.this, e);
                    }
                    pushState();
                }
            });
        }

        @JavascriptInterface
        public void test() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (needsPermission()) {
                            requestPermissions(new String[]{Notifier.PERM}, REQ_NOTIF);
                            return;
                        }
                    } catch (Throwable e) {
                        Notifier.error(MainActivity.this, e);
                        return;
                    }
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            Notifier.test(getApplicationContext());
                        }
                    }).start();
                }
            });
        }

        /** Abre los ajustes de notificaciones de Android para esta app. */
        @JavascriptInterface
        public void openSystemSettings() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Intent i;
                    if (Build.VERSION.SDK_INT >= 26) {
                        i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                    } else {
                        i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()));
                    }
                    try {
                        startActivity(i);
                    } catch (Exception ignored) {
                    }
                }
            });
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_FILE && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            fileCallback = null;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        web.saveState(outState);
    }

    @Override
    public void onBackPressed() {
        // La app decide: cierra la ficha u hoja abierta, o vuelve a Inicio. Si no hay nada que cerrar, sale.
        web.evaluateJavascript(
                "(function(){try{return !!(window.__back&&window.__back())}catch(e){return false}})()",
                new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String handled) {
                        if (!"true".equals(handled)) {
                            finish();
                        }
                    }
                });
    }
}
