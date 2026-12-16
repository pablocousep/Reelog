package io.github.pablocousep.reelog.ui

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
import org.json.JSONObject

/* =========================================================================
   Amigos: pestaña en Actividad, hojas (añadir, invitar, perfil, recomendar,
   denunciar) y el bloque «Tus amigos» de cada ficha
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

/* ---------------- Pestaña Amigos ---------------- */

@Composable
fun FriendsBody() {
    Bus.rev.intValue
    if (!Social.on()) {
        EmptyState(Tmdb.trending.drop(2), Ic.people, "Ve cine con tus amigos", "Mira qué están viendo, compara notas y recomendaos películas y series.", "Entrar o crear una cuenta") { Onb.open(1) }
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
    val me = Social.me
    if (me == null) {
        // .socsetup: tarjeta para crear el perfil
        val sh = RoundedCornerShape(28.dp)
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp).clip(sh).background(Color(0x0EFFFFFF)).border(1.dp, Color(0x1AFFFFFF), sh).topLight(.09f, sh)
            .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 18.dp)) { SetupForm(false) }
        return
    }
    Group(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 66.dp).clickable { Ui.sheet = Sheet.SoSetup(true) }.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            SFace(me, 40.dp)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(Social.pname(me), color = Color.White, fontSize = 17.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val n = Social.friends.size
                Text("@${me.str("username")} · $n ${if (n == 1) "amigo" else "amigos"}", color = C.faint, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Icon(Ic.chev, null, tint = Color(0xFF8E8E93), modifier = Modifier.size(18.dp))
        }
    }
    Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        IconTextBtn("Añadir amigos", Ic.plus, Modifier.weight(1f)) { Ui.sheet = Sheet.AddFriends("") }
        Btn("Invitar", Modifier.weight(1f), ghost = true) { shareInvite() }
    }
    val ins = Social.incoming()
    if (ins.isNotEmpty()) {
        GHead("Solicitudes")
        Group(inset = 70.dp) { ins.forEach { r ->
            val id = r.str("requester"); val p = Social.people[id] ?: JSONObject().put("user_id", id).put("username", "…")
            SoRow(p, "@${p.str("username")} quiere ser tu amigo") {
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
            A2Row(m, buildAnnotatedString { append("${Social.pname(p)} te la recomienda · ${Dates.ago(t)}") }, r.str("note").ifEmpty { null }, unread = !r.optBoolean("seen")) {
                SBtn("", icon = Ic.x) { Social.deleteReco(r.optLong("id")) }
            }
        } }
    }
    if (Social.friends.isEmpty()) {
        Text("Aún no tienes amigos en Reelog.\nBúscalos por su @usuario o envíales tu enlace.", color = C.dim, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(start = 30.dp, end = 30.dp, top = 26.dp, bottom = 10.dp))
        return
    }
    GHead("Amigos")
    val fs = Social.friends   // variable local: así la fila se rehace cuando cambia la lista
    LazyRow(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        items(fs, key = { it.str("user_id") }) { f ->
            Column(Modifier.width(80.dp).press({ Ui.sheet = Sheet.FriendProfile(f.str("user_id")) }, .95f), horizontalAlignment = Alignment.CenterHorizontally) {
                SFace(f, 68.dp)
                Text(Social.pname(f), color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 7.dp))
            }
        }
    }
    Feed()
}

private val FVERB = mapOf("watched" to "vio", "rated" to "puntuó", "ep" to "vio", "fav" to "marcó como favorita", "added" to "quiere ver", "list" to "añadió a una lista")
private val FBADGE = mapOf("ep" to Triple(Ic.tv, Color(0xFFFF453A), Color.White), "watched" to Triple(Ic.checks, Color(0xFF30D158), Color.Black), "rated" to Triple(Ic.star, Color(0xFFFFD60A), Color.Black),
    "fav" to Triple(Ic.heartF, Color(0xFFFF375F), Color.White), "added" to Triple(Ic.bookmark, Color(0xFF0A84FF), Color.White), "list" to Triple(Ic.list, Color(0xFF5E5CE6), Color.White))

@Composable
private fun Feed() {
    data class Ev(val f: JSONObject, val k: String, val verb: String, val x: String, val t: Long)
    val ev = Social.friends.flatMap { f -> Social.data(f).optJSONArray("activity").objects().mapNotNull { a ->
        val k = a.str("k"); val v = a.str("verb")
        if (k.isNotEmpty() && FVERB[v] != null && Store.item(k) != null) Ev(f, k, v, a.str("x"), a.optLong("t")) else null } }.sortedByDescending { it.t }
    // Si un amigo vio y puntuó lo mismo seguido, se queda una sola línea
    val seen = HashSet<String>()
    val l = ev.filter { seen.add(it.f.str("user_id") + it.k + (if (it.verb == "ep") it.x else "") + Dates.dayLabel(it.t)) }.take(60)
    if (l.isEmpty()) {
        GHead("Actividad de tus amigos")
        Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Ic.bell, null, tint = C.faint, modifier = Modifier.size(36.dp))
            Text("Cuando tus amigos vean o puntúen algo,\naparecerá aquí.", color = C.dim, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
        }
        return
    }
    l.groupBy { Dates.dayLabel(it.t) }.forEach { (day, xs) ->
        GHead(day)
        Group(inset = 74.dp) { xs.forEach { e ->
            val m = Store.item(e.k)!!; val d = Social.data(e.f)
            val r = d.optJSONObject("ratings")?.optInt(e.k, 0) ?: 0
            val note = d.optJSONArray("diary").objects().filter { it.str("k") == e.k && it.str("note").isNotEmpty() }.maxByOrNull { it.str("d") }?.str("note")
            val what = if (e.verb == "ep") "vio ${e.x}" else if (e.verb == "list" && e.x.isNotEmpty()) "añadió a «${e.x}»" else FVERB[e.verb]!!
            A2Row(m, buildAnnotatedString {
                withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.SemiBold)) { append(Social.pname(e.f)) }
                append(" $what")
                if (r > 0 && e.verb != "added") { append(" "); append(stars(r)) }
            }, if (e.verb == "watched" || e.verb == "rated") note else null, badge = FBADGE[e.verb]) {
                Box(Modifier.padding(start = 6.dp).press({ Ui.sheet = Sheet.FriendProfile(e.f.str("user_id")) }, .9f).padding(4.dp)) { SFace(e.f, 30.dp) }
            }
        } }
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
    Btn(if (busy) "Guardando…" else if (onDone != null) "Continuar" else "Guardar", Modifier.fillMaxWidth().padding(top = 2.dp), enabled = !busy) {
        val uu = u.trim().removePrefix("@")
        if (!Regex("^[a-z0-9_.]{3,20}$").matches(uu)) { st = "De 3 a 20 caracteres: minúsculas, números, punto o guion bajo."; return@Btn }
        busy = true; st = null
        Cloud0.launch {
            val e = Social.saveProfile(uu, n.trim().take(60))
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

@Composable
fun AddFriendsSheet(q0: String) {
    Bus.rev.intValue
    var q by remember { mutableStateOf(q0) }
    var res by remember { mutableStateOf<List<JSONObject>?>(emptyList()) }
    LaunchedEffect(q) {
        val qq = q.trim().lowercase().removePrefix("@")
        if (qq.length < 2) { res = emptyList(); return@LaunchedEffect }
        delay(280); res = null
        res = try { Social.find(qq) } catch (e: Exception) { Ui.show(Cloud.explain(e)); emptyList() }
    }
    H3("Añadir amigos")
    AtField(q, { q = it.take(20) }, "Busca por nombre de usuario", autoFocus = q.isEmpty())
    val r = res
    when {
        q.removePrefix("@").length < 2 -> SoHelp("Escribe al menos 2 letras del @usuario de tu amigo.")
        r == null -> Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { Spin() }
        r.isEmpty() -> SoHelp("No hay nadie con ese nombre de usuario.")
        else -> Group(Modifier.padding(bottom = 10.dp), inSheet = true, inset = 70.dp) { r.forEach { p -> SoRow(p, "@${p.str("username")}") { RelBtn(p.str("user_id")) } } }
    }
    IconTextBtn("Invitar con un enlace", Ic.people, Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), ghost = true) { shareInvite() }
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
private fun SheetHead(t: String) = Text(t.uppercase(), color = C.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = .9.sp, modifier = Modifier.padding(start = 2.dp, top = 14.dp, bottom = 8.dp))

/** Invitar: menú de compartir de Android con el enlace */
fun shareInvite() {
    val url = Social.inviteUrl()
    Native.shareText("Sígueme en Reelog, mi diario de películas y series: $url")
}

@Composable
fun FriendProfileSheet(id: String) {
    Bus.rev.intValue
    val f = Social.friendOf(id); val p = f ?: Social.people[id]
    if (p == null) { LaunchedEffect(Unit) { Ui.sheet = null }; return }
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            SFace(p, 92.dp, xl = true)
            Text(Social.pname(p), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
            Text("@${p.str("username")}", color = C.dim, fontSize = 14.sp)
        }
        Box(Modifier.align(Alignment.TopEnd)) { SheetX() }
    }
    if (f == null) {
        SoHelp("Aún no sois amigos.")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { RelBtn(id) }
        return
    }
    val d = Social.data(f); val its = d.optJSONObject("items")
    fun item(k: String): Title? = Store.item(k) ?: its?.optJSONObject(k)?.let { o -> Title(k).apply { absorb(o) } }
    val w = d.optJSONArray("watched").strings().filter { item(it) != null }
    val eps = d.optJSONObject("eps")
    val epKeys = eps?.keys()?.asSequence()?.toList().orEmpty()
    val mv = w.count { it.startsWith("m") }; val sr = w.count { it.startsWith("t") } + epKeys.count { it !in w }
    val epN = epKeys.sumOf { k -> eps!!.opt(k).let { v -> when (v) { is Number -> v.toInt(); is JSONObject -> v.length(); else -> v?.toString()?.toIntOrNull() ?: 0 } } }
    val ratings = d.optJSONObject("ratings")
    val rated = ratings?.length() ?: 0
    val mine = (Store.watched + Store.eps.keys).toSet(); val common = w.count { it in mine }
    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(mv to (if (mv == 1) "película" else "películas"), sr to (if (sr == 1) "serie" else "series"), epN to "episodios", rated to "valoradas").forEach { (n, l) ->
            val sh = RoundedCornerShape(18.dp)
            Column(Modifier.weight(1f).clip(sh).background(Color(0x0EFFFFFF)).border(1.dp, Color(0x1AFFFFFF), sh).padding(horizontal = 4.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$n", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                Text(l, color = C.dim, fontSize = 11.5.sp, maxLines = 1)
            }
        }
    }
    if (common > 0) Text("$common ${if (common == 1) "título visto" else "títulos vistos"} por los dos", color = C.green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp))
    val wa = d.optJSONObject("watchedAt")
    val rec = w.sortedByDescending { wa?.str(it).orEmpty() }.take(18).mapNotNull(::item)
    val fav = d.optJSONArray("favorites").strings().mapNotNull(::item).take(18)
    val top = ratings?.keys()?.asSequence()?.filter { ratings.optInt(it) >= 5 }?.mapNotNull(::item)?.take(18)?.toList().orEmpty()
    FRail("Últimas vistas", rec); FRail("Favoritas", fav); FRail("Sus cinco estrellas", top)
    val reviews = d.optJSONArray("diary").objects().filter { it.str("note").isNotEmpty() && item(it.str("k")) != null }.sortedByDescending { it.str("d") }.take(5)
    if (reviews.isNotEmpty()) {
        SheetHead("Reseñas")
        Group(Modifier.padding(bottom = 10.dp), inSheet = true, inset = 74.dp) { reviews.forEach { x ->
            val m = item(x.str("k"))!!; val r = x.optInt("r")
            A2Row(m, if (r > 0) stars(r) else buildAnnotatedString { }, x.str("note"), onClick = { Store.cache.putIfAbsent(m.key, m); Ui.open(m.key) })
        } }
    }
    d.optJSONArray("lists").objects().filter { it.optJSONArray("items")?.length() ?: 0 > 0 }.take(4).forEach { L ->
        FRail(L.str("name"), L.optJSONArray("items").strings().mapNotNull(::item).take(20))
    }
    Column(Modifier.padding(top = 18.dp, bottom = 6.dp)) {
        Btn("Eliminar de amigos", Modifier.fillMaxWidth(), ghost = true) {
            if (armed("u$id", "Pulsa otra vez para eliminarlo de tus amigos")) { Ui.sheet = null; soDo { Social.drop(id, "Eliminado de tus amigos") } }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally)) {
            Text("Bloquear", color = Color(0xFFFF6961), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable {
                if (armed("b$id", "Pulsa otra vez para bloquear: dejaréis de ser amigos")) { Ui.sheet = null; soDo { Social.block(id) } } }.padding(8.dp))
            Text("Denunciar", color = Color(0xFFFF6961), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { Ui.sheet = Sheet.Report(id) }.padding(8.dp))
        }
    }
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
            Row(Modifier.fillMaxWidth().clickable { Ui.sheet = Sheet.FriendProfile(x.f.str("user_id")) }.padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
