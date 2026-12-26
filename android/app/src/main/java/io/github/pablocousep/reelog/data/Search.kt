package io.github.pablocousep.reelog.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val DATA = Cloud.URL + "/functions/v1/data"

/** Imágenes: las que ya están en nuestro servidor se piden allí en vez de al proveedor (OWN de la web). Las que se enseñan desde el
 *  proveedor se le apuntan, y él las guarda para la próxima vez. En la biblioteca se guarda siempre la dirección del proveedor */
object Pics {
    private const val BASE = Cloud.URL + "/storage/v1/object/public/covers/"
    private const val FILE = "reelog_own.json"
    private val HOST = Regex("^https://(image\\.tmdb\\.org|images\\.igdb\\.com|covers\\.openlibrary\\.org|s4\\.anilist\\.co)/.+")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val own: MutableSet<String> by lazy {
        val s = LinkedHashSet<String>()
        try { Kv.read(FILE)?.let { t -> val a = JSONArray(t); for (i in 0 until a.length()) s.add(a.optString(i)) } } catch (_: Exception) { }
        s
    }
    private val shown = HashSet<String>(); private val queue = ArrayDeque<String>()
    private var saving: Job? = null; private var sending: Job? = null

    /** La dirección desde la que pedir una imagen: la nuestra si la tenemos */
    fun of(url: String): String = if (url.startsWith("https://") && synchronized(own) { url.substring(8) in own }) BASE + url.substring(8) else url
    fun add(l: JSONArray?) {
        if (l == null || l.length() == 0) return
        synchronized(own) { for (i in 0 until l.length()) l.optString(i).let { own.remove(it); own.add(it) } }
        save()
    }
    /** La nuestra ha fallado: vuelve la del proveedor */
    fun drop(url: String) { synchronized(own) { own.remove(url.removePrefix("https://")) }; save() }
    @Synchronized private fun save() {
        saving?.cancel()
        saving = scope.launch { delay(2000); Kv.write(FILE, synchronized(own) { JSONArray(own.toList().takeLast(4000)) }.toString()) }
    }
    /** Se ha enseñado una imagen del proveedor */
    @Synchronized fun shown(url: String) {
        if (!HOST.matches(url) || !shown.add(url)) return
        queue.add(url.substring(8))
        if (sending?.isActive != true) sending = scope.launch { do { delay(2500) } while (send()) }
    }
    @Synchronized private fun take(): List<String> = List(minOf(80, queue.size)) { queue.removeFirst() }
    private fun send(): Boolean {
        val l = take(); if (l.isEmpty()) return false
        try {
            val body = JSONObject().put("img", JSONArray(l)).toString().toRequestBody("application/json".toMediaType())
            Net.http.newCall(Request.Builder().url(DATA).header("apikey", Cloud.KEY).post(body).build()).execute().use { r ->
                if (r.isSuccessful) add(JSONObject(r.body!!.string()).optJSONArray("img"))
            }
        } catch (_: Exception) { }
        return true
    }
}

/** Nuestra función «data» (sget de la web): contesta con lo guardado, ya comparado con el proveedor, y dice qué imágenes son nuestras.
 *  Si no contesta, se pregunta al proveedor como siempre */
object Search {
    private val off = ConcurrentHashMap<String, Long>()

    /** Llamar fuera del hilo principal */
    fun get(sec: String, params: Map<String, String>): Any {
        val g = if (sec == "tmdb") "api" else sec
        if (System.currentTimeMillis() < (off[g] ?: 0L)) throw HttpError(0, "pausa")
        val b = DATA.toHttpUrl().newBuilder(); params.forEach { (k, v) -> b.addQueryParameter(k, v) }; b.addQueryParameter("sec", sec)
        val http = Net.http.newBuilder().callTimeout(if (g == "api" || g == "imdb") 9 else 15, TimeUnit.SECONDS).build()
        http.newCall(Request.Builder().url(b.build()).header("apikey", Cloud.KEY).build()).execute().use { r ->
            if (r.code in setOf(402, 404, 429, 503, 546)) off[g] = System.currentTimeMillis() + 600_000   // sin función, sin clave o sin cupo: diez minutos sin insistir
            if (!r.isSuccessful) throw HttpError(r.code, "HTTP ${r.code}")
            val j = JSONObject(r.body!!.string())
            if (j.has("status")) throw HttpError(j.optInt("status"), "HTTP ${j.optInt("status")}", "proveedor")
            Pics.add(j.optJSONArray("img"))
            return j.get("d")
        }
    }
    private suspend fun <T> or(sec: String, params: Map<String, String>, direct: suspend () -> T): T {
        try { @Suppress("UNCHECKED_CAST") return withContext(Dispatchers.IO) { get(sec, params) } as T }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { if (e is HttpError && e.code == "proveedor") throw e; return direct() }   // el proveedor no lo tiene: preguntarle otra vez no sirve
    }

    /** Cualquier consulta a TMDB */
    suspend fun api(path: String, params: Map<String, Any>, direct: suspend () -> JSONObject): JSONObject =
        or("api", params.mapValues { it.value.toString() } + ("path" to path), direct)
    suspend fun tmdb(type: String, q: String, page: Int, direct: suspend () -> JSONObject): JSONObject = or("tmdb", mapOf("type" to type, "q" to q, "p" to "$page"), direct)
    /** sec: games o books */
    suspend fun list(sec: String, q: String, direct: suspend () -> Any): Any = or(sec, mapOf("q" to q), direct)
    /** La nota de IMDb; null si hay que preguntarla directamente */
    suspend fun imdb(id: String): JSONObject? = or<JSONObject?>("imdb", mapOf("id" to id)) { null }
}
