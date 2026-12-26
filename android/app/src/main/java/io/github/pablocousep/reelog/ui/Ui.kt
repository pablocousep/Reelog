package io.github.pablocousep.reelog.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import io.github.pablocousep.reelog.data.Bus
import io.github.pablocousep.reelog.data.Checkin
import io.github.pablocousep.reelog.data.Chk
import io.github.pablocousep.reelog.data.Cloud
import io.github.pablocousep.reelog.data.Dates
import io.github.pablocousep.reelog.data.Store
import io.github.pablocousep.reelog.data.Title
import io.github.pablocousep.reelog.data.Tmdb
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Filtros del Inicio de Juegos: dónde jugar (p), género (g) y nota mínima */
data class GFilters(val p: String = "", val g: String = "", val min: Int = 0) {
    val count get() = (if (p.isNotEmpty()) 1 else 0) + (if (g.isNotEmpty()) 1 else 0) + (if (min > 0) 1 else 0)
    /** Cómo se dice en los avisos: «en tus plataformas» si solo filtras por las tuyas */
    val note get() = if (p == "mine" && g.isEmpty() && min == 0) "en tus plataformas" else "con estos filtros"
    fun pass(m: io.github.pablocousep.reelog.data.Title) = (p.isEmpty() || io.github.pablocousep.reelog.data.GPlat.on(m, p)) && (g.isEmpty() || g in m.genres) && (min == 0 || m.rating >= min)
    companion object {
        val PL = listOf("mine" to "Mis plataformas", "pc" to "Windows", "ps5" to "PS5", "ps4" to "PS4", "xsx" to "Xbox Series", "xone" to "Xbox One", "sw2" to "Switch 2", "sw" to "Switch", "movil" to "Móvil")
        val GEN = listOf("Acción", "Aventura", "Rol", "Disparos", "Plataformas", "Deportes", "Carreras", "Lucha", "Estrategia", "Simulación", "Puzle", "Terror", "Mundo abierto", "Indie")
        fun load(): GFilters = try {
            val o = io.github.pablocousep.reelog.data.Kv.read("reelog_gf")?.let { org.json.JSONObject(it) }
            if (o != null) GFilters(o.optString("p"), o.optString("g"), o.optInt("min"))
            else GFilters(p = if (io.github.pablocousep.reelog.data.Kv.read("reelog_gmf") == "1") "mine" else "")   // antes era el botón «Solo en mis plataformas»
        } catch (e: Exception) { GFilters() }
    }
}

/** Hojas que suben desde abajo (las .sheet de la web) */
sealed class Sheet {
    data object Settings : Sheet()
    data object Filters : Sheet()
    data object GFilters : Sheet()
    data object BFilters : Sheet()
    /** ¿Por qué página (capítulo, volumen) vas? */
    data class Pg(val k: String) : Sheet()
    data object Data : Sheet()
    data object Account : Sheet()
    data object NewPassword : Sheet()
    data object MyProv : Sheet()
    data object GPlats : Sheet()
    data object HomeEdit : Sheet()
    data object AppIcon : Sheet()
    data object EpiPicker : Sheet()
    data class When(val title: String, val sub: String, val airDate: String?, val airMany: Boolean, val game: Boolean = false, val done: String = "") : Sheet()
    data class Rate(val k: String) : Sheet()
    data class Pick(val k: String) : Sheet()
    data class NewList(val add: String?) : Sheet()
    data class EditList(val id: String) : Sheet()
    data class Poll(val k: String, val s: Int, val e: Int) : Sheet()
    data class DiaryEdit(val id: String) : Sheet()
    data class Person(val id: Int) : Sheet()
    data object Stats : Sheet()
    data class SoSetup(val edit: Boolean) : Sheet()
    data object Friends : Sheet()
    data object News : Sheet()
    data class Recommend(val k: String) : Sheet()
    data class Report(val id: String) : Sheet()
    data class Year(val y: String?) : Sheet()
    data class ShareImage(val title: String) : Sheet()
}

/** Respuesta de «¿Cuándo lo viste?»: now | air | date */
data class WhenChoice(val mode: String, val date: String? = null)

fun stampOf(c: WhenChoice, airDate: String?): String = when {
    c.mode == "date" -> c.date!!
    c.mode == "air" && !airDate.isNullOrEmpty() && airDate <= Dates.today() -> airDate
    else -> Dates.nowStamp()
}

data class Snack(val text: String, val action: String, val run: () -> Unit)

/** Estado de la interfaz: pestaña, ficha abierta, hojas, avisos */
/** Pestañas de cada sección */
fun tabIds(s: String) = when (s) {
    io.github.pablocousep.reelog.data.Sec.GAMES -> listOf("home", "games", "activity", "library")
    io.github.pablocousep.reelog.data.Sec.BOOKS -> listOf("home", "books", "activity", "library")
    else -> listOf("home", "progress", "movies", "activity", "library")
}

object Ui {
    var tab by mutableStateOf("home")
    /** Sección activa (cine | games): se recuerda en este dispositivo */
    var sec by mutableStateOf(io.github.pablocousep.reelog.data.Kv.read("reelog_sec") ?: "cine")
    /** Menú de secciones abierto (sale de la burbuja junto a la barra) */
    var secMenu by mutableStateOf(false)
    init { io.github.pablocousep.reelog.data.Tmdb.useSec(sec) }
    fun pickSec(s: String) {
        secMenu = false
        if (s == sec) return
        sec = s; io.github.pablocousep.reelog.data.Kv.write("reelog_sec", s)
        io.github.pablocousep.reelog.data.Tmdb.useSec(s)
        // Entre Cine y Anime las pestañas son las mismas; con Videojuegos o Libros, a Inicio si la pestaña no existe allí
        if (tab !in tabIds(s)) tab = "home"
        libList = null; detail.clear(); pf.clear(); stopTrailer()
    }
    val detail = mutableStateListOf<String>()       // pila de fichas abiertas
    /** Perfiles abiertos como páginas, como en Instagram (el último a la vista). La sección sigue debajo tal como estaba */
    val pf = mutableStateListOf<String>()
    /** Tu perfil en modo edición: el nombre, el usuario y la biografía pasan a ser campos en el propio perfil */
    var pfEdit by mutableStateOf(false)
    fun openProfile(id: String) {
        sheet = null; detail.clear()   // desde una ficha: la ficha se cierra y se abre el perfil
        if (pf.lastOrNull() == id) return
        pfEdit = false; pf.add(id); Haptic.tick()
    }
    fun closeProfile() { pfEdit = false; if (pf.isNotEmpty()) pf.removeAt(pf.size - 1) }
    val openKey get() = detail.lastOrNull()
    var sheet by mutableStateOf<Sheet?>(null)
    var toast by mutableStateOf<String?>(null); private var toastJob: Job? = null
    var snack by mutableStateOf<Snack?>(null); private var snackJob: Job? = null
    var libList by mutableStateOf<String?>(null)
    var gameTab by mutableStateOf("a")
    var progTab by mutableStateOf("a"); var movTab by mutableStateOf("a")
    /** Buscador de amigos de Actividad (y un contador para ponerle el cursor) */
    var soQ by mutableStateOf(""); var focusSoQ by mutableStateOf(0)
    var wlFilter by mutableStateOf("all")
    /** Filtros del Inicio de Juegos (botón de filtrar, como en Cine y series). Se guardan en este dispositivo */
    var gf by mutableStateOf(GFilters.load())
    /** Filtros del Inicio de Libros: tipo y género */
    var bf by mutableStateOf(io.github.pablocousep.reelog.data.BFilters.load())
    fun saveBf(v: io.github.pablocousep.reelog.data.BFilters) {
        val g = if (io.github.pablocousep.reelog.data.BFilters.genOk(v.g, v.t)) v.g else ""
        bf = v.copy(g = g); io.github.pablocousep.reelog.data.Books.resetBrowse()
        io.github.pablocousep.reelog.data.Kv.write("reelog_bf", org.json.JSONObject().put("t", bf.t).put("g", bf.g).toString())
    }
    fun saveGf(v: GFilters) {
        gf = v
        io.github.pablocousep.reelog.data.Kv.write("reelog_gf", org.json.JSONObject().put("p", v.p).put("g", v.g).put("min", v.min).toString())
        io.github.pablocousep.reelog.data.Kv.write("reelog_gmf", null)
    }
    /** Modo de una lista propia: grid, sort o tier (lmode de la web) y carátula elegida en la tier list */
    var lmode by mutableStateOf("grid")
    var tierSel by mutableStateOf<String?>(null)
    var trailer by mutableStateOf<String?>(null)   // vídeo de YouTube que se está reproduciendo
    var trailerKey by mutableStateOf<String?>(null) // ficha a la que pertenece
    /** Sitio del banner de su ficha (en la pantalla): ahí se reproduce; si no está a la vista, va a una esquina */
    var trailerDock by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    var trailerTop by mutableIntStateOf(0)          // pide a la ficha que suba al principio
    fun playTrailer(id: String, k: String) { trailerKey = k; trailer = id; trailerTop++ }
    fun stopTrailer() { trailer = null; trailerKey = null; trailerFull = 0 }
    var trailerFull by mutableIntStateOf(0)        // 0 normal; 1 o 2: a pantalla completa en horizontal (un lado u otro)
    var trailerHold = false                        // salió de pantalla completa con «atrás»: espera a que vuelva a estar vertical
    var curSeason by mutableStateOf(1); var curEp by mutableStateOf(1)
    var focusSearch by mutableStateOf(0)
    private var whenRes: CompletableDeferred<WhenChoice?>? = null
    private val scope get() = Cloud.scope

    fun show(msg: String) {
        toast = msg; toastJob?.cancel()
        toastJob = scope.launch { delay(1800); toast = null }
    }
    fun snack(s: Snack) {
        toast = null; snack = s; snackJob?.cancel()
        snackJob = scope.launch { delay(6000); snack = null }
    }
    fun hideSnack() { snackJob?.cancel(); snack = null }

    fun open(k: String) {
        val m = Store.item(k) ?: return
        sheet = null
        if (openKey == k) return
        detail.add(k)
        val n = Store.nextEp(m)
        curSeason = n?.s ?: m.seasons?.firstOrNull()?.n ?: 1; curEp = n?.e ?: 1
        if (m.isGame) { scope.launch { io.github.pablocousep.reelog.data.Games.ensureFull(m) }; return }
        if (m.isBook) { scope.launch { io.github.pablocousep.reelog.data.Books.ensureFull(m) }; return }
        scope.launch {
            val was = m.full
            if (!was) Tmdb.connected()
            Tmdb.ensureFull(m)
            if (!was && m.full && openKey == k) { val n2 = Store.nextEp(m); curSeason = n2?.s ?: m.seasons?.firstOrNull()?.n ?: 1; curEp = n2?.e ?: 1 }
            io.github.pablocousep.reelog.data.Imdb.want(k)
        }
    }
    fun closeDetail() { hideSnack(); if (detail.isNotEmpty()) detail.removeAt(detail.size - 1) }

    /** Pregunta cuándo se vio. null si se cancela */
    suspend fun askWhen(title: String, sub: String, airDate: String? = null, airMany: Boolean = false, game: Boolean = false, done: String = ""): WhenChoice? {
        whenRes?.complete(null)
        val d = CompletableDeferred<WhenChoice?>(); whenRes = d
        sheet = Sheet.When(title, sub, airDate, airMany, game, done)
        return d.await()
    }
    fun answerWhen(c: WhenChoice?) { val d = whenRes; whenRes = null; if (sheet is Sheet.When) sheet = null; d?.complete(c) }
    fun closeSheet() { if (sheet is Sheet.When) answerWhen(null) else sheet = null }

    /** Botón atrás de Android: cierra hoja, ficha, lista o vuelve a Inicio. false = salir */
    fun back(): Boolean {
        if (trailerFull != 0) { trailerFull = 0; trailerHold = true; return true }
        if (secMenu) { secMenu = false; return true }
        if (sheet != null) { closeSheet(); return true }
        if (detail.isNotEmpty()) { closeDetail(); return true }
        if (pf.isNotEmpty() && pfEdit) { pfEdit = false; return true }
        if (pf.isNotEmpty()) { closeProfile(); return true }
        if (tab == "library" && libList != null) { libList = null; return true }
        if (tab == "home" && io.github.pablocousep.reelog.data.Explore.exploring) {
            io.github.pablocousep.reelog.data.Explore.q = ""; io.github.pablocousep.reelog.data.Explore.genre = null
            io.github.pablocousep.reelog.data.Explore.f = io.github.pablocousep.reelog.data.Filters(); return true
        }
        if (tab != "home") { tab = "home"; return true }
        return false
    }
}

/** Acciones sobre la biblioteca (doAction, toggleWatched, tapEpisode… de la web) */
object Act {
    private val scope get() = Cloud.scope

    fun quickAdd(k: String) {
        if ((k.startsWith("g") || io.github.pablocousep.reelog.data.Books.isKey(k)) && Store.gameState(k).let { it.isNotEmpty() && it != "pending" }) { Ui.open(k); return }   // ya está en tu biblioteca: a su ficha
        val (_, msg) = Store.addPending(k); Store.save(); Haptic.ok(); Ui.show(msg)
    }

    fun pending(k: String) = quickAdd(k)
    fun fav(k: String) { val msg = Store.toggleFav(k); Store.save(); Haptic.ok(); Ui.show(msg) }

    fun watched(k: String) = scope.launch {
        val m = Store.item(k) ?: return@launch
        if (k in Store.watched) { Ui.show(Store.unwatch(k)); Store.save(); Haptic.tick(); return@launch }
        if (m.isSerie) { markSeriesWatched(m); return@launch }
        val c = Ui.askWhen("¿Cuándo la viste?", m.title, m.date) ?: return@launch
        Ui.show(Store.setWatched(k, stampOf(c, m.date))); Store.save(); Haptic.ok()
    }

    /** Serie completa: marca todos los episodios emitidos con la fecha elegida */
    private suspend fun markSeriesWatched(m: Title) {
        val k = m.key
        val c = Ui.askWhen("¿Cuándo terminaste la serie?", m.title, null, true) ?: return
        Ui.show("Marcando episodios…")
        Tmdb.ensureFull(m)
        val ss = (m.seasons ?: emptyList()).take(40)
        ss.forEach { try { Tmdb.loadSeason(m, it.n) } catch (e: Exception) { } }
        val w = Store.epsOf(k); val la = m.lastAired; val today = Dates.today()
        ss.forEach { se ->
            val eps = Tmdb.seasonCached(m, se.n)
            if (!eps.isNullOrEmpty()) eps.forEach { ep -> if (ep.date.isNotEmpty() && ep.date > today) return@forEach; if (!w.containsKey("${se.n}x${ep.n}")) Store.setEp(k, se.n, ep.n, stampOf(c, ep.date)) }
            else for (i in 1..se.count) { if (la != null && (se.n > la.s || (se.n == la.s && i > la.e))) break; if (!w.containsKey("${se.n}x$i")) Store.setEp(k, se.n, i, stampOf(c, null)) }
        }
        val msg = Store.setWatched(k, if (c.mode == "air") Store.latestEp(k) ?: Dates.nowStamp() else stampOf(c, null))
        Store.save(); Ui.show(msg); Haptic.ok()
    }

    fun rate(k: String, n: Int) { Ui.show(Store.rate(k, n)); Store.save(); Haptic.ok() }

    /** Videojuegos: pendiente, jugando, terminado (pregunta cuándo) o abandonado; repetir el mismo lo quita */
    fun gameState(k: String, st: String) = scope.launch {
        val m = Store.item(k) ?: return@launch
        if (st == "done" && Store.gameEnd(m)) return@launch   // un juego sin final no se termina
        if (st == "done" && Store.gameState(k) != "done") {
            val c = (if (m.isBook) Ui.askWhen("¿Cuándo lo terminaste de leer?", m.title, null, false, game = true, done = "Leído hoy")
                else Ui.askWhen("¿Cuándo lo terminaste?", m.title, null, false, game = true)) ?: return@launch
            Ui.show(Store.setGameState(k, "done", stampOf(c, null))); Store.save(); Haptic.ok(); return@launch
        }
        Ui.show(Store.setGameState(k, st)); Store.save(); Haptic.ok()
    }

    /** Libros: apunta por dónde vas; al llegar al final, ¿cuándo lo terminaste? */
    fun bookPg(k: String, n: Int) {
        val m = Store.item(k) ?: return
        val end = io.github.pablocousep.reelog.data.Books.setPg(k, n); Haptic.tick()
        if (end) gameState(k, "done") else Ui.show(io.github.pablocousep.reelog.data.Books.progTxt(m))
    }
    fun bookAdd(k: String, d: Int) { val m = Store.item(k) ?: return; bookPg(k, io.github.pablocousep.reelog.data.Books.pg(k) + d * io.github.pablocousep.reelog.data.Books.step(m)) }
    /** Desde la lista: un capítulo o volumen más; en un libro se escribe la página */
    fun bookStep(k: String) { val m = Store.item(k) ?: return; if (io.github.pablocousep.reelog.data.Books.unit(m) == "p") Ui.sheet = Sheet.Pg(k) else bookAdd(k, 1) }

    /** ✓ del siguiente episodio (Continuar viendo, Mis series) */
    fun markNext(k: String) = scope.launch {
        val m = Store.item(k) ?: return@launch
        val n = Store.nextEp(m) ?: return@launch
        val date = try { Tmdb.loadSeason(m, n.s).find { it.n == n.e }?.date } catch (e: Exception) { null }
        val c = Ui.askWhen("¿Cuándo lo viste?", "${m.title} · T${n.s} · E${n.e}", date) ?: return@launch
        Store.setEp(k, n.s, n.e, stampOf(c, date)); Store.logAct(k, "ep", "T${n.s}·E${n.e}")
        val done = Store.checkComplete(m); Store.save()
        Ui.show(if (done) "¡Serie completada!" else "T${n.s} · E${n.e} vista"); Haptic.ok()
        Checkin.cur?.let { if (it.k == k && it.s == n.s && it.e == n.e) Checkin.end() }
        maybePoll(m, n.s, n.e)
    }

    /** Tocar el botón de un episodio en la ficha */
    fun tapEpisode(m: Title, s: Int, e: Int) = scope.launch {
        val k = m.key
        val ep = Tmdb.seasonCached(m, s)?.find { it.n == e }
        if (ep != null && ep.date.isNotEmpty() && ep.date > Dates.today()) return@launch
        if (Store.epsOf(k).containsKey("${s}x$e")) { Store.setEp(k, s, e, null); afterEps(m); Ui.hideSnack(); Haptic.tick(); return@launch }
        val c = Ui.askWhen("¿Cuándo lo viste?", "${m.title} · T$s · E$e", ep?.date) ?: return@launch
        if (Ui.openKey != k) return@launch
        Store.setEp(k, s, e, stampOf(c, ep?.date)); Store.logAct(k, "ep", "T$s·E$e"); afterEps(m); Haptic.ok()
        Checkin.cur?.let { if (it.k == k && it.s == s && it.e == e) Checkin.end() }
        maybePoll(m, s, e)
        val prev = prevUnwatched(m, s, e)
        if (prev.isNotEmpty()) Ui.snack(Snack(if (prev.size == 1) "Queda 1 anterior sin ver" else "Quedan ${prev.size} anteriores sin ver", "Marcar hasta aquí") {
            scope.launch {
                Ui.hideSnack()
                if (c.mode == "air") prev.map { it.first }.distinct().forEach { try { Tmdb.loadSeason(m, it) } catch (x: Exception) { } }
                prev.forEach { (a, b) -> Store.setEp(k, a, b, stampOf(c, Tmdb.seasonCached(m, a)?.find { it.n == b }?.date)) }
                Store.logAct(k, "ep", "hasta T$s·E$e"); afterEps(m); Ui.show("Visto hasta T$s · E$e"); Haptic.ok()
            }
        }) else Ui.hideSnack()
    }

    private fun prevUnwatched(m: Title, s: Int, e: Int): List<Pair<Int, Int>> {
        val w = Store.epsOf(m.key); val out = mutableListOf<Pair<Int, Int>>()
        m.seasons?.forEach { se -> if (se.n > s) return@forEach; val top = if (se.n < s) se.count else e - 1; for (i in 1..top) if (!w.containsKey("${se.n}x$i")) out.add(se.n to i) }
        return out
    }

    private fun afterEps(m: Title) { val done = Store.checkComplete(m); Store.save(); if (done) Ui.show("¡Serie completada!") }

    fun seasonAll(m: Title, s: Int) = scope.launch {
        val k = m.key; val today = Dates.today()
        val eps = (try { Tmdb.loadSeason(m, s) } catch (e: Exception) { emptyList() }).filter { !(it.date.isNotEmpty() && it.date > today) }
        if (eps.isEmpty()) return@launch
        val w = Store.epsOf(k)
        if (eps.all { w.containsKey("${s}x${it.n}") }) { eps.forEach { Store.setEp(k, s, it.n, null) }; Ui.show("Temporada $s desmarcada"); Haptic.tick() }
        else {
            val c = Ui.askWhen("¿Cuándo viste la temporada $s?", m.title, null, true) ?: return@launch
            if (Ui.openKey != k) return@launch
            eps.filter { !Store.epsOf(k).containsKey("${s}x${it.n}") }.forEach { Store.setEp(k, s, it.n, stampOf(c, it.date)) }
            Store.logAct(k, "ep", "la temporada $s"); Ui.show("Temporada $s vista"); Haptic.ok()
        }
        afterEps(m)
    }

    fun maybePoll(m: Title, s: Int, e: Int) {
        if (!Store.epPoll) return
        scope.launch { delay(450); if (Ui.sheet == null) Ui.sheet = Sheet.Poll(m.key, s, e) }
    }

    /* ---- Check-in «Viendo ahora» ---- */
    fun startCheckin(k: String) = scope.launch {
        val m = Store.item(k) ?: return@launch
        if (Checkin.cur?.k == k) { Ui.show("Ya la estás viendo. Usa la barra de abajo para terminar"); return@launch }
        Tmdb.ensureFull(m)
        var s = 0; var e = 0; var dur: Int; var name = ""
        if (m.isSerie) {
            val n = Store.nextEp(m) ?: run { Ui.show(if (m.seasons != null) "No te quedan episodios emitidos" else "Cargando episodios… prueba otra vez"); return@launch }
            s = n.s; e = n.e
            val ep = try { Tmdb.loadSeason(m, s).find { it.n == e } } catch (x: Exception) { null }
            dur = ep?.rt ?: 0; name = ep?.name.orEmpty()
            if (dur == 0) dur = if (m.epRun > 0) m.epRun else 45
        } else dur = if (m.rtMin > 0) m.rtMin else parseRt(m.runtime).takeIf { it > 0 } ?: 110
        val prev = Checkin.cur?.title
        Checkin.start(Chk(k, s, e, dur, System.currentTimeMillis(), 0, 0, m.title, name, m.poster, false))
        Store.remember(k); Store.save()
        val end = Dates.hhmm(System.currentTimeMillis() + dur * 60000L)
        Ui.show(if (prev != null) "Cambiado a ${m.title} · acaba a las $end" else "¡A disfrutar! Acaba a las $end")
    }
    fun finishCheckin() {
        val c = Checkin.cur ?: return; val m = Store.item(c.k) ?: run { Checkin.end(); return }
        if (c.s > 0) {
            Store.setEp(c.k, c.s, c.e, Dates.nowStamp()); Store.logAct(c.k, "ep", "T${c.s}·E${c.e}")
            val done = Store.checkComplete(m); Store.save(); Checkin.end()
            Ui.show(if (done) "¡Serie completada!" else "T${c.s} · E${c.e} vista"); maybePoll(m, c.s, c.e)
        } else { val msg = Store.setWatched(c.k, Dates.nowStamp()); Store.save(); Checkin.end(); Ui.show(msg) }
    }
    private fun parseRt(s: String): Int { val h = Regex("(\\d+)h").find(s)?.groupValues?.get(1)?.toInt() ?: 0; val mm = Regex("(\\d+)m").find(s)?.groupValues?.get(1)?.toInt() ?: 0; return h * 60 + mm }

    fun touch() = Bus.bump()
}
