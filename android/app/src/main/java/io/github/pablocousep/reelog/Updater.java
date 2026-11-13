package io.github.pablocousep.reelog;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.os.Build;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Actualizador del APK de GitHub (en la versión de Google Play está desactivado: BuildConfig.SELF_UPDATE).
 * Mira version.json en las releases públicas de pablocousep/reelog-releases; si hay un versionCode mayor,
 * descarga el APK en segundo plano, comprueba que es Reelog y de esa versión, y avisa a la app web.
 * Al pulsar «Instalar», Android pide confirmación y solo acepta un APK firmado con la misma clave.
 */
final class Updater {

    static final String ACTION_STATUS = "io.github.pablocousep.reelog.UPDATE_STATUS";
    private static final long MIN_GAP = 10 * 60 * 1000L;   // como mucho una comprobación cada 10 minutos

    private final Activity act;
    private final Listener listener;
    private String state = "none";      // none · checking · downloading · ready · installing · error
    private long remoteCode = 0;
    private int progress = 0;
    private String error = "";
    private long lastCheck = 0;
    private boolean busy = false;

    interface Listener { void onUpdateState(String json); }

    Updater(Activity act, Listener listener) {
        this.act = act;
        this.listener = listener;
        cleanOld();
    }

    static boolean enabled() {
        return BuildConfig.SELF_UPDATE && BuildConfig.UPDATE_BASE.startsWith("https://github.com/");
    }

    synchronized String stateJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("enabled", enabled());
            o.put("state", state);
            o.put("current", BuildConfig.VERSION_CODE);
            o.put("remote", remoteCode);
            o.put("progress", progress);
            o.put("error", error);
            return o.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    private void publish() {
        listener.onUpdateState(stateJson());
    }

    private synchronized void set(String s) {
        state = s;
    }

    /** Comprueba si hay versión nueva (force: aunque se haya mirado hace poco). */
    void check(final boolean force) {
        if (!enabled()) return;
        synchronized (this) {
            if (busy || "installing".equals(state)) return;
            if (!force && System.currentTimeMillis() - lastCheck < MIN_GAP) return;
            if ("ready".equals(state) && !force) return;
            busy = true;
            lastCheck = System.currentTimeMillis();
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    run0(force);
                } catch (Throwable e) {
                    synchronized (Updater.this) {
                        state = "error";
                        error = String.valueOf(e.getMessage());
                    }
                    publish();
                } finally {
                    synchronized (Updater.this) {
                        busy = false;
                    }
                }
            }
        }, "reelog-update").start();
    }

    private void run0(boolean force) throws Exception {
        if (force) {
            set("checking");
            publish();
        }
        JSONObject v = new JSONObject(new String(get(BuildConfig.UPDATE_BASE + "latest/download/version.json", 64 * 1024), "UTF-8"));
        long code = v.getLong("versionCode");
        synchronized (this) {
            remoteCode = code;
            error = "";
        }
        if (code <= BuildConfig.VERSION_CODE) {
            set("none");
            publish();
            return;
        }
        File apk = apkFile(code);
        if (apk.exists() && isValid(apk, code)) {
            set("ready");
            publish();
            return;
        }
        // Descarga en segundo plano
        synchronized (this) {
            state = "downloading";
            progress = 0;
        }
        publish();
        File tmp = new File(apk.getPath() + ".part");
        download(BuildConfig.UPDATE_BASE + "latest/download/reelog.apk", tmp);
        if (!isValid(tmp, code)) {
            tmp.delete();
            throw new Exception("El archivo descargado no es la versión esperada");
        }
        if (!tmp.renameTo(apk)) throw new Exception("No se pudo guardar la actualización");
        set("ready");
        publish();
    }

    /** Instala la versión descargada: Android muestra su propia confirmación. */
    void install() {
        if (!enabled()) return;
        final long code;
        synchronized (this) {
            if (!"ready".equals(state)) return;
            code = remoteCode;
            state = "installing";
        }
        publish();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    File apk = apkFile(code);
                    PackageInstaller pi = act.getPackageManager().getPackageInstaller();
                    PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                    p.setAppPackageName(act.getPackageName());
                    if (Build.VERSION.SDK_INT >= 31) {
                        p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
                    }
                    int id = pi.createSession(p);
                    PackageInstaller.Session s = pi.openSession(id);
                    try (InputStream in = new FileInputStream(apk); OutputStream out = s.openWrite("reelog.apk", 0, apk.length())) {
                        byte[] buf = new byte[64 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        s.fsync(out);
                    }
                    Intent i = new Intent(act, MainActivity.class).setAction(ACTION_STATUS);
                    int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                    PendingIntent pend = PendingIntent.getActivity(act, 41, i, flags);
                    s.commit(pend.getIntentSender());
                    s.close();
                } catch (Throwable e) {
                    synchronized (Updater.this) {
                        state = "ready";
                        error = String.valueOf(e.getMessage());
                    }
                    publish();
                }
            }
        }, "reelog-install").start();
    }

    /** Respuesta del instalador de Android (llega a MainActivity como intent). */
    void onStatus(Intent i) {
        int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                try {
                    act.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    return;
                } catch (Exception ignored) {
                }
            }
        }
        // Cancelado o fallido: se puede volver a intentar
        synchronized (this) {
            state = "ready";
            String msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            error = st == PackageInstaller.STATUS_FAILURE_ABORTED ? "" : (msg == null ? "" : msg);
        }
        publish();
    }

    // ---------- utilidades ----------

    private File dir() {
        File d = new File(act.getCacheDir(), "updates");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private File apkFile(long code) {
        return new File(dir(), "reelog-" + code + ".apk");
    }

    /** Borra descargas de versiones que ya están instaladas. */
    private void cleanOld() {
        File[] fs = dir().listFiles();
        if (fs == null) return;
        for (File f : fs) {
            String n = f.getName();
            if (n.endsWith(".part")) {
                f.delete();
                continue;
            }
            try {
                long c = Long.parseLong(n.replace("reelog-", "").replace(".apk", ""));
                if (c <= BuildConfig.VERSION_CODE) f.delete();
            } catch (Exception e) {
                f.delete();
            }
        }
    }

    /** El APK tiene que ser Reelog y de la versión anunciada (la firma la comprueba Android al instalar). */
    private boolean isValid(File f, long code) {
        PackageInfo info = act.getPackageManager().getPackageArchiveInfo(f.getPath(), 0);
        if (info == null || !act.getPackageName().equals(info.packageName)) return false;
        long c = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
        return c == code;
    }

    private static HttpURLConnection open(String url) throws Exception {
        if (!url.startsWith(BuildConfig.UPDATE_BASE)) throw new Exception("Origen no permitido");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);   // GitHub redirige a su CDN (también https)
        c.setRequestProperty("User-Agent", "Reelog-Android");
        c.setRequestProperty("Cache-Control", "no-cache");
        if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
        if (!"https".equals(c.getURL().getProtocol())) throw new Exception("Conexión no segura");
        return c;
    }

    private static byte[] get(String url, int max) throws Exception {
        HttpURLConnection c = open(url);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > max) throw new Exception("Respuesta demasiado grande");
            }
            return out.toByteArray();
        } finally {
            c.disconnect();
        }
    }

    private void download(String url, File to) throws Exception {
        HttpURLConnection c = open(url);
        long total = c.getContentLength();
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[64 * 1024];
            long done = 0;
            int n, last = -1;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                done += n;
                if (done > 200L * 1024 * 1024) throw new Exception("Archivo demasiado grande");
                if (total > 0) {
                    int p = (int) (done * 100 / total);
                    if (p != last && p % 5 == 0) {
                        last = p;
                        synchronized (this) {
                            progress = p;
                        }
                        publish();
                    }
                }
            }
        } finally {
            c.disconnect();
        }
    }
}
