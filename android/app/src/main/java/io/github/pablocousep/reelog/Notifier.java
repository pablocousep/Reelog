package io.github.pablocousep.reelog;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Icon;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Avisos del sistema. Cada pocas horas (aunque la app esté cerrada) consulta en TMDB lo que sigues
 * y notifica lo que ha cambiado desde la última vez: episodios nuevos, temporadas anunciadas,
 * fechas de estreno, estrenos y cambios de estado. La primera vez que ve un título solo guarda su estado.
 */
final class Notifier {

    static final String PREFS = "reelog_notif";
    static final String CHANNEL = "novedades";
    static final int JOB_ID = 4242;
    static final long PERIOD = 4L * 60 * 60 * 1000;   // cada 4 horas; Android puede retrasarlo para ahorrar batería
    static final String PERM = "android.permission.POST_NOTIFICATIONS";
    private static final int MAX_ITEMS = 60;
    private static final String[] MES = {"ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"};

    private Notifier() {
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean enabled(Context c) {
        return prefs(c).getBoolean("enabled", false);
    }

    /** ¿Puede la app mostrar notificaciones? (permiso de Android 13+ y que no estén bloqueadas en Ajustes) */
    static boolean permitted(Context c) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(PERM) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm == null || nm.areNotificationsEnabled();
    }

    /** Programa (o cancela) la comprobación periódica según el interruptor de Ajustes. */
    static void schedule(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) {
            return;
        }
        if (!enabled(c)) {
            js.cancel(JOB_ID);
            return;
        }
        for (JobInfo j : js.getAllPendingJobs()) {
            if (j.getId() == JOB_ID && j.getIntervalMillis() == PERIOD) {
                return;   // ya está programada
            }
        }
        ComponentName svc = new ComponentName(c, CheckService.class);
        try {
            // Con conexión y sobreviviendo a reinicios del móvil
            js.schedule(new JobInfo.Builder(JOB_ID, svc).setPeriodic(PERIOD)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
        } catch (Throwable e) {
            error(c, e);
            try {
                // Plan B: sin condiciones (si no hay red, la comprobación simplemente no hace nada)
                js.schedule(new JobInfo.Builder(JOB_ID, svc).setPeriodic(PERIOD).build());
            } catch (Throwable e2) {
                error(c, e2);
            }
        }
    }

    /** Guarda el último error (se ve en Ajustes) en vez de cerrar la app. */
    static void error(Context c, Throwable e) {
        try {
            prefs(c).edit().putString("err", e.getClass().getSimpleName() + ": " + e.getMessage()).apply();
        } catch (Throwable ignored) {
        }
    }

    /** Comprueba lo que sigues y muestra los avisos. Devuelve cuántas notificaciones ha mostrado. */
    static synchronized int check(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.getBoolean("enabled", false)) {
            return 0;
        }
        int shown = 0;
        try {
            JSONObject follow = new JSONObject(p.getString("follow", "{}"));
            String key = follow.optString("key", "");
            JSONArray items = follow.optJSONArray("items");
            if (key.isEmpty() || items == null) {
                return 0;
            }
            JSONArray prov = follow.optJSONArray("prov");   // plataformas que paga el usuario
            boolean wantProv = prov != null && prov.length() > 0;
            JSONObject snaps = new JSONObject(p.getString("snaps", "{}"));
            JSONObject next = new JSONObject();
            String today = today();
            boolean canShow = permitted(c);

            for (int i = 0; i < items.length() && i < MAX_ITEMS; i++) {
                JSONObject it = items.optJSONObject(i);
                if (it == null) {
                    continue;
                }
                String k = it.optString("k", "");
                if (!k.matches("[mt]\\d+")) {
                    continue;
                }
                boolean tv = k.charAt(0) == 't';
                JSONObject old = snaps.optJSONObject(k);
                JSONObject d;
                try {
                    boolean pend = wantProv && it.optInt("w", 0) == 1;
                    d = get("https://api.themoviedb.org/3/" + (tv ? "tv/" : "movie/") + k.substring(1) + "?language=es-ES"
                            + (pend ? "&append_to_response=watch/providers" : ""), key);
                } catch (Exception e) {
                    if (old != null) {
                        next.put(k, old);   // sin red o error puntual: se conserva lo que había
                    }
                    continue;
                }
                String name = d.optString(tv ? "name" : "title", it.optString("t", "Reelog"));
                List<String> msgs = new ArrayList<String>();
                JSONObject sn = tv ? diffTv(d, old, msgs) : diffMovie(d, old, today, msgs);
                if (wantProv && it.optInt("w", 0) == 1) {
                    diffProv(d, old, sn, prov, msgs);
                }
                next.put(k, sn);
                if (!msgs.isEmpty() && canShow) {
                    show(c, k, name, join(msgs), d.optString("poster_path", ""));
                    shown++;
                }
            }
            p.edit().putString("snaps", next.toString()).putLong("last", System.currentTimeMillis()).apply();
        } catch (Throwable e) {
            error(c, e);
        }
        return shown;
    }

    private static JSONObject diffTv(JSONObject d, JSONObject old, List<String> msgs) throws Exception {
        JSONObject sn = new JSONObject();
        JSONObject la = d.optJSONObject("last_episode_to_air");
        JSONObject ne = d.optJSONObject("next_episode_to_air");
        String st = d.optString("status", "");
        int ns = d.optInt("number_of_seasons", 0);
        sn.put("st", st);
        sn.put("ns", ns);
        if (la != null) {
            sn.put("ls", la.optInt("season_number"));
            sn.put("le", la.optInt("episode_number"));
        }
        if (ne != null) {
            sn.put("xs", ne.optInt("season_number"));
            sn.put("xe", ne.optInt("episode_number"));
            sn.put("xd", ne.optString("air_date", ""));
        }
        if (old == null) {
            return sn;
        }
        // Episodio nuevo emitido
        if (la != null && sn.optInt("ls") * 1000 + sn.optInt("le") > old.optInt("ls") * 1000 + old.optInt("le")) {
            String ep = la.optString("name", "");
            msgs.add("Nuevo episodio: T" + sn.optInt("ls") + " · E" + sn.optInt("le")
                    + (ep.isEmpty() || ep.startsWith("Episodio") ? "" : " «" + ep + "»") + " ya disponible");
        }
        // Temporada nueva anunciada
        if (ns > old.optInt("ns") && old.optInt("ns") > 0) {
            msgs.add("Anunciada la temporada " + ns);
        }
        // Fecha de estreno de temporada (primer episodio) nueva o cambiada
        if (ne != null && sn.optInt("xe") == 1 && !sn.optString("xd").isEmpty()
                && !(sn.optInt("xs") == old.optInt("xs") && sn.optString("xd").equals(old.optString("xd")))) {
            msgs.add("La temporada " + sn.optInt("xs") + " se estrena el " + fecha(sn.optString("xd")));
        }
        // Cambios de estado
        String ost = old.optString("st", "");
        if (!st.equals(ost) && !ost.isEmpty()) {
            if ("Returning Series".equals(st) && ("Ended".equals(ost) || "Canceled".equals(ost))) {
                msgs.add("¡Renovada!");
            } else if ("Ended".equals(st)) {
                msgs.add("La serie ha terminado");
            } else if ("Canceled".equals(st)) {
                msgs.add("La serie ha sido cancelada");
            }
        }
        return sn;
    }

    private static JSONObject diffMovie(JSONObject d, JSONObject old, String today, List<String> msgs) throws Exception {
        JSONObject sn = new JSONObject();
        String st = d.optString("status", "");
        String rd = d.optString("release_date", "");
        sn.put("st", st);
        sn.put("rd", rd);
        boolean released = "Released".equals(st) || (!rd.isEmpty() && rd.compareTo(today) <= 0);
        if (old == null) {
            sn.put("rel", released);
            return sn;
        }
        boolean rel = old.optBoolean("rel", false);
        if (!rel && released) {
            msgs.add(rd.equals(today) ? "Se estrena hoy" : "¡Ya se ha estrenado!");
            rel = true;
        } else if (!rel && !rd.isEmpty() && rd.compareTo(today) > 0 && !rd.equals(old.optString("rd"))) {
            msgs.add(old.optString("rd").isEmpty() ? "Ya tiene fecha de estreno: " + fecha(rd) : "Nueva fecha de estreno: " + fecha(rd));
        }
        if ("Canceled".equals(st) && !"Canceled".equals(old.optString("st"))) {
            msgs.add("La película ha sido cancelada");
        }
        sn.put("rel", rel);
        return sn;
    }

    /** Algo pendiente ha llegado a una de las plataformas del usuario (incluido en la suscripción, gratis o con anuncios). */
    private static void diffProv(JSONObject d, JSONObject old, JSONObject sn, JSONArray prov, List<String> msgs) throws Exception {
        JSONObject wp = d.optJSONObject("watch/providers");
        JSONObject es = wp == null ? null : wp.optJSONObject("results");
        es = es == null ? null : es.optJSONObject("ES");
        JSONArray now = new JSONArray();
        java.util.Map<Integer, String> names = new java.util.HashMap<Integer, String>();
        if (es != null) {
            for (String t : new String[]{"flatrate", "free", "ads"}) {
                JSONArray a = es.optJSONArray(t);
                for (int i = 0; a != null && i < a.length(); i++) {
                    JSONObject o = a.optJSONObject(i);
                    if (o == null || names.containsKey(o.optInt("provider_id"))) {
                        continue;
                    }
                    names.put(o.optInt("provider_id"), o.optString("provider_name", ""));
                    now.put(o.optInt("provider_id"));
                }
            }
        }
        sn.put("pv", now);
        JSONArray before = old == null ? null : old.optJSONArray("pv");
        if (before == null) {
            return;   // primera vez: solo se apunta cómo está
        }
        java.util.Set<Integer> had = new java.util.HashSet<Integer>();
        for (int i = 0; i < before.length(); i++) {
            had.add(before.optInt(i));
        }
        for (int i = 0; i < prov.length(); i++) {
            int id = prov.optInt(i);
            if (names.containsKey(id) && !had.contains(id)) {
                msgs.add("Ya está en " + names.get(id));
            }
        }
    }

    /** Notificación de ejemplo para comprobar que todo funciona. */
    static void test(Context c) {
        try {
            show(c, "test", "Reelog", "Así te avisaremos de los episodios nuevos, temporadas anunciadas y estrenos de lo que sigues.", "");
        } catch (Throwable e) {
            error(c, e);
        }
    }

    static void channel(Context c) {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null || nm.getNotificationChannel(CHANNEL) != null) {
                return;
            }
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Novedades de lo que sigues", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("Episodios nuevos, temporadas anunciadas, fechas de estreno y estrenos");
            nm.createNotificationChannel(ch);
        } catch (Throwable e) {
            error(c, e);
        }
    }

    @SuppressWarnings("deprecation")
    private static void show(Context c, String k, String title, String text, String posterPath) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        channel(c);
        Intent open = new Intent(c, ReelogActivity.class)
                .setAction("reelog.OPEN." + k)
                .putExtra("open", k)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, k.hashCode(), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CHANNEL) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat_reelog)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setColor(0xFF3B82F6)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setShowWhen(true)
                .setWhen(System.currentTimeMillis());
        if (Build.VERSION.SDK_INT < 26) {
            b.setDefaults(Notification.DEFAULT_ALL);
        }
        if (posterPath != null && !posterPath.isEmpty()) {
            Bitmap poster = bitmap("https://image.tmdb.org/t/p/w185" + posterPath);
            if (poster != null) {
                b.setLargeIcon(poster);
            }
        }
        nm.notify(k.hashCode(), b.build());
    }

    /** Icono de la barra de estado: silueta blanca (un «play» dentro de un marco redondeado). */
    private static JSONObject get(String url, String key) throws Exception {
        boolean bearer = key.length() > 60;
        if (!bearer) {
            url += (url.contains("?") ? "&" : "?") + "api_key=" + URLEncoder.encode(key, "UTF-8");
        }
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(20000);
        h.setRequestProperty("Accept", "application/json");
        if (bearer) {
            h.setRequestProperty("Authorization", "Bearer " + key);
        }
        try {
            if (h.getResponseCode() != 200) {
                throw new IOException("HTTP " + h.getResponseCode());
            }
            return new JSONObject(read(h.getInputStream()));
        } finally {
            h.disconnect();
        }
    }

    private static Bitmap bitmap(String url) {
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(url).openConnection();
            h.setConnectTimeout(10000);
            h.setReadTimeout(15000);
            InputStream in = h.getInputStream();
            try {
                return BitmapFactory.decodeStream(in);
            } finally {
                in.close();
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (h != null) {
                h.disconnect();
            }
        }
    }

    private static String read(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toString("UTF-8");
        } finally {
            in.close();
        }
    }

    private static String join(List<String> msgs) {
        StringBuilder sb = new StringBuilder();
        for (String m : msgs) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(m);
        }
        return sb.toString();
    }

    private static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    /** "2026-12-12" → "12 dic" (con el año si no es el actual). */
    static String fecha(String iso) {
        try {
            String[] p = iso.split("-");
            int m = Integer.parseInt(p[1]);
            String s = Integer.parseInt(p[2]) + " " + MES[m - 1];
            return p[0].equals(today().substring(0, 4)) ? s : s + " de " + p[0];
        } catch (Exception e) {
            return iso;
        }
    }
}
