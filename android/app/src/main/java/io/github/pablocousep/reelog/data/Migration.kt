package io.github.pablocousep.reelog.data

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * La versión anterior de la app guardaba todo en el localStorage de su WebView (file:///android_asset/).
 * La primera vez que se abre la versión nativa, se carga una página vacía del mismo origen, se leen
 * esas claves y se pasan a los archivos de la app. Así nadie pierde su biblioteca al actualizar.
 */
object Migration {
    private val KEYS = mapOf(
        "reelog_v3" to Store.FILE, "reelog_sync" to "reelog_sync.json", "reelog_news" to "reelog_news.json",
        "reelog_pv" to "reelog_pv.json", "reelog_imdb" to "reelog_imdb.json", "reelog_omdb_day" to "reelog_omdb_day.json", "reelog_now" to "reelog_now.json")

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun fromWebView(ctx: Context): Boolean {
        val json = withTimeoutOrNull(8000) {
            suspendCancellableCoroutine<String?> { cont ->
                val w = WebView(ctx)
                w.settings.javaScriptEnabled = true
                w.settings.domStorageEnabled = true
                w.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        val js = "(function(){var o={};for(var i=0;i<localStorage.length;i++){var k=localStorage.key(i);" +
                            "if(k&&(k.indexOf('reelog_')==0||k.indexOf('cinevault_')==0))o[k]=localStorage.getItem(k);}return JSON.stringify(o);})()"
                        view.evaluateJavascript(js) { r ->
                            if (cont.isActive) cont.resume(r)
                            view.destroy()
                        }
                    }
                }
                w.loadUrl("file:///android_asset/migrar.html")
                cont.invokeOnCancellation { try { w.destroy() } catch (e: Exception) { } }
            }
        } ?: return false
        return try {
            // evaluateJavascript devuelve el resultado como literal JSON (una cadena entre comillas)
            val o = JSONObject(org.json.JSONTokener(json).nextValue() as? String ?: return false)
            if (o.length() == 0) return false
            KEYS.forEach { (ls, file) ->
                val v = o.strOrNull(ls) ?: o.strOrNull("cinevault_" + ls.removePrefix("reelog_"))
                if (v != null) Kv.write(file, v)
            }
            o.has("reelog_v3") || o.has("cinevault_v3")
        } catch (e: Exception) { false }
    }
}
