package io.github.pablocousep.cinevault;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

/** Widget de la pantalla de inicio: el siguiente episodio de las series que estás viendo y un botón de búsqueda. */
public class NextWidget extends AppWidgetProvider {

    private static final int[] ROWS = {R.id.w_row1, R.id.w_row2, R.id.w_row3};
    private static final int[] TITLES = {R.id.w_t1, R.id.w_t2, R.id.w_t3};
    private static final int[] EPS = {R.id.w_e1, R.id.w_e2, R.id.w_e3};

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) {
            m.updateAppWidget(id, build(c));
        }
    }

    /** Lo llama la app cuando cambian tus series. */
    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, NextWidget.class));
        if (ids == null) {
            return;
        }
        for (int id : ids) {
            m.updateAppWidget(id, build(c));
        }
    }

    private static PendingIntent open(Context c, String extra, String value, int code) {
        Intent i = new Intent(c, MainActivity.class);
        i.setAction("io.github.pablocousep.cinevault.WIDGET_" + code);   // cada botón con su propio intent
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (extra != null) {
            i.putExtra(extra, value);
        }
        return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static RemoteViews build(Context c) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_next);
        v.setOnClickPendingIntent(R.id.w_head, open(c, null, null, 9000));
        v.setOnClickPendingIntent(R.id.w_search, open(c, "search", "1", 9001));
        int n = 0;
        try {
            JSONArray a = new JSONArray(Notifier.prefs(c).getString("widget", "[]"));
            for (int i = 0; i < a.length() && n < ROWS.length; i++) {
                JSONObject o = a.getJSONObject(i);
                String k = o.optString("k", "");
                if (k.isEmpty()) {
                    continue;
                }
                v.setTextViewText(TITLES[n], o.optString("t", ""));
                v.setTextViewText(EPS[n], o.optString("e", ""));
                v.setViewVisibility(ROWS[n], View.VISIBLE);
                v.setOnClickPendingIntent(ROWS[n], open(c, "open", k, 9100 + n));
                n++;
            }
        } catch (Exception ignored) {
        }
        for (int i = n; i < ROWS.length; i++) {
            v.setViewVisibility(ROWS[i], View.GONE);
        }
        v.setViewVisibility(R.id.w_empty, n == 0 ? View.VISIBLE : View.GONE);
        return v;
    }
}
