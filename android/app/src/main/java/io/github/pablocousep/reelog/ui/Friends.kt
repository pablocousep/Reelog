package io.github.pablocousep.reelog.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pablocousep.reelog.data.Bus
import io.github.pablocousep.reelog.data.Cloud
import io.github.pablocousep.reelog.data.Dates
import io.github.pablocousep.reelog.data.Social
import io.github.pablocousep.reelog.data.Store
import io.github.pablocousep.reelog.data.Title
import io.github.pablocousep.reelog.data.Tmdb
import io.github.pablocousep.reelog.data.objects
import io.github.pablocousep.reelog.data.str
import io.github.pablocousep.reelog.data.strings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/* =========================================================================
   Amigos: Actividad (buscador, caras, solicitudes y el feed de publicaciones),
   perfiles (el tuyo y los de tus amigos), hojas (amigos, recomendar, denunciar)
   y el bloque «Tus amigos» de cada ficha
   ========================================================================= */

/** Modelo para Coil: las fotos en data: se decodifican a bytes */
fun photoModel(p: String?): Any? = when {
    p == null -> null
    p.startsWith("data:") -> try { android.util.Base64.decode(p.substringAfter(","), android.util.Base64.DEFAULT) } catch (e: Exception) { null }
    else -> p
}

/** Cara de una persona (.sface): degradado, inicial o foto */
@Composable
fun SFace(p: JSONObject?, size: Dp = 44.dp, xl: Boolean = false) {
    val n = (p?.str("name")?.ifEmpty { null } ?: p?.str("username") ?: "?").trim().ifEmpty { "?" }
    val photo = p?.str("photo")?.takeIf { Social.okPhoto(it) }
    Box(Modifier.size(size).then(if (xl) Modifier.shadow(15.dp, CircleShape) else Modifier).clip(CircleShape).background(grad(p?.str("user_id")?.ifEmpty { null } ?: n))
        .border(1.dp, Color(if (xl) 0x2EFFFFFF else 0x24FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
        Text(n.take(1).uppercase(), color = Color.White, fontSize = (size.value * .38f).sp, fontWeight = FontWeight.ExtraBold)
        if (photo != null) coil3.compose.AsyncImage(photoModel(photo), null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

/** Botón pequeño de las filas (.sbtn) */
@Composable
private fun SBtn(label: String, ok: Boolean = false, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    var dis by remember { mutableStateOf(false) }
    val sh = RoundedCornerShape(18.dp)
    Row(Modifier.alpha(if (dis) .45f else 1f).clip(sh).background(if (ok) Color.White else Color(0x14FFFFFF)).border(1.dp, if (ok) Color.White else Color(0x24FFFFFF), sh)
        .press({ if (!dis) { dis = true; onClick() } }, .92f).padding(horizontal = if (icon != null && label.isEmpty()) 9.dp else 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, null, tint = if (ok) Color.Black else Color.White, modifier = Modifier.size(14.dp))
        if (label.isNotEmpty()) Text(label, color = if (ok) Color.Black else Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
    }
}

/** Fila de persona (.sorow) */
@Composable
private fun SoRow(p: JSONObject?, sub: String, onClick: (() -> Unit)? = null, trail: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SFace(p)
        Column(Modifier.weight(1f)) {
            Text(Social.pname(p), color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = C.dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        trail()
    }
}

/** Nota entre comillas (.snote) */
@Composable
private fun SNote(t: String) = Text("«$t»", color = Color(0xFFD1D1D6), fontSize = 13.sp, lineHeight = 18.8.sp, fontStyle = FontStyle.Italic, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))

/** Fila de título (.act.a2): carátula de 44, insignia, título y texto */
@Composable
private fun A2Row(m: Title, sub: androidx.compose.ui.text.AnnotatedString, note: String? = null, unread: Boolean = false, badge: Triple<androidx.compose.ui.graphics.vector.ImageVector, Color, Color>? = null,
                  onClick: () -> Unit = { Ui.open(m.key) }, trail: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 14.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box {
            Box(Modifier.width(44.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp))) { Placeholder(m, 14.dp); Img(m.poster, Modifier.fillMaxSize()) }
            if (badge != null) Box(Modifier.align(Alignment.BottomEnd).offset(7.dp, 5.dp).size(22.dp).border(2.5.dp, Color(0xFF111111), CircleShape).padding(1.dp).clip(CircleShape).background(badge.second), contentAlignment = Alignment.Center) {
                Icon(badge.first, null, tint = badge.third, modifier = Modifier.size(12.dp))
            }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                if (unread) Box(Modifier.padding(start = 7.dp).size(7.dp).clip(CircleShape).background(C.accent))
            }
            Text(sub, color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
            if (note != null) SNote(note)
        }
        trail()
    }
}

private fun stars(n: Int) = buildAnnotatedString { withStyle(SpanStyle(color = C.star, letterSpacing = 1.sp)) { append("★".repeat(n)) } }

/* ---------------- Actividad: tus amigos ---------------- */

@Composable
fun FriendsBody() {
    Bus.rev.intValue
    if (!Social.on()) {
        EmptyState(Tmdb.trending.drop(2), Ic.people, "Lo que ven y juegan tus amigos", "Sigue lo que ven y juegan, compara notas y recomendaos películas, series y juegos.", "Entrar o crear una cuenta") { Onb.open(1) }
        return
    }
    LaunchedEffect(Social.t) {
        if (Social.t == 0L) { if (Social.err.isEmpty()) Social.load() }
        else { Social.markRecosSeen(); if (System.currentTimeMillis() - Social.t > 60000) Social.load(true) }
    }
    if (Social.t == 0L) {
        if (Social.err.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(vertical = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Ic.people, null, tint = C.faint, modifier = Modifier.size(40.dp))
            Text(Social.err, color = C.dim, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 30.dp, vertical = 14.dp))
            PillBtn("Reintentar") { Social.err = ""; Bus.bump(); Cloud0.launch { Social.load(true) } }
        } else Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) { Spin() }
        return
    }
    if (Social.me == null) {
        // .socsetup: tarjeta para crear el perfil
        val sh = RoundedCornerShape(28.dp)
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp).clip(sh).background(Color(0x0EFFFFFF)).border(1.dp, Color(0x1AFFFFFF), sh).topLight(.09f, sh)
            .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 18.dp)) { SetupForm(false) }
        return
    }
    // Fila de caras, como las historias: la primera invita
    val fs = Social.friends   // variable local: así la fila se rehace cuando cambia la lista
    LazyRow(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        item(key = "+") {
            Column(Modifier.width(80.dp).press({ shareInvite() }, .95f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(68.dp).clip(CircleShape).background(Color(0x14FFFFFF)).border(1.dp, Color(0x24FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Ic.userPlus, null, tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Text("Invitar", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 7.dp))
            }
        }
        items(fs, key = { it.str("user_id") }) { f ->
            Column(Modifier.width(80.dp).press({ Ui.openProfile(f.str("user_id")) }, .95f), horizontalAlignment = Alignment.CenterHorizontally) {
                SFace(f, 68.dp)
                Text(Social.pname(f), color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 7.dp))
            }
        }
    }
    val ins = Social.incoming()
    if (ins.isNotEmpty()) {
        GHead("Solicitudes")
        Group(inset = 70.dp) { ins.forEach { r ->
            val id = r.str("requester"); val p = Social.people[id] ?: JSONObject().put("user_id", id).put("username", "…")
            SoRow(p, "@${p.str("username")} quiere ser tu amigo", onClick = { Ui.openProfile(id) }) {
                SBtn("Aceptar", ok = true) { soDo { Social.accept(id) } }
                Spacer(Modifier.width(6.dp))
                SBtn("", icon = Ic.x) { soDo { Social.drop(id, "Solicitud rechazada") } }
            }
        } }
    }
    if (Social.recos.isNotEmpty()) {
        GHead("Te recomiendan")
        Group(inset = 74.dp) { Social.recos.take(12).forEach { r ->
            val k = r.str("k"); val m = Store.item(k) ?: return@forEach
            val p = Social.people[r.str("sender")]
            val t = try { java.time.OffsetDateTime.parse(r.str("created_at")).toInstant().toEpochMilli() } catch (e: Exception) { System.currentTimeMillis() }
            A2Row(m, buildAnnotatedString { append("${Social.pname(p)} te ${if (m.isGame) "lo" else "la"} recomienda · ${Dates.ago(t)}") }, r.str("note").ifEmpty { null }, unread = !r.optBoolean("seen")) {
                SBtn("", icon = Ic.x) { Social.deleteReco(r.optLong("id")) }
            }
        } }
    }
    if (Social.friends.isEmpty()) Text("Aún no tienes amigos en Reelog.\nBúscalos arriba por su @usuario o invítalos con tu enlace.", color = C.dim, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(start = 30.dp, end = 30.dp, top = 26.dp, bottom = 10.dp))
    else Spacer(Modifier.height(8.dp))
}

/** El feed solo se pinta con amigos (ActivityScreen lo pone debajo de FriendsBody) */
fun feedOn() = Social.on() && Social.t > 0 && Social.me != null && Social.friends.isNotEmpty()

/** Buscando a alguien en la barra de Actividad */
fun soSearching() = Social.on() && Social.me != null && Ui.soQ.removePrefix("@").isNotBlank()

/** Abre Actividad con el buscador (desde tu lista de amigos) */
fun openFriendSearch(q: String = "") { Ui.sheet = null; Ui.soQ = q; Ui.tab = "activity"; if (q.isEmpty()) Ui.focusSoQ++ }

/** Tu perfil (al tocar tu foto): se ve igual que lo ven tus amigos */
fun openMyProfile() { Ui.openProfile("me"); if (Social.on() && Social.t == 0L) Cloud0.launch { Social.load() } }

/** Buscador de amigos de la barra superior de Actividad (#soQ) */
@Composable
fun RowScope.SoSearchPill() {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Ui.focusSoQ) { if (Ui.focusSoQ > 0) { delay(250); runCatching { focus.requestFocus() } } }
    val sh = RoundedCornerShape(21.dp)
    Row(Modifier.weight(1f).height(42.dp).glass(sh, tint = Color(0x612C2C30), fallback = Color(0xFF161616), border = Color(0x21FFFFFF), blur = 14.dp, sat = 1f, bright = .58f, hi = .16f).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.search, null, tint = Color(0xFFD1D1D6), modifier = Modifier.size(20.dp))
        Box(Modifier.weight(1f).padding(start = 10.dp)) {
            if (Ui.soQ.isEmpty()) Text("Buscar amigos", color = Color(0xFF8E8E93), fontSize = 16.sp, maxLines = 1)
            BasicTextField(Ui.soQ, { Ui.soQ = it.take(21) }, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 16.sp), cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                modifier = Modifier.fillMaxWidth().focusRequester(focus))
        }
        if (Ui.soQ.isNotBlank()) Icon(Ic.x, "Borrar búsqueda", tint = C.dim, modifier = Modifier.size(18.dp).press({ Ui.soQ = "" }))
    }
}

/** Resultados del buscador de amigos */
@Composable
fun SoResults() {
    Bus.rev.intValue
    val q = Ui.soQ.trim().lowercase().removePrefix("@")
    var res by remember { mutableStateOf<List<JSONObject>?>(emptyList()) }
    LaunchedEffect(q) {
        if (q.length < 2) { res = emptyList(); return@LaunchedEffect }
        delay(280); res = null
        res = try { Social.find(q) } catch (e: Exception) { Ui.show(Cloud.explain(e)); emptyList() }
    }
    val r = res
    when {
        q.length < 2 -> Box(Modifier.padding(horizontal = 16.dp)) { SoHelp("Escribe al menos 2 letras del @usuario de tu amigo.") }
        r == null -> Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { Spin() }
        r.isEmpty() -> Box(Modifier.padding(horizontal = 16.dp)) { SoHelp("No hay nadie con ese nombre de usuario.") }
        else -> Group(inset = 70.dp) { r.forEach { p -> SoRow(p, "@${p.str("username")}", onClick = { Ui.openProfile(p.str("user_id")) }) { RelBtn(p.str("user_id")) } } }
    }
}

/* ---------------- Feed: lo que hacen tus amigos, como publicaciones ---------------- */

private val FOK = setOf("watched", "rated", "ep", "fav", "added", "list"); private val FOK_G = setOf("watched", "playing", "dropped", "rated", "fav", "added", "list")
private fun isBk(k: String) = io.github.pablocousep.reelog.data.Books.isKey(k)
/** «un libro», «un manga», «una novela ligera» */
private fun bookNoun(m: Title?) = (m?.type?.ifEmpty { null } ?: "libro").let { if (it == "novela ligera") "una novela ligera" else "un $it" }
private val FPRI = listOf("watched", "playing", "dropped", "ep", "rated", "fav", "list", "added")

/** Una publicación: todo lo que hizo un amigo con un título en un día */
class Post(val f: JSONObject, val k: String, val id: String) { var t = 0L; val vs = HashSet<String>(); val eps = mutableListOf<Pair<Long, String>>(); var lst = ""; var v = "" }

fun feedPosts(): List<Post> {
    val by = LinkedHashMap<String, Post>()
    Social.friends.forEach { f -> Social.data(f).optJSONArray("activity").objects().forEach { a ->
        val k = a.str("k"); val verb = a.str("verb")
        if (k.isEmpty() || verb !in (if (k.startsWith("g") || isBk(k)) FOK_G else FOK) || Store.item(k) == null) return@forEach
        val t = a.optLong("t"); val id = f.str("user_id") + "|" + k + "|" + Dates.dayLabel(t)
        val p = by.getOrPut(id) { Post(f, k, id) }
        p.t = maxOf(p.t, t); p.vs.add(verb)
        if (verb == "ep") p.eps.add(t to a.str("x"))
        if (verb == "list" && a.str("x").isNotEmpty()) p.lst = a.str("x")
    } }
    return by.values.onEach { p -> p.v = FPRI.first { it in p.vs } }.sortedByDescending { it.t }.take(40)
}

/** Lo que hizo, sin el título (va en la imagen): «vio una película», «vio 3 episodios», «terminó un juego» */
private fun postVerb(p: Post): String {
    val l = if (p.lst.isNotEmpty()) "«${p.lst}»" else "una lista"
    if (isBk(p.k)) { val n = bookNoun(Store.item(p.k)); return when (p.v) { "watched" -> "terminó de leer $n"; "playing" -> "empezó a leer $n"; "dropped" -> "abandonó $n"; "rated" -> "valoró $n"
        "fav" -> "marcó como favorito $n"; "list" -> "añadió $n a $l"; else -> "quiere leer $n" } }
    if (p.k.startsWith("g")) return when (p.v) { "watched" -> "terminó un juego"; "playing" -> "empezó a jugar"; "dropped" -> "abandonó un juego"; "rated" -> "valoró un juego"
        "fav" -> "marcó un juego como favorito"; "list" -> "añadió un juego a $l"; else -> "quiere jugar" }
    if (p.v == "ep") return if (p.eps.size == 1) "vio un episodio" else "vio ${p.eps.size} episodios"
    val w = if (p.k.startsWith("t")) "una serie" else "una película"
    return when (p.v) { "watched" -> "vio $w"; "rated" -> "puntuó $w"; "fav" -> "marcó como favorita $w"; "list" -> "añadió $w a $l"; else -> "quiere ver $w" }
}

@Composable
fun FeedEmpty() {
    GHead("Actividad de tus amigos")
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Ic.bell, null, tint = C.faint, modifier = Modifier.size(36.dp))
        Text("Cuando tus amigos vean, jueguen o puntúen algo,\naparecerá aquí.", color = C.dim, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
    }
}

/** Publicación (.post): quién y cuándo, la imagen grande con el título, botones y su nota */
@Composable
fun PostCard(p: Post) {
    Bus.rev.intValue
    val m = Store.item(p.k) ?: return
    val g = m.isGame || m.isBook; val d = Social.data(p.f); val uid = p.f.str("user_id"); val who = Social.pname(p.f)
    val r = if (p.v != "added") d.optJSONObject("ratings")?.optInt(p.k, 0) ?: 0 else 0
    val note = if (p.v == "watched" || p.v == "rated") d.optJSONArray("diary").objects().filter { it.str("k") == p.k && it.str("note").isNotEmpty() }.maxByOrNull { it.str("d") }?.str("note") else null
    val xs = p.eps.sortedBy { it.first }.map { it.second }.filter { it.isNotEmpty() }
    val meta = listOf(if (m.isBook) io.github.pablocousep.reelog.data.cap(m.type.ifEmpty { "libro" }) else if (g) "Juego" else if (p.k.startsWith("t")) "Serie" else "Película", if (xs.isNotEmpty()) (if (xs.size > 1) "${xs.first()} – ${xs.last()}" else xs[0]) else m.year)
        .filter { it.isNotEmpty() }.joinToString(" · ")
    // Si ya lo tienes, el botón lo dice (y abre la ficha) en vez de moverlo a pendientes
    val mine = p.k in Store.watched || (if (g) Store.gameState(p.k) in setOf("playing", "dropped") else Store.eps[p.k]?.isNotEmpty() == true)
    val saved = !mine && p.k in Store.watchlist
    val sh = RoundedCornerShape(26.dp)
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp).fillMaxWidth().clip(sh).background(Color(0x0EFFFFFF)).border(1.dp, Color(0x1AFFFFFF), sh).topLight(.09f, sh)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.press({ Ui.openProfile(uid) }, .92f)) { SFace(p.f, 38.dp) }
            Column(Modifier.weight(1f).padding(start = 11.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(who, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, false).clickable { Ui.openProfile(uid) })
                    Text("· ${Dates.ago(p.t)}", color = C.faint, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(start = 7.dp))
                }
                Text(postVerb(p), color = C.dim, fontSize = 13.sp, lineHeight = 17.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
            }
        }
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clipToBounds().background(Color(0xFF1C1C1E)).clickable { Ui.open(p.k) }) {
            if (m.backdrop != null) {
                Img(m.backdrop, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.4f to Color.Transparent, 1f to Color(0xD6000000))))
                Row(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 14.dp, bottom = 13.dp), verticalAlignment = Alignment.Bottom) {
                    Box(Modifier.width(54.dp).aspectRatio(2f / 3f).shadow(10.dp, RoundedCornerShape(9.dp)).clip(RoundedCornerShape(9.dp))) { Placeholder(m, 16.dp); Img(m.poster, Modifier.fillMaxSize()) }
                    PostTitle(m.title, meta, 18.sp, Modifier.padding(start = 12.dp, bottom = 2.dp))
                }
            } else {
                // Sin imagen ancha (muchos juegos): la carátula grande y nítida a la izquierda, sobre su propio desenfoque
                Img(m.poster, Modifier.fillMaxSize().graphicsLayer(scaleX = 1.25f, scaleY = 1.25f).blur(30.dp))
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0x99000000), Color(0xC7000000)))))
                Row(Modifier.fillMaxSize().padding(14.dp), verticalAlignment = Alignment.Bottom) {
                    Box(Modifier.fillMaxHeight().aspectRatio(2f / 3f).shadow(12.dp, RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp))) { Placeholder(m, 22.dp); Img(m.poster, Modifier.fillMaxSize()) }
                    PostTitle(m.title, meta, 20.sp, Modifier.padding(start = 16.dp, bottom = 2.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = if (note == null) 8.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
            PostBtn(if (mine) Ic.check else if (saved) Ic.bookmark else Ic.bookmarkO, if (mine) C.green else Color.White,
                if (mine) "Ya lo tienes: abrir la ficha" else if (saved) "Quitar de pendientes" else "Guardar en pendientes") { if (mine) Ui.open(p.k) else Act.quickAdd(p.k) }
            if (!g) PostBtn(Ic.send, Color.White, "Recomendar a un amigo") { Ui.sheet = Sheet.Recommend(p.k) }
            Spacer(Modifier.weight(1f))
            if (r > 0) Text("★".repeat(r), color = C.star, fontSize = 16.sp, letterSpacing = 1.sp, modifier = Modifier.padding(end = 10.dp))
        }
        if (note != null) Text(buildAnnotatedString { withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append(who) }; append("  "); append(note) },
            color = Color(0xFFE5E5EA), fontSize = 14.5.sp, lineHeight = 21.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 15.dp))
    }
}

@Composable
private fun PostTitle(t: String, meta: String, size: androidx.compose.ui.unit.TextUnit, modifier: Modifier) = Column(modifier) {
    Text(t, color = Color.White, fontSize = size, fontWeight = FontWeight.Bold, lineHeight = size * 1.22f, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Text(meta, color = Color(0xFFD1D1D6), fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
}

/** Botón de icono de la publicación: al tocarlo da un pequeño salto */
@Composable
private fun PostBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, desc: String, onClick: () -> Unit) {
    val sc = remember { androidx.compose.animation.core.Animatable(1f) }; val scope = rememberCoroutineScope()
    Box(Modifier.size(44.dp).graphicsLayer(scaleX = sc.value, scaleY = sc.value).semantics { contentDescription = desc }
        .press({ Haptic.tick(); onClick(); scope.launch { sc.animateTo(1.28f, androidx.compose.animation.core.tween(110)); sc.animateTo(1f, androidx.compose.animation.core.spring(.45f, 400f)) } }, .84f),
        contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(25.dp))
    }
}

/** Botón blanco con icono (.sobtns .btn) */
@Composable
fun IconTextBtn(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, ghost: Boolean = false, onClick: () -> Unit) {
    Row(modifier.heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(if (ghost) Color(0x14FFFFFF) else Color.White).press(onClick, .96f).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Icon(icon, null, tint = if (ghost) Color.White else Color.Black, modifier = Modifier.size(17.dp))
        Text(label, color = if (ghost) Color.White else Color.Black, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 7.dp))
    }
}

private fun soDo(fn: suspend () -> String?) { Cloud0.launch { fn()?.let { Ui.show(it) } } }

/* ---------------- Perfil propio (crear / editar) ---------------- */

@Composable
private fun AtField(v: String, onV: (String) -> Unit, ph: String, autoFocus: Boolean = false) {
    val fr = remember { androidx.compose.ui.focus.FocusRequester() }
    // Como la web: al abrir «Añadir amigos» sin búsqueda, el cursor ya está en el campo
    if (autoFocus) LaunchedEffect(Unit) { delay(350); runCatching { fr.requestFocus() } }
    val sh = RoundedCornerShape(12.dp)
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(sh).background(Color(0xFF0F0F11)).border(1.dp, Color(0xFF2C2C2F), sh).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("@", color = C.dim, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.weight(1f).heightIn(min = 46.dp).padding(start = 4.dp, end = 14.dp), contentAlignment = Alignment.CenterStart) {
            if (v.isEmpty()) Text(ph, color = C.faint, fontSize = 15.sp)
            BasicTextField(v, onV, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 15.sp), cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false), modifier = Modifier.fillMaxWidth().focusRequester(fr))
        }
    }
}

@Composable
fun SetupForm(edit: Boolean, onDone: (() -> Unit)? = null) {
    val me = Social.me
    var u by remember { mutableStateOf(if (edit) me?.str("username").orEmpty() else Social.suggest(Cloud.user?.name)) }
    var n by remember { mutableStateOf(if (edit) me?.str("name").orEmpty() else Cloud.user?.name.orEmpty()) }
    var bio by remember { mutableStateOf(me?.str("bio").orEmpty()) }
    var st by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(bottom = 10.dp).size(58.dp).clip(CircleShape).background(Color(0x14FFFFFF)).border(1.dp, Color(0x1FFFFFFF), CircleShape), contentAlignment = Alignment.Center) {
            Icon(Ic.people, null, tint = Color.White, modifier = Modifier.size(28.dp))
        }
        Text(if (edit) "Tu perfil" else "Elige tu nombre de usuario", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
        Text(if (edit) "Así te ven tus amigos." else "Así te encontrarán tus amigos en Reelog. Solo verán tu actividad las personas que aceptes.",
            color = C.dim, fontSize = 14.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 16.dp))
    }
    AtField(u, { u = it.lowercase().replace(Regex("[^a-z0-9_.]"), "").take(20) }, "usuario")
    Field(n, { n = it.take(60) }, "Nombre (opcional)")
    if (edit) Field(bio, { bio = it.take(150) }, "Biografía (opcional)", multiline = true)
    Btn(if (busy) "Guardando…" else if (onDone != null) "Continuar" else "Guardar", Modifier.fillMaxWidth().padding(top = 2.dp), enabled = !busy) {
        val uu = u.trim().removePrefix("@")
        if (!Regex("^[a-z0-9_.]{3,20}$").matches(uu)) { st = "De 3 a 20 caracteres: minúsculas, números, punto o guion bajo."; return@Btn }
        busy = true; st = null
        Cloud0.launch {
            val e = Social.saveProfile(uu, n.trim().take(60), if (edit) bio.trim().take(150) else null)
            busy = false
            if (e != null) st = e else { Ui.show("Perfil guardado"); Social.askName = false; if (onDone != null) onDone() else if (Ui.sheet is Sheet.SoSetup) Ui.sheet = null }
        }
    }
    Status(st, true)
}

/* ---------------- Hojas ---------------- */

@Composable
fun SoSetupSheet(edit: Boolean) {
    Bus.rev.intValue
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { SheetX() }
    SetupForm(edit)
}

@Composable
private fun SheetX() = Box(Modifier.size(34.dp).press({ Ui.sheet = null }, .9f).clip(CircleShape).background(Color(0xFF2A2A2D)), contentAlignment = Alignment.Center) {
    Icon(Ic.x, "Cerrar", tint = Color(0xFFC7C7CC), modifier = Modifier.size(15.dp))
}

@Composable
private fun RelBtn(id: String) = when (Social.relWith(id)) {
    "friend" -> Text("Amigos", color = C.green, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
    "sent" -> SBtn("Pendiente") { soDo { Social.drop(id, "Solicitud cancelada") } }
    "received" -> SBtn("Aceptar", ok = true) { soDo { Social.accept(id) } }
    "blocked" -> SBtn("Desbloquear") { soDo { Social.unblock(id) } }
    else -> SBtn("Añadir", ok = true) { soDo { Social.request(id) } }
}

/** Tus amigos (al tocar «amigos» en tu perfil), con las solicitudes enviadas y los bloqueados */
@Composable
fun FriendsListSheet() {
    Bus.rev.intValue
    H3("Amigos")
    if (Social.friends.isNotEmpty()) Group(Modifier.padding(bottom = 10.dp), inSheet = true, inset = 70.dp) {
        Social.friends.forEach { f -> SoRow(f, "@${f.str("username")}", onClick = { Ui.openProfile(f.str("user_id")) }) }
    } else SoHelp("Aún no tienes amigos en Reelog.")
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        IconTextBtn("Buscar amigos", Ic.search, Modifier.weight(1f)) { openFriendSearch() }
        IconTextBtn("Invitar", Ic.userPlus, Modifier.weight(1f), ghost = true) { shareInvite() }
    }
    val out = Social.outgoing(); val bl = Social.blocked()
    if (out.isNotEmpty()) { SheetHead("Enviadas"); Group(Modifier.padding(bottom = 10.dp), inSheet = true, inset = 70.dp) { out.forEach { x -> val id = x.str("addressee")
        SoRow(Social.people[id] ?: JSONObject().put("user_id", id), "@${Social.people[id]?.str("username") ?: "…"}") { SBtn("Cancelar") { soDo { Social.drop(id, "Solicitud cancelada") } } } } } }
    if (bl.isNotEmpty()) { SheetHead("Bloqueados"); Group(Modifier.padding(bottom = 10.dp), inSheet = true, inset = 70.dp) { bl.forEach { x -> val id = x.str("addressee")
        SoRow(Social.people[id] ?: JSONObject().put("user_id", id), "@${Social.people[id]?.str("username") ?: "…"}") { SBtn("Desbloquear") { soDo { Social.unblock(id) } } } } } }
}

@Composable
private fun SoHelp(t: String, center: Boolean = true) = Text(t, color = C.dim, fontSize = 13.5.sp, lineHeight = 20.sp, textAlign = if (center) TextAlign.Center else TextAlign.Start,
    modifier = Modifier.fillMaxWidth().padding(horizontal = if (center) 6.dp else 0.dp, vertical = if (center) 12.dp else 0.dp).then(if (center) Modifier else Modifier.padding(bottom = 10.dp)))

@Composable
fun SheetHead(t: String) = Text(t.uppercase(), color = C.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = .9.sp, modifier = Modifier.padding(start = 2.dp, top = 14.dp, bottom = 8.dp))

/** Invitar: menú de compartir de Android con el enlace */
fun shareInvite() {
    val url = Social.inviteUrl()
    Native.shareText("Sígueme en Reelog, mi diario de películas y series: $url")
}

/* ---------------- Perfiles: el tuyo (al tocar tu foto) se ve igual que lo ven tus amigos ---------------- */

/** Películas, series y juegos de un perfil (con la forma de friend_libraries) */
private data class PfN(val mv: Int, val sr: Int, val gm: Int, val bk: Int)
private fun pfCounts(d: JSONObject): PfN {
    val w = d.optJSONArray("watched").strings().filter { Store.item(it) != null }
    val sr = w.filter { it.startsWith("t") }.toMutableSet(); d.optJSONObject("eps")?.keys()?.forEach { if (it.startsWith("t")) sr.add(it) }
    val gm = w.filter { it.startsWith("g") }.toMutableSet(); val bk = w.filter { isBk(it) }.toMutableSet()
    d.optJSONObject("games")?.let { gs -> gs.keys().forEach { k -> val st = gs.optJSONObject(k)?.str("st"); if (st == "playing" || st == "dropped") (if (isBk(k)) bk else gm).add(k) } }
    return PfN(w.count { it.startsWith("m") }, sr.size, gm.size, bk.size)
}

/** Horas delante de la pantalla: duración de las películas vistas y de los episodios (si falta, una media) */
private fun pfHours(d: JSONObject): Int {
    val mv = d.optJSONArray("watched").strings().filter { it.startsWith("m") }.sumOf { k -> Store.item(k)?.let { movieMin(it) } ?: 0 }
    val eps = d.optJSONObject("eps"); var ep = 0
    eps?.keys()?.forEach { k -> val n = eps.optJSONObject(k)?.length() ?: eps.optInt(k); ep += n * (Store.item(k)?.epRun?.takeIf { it > 0 } ?: 40) }
    return Math.round((mv + ep) / 60f)
}

private fun nf(n: Int) = String.format(java.util.Locale("es", "ES"), "%,d", n)

/** Ocupa también el margen de la hoja (18 dp a cada lado): pestañas y cuadrícula a todo el ancho, como en Instagram */
private fun Modifier.bleed(x: Dp) = layout { m, c ->
    val px = x.roundToPx(); val w = c.maxWidth + 2 * px
    val pl = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, pl.height) { pl.place(-px, 0) }
}

/** Tarjeta grande de cifra (películas, series, juegos, horas) con su icono de color */
@Composable
private fun RowScope.PfCard(icon: ImageVector, tint: Color, n: String, label: String) {
    val sh = RoundedCornerShape(20.dp)
    Column(Modifier.weight(1f).clip(sh).background(Color(0x0EFFFFFF)).border(1.dp, Color(0x1AFFFFFF), sh).padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Text(n, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.5).sp, lineHeight = 31.sp, maxLines = 1, modifier = Modifier.padding(top = 8.dp))
        Text(label, color = C.dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Botón ancho del perfil (Editar perfil, Compartir perfil) */
@Composable
private fun PfBtn(label: String, modifier: Modifier, icon: ImageVector? = null, white: Boolean = false, onClick: () -> Unit) =
    Row(modifier.heightIn(min = 42.dp).clip(RoundedCornerShape(12.dp)).background(if (white) Color.White else Color(0x1FFFFFFF)).press(onClick, .96f).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (icon != null) Icon(icon, null, tint = if (white) Color.Black else Color.White, modifier = Modifier.padding(end = 7.dp).size(17.dp))
        Text(label, color = if (white) Color.Black else Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }

/** Editar tu perfil en el propio perfil: la foto lleva una cámara y el nombre, el usuario y la biografía pasan a ser campos */
@Composable
private fun PfEditor(p: JSONObject) {
    val me = Social.me
    var n by remember { mutableStateOf(me?.str("name").orEmpty()) }
    var u by remember { mutableStateOf(me?.str("username").orEmpty()) }
    var bio by remember { mutableStateOf(me?.str("bio").orEmpty()) }
    var st by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(start = 2.dp).semantics { contentDescription = "Cambiar foto" }) {
            Box(Modifier.clip(CircleShape).clickable { Native.pickPhoto() }) { SFace(p, 88.dp, xl = true) }
            Box(Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp).size(32.dp).clip(CircleShape).background(Color.Black).padding(3.dp).clip(CircleShape).background(Color.White)
                .clickable { Native.pickPhoto() }, contentAlignment = Alignment.Center) { Icon(Ic.cam, null, tint = Color.Black, modifier = Modifier.size(15.dp)) }
        }
        Column(Modifier.weight(1f).padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PfIn(n, { n = it.take(60) }, "Nombre", big = true)
            PfIn(u, { u = it.lowercase().replace(Regex("[^a-z0-9_.]"), "").take(20) }, "usuario", at = true)
        }
    }
    PfIn(bio, { bio = it.take(150) }, "Biografía (opcional)", max = 150)
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PfBtn("Cancelar", Modifier.weight(1f)) { Ui.pfEdit = false }
        PfBtn(if (busy) "Guardando…" else "Guardar", Modifier.weight(1f), white = true) {
            if (busy) return@PfBtn
            val uu = u.trim().removePrefix("@")
            if (!Regex("^[a-z0-9_.]{3,20}$").matches(uu)) { st = "De 3 a 20 caracteres: minúsculas, números, punto o guion bajo."; return@PfBtn }
            busy = true; st = null
            Cloud0.launch {
                val e = Social.saveProfile(uu, n.trim().take(60), bio.trim().take(150))
                busy = false
                if (e != null) st = e else { Ui.show("Perfil guardado"); Social.askName = false; Ui.pfEdit = false; Haptic.tick() }
            }
        }
    }
    Status(st, true)
}

/** Campo del perfil en edición: con borde que se ilumina al escribir */
@Composable
private fun PfIn(v: String, onV: (String) -> Unit, ph: String, big: Boolean = false, at: Boolean = false, max: Int = 0) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val foc by src.collectIsFocusedAsState()
    val bc by animateColorAsState(if (foc) Color(0x80FFFFFF) else Color(0x2EFFFFFF), tween(200), label = "pfin")
    val sh = RoundedCornerShape(12.dp)
    val ts = TextStyle(color = Color.White, fontSize = if (big) 18.sp else if (max > 0) 14.5.sp else 15.sp, fontWeight = if (big) FontWeight.ExtraBold else FontWeight.Normal,
        lineHeight = if (max > 0) 21.sp else androidx.compose.ui.unit.TextUnit.Unspecified)
    Column(Modifier.fillMaxWidth().clip(sh).background(Color(0x0FFFFFFF)).border(1.dp, bc, sh).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (at) Text("@", color = C.dim, fontSize = 15.sp, modifier = Modifier.padding(end = 1.dp))
            Box(Modifier.weight(1f)) {
                if (v.isEmpty()) Text(ph, style = ts.copy(color = C.faint))
                BasicTextField(v, onV, singleLine = max == 0, textStyle = ts, cursorBrush = SolidColor(Color.White), interactionSource = src,
                    keyboardOptions = if (at) KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false) else KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().then(if (max > 0) Modifier.heightIn(min = 64.dp) else Modifier))
            }
        }
        if (max > 0) Text("${v.length}/$max", color = Color(0xFF6E6E73), fontSize = 12.sp, modifier = Modifier.align(Alignment.End))
    }
}

/** Pestañas del perfil: Vistas (cuadrícula de carátulas), Actividad (día a día) y Favoritas y reseñas */
private val PFT = listOf(Triple("grid", "Vistas", Ic.grid), Triple("act", "Actividad", Ic.clock), Triple("fav", "Favoritas y reseñas", Ic.star))

/** Los perfiles abiertos, uno encima de otro como páginas: entra desde la derecha y, al volver, sale hacia la derecha */
@Composable
fun ProfilePages() {
    val top = Ui.pf.lastOrNull(); val depth = Ui.pf.size
    val shown = remember { arrayOfNulls<String>(1) }   // el último, para que se siga viendo mientras sale
    if (top != null) shown[0] = top
    // Cada página recuerda hasta dónde bajaste, para encontrarla igual al volver a ella
    val states = remember { HashMap<String, androidx.compose.foundation.lazy.LazyListState>() }
    states.keys.removeAll { it.substringBefore(':').toInt() > depth }
    val ease = CubicBezierEasing(.22f, 1f, .36f, 1f)
    AnimatedVisibility(top != null, enter = slideInHorizontally(tween(420, easing = ease)) { it } + fadeIn(tween(200)),
        exit = slideOutHorizontally(tween(340, easing = ease)) { it } + fadeOut(tween(300))) {
        val id = shown[0] ?: return@AnimatedVisibility
        AnimatedContent(id to depth, transitionSpec = {
            val push = targetState.second > initialState.second
            (slideInHorizontally(tween(400, easing = ease)) { if (push) it else -it / 3 } + fadeIn(tween(240))) togetherWith
                (slideOutHorizontally(tween(400, easing = ease)) { if (push) -it / 3 else it } + fadeOut(tween(240)))
        }, contentKey = { it.first }, label = "pf") { (pid, d) ->
            ProfilePage(pid, states.getOrPut("$d:$pid") { androidx.compose.foundation.lazy.LazyListState() })
        }
    }
}

/** Página de un perfil (el tuyo, al tocar tu foto, se ve igual que lo ven tus amigos) */
@Composable
private fun ProfilePage(id: String, state: androidx.compose.foundation.lazy.LazyListState) {
    Bus.rev.intValue
    val me = id == "me" || id == Social.myId()
    val f = if (me) null else Social.friendOf(id)
    val p: JSONObject? = if (me) JSONObject((Social.me ?: JSONObject()).toString()).apply {
        put("user_id", Social.myId() ?: "me")
        (Store.photo?.takeIf { Social.okPhoto(it) } ?: Social.me?.str("photo")?.ifEmpty { null })?.let { put("photo", it) }
    } else f ?: Social.people[id]
    if (p == null) { LaunchedEffect(Unit) { Ui.pf.remove(id) }; return }
    val u = p.str("username")
    TabPage(state, top = {
        TopRow {
            IconBtn(Ic.back, { Ui.closeProfile() })
            Text(if (u.isNotEmpty()) "@$u" else if (me) "Tu perfil" else "", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 2.dp))
        }
    }, z = 1f) {
        item(key = "pf") { Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) { ProfileBody(id, me, f, p) } }
    }
}

@Composable
private fun ProfileBody(id: String, me: Boolean, f: JSONObject?, p: JSONObject) {
    var pt by remember(id) { mutableStateOf("grid") }
    val d = if (me) Social.myData() else f?.let { Social.data(it) }
    val fr: Int? = if (me) (if (Social.t > 0 && Social.me != null) Social.friends.size else null) else f?.takeIf { it.has("friends") }?.optInt("friends")
    val u = p.str("username")
    val editing = me && Ui.pfEdit && Social.me != null
    if (editing) PfEditor(p) else {
    // Foto y, a su lado, nombre, @usuario y amigos
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(start = 2.dp)) { SFace(p, 88.dp, xl = true) }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(if (!me || Social.me != null) Social.pname(p) else "Tu perfil", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.3).sp, lineHeight = 24.sp)
            if (u.isNotEmpty()) Text("@$u", color = C.dim, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
            else if (me) Text("Aún sin nombre de usuario", color = C.dim, fontSize = 14.sp, modifier = Modifier.padding(top = 1.dp))
            if (fr != null) Text(buildAnnotatedString { withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append(nf(fr)) }; append(if (fr == 1) " amigo" else " amigos") },
                color = C.dim, fontSize = 14.sp, modifier = Modifier.padding(top = 5.dp).then(if (me) Modifier.clip(RoundedCornerShape(8.dp)).clickable { Ui.sheet = Sheet.Friends }.padding(vertical = 2.dp) else Modifier))
        }
    }
    val bio = p.str("bio")
    if (bio.isNotEmpty()) Text(bio, color = Color.White, fontSize = 14.5.sp, lineHeight = 21.sp)
    if (me) when {
        !Social.on() -> {
            Text("Entra para tener tu perfil, añadir amigos y ver lo que ven y juegan.", color = C.dim, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 10.dp, bottom = 12.dp))
            Btn("Entrar o crear una cuenta", Modifier.fillMaxWidth()) { Ui.sheet = null; Onb.open(1) }
        }
        Social.me == null && Social.t > 0 -> {
            Text("Elige tu nombre de usuario para que tus amigos te encuentren.", color = C.dim, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 10.dp, bottom = 12.dp))
            Btn("Elegir nombre de usuario", Modifier.fillMaxWidth()) { Ui.sheet = Sheet.SoSetup(false) }
        }
        Social.me != null -> Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PfBtn("Editar perfil", Modifier.weight(1f)) { Ui.pfEdit = true; Haptic.tick() }
            PfBtn("Compartir perfil", Modifier.weight(1f), Ic.share) { shareInvite() }
        }
    } else if (f != null && d != null) {
        val mine = (Store.watched + Store.eps.keys).toSet(); val common = d.optJSONArray("watched").strings().count { it in mine }
        if (common > 0) Text("$common ${if (common == 1) "título visto" else "títulos vistos"} por los dos", color = C.green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    }
    }
    if (!me && f == null) {
        // Sin amistad: lo que ve y juega no se enseña
        Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 26.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Ic.lock, null, tint = C.dim, modifier = Modifier.size(28.dp))
            Text("Lo que ve y juega solo lo ven sus amigos.", color = C.dim, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp))
            RelBtn(id)
        }
        return
    }
    if (d == null) return
    val dim by androidx.compose.animation.core.animateFloatAsState(if (editing) .3f else 1f, tween(300), label = "pfdim")
    // ModulateAlpha: se apaga sin pasar por una capa aparte, que recortaría la cuadrícula a todo el ancho
    Box { Column(Modifier.graphicsLayer { alpha = dim; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha }) {
    // Las cifras en tarjetas grandes de 2 × 2
    val c = pfCounts(d); val hr = pfHours(d)
    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            PfCard(Ic.clap, Color(0xFFFF453A), nf(c.mv), if (c.mv == 1) "película" else "películas")
            PfCard(Ic.tv, Color(0xFF0A84FF), nf(c.sr), if (c.sr == 1) "serie" else "series")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            PfCard(Ic.pad, Color(0xFF30D158), nf(c.gm), if (c.gm == 1) "juego" else "juegos")
            if (c.bk > 0) PfCard(Ic.book, Color(0xFFFF9F0A), nf(c.bk), if (c.bk == 1) "libro" else "libros")
            else PfCard(Ic.clock, Color(0xFFFFD60A), "${nf(hr)} h", "delante de la pantalla")
        }
        if (c.bk > 0) Row { PfCard(Ic.clock, Color(0xFFFFD60A), "${nf(hr)} h", "delante de la pantalla") }
    }
    // Pestañas con iconos, a todo el ancho
    Box(Modifier.bleed(18.dp).padding(top = 18.dp)) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(1.dp).background(Color(0x1AFFFFFF)))
        Row(Modifier.fillMaxWidth()) {
            PFT.forEach { (k, label, ic) ->
                val on = pt == k
                val col by animateColorAsState(if (on) Color.White else Color(0xFF6E6E73), tween(200), label = "pft")
                Column(Modifier.weight(1f).semantics { contentDescription = label }.clickable { if (!on) { pt = k; Haptic.tick() } }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(ic, null, tint = col, modifier = Modifier.padding(top = 11.dp, bottom = 10.dp).size(22.dp))
                    Box(Modifier.fillMaxWidth().height(1.5.dp).background(if (on) Color.White else Color.Transparent))
                }
            }
        }
    }
    // El contenido entra desde el lado de la pestaña elegida, como en la web
    AnimatedContent(pt, transitionSpec = {
        val dir = if (PFT.indexOfFirst { it.first == targetState } > PFT.indexOfFirst { it.first == initialState }) 1 else -1
        (slideInHorizontally(tween(340, easing = CubicBezierEasing(.22f, 1f, .36f, 1f))) { it / 4 * dir } + fadeIn(tween(220))) togetherWith
            (slideOutHorizontally(tween(220)) { -it / 4 * dir } + fadeOut(tween(160))) using SizeTransform(clip = false)
    }, label = "pfbody") { t -> Column(Modifier.fillMaxWidth().padding(top = if (t == "grid") 2.dp else 12.dp)) { ProfileTab(me, d, t) } }
    }
    if (editing) Box(Modifier.matchParentSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } })
    }
    if (!me) Column(Modifier.padding(top = 18.dp, bottom = 6.dp)) {
        Btn("Eliminar de amigos", Modifier.fillMaxWidth(), ghost = true) {
            if (armed("u$id", "Pulsa otra vez para eliminarlo de tus amigos")) soDo { Social.drop(id, "Eliminado de tus amigos") }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally)) {
            Text("Bloquear", color = Color(0xFFFF6961), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable {
                if (armed("b$id", "Pulsa otra vez para bloquear: dejaréis de ser amigos")) { Ui.pf.remove(id); soDo { Social.block(id) } } }.padding(8.dp))
            Text("Denunciar", color = Color(0xFFFF6961), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { Ui.sheet = Sheet.Report(id) }.padding(8.dp))
        }
    }
}

@Composable
private fun ProfileTab(me: Boolean, d: JSONObject, pt: String) {
    fun item(k: String): Title? = Store.item(k)
    val ratings = d.optJSONObject("ratings")
    if (pt == "grid") {
        // Lo que ha visto y juega, lo último primero, en una cuadrícula de carátulas (como las fotos de Instagram)
        val wa = d.optJSONObject("watchedAt")
        val w = d.optJSONArray("watched").strings().filter { item(it) != null }.sortedByDescending { wa?.str(it).orEmpty() }
        val gs = d.optJSONObject("games")
        val playing = gs?.keys()?.asSequence()?.filter { gs.optJSONObject(it)?.str("st") == "playing" && item(it) != null }?.toList().orEmpty()
        val watching = d.optJSONObject("eps")?.keys()?.asSequence()?.filter { item(it) != null }?.toList().orEmpty()
        val ks = (playing + w + watching).distinct().take(90)
        if (ks.isEmpty()) { SoHelp(if (me) "Lo que veas, juegues o leas aparecerá aquí." else "Aún no ha visto nada."); return }
        Column(Modifier.bleed(18.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ks.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    row.forEach { k ->
                        val m = item(k)!!; val r = ratings?.optInt(k, 0) ?: 0
                        Box(Modifier.weight(1f).aspectRatio(2f / 3f).background(Color(0xFF1C1C1E)).press({ Store.cache.putIfAbsent(k, m); Ui.open(k) }, .97f)) {
                            Placeholder(m); Img(m.poster, Modifier.fillMaxSize())
                            if (r > 0) Text("★ $r", color = C.star, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                                .clip(RoundedCornerShape(8.dp)).background(Color(0x99000000)).padding(horizontal = 6.dp, vertical = 1.dp))
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        return
    }
    if (pt == "fav") {
        val fav = d.optJSONArray("favorites").strings().mapNotNull(::item).take(18)
        val top = ratings?.keys()?.asSequence()?.filter { ratings.optInt(it) >= 5 }?.mapNotNull(::item)?.take(18)?.toList().orEmpty()
        val reviews = d.optJSONArray("diary").objects().filter { it.str("note").isNotEmpty() && item(it.str("k")) != null }.sortedByDescending { it.str("d") }.take(5)
        val lists = d.optJSONArray("lists").objects().filter { (it.optJSONArray("items")?.length() ?: 0) > 0 }.take(4)
        if (fav.isEmpty() && top.isEmpty() && reviews.isEmpty() && lists.isEmpty()) { SoHelp(if (me) "Aún no tienes favoritas ni reseñas." else "Aún no tiene favoritas ni reseñas."); return }
        FRail("Favoritas", fav); FRail("Cinco estrellas", top)
        if (reviews.isNotEmpty()) {
            SheetHead("Reseñas")
            Group(Modifier.padding(bottom = 10.dp), inSheet = true, inset = 74.dp) { reviews.forEach { x ->
                val m = item(x.str("k"))!!; val r = x.optInt("r")
                A2Row(m, if (r > 0) stars(r) else buildAnnotatedString { }, x.str("note"))
            } }
        }
        lists.forEach { L -> FRail(L.str("name"), L.optJSONArray("items").strings().mapNotNull(::item).take(20)) }
        return
    }
    val acts = d.optJSONArray("activity").objects().mapNotNull { a -> a.str("k").takeIf { it.isNotEmpty() && item(it) != null }?.let { io.github.pablocousep.reelog.data.Act(it, a.str("verb"), a.str("x"), a.optLong("t")) } }
        .sortedByDescending { it.t }.take(200)
    if (acts.isEmpty()) SoHelp(if (me) "Cada película, episodio o juego que marques aparecerá aquí, día a día." else "Aún no hay actividad.")
    else ActsList(acts, ::item) { k -> ratings?.optInt(k, 0) ?: 0 }
}

private val soArm = HashMap<String, Long>()
private fun armed(key: String, msg: String): Boolean {
    val t = soArm[key]
    if (t != null && System.currentTimeMillis() - t < 4000) { soArm.remove(key); return true }
    soArm[key] = System.currentTimeMillis(); Ui.show(msg); return false
}

@Composable
private fun FRail(t: String, l: List<Title>) {
    if (l.isEmpty()) return
    SheetHead(t)
    LazyRow(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        items(l, key = { it.key }) { m -> PosterCard(m, Modifier.width(112.dp), { k -> Store.cache.putIfAbsent(k, m); Ui.open(k) }, Act::quickAdd) }
    }
}

@Composable
fun RecommendSheet(k: String) {
    Bus.rev.intValue
    val m = Store.item(k) ?: return
    val sel = remember { mutableStateListOf<String>() }
    var note by remember { mutableStateOf("") }; var st by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }
    H3("Recomendar")
    SoHelp("«${m.title}» a:", center = false)
    Group(Modifier.padding(bottom = 10.dp), inSheet = true, inset = 70.dp) { Social.friends.forEach { f ->
        val id = f.str("user_id"); val on = id in sel
        SoRow(f, "@${f.str("username")}", { if (on) sel.remove(id) else sel.add(id) }) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(if (on) Color.White else Color.Transparent).border(2.dp, if (on) Color.White else Color(0x40FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
                if (on) Icon(Ic.check, null, tint = Color.Black, modifier = Modifier.size(15.dp))
            }
        }
    } }
    Field(note, { note = it.take(280) }, "Añade un mensaje (opcional)", multiline = true)
    Btn(if (busy) "Enviando…" else "Enviar", Modifier.fillMaxWidth().padding(top = 4.dp), enabled = sel.isNotEmpty() && !busy) {
        busy = true
        Cloud0.launch {
            val e = Social.recommend(k, sel.toList(), note.trim())
            busy = false
            if (e != null) st = e else { Ui.sheet = null; Ui.show(if (sel.size > 1) "Recomendación enviada a ${sel.size} amigos" else "Recomendación enviada") }
        }
    }
    Status(st, true)
}

@Composable
fun ReportSheet(id: String) {
    Bus.rev.intValue
    var why by remember { mutableStateOf("") }; var st by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }
    H3("Denunciar")
    SoHelp("Cuéntanos qué ha pasado con ${Social.pname(Social.people[id])}. Lo revisaremos; esta persona no sabrá que la has denunciado.", center = false)
    Field(why, { why = it.take(500) }, "Motivo (opcional)", multiline = true)
    Btn("Enviar denuncia", Modifier.fillMaxWidth().padding(top = 4.dp), enabled = !busy) {
        busy = true
        Cloud0.launch { val e = Social.report(id, why); busy = false; if (e != null) st = e else { Ui.sheet = null; Ui.show("Denuncia enviada. Gracias por avisar") } }
    }
    Status(st, true)
}

/* ---------------- Bloque «Tus amigos» en cada ficha ---------------- */

@Composable
fun FriendsBlock(m: Title) {
    Bus.rev.intValue
    if (!Social.on()) return
    if (Social.t == 0L) { LaunchedEffect(Unit) { if (Social.err.isEmpty()) Social.load() }; return }
    val k = m.key
    data class R(val f: JSONObject, val r: Int, val note: String?, val st: String, val fav: Boolean, val o: Int)
    val rows = Social.friends.mapNotNull { f ->
        val d = Social.data(f)
        val w = k in d.optJSONArray("watched").strings()
        val ep = d.optJSONObject("eps")?.opt(k).let { v -> when (v) { is Number -> v.toInt(); is JSONObject -> v.length(); else -> 0 } }
        val r = d.optJSONObject("ratings")?.optInt(k, 0) ?: 0
        val wl = k in d.optJSONArray("watchlist").strings(); val fav = k in d.optJSONArray("favorites").strings()
        if (!w && ep == 0 && r == 0 && !wl && !fav) return@mapNotNull null
        val note = d.optJSONArray("diary").objects().filter { it.str("k") == k && it.str("note").isNotEmpty() }.maxByOrNull { it.str("d") }?.str("note")
        val st = if (w) (if (m.isSerie) "La ha terminado" else "La ha visto") else if (ep > 0) "Viendo · $ep ${if (ep == 1) "episodio" else "episodios"}" else "Quiere verla"
        R(f, r, note, st, fav, r * 10 + (if (w) 5 else if (ep > 0) 3 else 1))
    }.sortedByDescending { it.o }
    val can = Social.me != null && Social.friends.isNotEmpty()
    if (rows.isEmpty() && !can) return
    Column(Modifier.padding(bottom = 14.dp)) {
        Text("TUS AMIGOS", color = C.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = .9.sp, modifier = Modifier.padding(bottom = 8.dp))
        if (rows.isNotEmpty()) Group(Modifier, inset = 70.dp) { rows.forEach { x ->
            Row(Modifier.fillMaxWidth().clickable { Ui.openProfile(x.f.str("user_id")) }.padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SFace(x.f)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Social.pname(x.f), color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (x.fav) Icon(Ic.heartF, null, tint = C.accent, modifier = Modifier.padding(start = 6.dp).size(13.dp))
                    }
                    Text(buildAnnotatedString { append(x.st); if (x.r > 0) { append(" · "); append(stars(x.r)) } }, color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                    if (x.note != null) SNote(x.note)
                }
            }
        } }
        else Text("Ninguno de tus amigos la ha visto todavía.", color = C.dim, fontSize = 13.5.sp)
        if (can) Box(Modifier.padding(top = 10.dp)) { PillBtn("Recomendar a un amigo", Ic.people) { Ui.sheet = Sheet.Recommend(k) } }
    }
}
