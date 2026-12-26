package io.github.pablocousep.reelog.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pablocousep.reelog.BuildConfig
import io.github.pablocousep.reelog.R
import io.github.pablocousep.reelog.data.*
import java.util.Calendar

/** Lo que la interfaz necesita del sistema (lo rellena AppActivity) */
object Native {
    var notifState: () -> Triple<Boolean, Boolean, String> = { Triple(false, false, "") }   // activadas, permitidas, error
    var setNotif: (Boolean) -> Unit = {}
    var testNotif: () -> Unit = {}
    var crashLog: () -> String = { "" }   // el último cierre por un fallo, hasta que se copia
    var clearCrash: () -> Unit = {}
    var openUrl: (String) -> Unit = {}
    var exportFile: (String) -> Unit = {}
    var importFile: () -> Unit = {}
    var copy: (String) -> Unit = {}
    var paste: () -> String = { "" }
    var shareText: (String) -> Unit = {}
    var pickPhoto: () -> Unit = {}
    var googleSignIn: () -> Unit = {}
    var appIcon: () -> String = { "crema" }   // crema | negro
    var setAppIcon: (String) -> Unit = {}
    var updater: io.github.pablocousep.reelog.Updater? = null
}

@Composable
fun SheetBody(s: Sheet) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 28.dp)) {
        when (s) {
            Sheet.Settings -> SettingsSheet()
            Sheet.Filters -> FiltersSheet()
            Sheet.GFilters -> GFiltersSheet()
            Sheet.BFilters -> BFiltersSheet()
            is Sheet.Pg -> PgSheet(s.k)
            Sheet.Data -> DataSheet()
            Sheet.AppIcon -> AppIconSheet()
            Sheet.Account -> AccountSheet()
            Sheet.NewPassword -> NewPasswordSheet()
            Sheet.MyProv -> MyProvSheet()
            Sheet.GPlats -> GPlatsSheet()
            Sheet.HomeEdit -> HomeEditSheet()
            Sheet.EpiPicker -> EpiPickerSheet()
            is Sheet.When -> WhenSheet(s)
            is Sheet.Rate -> RateSheet(s.k)
            is Sheet.Pick -> PickSheet(s.k)
            is Sheet.NewList -> NewListSheet(s.add)
            is Sheet.EditList -> EditListSheet(s.id)
            is Sheet.Poll -> PollSheet(s)
            is Sheet.DiaryEdit -> DiaryEditSheet(s.id)
            is Sheet.Person -> PersonSheet(s.id)
            Sheet.Stats -> StatsSheet()
            is Sheet.SoSetup -> SoSetupSheet(s.edit)
            Sheet.Friends -> FriendsListSheet()
            Sheet.News -> NewsSheet()
            is Sheet.Recommend -> RecommendSheet(s.k)
            is Sheet.Report -> ReportSheet(s.id)
            is Sheet.Year -> YearSheet(s.y)
            is Sheet.ShareImage -> ShareImageSheet(s.title)
        }
    }
}

/** Título de hoja (h3 20/700) con el botón de cerrar redondo de la web (.shx) */
@Composable fun H3(t: String) = Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(t, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
    Box(Modifier.size(34.dp).press({ Ui.sheet = null }, .9f).clip(CircleShape).background(Color(0xFF2A2A2D)), contentAlignment = Alignment.Center) {
        Icon(Ic.x, "Cerrar", tint = Color(0xFFC7C7CC), modifier = Modifier.size(15.dp))
    }
}
@Composable fun H5(t: String) = Text(t, color = C.dim, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
@Composable fun P(t: String) = Text(t, color = C.dim, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(bottom = 12.dp))
@Composable fun Status(t: String?, err: Boolean) { if (!t.isNullOrEmpty()) Text(t, color = if (err) C.accent else C.green, fontSize = 13.5.sp, modifier = Modifier.padding(top = 10.dp)) }

@Composable
fun Field(v: String, onV: (String) -> Unit, ph: String, password: Boolean = false, multiline: Boolean = false, email: Boolean = false) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp)).background(C.sheetRow).padding(horizontal = 14.dp, vertical = 13.dp)) {
        if (v.isEmpty()) Text(ph, color = C.faint, fontSize = 15.sp)
        BasicTextField(v, onV, singleLine = !multiline, textStyle = TextStyle(color = Color.White, fontSize = 15.sp), cursorBrush = SolidColor(Color.White),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else if (email) KeyboardType.Email else KeyboardType.Text),
            modifier = Modifier.fillMaxWidth().then(if (multiline) Modifier.heightIn(min = 90.dp) else Modifier))
    }
}

/* ---------------- Ajustes ---------------- */

@Composable
private fun SettingsSheet() {
    Bus.rev.intValue
    H3("Ajustes")
    val u = Cloud.user
    // Como Biblioteca: tarjetas de cristal e iconos blancos, sin baldosas de colores
    val card = RoundedCornerShape(28.dp); val gap = Modifier.padding(bottom = 16.dp)
    Row(gap.fillMaxWidth().clip(card).background(Color(0x0EFFFFFF)).border(1.dp, Color(0x1AFFFFFF), card).topLight(.09f, card).padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.border(2.dp, Color(0xFF2C2C2F), CircleShape).padding(2.dp)) { Avatar(56.dp) { Native.pickPhoto() } }
        Column(Modifier.padding(start = 14.dp)) {
            Text(u?.name?.ifEmpty { null } ?: "Tu perfil", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(u?.email ?: "Sin cuenta: todo se guarda en este dispositivo", color = Color(0xFF8E8E93), fontSize = 12.5.sp, modifier = Modifier.padding(top = 1.dp))
            // .profb: «Cambiar foto» y «Quitar» (.mini)
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniBtn("Cambiar foto") { Native.pickPhoto() }
                if (Store.photo != null) MiniBtn("Quitar") { Store.photo = null; Store.save(); Cloud0.launch { io.github.pablocousep.reelog.data.Social.photoSync() } }
            }
        }
    }
    Group(gap) {
        if (Ui.sec == Sec.BOOKS) Unit
        else if (Ui.sec == Sec.GAMES) Row0(Ic.pad, "Mis plataformas", sub = Store.myGPlat.size.let { if (it > 0) "$it plataforma${if (it > 1) "s" else ""}" else "Consolas, Steam, Epic…" }) { Ui.sheet = Sheet.GPlats }
        else Row0(Ic.play, "Mis plataformas", sub = Store.myProv.size.let { if (it > 0) "$it plataforma${if (it > 1) "s" else ""}" else "Elige las que pagas" }) { Ui.sheet = Sheet.MyProv }
        Row0(Ic.layout, "Personalizar Inicio") { Ui.sheet = Sheet.HomeEdit }
        Row0(Ic.phone, "Icono de la app", sub = if (Native.appIcon() == "negro") "Negro" else "Crema") { Ui.sheet = Sheet.AppIcon }
    }
    Group(gap) {
        Row0(Ic.shield, "Escudo anti-spoilers", sub = "Difumina lo que aún no has visto", trail = { Toggle(Store.spoil) }) { Store.spoil = !Store.spoil; Store.save() }
        Row0(Ic.star, "Valorar episodios", sub = "Te pregunta qué tal al verlos", trail = { Toggle(Store.epPoll) }) { Store.epPoll = !Store.epPoll; Store.save() }
    }
    Group(gap) {
        Row0(Ic.spark, "Ver la introducción") { Ui.sheet = null; Cloud0.launch { kotlinx.coroutines.delay(300); Onb.open(0) } }
    }
    var crash by remember { mutableStateOf(Native.crashLog()) }
    if (crash.isNotEmpty()) Group(gap) {
        Row0(Ic.info, "La app se cerró por un fallo", sub = "Toca para copiar el detalle", chev = false) { Native.copy(crash); Native.clearCrash(); crash = ""; Ui.show("Detalle copiado") }
    }
    if (u != null) Group(gap) { LogoutRow(); DeleteAccountRow() }
    val upd = Native.updater
    Text("Tus listas se guardan ${if (u != null) "en tu cuenta y en este dispositivo" else "solo en este dispositivo"}. Datos de películas y series: TMDB. Este producto utiliza la API de TMDB pero no está avalado ni certificado por TMDB. Notas de IMDb obtenidas a través de OMDb; disponibilidad en plataformas de JustWatch.",
        color = C.faint, fontSize = 11.5.sp, lineHeight = 16.sp)
    Row(Modifier.padding(top = 8.dp)) {
        Text("Política de privacidad", color = Color(0xFFA1A1A6), fontSize = 11.5.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline, modifier = Modifier.clickable { Native.openUrl(Cloud.SITE + "privacidad.html") })
        Text(" · ", color = C.faint, fontSize = 11.5.sp)
        Text("Condiciones de uso", color = Color(0xFFA1A1A6), fontSize = 11.5.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline, modifier = Modifier.clickable { Native.openUrl(Cloud.SITE + "condiciones.html") })
    }
    Row(Modifier.padding(top = 6.dp)) {
        Text("LogEmAll versión ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = C.faint, fontSize = 11.5.sp)
        if (upd != null && io.github.pablocousep.reelog.Updater.enabled()) Text("  ·  Buscar actualizaciones", color = C.blue, fontSize = 12.sp, modifier = Modifier.clickable { Ui.show("Buscando actualizaciones…"); upd.asked = true; upd.check(true) })
    }
}

/** Elegir el icono de la app: crema o negro */
@Composable
private fun AppIconSheet() {
    H3("Icono de la app")
    var sel by remember { mutableStateOf(Native.appIcon()) }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(Triple("crema", "Crema", R.mipmap.ic_launcher_foreground to Color(0xFFF6F1E7)), Triple("negro", "Negro", R.mipmap.ic_launcher_negro_foreground to Color(0xFF0B0B0D))).forEach { (id, name, art) ->
            val on = sel == id; val sh = RoundedCornerShape(24.dp)
            Column(Modifier.weight(1f).press({ if (!on) { sel = id; Native.setAppIcon(id); Bus.bump() } }).clip(sh).background(C.sheetRow).border(2.dp, if (on) Color.White else Color(0x14FFFFFF), sh).padding(vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                // Lo visible de un icono adaptable es el centro: 72 de sus 108 dp
                Box(Modifier.size(88.dp).clip(RoundedCornerShape(22.dp)).background(art.second).border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(art.first), null, Modifier.requiredSize(132.dp))
                }
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (on) Icon(Ic.check, "Elegido", tint = Color.White, modifier = Modifier.size(15.dp))
                    Text(name, color = if (on) Color.White else C.dim, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    Text("Verás el icono nuevo al salir de la app. Si desaparece de tu pantalla de inicio, vuelve a ponerlo desde el menú de aplicaciones.", color = C.faint, fontSize = 12.5.sp, lineHeight = 17.sp)
}

@Composable
private fun LogoutRow() {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    var armed by remember { mutableStateOf(0L) }
    var label by remember { mutableStateOf("Cerrar sesión") }
    Row0(Ic.logout, label, danger = true, chev = false) {
        if (System.currentTimeMillis() - armed > 4000) { armed = System.currentTimeMillis(); label = "Pulsa otra vez para cerrar sesión"; Ui.show("Se borrarán los datos de este dispositivo; seguirán en tu cuenta"); return@Row0 }
        label = "Guardando en tu cuenta…"
        Cloud0.launch {
            val e = Cloud.logout()
            if (e != null) { label = "Cerrar sesión"; Ui.show(e) } else { Ui.sheet = null; Ui.tab = "home"; Ui.show("Sesión cerrada"); Onb.afterLogout() }
        }
    }
}

/** Eliminar la cuenta (dos toques para confirmar) */
@Composable
private fun DeleteAccountRow() {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    var armed by remember { mutableStateOf(0L) }
    var label by remember { mutableStateOf("Eliminar cuenta") }
    Row0(Ic.x, label, danger = true, chev = false) {
        if (System.currentTimeMillis() - armed > 4000) { armed = System.currentTimeMillis(); label = "Pulsa otra vez para eliminarla"; Ui.show("Se borrarán tu cuenta y sus datos de la nube, para siempre"); return@Row0 }
        label = "Eliminando la cuenta…"
        Cloud0.launch {
            val e = Cloud.deleteAccount()
            if (e != null) { label = "Eliminar cuenta"; Ui.show(e) } else { Ui.sheet = null; Ui.tab = "home"; Ui.show("Cuenta eliminada"); Onb.afterLogout() }
        }
    }
}

/* ---------------- Cuenta y sincronización ---------------- */

@Composable
private fun AccountSheet() {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val u = Cloud.user
    var email by remember { mutableStateOf("") }; var pw by remember { mutableStateOf("") }
    var st by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    if (u != null) {
        H3("Tu cuenta")
        P("Has entrado como ${u.email}. Tus listas, puntuaciones y episodios se sincronizan entre todos tus dispositivos, también con la web.")
        Group(Modifier.padding(bottom = 14.dp), inSheet = true) {
            Row0(Ic.cloud, if (Cloud.busy) "Sincronizando…" else "Sincronizar ahora", sub = Cloud.err.ifEmpty { if (Cloud.lastSync > 0) "Última vez ${Dates.ago(Cloud.lastSync)}" else "" }) { Cloud0.launch { if (Cloud.sync()) Ui.show("Sincronizado") } }
            LogoutRow()
        }
        var del by remember { mutableStateOf(false) }
        Btn(if (del) "Pulsa otra vez para eliminar" else "Eliminar cuenta", Modifier.fillMaxWidth(), ghost = true, danger = true) {
            if (!del) { del = true; st = "Se eliminarán tu cuenta y todos sus datos de la nube, para siempre. Lo que hay en este dispositivo se queda. Pulsa otra vez para confirmar." to true; return@Btn }
            st = "Eliminando la cuenta…" to false
            Cloud0.launch { val e = Cloud.deleteAccount(); if (e != null) st = e to true else { Ui.show("Cuenta eliminada. Tus datos siguen en este dispositivo"); Ui.sheet = null } }
        }
        Status(st?.first, st?.second == true)
        return
    }
    H3("Sincronizar entre dispositivos")
    P("Crea una cuenta o entra para guardar tu biblioteca en la nube y tenerla en el móvil y en la web.")
    GoogleBtn { Native.googleSignIn() }
    H5("O con tu correo")
    Field(email, { email = it }, "Correo electrónico", email = true)
    Field(pw, { pw = it }, "Contraseña (mínimo 6 caracteres)", password = true)
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Btn("Crear cuenta", Modifier.weight(1f), ghost = true) {
            st = "Creando la cuenta…" to false
            Cloud0.launch { val e = Cloud.auth(true, email.trim(), pw); st = when { e == null -> { Ui.sheet = null; Ui.show("Tus datos están sincronizados"); null }; e.startsWith("OK:") -> e.drop(3) to false; else -> e to true } }
        }
        Btn("Entrar", Modifier.weight(1f)) {
            st = "Entrando…" to false
            Cloud0.launch { val e = Cloud.auth(false, email.trim(), pw); st = if (e == null) { Ui.sheet = null; val n = Cloud.user?.name?.split(" ")?.firstOrNull().orEmpty(); Ui.show("¡Hola${if (n.isNotEmpty()) ", $n" else ""}! Tus datos están sincronizados"); null } else e to true }
        }
    }
    Text("¿Has olvidado la contraseña?", color = C.blue, fontSize = 13.5.sp, modifier = Modifier.padding(top = 14.dp).clickable {
        st = "Enviando…" to false
        Cloud0.launch { val r = Cloud.forgot(email); st = if (r.startsWith("ERR:")) r.drop(4) to true else r to false }
    })
    Status(st?.first, st?.second == true)
    Text("Al crear una cuenta aceptas la política de privacidad y las condiciones de uso.", color = C.faint, fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp).clickable { Native.openUrl(Cloud.SITE + "privacidad.html") })
}

@Composable
private fun NewPasswordSheet() {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    var pw by remember { mutableStateOf("") }; var st by remember { mutableStateOf<String?>(null) }
    H3("Contraseña nueva")
    P("Elige la contraseña nueva para ${Cloud.user?.email ?: "tu cuenta"}.")
    Field(pw, { pw = it }, "Contraseña nueva (mínimo 6 caracteres)", password = true)
    Btn("Guardar contraseña", Modifier.fillMaxWidth()) { Cloud0.launch { val e = Cloud.newPassword(pw); if (e == null) { Ui.show("Contraseña cambiada"); Ui.sheet = null } else st = e } }
    Status(st, true)
}

/* ---------------- Datos ---------------- */

@Composable
private fun DataSheet() {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    var txt by remember { mutableStateOf("") }; var st by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    H3("Tus datos")
    H5("Exportar")
    P("Copia de tus listas, puntuaciones y episodios vistos. Guárdala donde quieras. Es compatible con la versión web.")
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Btn("Copiar", Modifier.weight(1f), ghost = true) { Native.copy(Store.exportText()); Ui.show("Copia en el portapapeles") }
        Btn("Guardar .json", Modifier.weight(1f)) { Native.exportFile(Store.exportText()) }
    }
    H5("Importar")
    P("Pega una copia o elige el archivo. Reemplaza tus datos actuales.")
    Field(txt, { txt = it }, "{\"app\":\"reelog\", …}", multiline = true)
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Btn("Elegir archivo", Modifier.weight(1f), ghost = true) { Native.importFile() }
        Btn("Importar", Modifier.weight(1f)) {
            val t = txt.ifBlank { Native.paste() }
            val e = Store.importText(t); st = if (e == null) "Datos importados." to false else e to true
            if (e == null) Ui.show("Datos importados")
        }
    }
    Status(st?.first, st?.second == true)
    P("\nPara traer tu historial desde Letterboxd, IMDb, TV Time, Trakt y otras apps, de momento usa la versión web (reelog.netlify.app) y sincroniza con tu cuenta.")
}

/* ---------------- Filtros ---------------- */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FiltersSheet() {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    LaunchedEffect(Unit) { Tmdb.loadProviders() }
    val f = Explore.f
    H3("Filtros")
    @Composable fun grp(t: String, opts: List<Pair<String, String>>, cur: String, set: (String) -> Unit) {
        H5(t)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { opts.forEach { (v, l) -> Chip(l, v == cur) { set(v) } } }
    }
    grp("Tipo", listOf("all" to "Todo", "movie" to "Películas", "tv" to "Series"), f.type) { Explore.f = f.copy(type = it) }
    grp("Año", listOf("-1" to "Cualquiera") + Explore.YEARS.mapIndexed { i, y -> "$i" to y.l }, "${f.year}") { Explore.f = f.copy(year = it.toInt()) }
    grp("Nota mínima", listOf("0" to "Cualquiera", "6" to "6+", "7" to "7+", "8" to "8+"), "${f.min}") { Explore.f = f.copy(min = it.toInt()) }
    grp("Ordenar por", listOf("popular" to "Popularidad", "top" to "Mejor valoradas", "recent" to "Más recientes"), f.sort) { Explore.f = f.copy(sort = it) }
    H5("Dónde ver · en España")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Cualquiera", f.prov.isEmpty()) { Explore.f = f.copy(prov = "") }
        if (Store.myProv.isNotEmpty()) Chip("Mis plataformas", f.prov == "mine") { Explore.f = f.copy(prov = "mine") }
        Tmdb.provsFor(Ui.sec).forEach { p -> Chip(p.name, f.prov == p.id.toString(), p.logo) { Explore.f = f.copy(prov = p.id.toString()) } }
    }
    grp(if (f.type == "tv") "Duración del episodio" else "Duración máxima", listOf("0" to "Cualquiera", "30" to "≤ 30 min", "60" to "≤ 1 h", "90" to "≤ 1 h 30", "120" to "≤ 2 h"), "${f.rt}") { Explore.f = f.copy(rt = it.toInt()) }
    if (Explore.q.isNotBlank() && (f.prov.isNotEmpty() || f.rt > 0)) P("Al buscar por título no se aplican «Dónde ver» ni la duración: borra la búsqueda para combinarlos.")
    Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Btn("Restablecer", Modifier.weight(1f), ghost = true) { Explore.f = Filters() }
        Btn("Listo", Modifier.weight(1f)) { Ui.sheet = null }
    }
}

/** Filtros de Videojuegos: dónde jugar, género y nota mínima */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GFiltersSheet() {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val f = Ui.gf
    H3("Filtros")
    @Composable fun grp(t: String, opts: List<Pair<String, String>>, cur: String, set: (String) -> Unit) {
        H5(t)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { opts.forEach { (v, l) -> Chip(l, v == cur) { set(v) } } }
    }
    grp("Dónde jugar", listOf("" to "Cualquiera") + GFilters.PL.filter { it.first != "mine" || Store.myGPlat.isNotEmpty() }, f.p) { Ui.saveGf(f.copy(p = it)) }
    grp("Género", listOf("" to "Todos") + GFilters.GEN.map { it to it }, f.g) { Ui.saveGf(f.copy(g = it)) }
    grp("Nota mínima", listOf("0" to "Cualquiera", "6" to "6+", "7" to "7+", "8" to "8+"), "${f.min}") { Ui.saveGf(f.copy(min = it.toInt())) }
    Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Btn("Restablecer", Modifier.weight(1f), ghost = true) { Ui.saveGf(GFilters()) }
        Btn("Listo", Modifier.weight(1f)) { Ui.sheet = null }
    }
}

/* ---------------- Mis plataformas ---------------- */

@Composable
private fun MyProvSheet() {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    var list by remember { mutableStateOf<List<Provider>?>(null) }
    val sel = remember { mutableStateListOf<Int>().apply { addAll(Store.myProv) } }
    LaunchedEffect(Unit) { list = try { if (Tmdb.mode == "live") Tmdb.loadAllProviders() else Tmdb.provs } catch (e: Exception) { Tmdb.provs } }
    H3("Mis plataformas")
    P("Marca las que pagas. Verás «En tu Netflix» en las carátulas y en cada ficha, podrás filtrar por ellas y te avisaremos cuando algo de tus pendientes llegue a una.")
    val l = list
    if (l == null) Spin() else LazyVerticalGrid(GridCells.Fixed(3), Modifier.heightIn(max = 420.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(l, key = { it.id }) { p ->
            val on = p.id in sel
            Column(Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) Color(0x2230D158) else C.sheetRow).border(1.5.dp, if (on) C.green else Color.Transparent, RoundedCornerShape(14.dp))
                .clickable { if (on) sel.remove(p.id) else sel.add(p.id) }.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(C.elev2), contentAlignment = Alignment.Center) {
                    if (p.logo != null) Img(p.logo, Modifier.fillMaxSize()) else Text(p.name.take(1), color = Color.White, fontWeight = FontWeight.Bold)
                }
                Text(p.name, color = Color.White, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
    Btn("Guardar", Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Store.myProv = sel.toMutableList(); Store.save(); Ui.sheet = null; Ui.show("Plataformas guardadas")
        Cloud0.launch { Platforms.refresh(true) }
    }
}

/** Mis plataformas de juego: consolas, tiendas y launchers de PC y móvil */
@Composable
private fun GPlatsSheet() {
    val sel = remember { mutableStateListOf<String>().apply { addAll(Store.myGPlat) } }
    H3("Mis plataformas")
    P("Marca dónde juegas. En cada juego verás si lo puedes jugar con lo que tienes, y en Inicio podrás quedarte solo con eso.")
    // Botones de cristal de dos en dos y en blanco lo elegido, como Pendiente y Terminado en las fichas
    val max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * .58f).dp
    Column(Modifier.heightIn(max = max).verticalScroll(rememberScrollState())) {
        GPlat.ALL.groupBy { it.group }.forEach { (g, l) ->
            Text(g.uppercase(), color = C.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = .7.sp, modifier = Modifier.padding(top = 10.dp, bottom = 9.dp))
            l.chunked(2).forEach { row ->
                Row(Modifier.padding(bottom = 9.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    row.forEach { p -> GPlatBtn(Modifier.weight(1f), p, p.id in sel) { if (p.id in sel) sel.remove(p.id) else sel.add(p.id) } }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    Btn("Guardar", Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Store.myGPlat = GPlat.ALL.map { it.id }.filter { it in sel }.toMutableList(); Store.save(); Ui.sheet = null
        Ui.show(if (Store.myGPlat.isNotEmpty()) "Plataformas guardadas" else "Sin plataformas")
    }
}

@Composable
private fun GPlatBtn(mod: Modifier, p: GPlat.P, on: Boolean, onClick: () -> Unit) {
    val sh = RoundedCornerShape(20.dp)
    val bg by animateColorAsState(if (on) Color.White else Color(0x14FFFFFF), tween(300), label = "gpb")
    val fg by animateColorAsState(if (on) Color.Black else Color.White, tween(300), label = "gpf")
    Row(mod.height(56.dp).press({ Haptic.tick(); onClick() }, .95f).clip(sh).background(bg).border(1.dp, if (on) Color.White else Color(0x24FFFFFF), sh).topLight(if (on) 0f else .16f, sh)
        .semantics { selected = on }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(GLogo.of(p.id) ?: if (p.group == "Consolas") Ic.pad else if (p.group == "PC") Ic.tv else Ic.phone, null, tint = fg, modifier = Modifier.size(width = 28.dp, height = 21.dp))
        Text(p.name, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp, maxLines = 2, modifier = Modifier.padding(start = 11.dp))
    }
}

/* ---------------- Personalizar Inicio ---------------- */

@Composable
private fun HomeEditSheet() {
    Bus.rev.intValue
    H3("Personalizar Inicio")
    P("Usa las flechas para cambiar el orden y el interruptor para mostrar u ocultar cada bloque.")
    Group(Modifier.padding(bottom = 14.dp), inSheet = true) {
        Store.home.forEachIndexed { i, b ->
            val name = HOME_BLOCKS.find { it.first == b.id }?.second ?: b.id
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Icon(Ic.down, null, tint = if (i > 0) Color.White else Color(0xFF3A3A3C), modifier = Modifier.size(22.dp).androidxRotate(180f).clickable(enabled = i > 0) { java.util.Collections.swap(Store.home, i, i - 1); Store.save() })
                    Icon(Ic.down, null, tint = if (i < Store.home.size - 1) Color.White else Color(0xFF3A3A3C), modifier = Modifier.size(22.dp).clickable(enabled = i < Store.home.size - 1) { java.util.Collections.swap(Store.home, i, i + 1); Store.save() })
                }
                Text(name, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                Box(Modifier.clickable { b.on = !b.on; Store.save() }) { Toggle(b.on) }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Btn("Restablecer", Modifier.weight(1f), ghost = true) { Store.home = Store.homeOrder(null); Store.save() }
        Btn("Listo", Modifier.weight(1f)) { Ui.sheet = null }
    }
}

/* ---------------- ¿Cuándo lo viste? (con calendario propio) ---------------- */

@Composable
private fun WhenSheet(s: Sheet.When) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    var pick by remember { mutableStateOf(false) }
    val today = Dates.today()
    H3(s.title)
    if (s.sub.isNotEmpty()) P(s.sub)
    if (!pick) {
        val okAir = s.airMany || (!s.airDate.isNullOrEmpty() && s.airDate <= today)
        Group(Modifier, inSheet = true) {
            Row0(Ic.clock, s.done.ifEmpty { if (s.game) "Terminado hoy" else "Visto hoy" }, count = Dates.hhmm(), chev = false) { Ui.answerWhen(WhenChoice("now")) }
            if (!s.game) Row0(Ic.cal, "Visto en fecha de estreno", count = if (s.airMany) "cada episodio" else if (s.airDate.isNullOrEmpty()) "sin fecha" else if (s.airDate > today) "aún no" else Dates.short(s.airDate),
                chev = false, disabled = !okAir) { Ui.answerWhen(WhenChoice("air")) }
            Row0(Ic.calEdit, "Seleccionar fecha") { pick = true }
        }
    } else {
        var sel by remember { mutableStateOf(today) }
        CalendarPicker(sel) { sel = it }
        Text(Dates.full(sel), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Btn("Atrás", Modifier.weight(1f), ghost = true) { pick = false }
            Btn("Guardar", Modifier.weight(1f)) { if (sel > today) Ui.show("Elige una fecha que no sea futura") else Ui.answerWhen(WhenChoice("date", sel)) }
        }
    }
}

@Composable
fun CalendarPicker(sel: String, onSel: (String) -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val now = Calendar.getInstance(); val cy = now.get(Calendar.YEAR); val cm = now.get(Calendar.MONTH); val today = Dates.today()
    val init = Dates.parse(sel) ?: now
    var y by remember { mutableIntStateOf(init.get(Calendar.YEAR)) }; var m by remember { mutableIntStateOf(init.get(Calendar.MONTH)) }
    var mode by remember { mutableStateOf("days") }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.sheetRow).padding(12.dp)) {
        when (mode) {
            "years" -> {
                Text("Elige el año", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
                LazyVerticalGrid(GridCells.Fixed(4), Modifier.heightIn(max = 260.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items((cy downTo 1930).toList()) { yy -> CalCell("$yy", yy == y) { y = yy; mode = "months" } }
                }
            }
            "months" -> {
                Text("$y", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp).clickable { mode = "years" })
                LazyVerticalGrid(GridCells.Fixed(4), Modifier.heightIn(max = 200.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(12) { i -> val fut = y > cy || (y == cy && i > cm); CalCell(MESES[i].take(3), i == m, !fut) { m = i; mode = "days" } }
                }
            }
            else -> {
                val canNext = y < cy || (y == cy && m < cm)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ic.back, null, tint = Color.White, modifier = Modifier.size(34.dp).clip(CircleShape).clickable { if (m == 0) { m = 11; y-- } else m-- }.padding(7.dp))
                    Text("${cap(MESES[m])} $y", color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).clickable { mode = "years" })
                    Icon(Ic.chev, null, tint = if (canNext) Color.White else Color(0xFF3A3A3C), modifier = Modifier.size(34.dp).clip(CircleShape).clickable(enabled = canNext) { if (m == 11) { m = 0; y++ } else m++ }.padding(7.dp))
                }
                Row(Modifier.padding(vertical = 8.dp)) { listOf("L", "M", "X", "J", "V", "S", "D").forEach { Text(it, color = C.faint, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) } }
                val first = Calendar.getInstance().apply { clear(); set(y, m, 1) }
                val lead = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7; val days = first.getActualMaximum(Calendar.DAY_OF_MONTH)
                val cells = List(lead) { 0 } + (1..days).toList()
                cells.chunked(7).forEach { wk ->
                    Row { wk.forEach { d ->
                        Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                            if (d > 0) {
                                val v = "%04d-%02d-%02d".format(y, m + 1, d); val fut = v > today; val on = v == sel
                                Box(Modifier.fillMaxSize().clip(CircleShape).background(if (on) Color.White else Color.Transparent).then(if (v == today && !on) Modifier.border(1.dp, C.accent, CircleShape) else Modifier)
                                    .clickable(enabled = !fut) { onSel(v) }, contentAlignment = Alignment.Center) {
                                    Text("$d", color = if (on) Color.Black else if (fut) Color(0xFF3A3A3C) else Color.White, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        }
                    }; repeat(7 - wk.size) { Spacer(Modifier.weight(1f)) } }
                }
            }
        }
    }
}

@Composable
private fun CalCell(t: String, on: Boolean, enabled: Boolean = true, extra: Color? = null, onClick: () -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Box(Modifier.height(40.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Color.White else extra ?: Color(0x0FFFFFFF)).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(t, color = if (on) Color.Black else if (!enabled) Color(0xFF3A3A3C) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/* ---------------- Elegir temporada y episodio ---------------- */

@Composable
private fun EpiPickerSheet() {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val m = Store.item(Ui.openKey) ?: return; val ss = m.seasons ?: return; val w = Store.epsOf(m.key); val today = Dates.today()
    var s by remember { mutableIntStateOf(Ui.curSeason) }; var mode by remember { mutableStateOf("eps") }
    var eps by remember(s) { mutableStateOf(Tmdb.seasonCached(m, s)) }
    LaunchedEffect(s) { if (eps == null) eps = try { Tmdb.loadSeason(m, s) } catch (e: Exception) { emptyList() } }
    H3("Elegir episodio")
    if (mode == "seasons") LazyVerticalGrid(GridCells.Fixed(4), Modifier.heightIn(max = 320.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(ss) { x -> val all = x.count > 0 && w.keys.count { it.startsWith("${x.n}x") } >= x.count
            CalCell("T${x.n}", x.n == s, extra = if (all) Color(0x5530D158) else null) { s = x.n; mode = "eps" } }
    } else {
        val i = ss.indexOfFirst { it.n == s }; val se = ss.getOrNull(i)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
            Icon(Ic.back, null, tint = if (i > 0) Color.White else Color(0xFF3A3A3C), modifier = Modifier.size(34.dp).clickable(enabled = i > 0) { s = ss[i - 1].n }.padding(7.dp))
            Text("Temporada $s", color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).clickable { mode = "seasons" })
            Icon(Ic.chev, null, tint = if (i < ss.size - 1) Color.White else Color(0xFF3A3A3C), modifier = Modifier.size(34.dp).clickable(enabled = i < ss.size - 1) { s = ss[i + 1].n }.padding(7.dp))
        }
        LazyVerticalGrid(GridCells.Fixed(6), Modifier.heightIn(max = 320.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items((1..(se?.count ?: 0)).toList()) { e ->
                val ep = eps?.find { it.n == e }; val fut = ep != null && ep.date.isNotEmpty() && ep.date > today; val done = w.containsKey("${s}x$e")
                CalCell("$e", s == Ui.curSeason && e == Ui.curEp, extra = if (done) Color(0x5530D158) else if (fut) Color(0x05FFFFFF) else null) { Ui.curSeason = s; Ui.curEp = e; Ui.sheet = null }
            }
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Legend(Color(0x5530D158), "Visto"); Legend(Color(0x05FFFFFF), "Sin emitir"); Legend(Color.White, "Seleccionado")
        }
    }
}
@Composable private fun Legend(c: Color, t: String) = Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).clip(CircleShape).background(c).border(1.dp, Color(0x33FFFFFF), CircleShape)); Text("  $t", color = C.faint, fontSize = 12.sp) }

/* ---------------- Puntuar ---------------- */

@Composable
private fun RateSheet(k: String) {
    Bus.rev.intValue
    val m = Store.item(k) ?: return; val r = Store.ratings[k] ?: 0
    H3(m.title)
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center) {
        (1..5).forEach { n -> Text("★", color = if (n <= r) C.star else Color(0xFF3A3A3C), fontSize = 46.sp, modifier = Modifier.padding(horizontal = 4.dp).press({
            Act.rate(k, n); if (Store.ratings[k] != null) Cloud0.launch { kotlinx.coroutines.delay(650); if (Ui.sheet is Sheet.Rate) Ui.sheet = null }
        }, .8f)) }
    }
    if (r > 0) Btn("Quitar puntuación", Modifier.fillMaxWidth().padding(top = 10.dp), ghost = true) { Act.rate(k, r) }
}

/* ---------------- Listas ---------------- */

@Composable
private fun PickSheet(k: String) {
    Bus.rev.intValue
    H3("Añadir a una lista")
    Group(Modifier.padding(bottom = 14.dp), inSheet = true) { Row0(Ic.plus, "Nueva lista") { Ui.sheet = Sheet.NewList(k) } }
    val mine = Store.lists.filter { Store.listSec(it) == Sec.of(k) }
    if (mine.isNotEmpty()) Group(Modifier, inSheet = true) {
        mine.forEach { L ->
            val on = k in L.items
            Row0(if (on) Ic.check else Ic.list, L.name, count = "${L.items.size}", chev = false) {
                val a = Store.togglePick(L, k); Store.save(); Ui.show(if (a) "Añadida a «${L.name}»" else "Quitada de «${L.name}»")
            }
        }
    }
}

@Composable
private fun NewListSheet(add: String?) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    var name by remember { mutableStateOf("") }; var st by remember { mutableStateOf<String?>(null) }
    H3("Nueva lista")
    Field(name, { name = it.take(60) }, "Nombre, p. ej. «Para ver con amigos»")
    Btn("Crear lista", Modifier.fillMaxWidth()) {
        val n = name.trim(); if (n.isEmpty()) { st = "Escribe un nombre para la lista."; return@Btn }
        Store.newList(n, add, if (add != null) Sec.of(add) else Ui.sec); Store.save(); Ui.sheet = null; Ui.show(if (add != null) "Añadida a «$n»" else "Lista «$n» creada")
    }
    Status(st, true)
}

@Composable
private fun EditListSheet(id: String) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val L = Store.lists.find { it.id == id } ?: return
    var name by remember { mutableStateOf(L.name) }; var armed by remember { mutableStateOf(false) }; var st by remember { mutableStateOf<String?>(null) }
    H3("Editar lista")
    Field(name, { name = it.take(60) }, "Nombre de la lista")
    H5("Portada")
    val withPoster = L.items.mapNotNull { Store.item(it) }.filter { it.poster != null }
    Row(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        withPoster.take(5).forEach { m ->
            Box(Modifier.width(54.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)).border(2.dp, if (L.cover == m.key) Color.White else Color.Transparent, RoundedCornerShape(8.dp))
                .clickable { L.cover = if (L.cover == m.key) null else m.key; Store.save() }) { Img(m.poster, Modifier.fillMaxSize()) }
        }
        if (withPoster.isEmpty()) Text("Añade títulos para elegir portada.", color = C.faint, fontSize = 13.sp)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Btn(if (armed) "Pulsa otra vez" else "Eliminar lista", Modifier.weight(1f), ghost = true, danger = true) {
            if (!armed) { armed = true; st = "Se borrará la lista, no los títulos que contiene."; return@Btn }
            Store.lists.remove(L); Store.save(); Ui.sheet = null; Ui.libList = null; Ui.show("Lista eliminada")
        }
        Btn("Guardar", Modifier.weight(1f)) { val n = name.trim(); if (n.isEmpty()) { st = "Escribe un nombre."; return@Btn }; L.name = n; Store.save(); Ui.sheet = null; Ui.show("Lista renombrada") }
    }
    Status(st, true)
}

/* ---------------- ¿Qué tal el episodio? (reacción y MVP) ---------------- */

@Composable
private fun PollSheet(s: Sheet.Poll) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val m = Store.item(s.k) ?: return
    val v = Store.epv[s.k]?.get("${s.s}x${s.e}")
    var r by remember { mutableIntStateOf(v?.r ?: 0) }; var mvp by remember { mutableStateOf(v?.mvp.orEmpty()) }
    LaunchedEffect(Unit) { Tmdb.ensureFull(m) }
    Bus.rev.intValue
    H3("¿Qué tal el episodio?")
    P("${m.title} · T${s.s} · E${s.e}")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        REACT.forEachIndexed { i, (em, l) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (r == i + 1) Color(0x33FFFFFF) else C.sheetRow).clickable { r = i + 1 }.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(em, fontSize = 26.sp); Text(l, color = C.dim, fontSize = 10.5.sp, maxLines = 1)
            }
        }
    }
    val cast = m.cast.filter { it.role.isNotEmpty() || it.name.isNotEmpty() }.take(12)
    if (cast.isNotEmpty()) {
        H5("MVP del episodio")
        LazyVerticalGrid(GridCells.Fixed(4), Modifier.heightIn(max = 300.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(cast) { c -> val n = c.role.ifEmpty { c.name }
                Column(Modifier.clip(RoundedCornerShape(12.dp)).background(if (mvp == n) Color(0x33FFFFFF) else Color.Transparent).clickable { mvp = if (mvp == n) "" else n }.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(50.dp).clip(CircleShape).background(C.elev2), contentAlignment = Alignment.Center) { Text(n.take(1), color = C.faint, fontWeight = FontWeight.Bold); Img(c.photo, Modifier.fillMaxSize()) }
                    Text(n, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    if (c.role.isNotEmpty()) Text(c.name, color = C.faint, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Btn("Ahora no", Modifier.weight(1f), ghost = true) { Ui.sheet = null }
        Btn("Guardar", Modifier.weight(1f)) { if (r > 0 || mvp.isNotEmpty()) { Store.saveVote(s.k, s.s, s.e, r, mvp); Store.save(); Ui.show("Guardado") }; Ui.sheet = null }
    }
    Text("Puedes desactivar esta pregunta en Ajustes.", color = C.faint, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
}

/* ---------------- Visionado del diario ---------------- */

@Composable
private fun DiaryEditSheet(id: String) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val x = Store.diary.find { it.id == id } ?: return
    val m = Store.item(x.k)
    var r by remember { mutableIntStateOf(x.r) }; var d by remember { mutableStateOf(x.d) }; var note by remember { mutableStateOf(x.note) }
    var pick by remember { mutableStateOf(false) }; var armed by remember { mutableStateOf(false) }
    H3(m?.title ?: "Visionado")
    if (pick) {
        var sel by remember { mutableStateOf(Dates.stampDay(d) ?: Dates.today()) }
        CalendarPicker(sel) { sel = it }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Btn("Atrás", Modifier.weight(1f), ghost = true) { pick = false }
            Btn("Usar esta fecha", Modifier.weight(1f)) { d = sel; pick = false }
        }
        return
    }
    Group(Modifier, inSheet = true) { Row0(Ic.cal, "Fecha", sub = Dates.stampDay(d)?.let { Dates.short(it) } ?: "Sin fecha") { pick = true } }
    H5("Tu nota de este visionado")
    Row { (1..5).forEach { n -> Text("★", color = if (n <= r) C.star else Color(0xFF3A3A3C), fontSize = 34.sp, modifier = Modifier.padding(end = 6.dp).clickable { r = if (r == n) 0 else n }) } }
    H5("Reseña")
    Field(note, { note = it.take(1000) }, "¿Qué te ha parecido? (opcional)", multiline = true)
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Btn(if (armed) "Pulsa otra vez" else "Eliminar visionado", Modifier.weight(1f), ghost = true, danger = true) {
            if (!armed) { armed = true; return@Btn }
            Store.diary.remove(x); Store.save(); Ui.sheet = null; Ui.show("Visionado eliminado")
        }
        Btn("Guardar", Modifier.weight(1f)) { x.r = r; x.d = d; x.note = note.trim(); Store.save(); Ui.sheet = null; Ui.show("Guardado") }
    }
}


/* ---------------- Ficha de persona (#pesheet) ---------------- */

@Composable
private fun PersonSheet(id: Int) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    var d by remember(id) { mutableStateOf<io.github.pablocousep.reelog.data.PersonInfo?>(null) }
    var err by remember(id) { mutableStateOf<String?>(null) }
    var tab by remember(id) { mutableStateOf("cast") }
    var more by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) {
        io.github.pablocousep.reelog.data.Tmdb.connected()
        if (io.github.pablocousep.reelog.data.Tmdb.mode != "live") { err = "Sin conexión con el catálogo."; return@LaunchedEffect }
        try {
            val p = io.github.pablocousep.reelog.data.Tmdb.person(id)
            tab = if (p.dept == "Directing" && p.dir.isNotEmpty()) "dir" else "cast"; d = p
        } catch (e: Exception) { err = "No se pudo cargar." }
    }
    val p = d
    if (p == null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { CloseX() }
        if (err != null) Text(err!!, color = C.dim, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp))
        else Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) { Spin() }
        return
    }
    // .pehead: foto redonda de 84 y datos a la derecha
    Box(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 2.dp, end = 44.dp, top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(84.dp).clip(CircleShape).background(Color(0xFF2A2A2D)), contentAlignment = Alignment.Center) {
                Text(p.name.take(1).ifEmpty { "?" }, color = Color(0xFF8E8E93), fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                Img(p.photo, Modifier.fillMaxSize())
            }
            Column(Modifier.padding(start = 16.dp)) {
                Text(p.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
                val dept = mapOf("Acting" to "Interpretación", "Directing" to "Dirección", "Writing" to "Guion", "Production" to "Producción")[p.dept] ?: p.dept
                val age = p.birthday?.let { b -> Dates.parse(b)?.let { bc ->
                    val end = p.deathday?.let(Dates::parse) ?: java.util.Calendar.getInstance()
                    ((end.timeInMillis - bc.timeInMillis) / 31557600000L).toInt() } }
                val line = dept + (if (p.birthday != null) " · " + (if (p.deathday == null && age != null) "$age años · " else "") + Dates.short(p.birthday) + (p.deathday?.let { " – " + Dates.short(it) } ?: "") else "")
                Text(line, color = Color(0xFFA1A1A6), fontSize = 13.sp, lineHeight = 18.sp)
                if (!p.place.isNullOrEmpty()) Text(p.place, color = Color(0xFFA1A1A6), fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        Box(Modifier.align(Alignment.TopEnd)) { CloseX() }
    }
    if (p.bio.isNotEmpty()) {
        Text(p.bio, color = C.dim, fontSize = 14.sp, lineHeight = 20.sp, maxLines = if (more) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.animateContentSize())
        Text(if (more) "Leer menos" else "Leer más", color = C.blue, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 6.dp).clickable { more = !more })
    }
    val keys = if (tab == "dir") p.dir else p.cast
    val items = keys.mapNotNull { Store.item(it) }
    if (p.cast.isNotEmpty() && p.dir.isNotEmpty())
        Segmented(listOf("cast" to "Actuación", "dir" to "Dirección"), tab, { tab = it }, Modifier.padding(top = 12.dp, bottom = 12.dp))
    else Spacer(Modifier.height(12.dp))
    val w = items.count { it.key in Store.watched || !Store.eps[it.key].isNullOrEmpty() }
    Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 10.dp)) {
        Text("${items.size} título${if (items.size == 1) "" else "s"}", color = C.dim, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(buildAnnotatedString { append("Has visto "); withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Color.White)) { append("$w") } }, color = C.dim, fontSize = 13.sp)
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        items.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { m -> PosterCard(m, Modifier.weight(1f), Ui::open, Act::quickAdd) }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CloseX() = Box(Modifier.size(34.dp).press({ Ui.sheet = null }, .9f).clip(CircleShape).background(Color(0xFF2A2A2D)), contentAlignment = Alignment.Center) {
    Icon(Ic.x, "Cerrar", tint = Color(0xFFC7C7CC), modifier = Modifier.size(15.dp))
}

@Composable
private fun MiniBtn(t: String, onClick: () -> Unit) = Text(t, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF2C2C2F)).press(onClick, .95f).padding(horizontal = 11.dp, vertical = 8.dp))

/** Logo «G» de Google a cuatro colores (I.google de la web) */
private val GoogleG: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    val b = androidx.compose.ui.graphics.vector.ImageVector.Builder("google", 24.dp, 24.dp, 24f, 24f)
    listOf(
        0xFF4285F4 to "M22.6 12.3c0-.8-.1-1.5-.2-2.3H12v4.3h5.9a5 5 0 0 1-2.2 3.3v2.8h3.6c2.1-1.9 3.3-4.8 3.3-8.1z",
        0xFF34A853 to "M12 23c3 0 5.5-1 7.3-2.7l-3.6-2.8c-1 .7-2.2 1.1-3.7 1.1-2.9 0-5.3-1.9-6.2-4.5H2.1v2.9A11 11 0 0 0 12 23z",
        0xFFFBBC05 to "M5.8 14.1a6.6 6.6 0 0 1 0-4.2V7H2.1a11 11 0 0 0 0 9.9z",
        0xFFEA4335 to "M12 5.4c1.6 0 3.1.6 4.2 1.7l3.2-3.2A11 11 0 0 0 2.1 7l3.7 2.9C6.7 7.3 9.1 5.4 12 5.4z"
    ).forEach { (c, d) -> b.addPath(androidx.compose.ui.graphics.vector.addPathNodes(d), fill = androidx.compose.ui.graphics.SolidColor(Color(c))) }
    b.build()
}

/** .gbtn: botón blanco con el logo de Google */
@Composable
fun GoogleBtn(onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).press(onClick, .96f).padding(13.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
    androidx.compose.foundation.Image(GoogleG, "Google", Modifier.size(20.dp))
    Text("Continuar con Google", color = Color(0xFF1F1F1F), fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
}
