package io.github.pablocousep.reelog;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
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

import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.exceptions.GetCredentialException;
import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.concurrent.Executor;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/** Envoltorio: muestra la app web (incluida en assets) a pantalla completa y le da notificaciones del sistema. */
public class MainActivity extends Activity {

    private static final String HOME = "file:///android_asset/index.html";
    private static final int PICK_FILE = 1;
    private static final int REQ_NOTIF = 7;

    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private boolean pageReady = false;
    private String pendingOpen = null;
    private boolean pendingSearch = false;
    private String pendingAuth = null;
    private Updater updater;
    private boolean googleAuthInProgress = false;
    private static final String GOOGLE_WEB_CLIENT_ID = "1769914864-mnt8ci2kav4kn3caqm81jo0t7tso7jr5.apps.googleusercontent.com";
    private final android.os.Handler updTimer = new android.os.Handler(android.os.Looper.getMainLooper());
    /** Con la app abierta, vuelve a mirar si hay versión nueva cada 30 minutos */
    private final Runnable updTick = new Runnable() {
        @Override
        public void run() {
            if (updater != null) updater.check(false);
            updTimer.postDelayed(this, 30 * 60 * 1000L);
        }
    };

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
        // Android 15 dibuja las apps de borde a borde: la web queda por encima de la barra de gestos/navegación,
        // como en versiones anteriores (arriba, la barra de estado sigue siendo transparente y la web la respeta).
        if (Build.VERSION.SDK_INT >= 35) {
            web.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    int bottom = insets.getInsets(WindowInsets.Type.navigationBars() | WindowInsets.Type.ime()).bottom;
                    ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
                    if (lp != null && lp.bottomMargin != bottom) {
                        lp.bottomMargin = bottom;
                        v.setLayoutParams(lp);
                    }
                    return insets;
                }
            });
        }

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);   // localStorage: listas, puntuaciones y episodios
        settings.setDatabaseEnabled(true);
        web.addJavascriptInterface(new Bridge(), "ReelogNative");
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, new android.window.OnBackInvokedCallback() {
                        @Override
                        public void onBackInvoked() {
                            handleBack();
                        }
                    });
        }
        updater = new Updater(this, new Updater.Listener() {
            @Override
            public void onUpdateState(final String json) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (pageReady) web.evaluateJavascript("window.__updState&&window.__updState(" + json + ")", null);
                    }
                });
            }
        });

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
                updater.check(false);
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
        if (updater != null) {
            updater.check(false);
            updTimer.removeCallbacks(updTick);
            updTimer.postDelayed(updTick, 30 * 60 * 1000L);
        }
        pushState();   // por si vuelve de los ajustes de Android con el permiso cambiado
    }

    @Override
    protected void onPause() {
        super.onPause();
        updTimer.removeCallbacks(updTick);
    }

    /** Al tocar una notificación: abre la ficha de ese título. */
    private void handleIntent(Intent i) {
        // Respuesta del instalador de Android al actualizar
        if (i != null && Updater.ACTION_STATUS.equals(i.getAction())) {
            i.setAction(null);
            if (updater != null) updater.onStatus(i);
            return;
        }
        // Vuelta del inicio de sesión con Google (reelog://auth#access_token=…)
        if (i != null && i.getData() != null && "reelog".equals(i.getData().getScheme())) {
            pendingAuth = i.getData().toString();
            i.setData(null);
            deliverOpen();
        }
        if (i != null && i.hasExtra("search")) {   // botón «Buscar» del widget
            i.removeExtra("search");
            pendingSearch = true;
            deliverOpen();
        }
        if (i != null && i.hasExtra("open")) {
            pendingOpen = i.getStringExtra("open");
            i.removeExtra("open");
            deliverOpen();
        }
    }

    private void deliverOpen() {
        if (!pageReady) {
            return;
        }
        if (pendingAuth != null) {
            String a = JSONObject.quote(pendingAuth);
            pendingAuth = null;
            web.evaluateJavascript("window.__authCallback&&window.__authCallback(" + a + ")", null);
        }
        if (pendingSearch) {
            pendingSearch = false;
            web.evaluateJavascript("window.__search&&window.__search()", null);
        }
        if (pendingOpen == null) {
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
        }, "reelog-check-now").start();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIF) {
            pushState();
        }
    }

    /** Puente con la app web: window.ReelogNative */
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

        /** Inicio de sesión nativo con Google Credential Manager; no abre un navegador externo. */
        @JavascriptInterface
        public void googleSignIn() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (googleAuthInProgress) return;
                    googleAuthInProgress = true;
                    try {
                        byte[] random = new byte[32];
                        new SecureRandom().nextBytes(random);
                        final String nonce = Base64.encodeToString(random,
                                Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
                        byte[] digest = MessageDigest.getInstance("SHA-256").digest(nonce.getBytes("UTF-8"));
                        final char[] hex = "0123456789abcdef".toCharArray();
                        StringBuilder hashed = new StringBuilder();
                        for (byte value : digest) {
                            int v = value & 0xff;
                            hashed.append(hex[v >>> 4]).append(hex[v & 0x0f]);
                        }

                        GetGoogleIdOption googleOption = new GetGoogleIdOption.Builder()
                                .setFilterByAuthorizedAccounts(false)
                                .setServerClientId(GOOGLE_WEB_CLIENT_ID)
                                .setNonce(hashed.toString())
                                .setAutoSelectEnabled(false)
                                .build();
                        GetCredentialRequest request = new GetCredentialRequest.Builder()
                                .addCredentialOption(googleOption)
                                .build();
                        CredentialManager manager = CredentialManager.create(MainActivity.this);
                        Executor mainExecutor = command -> runOnUiThread(command);
                        manager.getCredentialAsync(MainActivity.this, request, null, mainExecutor,
                                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                                    @Override
                                    public void onResult(GetCredentialResponse response) {
                                        try {
                                            Credential credential = response.getCredential();
                                            if (!(credential instanceof CustomCredential)
                                                    || !GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())) {
                                                throw new IllegalStateException("Google no devolvió un ID token.");
                                            }
                                            GoogleIdTokenCredential googleCredential =
                                                    GoogleIdTokenCredential.createFrom(credential.getData());
                                            String idToken = googleCredential.getIdToken();
                                            if (idToken == null || idToken.isEmpty()) {
                                                throw new IllegalStateException("El ID token de Google está vacío.");
                                            }
                                            googleAuthInProgress = false;
                                            web.evaluateJavascript("window.__googleCredentialResult&&window.__googleCredentialResult("
                                                    + JSONObject.quote(idToken) + "," + JSONObject.quote(nonce) + ",null)", null);
                                        } catch (Throwable e) {
                                            sendGoogleAuthError(e.getMessage());
                                        }
                                    }

                                    @Override
                                    public void onError(GetCredentialException e) {
                                        sendGoogleAuthError(e.getMessage());
                                    }
                                });
                    } catch (Throwable e) {
                        sendGoogleAuthError(e.getMessage());
                    }
                }
            });
        }

        private void sendGoogleAuthError(String message) {
            googleAuthInProgress = false;
            if (web != null && pageReady) {
                String errorArg = JSONObject.quote(message == null ? "Error de autenticación" : message);
                web.evaluateJavascript("window.__googleCredentialResult&&window.__googleCredentialResult(null,null,"
                        + errorArg + ")", null);
            }
        }

        /** Compatibilidad para otros flujos OAuth que usan el callback deeplink. */
        @JavascriptInterface
        public void openAuth(final String url) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                    } catch (Exception e) {
                        Notifier.error(MainActivity.this, e);
                    }
                }
            });
        }

        /** Próximos episodios para el widget de la pantalla de inicio. */
        @JavascriptInterface
        public void widget(String json) {
            Notifier.prefs(MainActivity.this).edit().putString("widget", json).apply();
            try {
                NextWidget.refresh(getApplicationContext());
            } catch (Throwable e) {
                Notifier.error(getApplicationContext(), e);
            }
        }

        /**
         * Guarda un archivo (copia de datos, imagen de una tier list) en Descargas o Imágenes, carpeta Reelog.
         * Devuelve dónde se ha guardado o "error: …".
         */
        @JavascriptInterface
        public String saveFile(String base64, String name, String mime) {
            try {
                byte[] data = Base64.decode(base64, Base64.DEFAULT);
                String safe = name == null ? "reelog" : name.replaceAll("[^A-Za-z0-9._-]", "_");
                boolean image = mime != null && mime.startsWith("image/");
                if (Build.VERSION.SDK_INT >= 29) {
                    String dir = (image ? Environment.DIRECTORY_PICTURES : Environment.DIRECTORY_DOWNLOADS) + "/Reelog";
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.MediaColumns.DISPLAY_NAME, safe);
                    v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                    v.put(MediaStore.MediaColumns.RELATIVE_PATH, dir);
                    Uri coll = image ? MediaStore.Images.Media.EXTERNAL_CONTENT_URI : MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                    Uri uri = getContentResolver().insert(coll, v);
                    if (uri == null) {
                        return "error: no se pudo crear el archivo";
                    }
                    try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                        if (os == null) {
                            return "error: no se pudo escribir";
                        }
                        os.write(data);
                    }
                    return (image ? "Imágenes" : "Descargas") + "/Reelog";
                }
                File dir = getExternalFilesDir(image ? Environment.DIRECTORY_PICTURES : Environment.DIRECTORY_DOWNLOADS);
                if (dir == null) {
                    dir = getFilesDir();
                }
                File f = new File(dir, safe);
                try (FileOutputStream os = new FileOutputStream(f)) {
                    os.write(data);
                }
                return f.getAbsolutePath();
            } catch (Throwable e) {
                return "error: " + e.getMessage();
            }
        }

        /** Actualizador (solo el APK de GitHub): estado, comprobar ahora e instalar lo descargado. */
        @JavascriptInterface
        public String updateState() {
            return updater.stateJson();
        }

        @JavascriptInterface
        public void updateCheck() {
            updater.check(true);
        }

        @JavascriptInterface
        public void updateInstall() {
            updater.install();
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
        handleBack();
    }

    /** La app decide: cierra la ficha u hoja abierta, o vuelve a Inicio. Si no hay nada que cerrar, sale. */
    private void handleBack() {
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
