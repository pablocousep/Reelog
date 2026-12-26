package io.github.pablocousep.reelog.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pablocousep.reelog.R
import io.github.pablocousep.reelog.data.*

/* Introducción (primera vez): bienvenida → cuenta → importar → lo que ya has visto → últimos detalles.
   Se puede volver a ver desde Ajustes («Ver la introducción»). Es el obOpen/obPaint de la web. */
object Onb {
    private const val KEY = "reelog_ob"
    val STEPS = listOf("hola", "cuenta", "importar", "visto", "listo")
    var step by mutableStateOf<Int?>(null); private set
    var closing by mutableStateOf(false); private set
    /** Dentro de «Guarda tu biblioteca»: null = elegir, "signup" = crear cuenta, "login" = iniciar sesión */
    var mode by mutableStateOf<String?>(null)
    val picks = mutableStateListOf<String>()

    /** Nada guardado aún: quien ya usaba la app no ve la introducción */
    private fun fresh() = Store.watched.isEmpty() && Store.watchlist.isEmpty() && Store.eps.isEmpty() && Store.lists.isEmpty() && Store.ratings.isEmpty()

    /** Al arrancar (antes del primer fotograma, para que no se vea Inicio por detrás) */
    fun boot() {
        Cloud.onKnown = { known() }
        if (!Store.onboarded && !fresh()) { Store.onboarded = true; Store.save() }
        if (!Cloud.logged()) open(0)   // cuenta obligatoria: sin sesión no se puede usar Reelog (empieza por la bienvenida)
        else if (!Store.onboarded) open(Kv.read(KEY)?.toIntOrNull() ?: 0)
    }
    /** La cuenta ya existía: en este dispositivo se entra directo, sin repetir la bienvenida */
    private fun known() { if (!closing && step != null && step!! <= 1) close() }
    fun open(s: Int) { closing = false; go(s) }
    fun go(s: Int) { step = s.coerceIn(0, STEPS.size - 1); mode = null; Kv.write(KEY, step.toString()) }
    fun next() {
        if (STEPS[step ?: 0] == "cuenta" && !Cloud.logged()) { Ui.show("Inicia sesión o crea una cuenta para continuar."); return }
        if (STEPS[step ?: 0] == "visto") savePicks(); go((step ?: 0) + 1)
    }
    fun canBack() = mode != null || (step ?: 0) > 0
    fun back() { if (mode != null) mode = null else if (canBack()) go((step ?: 0) - 1) }
    fun close() {
        Store.onboarded = true; Store.save(); Kv.write(KEY, null); closing = true
        // Si se salió de la bienvenida antes del paso de las notificaciones, el permiso se pide ahora
        if (!Store.notifAsked) { Store.notifAsked = true; Store.save(); Cloud0.launch { kotlinx.coroutines.delay(700); Native.setNotif(true) } }
        Cloud0.launch { kotlinx.coroutines.delay(420); step = null; closing = false }
    }
    /** Tras cerrar sesión se vuelve a la pantalla de entrar */
    fun afterLogout() { Kv.write(KEY, "0"); open(0) }
    private fun savePicks() {
        picks.forEach { k -> if (k !in Store.watched) { Store.remember(k); Store.watched.add(k); Store.watchlist.remove(k); Store.logAct(k, "watched") } }
        picks.clear(); Store.save()
    }
}

private val K_EP = Color(0xFFFF453A); private val K_SOON = Color(0xFF0A84FF); private val K_WATCHED = Color(0xFF30D158)
private val K_SEASON = Color(0xFFBF5AF2); private val K_RATED = Color(0xFFF5C518)
private val TXT = Color(0xFFC7C7CC)

@Composable
fun Onboarding() {
    Bus.rev.intValue
    val st = Onb.step ?: return
    BackHandler(enabled = Onb.canBack()) { Onb.back() }
    val fade by animateFloatAsState(if (Onb.closing) 0f else 1f, tween(400), label = "obf")
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade }.background(Color.Black).clickable(enabled = false) {}) {
        ObBackdrop()
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x59000000), .35f to Color(0x99000000), .72f to Color.Black)))
        val name = Onb.STEPS[st]
        val scroll = rememberScrollState()
        LaunchedEffect(st) { scroll.scrollTo(0) }
        val bar = name == "visto" && obPool().isNotEmpty()
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 480.dp).fillMaxWidth().heightIn(max = maxHeight).verticalScroll(scroll)
                .statusBarsPadding().navigationBarsPadding().padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = if (bar) 110.dp else 26.dp)) {
                ObDots(st, Modifier.padding(top = if (name == "visto") 6.dp else 0.dp, bottom = 22.dp))
                // Cada paso entra subiendo (.obbody.enter)
                key(st, Onb.mode, Cloud.user?.id, Cloud.entering) {
                    val a = remember { Animatable(0f) }
                    LaunchedEffect(Unit) { a.animateTo(1f, tween(550, easing = CubicBezierEasing(.22f, 1f, .36f, 1f))) }
                    Column(Modifier.graphicsLayer { alpha = a.value; translationY = (1 - a.value) * 18.dp.toPx() }) {
                        when (name) {
                            "hola" -> StepHola()
                            "cuenta" -> StepCuenta()
                            "importar" -> StepImportar()
                            "visto" -> StepVisto()
                            else -> StepListo()
                        }
                    }
                }
            }
            if (bar) Box(Modifier.align(Alignment.BottomCenter).widthIn(max = 480.dp).fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, .45f to Color(0xEB000000), 1f to Color.Black))
                .navigationBarsPadding().padding(start = 22.dp, end = 22.dp, top = 34.dp, bottom = 26.dp)) {
                val n = Onb.picks.size
                ObMain(if (n > 0) "Continuar · $n vista${if (n > 1) "s" else ""}" else "Continuar") { Onb.next() }
            }
        }
        if (Onb.canBack()) Box(Modifier.statusBarsPadding().padding(start = 16.dp, top = 14.dp).size(40.dp).clip(CircleShape).background(Color(0x14FFFFFF))
            .border(1.dp, Color(0x29FFFFFF), CircleShape).clickable { Onb.back() }, contentAlignment = Alignment.Center) {
            Icon(Ic.back, "Atrás", tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

/** Carátulas de los listados del catálogo, sin repetir */
private fun obPool(): List<Title> = (Tmdb.trending + Tmdb.series + Tmdb.movies).filter { it.poster != null }.distinctBy { it.key }

/* Fondo: mosaico de carátulas inclinado, en cuatro columnas que suben y bajan despacio */
@Composable
private fun ObBackdrop() {
    val ps = obPool().mapNotNull { it.poster }.distinct().take(24)
    val inf = rememberInfiniteTransition(label = "obbg")
    val p by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(60000, easing = LinearEasing)), label = "obp")
    if (ps.isEmpty()) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x59FF453A), Color.Transparent), center = androidx.compose.ui.geometry.Offset(300f, 380f), radius = 900f))
            .background(Brush.radialGradient(listOf(Color(0x4D0A84FF), Color.Transparent), center = androidx.compose.ui.geometry.Offset(900f, 1300f), radius = 900f)))
        return
    }
    val inA = remember { Animatable(0f) }
    LaunchedEffect(Unit) { inA.animateTo(1f, tween(1200)) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Row(Modifier.requiredSize(maxWidth + 80.dp, maxHeight + 120.dp).rotate(-8f).alpha(.55f * inA.value), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            (0 until 4).forEach { c ->
                val col = ps.filterIndexed { i, _ -> i % 4 == c }
                var h by remember { mutableIntStateOf(0) }
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(0.dp))) {
                    Column(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).onSizeChanged { h = it.height }
                        .graphicsLayer { val f = if (c % 2 == 1) 1f - p else p; translationY = -f * h / 2f - if (c % 2 == 1) 120.dp.toPx() else 0f },
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        (col + col).forEach { u -> Img(u, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp))) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ObDots(st: Int, modifier: Modifier) = Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
    Onb.STEPS.indices.forEach { i ->
        val w by animateDpAsState(if (i == st) 24.dp else 7.dp, tween(400, easing = CubicBezierEasing(.22f, 1f, .36f, 1f)), label = "obd")
        Box(Modifier.size(w, 7.dp).clip(RoundedCornerShape(4.dp)).background(if (i == st) Color.White else if (i < st) Color(0x8CFFFFFF) else Color(0x38FFFFFF)))
    }
}

/** .btn.obmain: botón blanco grande */
@Composable
private fun ObMain(label: String, onClick: () -> Unit) = Box(Modifier.fillMaxWidth().shadow(30.dp, RoundedCornerShape(14.dp), ambientColor = Color.Black, spotColor = Color.Black)
    .clip(RoundedCornerShape(14.dp)).background(Color.White).press(onClick, .96f).padding(15.dp), contentAlignment = Alignment.Center) {
    Text(label, color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun ObSkip(label: String, onClick: () -> Unit) = Text(label, color = C.dim, fontSize = 14.sp, textAlign = TextAlign.Center,
    modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(top = 12.dp, bottom = 4.dp))

@Composable
private fun ObHead(icon: ImageVector, k: Color, title: String, text: String, tight: Boolean = false, bold: String? = null) {
    Column(Modifier.fillMaxWidth().padding(bottom = if (tight) 14.dp else 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!tight) Box(Modifier.padding(bottom = 16.dp).size(62.dp).clip(RoundedCornerShape(20.dp)).background(lerp(Color(0x0AFFFFFF), k, .22f))
            .border(1.dp, k.copy(alpha = .4f), RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = k, modifier = Modifier.size(30.dp)) }
        Text(title, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.5).sp, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 10.dp))
        Text(buildAnnotatedString {
            if (bold == null) append(text) else { val i = text.indexOf(bold); append(text.take(i)); withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append(bold) }; append(text.drop(i + bold.length)) }
        }, color = TXT, fontSize = 15.5.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
    }
}

/** Enlaces legales (legalLinks / legalAccept de la web) */
@Composable
private fun ObLegal(pre: String? = null) {
    val priv = { Native.openUrl(Cloud.SITE + "privacidad.html") }; val cond = { Native.openUrl(Cloud.SITE + "condiciones.html") }
    val link = SpanStyle(color = C.dim, textDecoration = TextDecoration.Underline)
    val t = buildAnnotatedString {
        if (pre != null) { append("$pre la "); withStyle(link) { append("política de privacidad") }; append(" y las "); withStyle(link) { append("condiciones de uso") }; append(".") }
        else { withStyle(link) { append("Política de privacidad") }; append(" · "); withStyle(link) { append("Condiciones de uso") } }
    }
    var w by remember { mutableIntStateOf(0) }
    Text(t, color = C.faint, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).onSizeChanged { w = it.width }.pointerInputTap { x -> if (x < w / 2) priv() else cond() })
}

private fun Modifier.pointerInputTap(on: (Float) -> Unit) = this.then(Modifier.pointerInput(Unit) { detectTapGestures { on(it.x) } })

@Composable
private fun StepHola() {
    Column(Modifier.fillMaxWidth().padding(bottom = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.logo_r), "Reelog", Modifier.padding(bottom = 22.dp).size(78.dp, 86.dp).shadow(0.dp))
        Text("Reelog", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .2.sp, modifier = Modifier.offset(y = (-10).dp).padding(bottom = 8.dp))
        Text("Tu cine y tus series,\nen un solo sitio", color = Color.White, fontSize = 31.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.6).sp, lineHeight = 34.sp,
            textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 12.dp))
        Text("Lleva la cuenta de lo que ves, descubre dónde verlo y no te pierdas ni un episodio.", color = TXT, fontSize = 15.5.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
    }
    Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ObFeat(Ic.tv, K_EP, "Sigue tus series", "Episodio a episodio, con aviso cuando salen nuevos")
        ObFeat(Ic.play, K_SOON, "Sabe dónde verlo", "Netflix, Prime Video, Disney+, HBO Max y más")
        ObFeat(Ic.shield, K_WATCHED, "Sin spoilers ni anuncios", "Gratis, sin anuncios y sin destripes")
    }
    ObMain("Empezar") { Onb.next() }
    ObLegal()
}

@Composable
private fun ObFeat(icon: ImageVector, k: Color, b: String, t: String) {
    val sh = RoundedCornerShape(20.dp)
    Row(Modifier.fillMaxWidth().clip(sh).background(Color(0x0FFFFFFF)).border(1.dp, Color(0x1AFFFFFF), sh).padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(k.copy(alpha = .22f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = k, modifier = Modifier.size(20.dp)) }
        Column(Modifier.padding(start = 14.dp)) {
            Text(b, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 1.dp))
            Text(t, color = C.dim, fontSize = 13.sp, lineHeight = 17.5.sp)
        }
    }
}

@Composable
private fun StepCuenta() {
    val u = Cloud.user
    if (Cloud.entering) {
        ObHead(Ic.cloud, K_SOON, "Entrando en tu cuenta…", "Un momento, estamos buscando tu biblioteca.")
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Spin() }
        return
    }
    // Recién entrado y sin nombre de usuario: se elige aquí mismo
    if (u != null && io.github.pablocousep.reelog.data.Social.askName && io.github.pablocousep.reelog.data.Social.me == null) {
        SetupForm(false) { Onb.next() }
        ObGhost("Ahora no", Ic.x) { io.github.pablocousep.reelog.data.Social.askName = false; Onb.next() }
        return
    }
    if (u != null) {
        val n = u.name.split(" ").firstOrNull().orEmpty()
        ObHead(Ic.check, K_WATCHED, "¡Hola${if (n.isNotEmpty()) ", $n" else ""}!",
            "Has entrado como ${u.email}. Tu biblioteca se guardará en la nube y estará igual en todos tus dispositivos.", bold = u.email.ifEmpty { null })
        ObMain("Continuar") { Onb.next() }
        return
    }
    when (Onb.mode) {
        "signup" -> { ObAuthForm(true); return }
        "login" -> { ObAuthForm(false); return }
    }
    ObHead(Ic.cloud, K_SOON, "Guarda tu biblioteca", "Con una cuenta tus listas, episodios y valoraciones se sincronizan entre el móvil, la web y el ordenador. Si cambias de móvil, no pierdes nada.")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GoogleBtn { Native.googleSignIn() }
        ObGhost("Crear cuenta", Ic.mail) { Onb.mode = "signup" }
        ObGhost("Iniciar sesión", Ic.person) { Onb.mode = "login" }
        ObLegal("Al continuar aceptas")
    }
}

/** .btn.ghost.obmail */
@Composable
private fun ObGhost(label: String, icon: ImageVector, onClick: () -> Unit) {
    val sh = RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().clip(sh).background(Color(0x1AFFFFFF)).border(1.dp, Color(0x1FFFFFFF), sh).press(onClick, .96f).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(19.dp))
        Text(label, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 9.dp))
    }
}

/** Crear cuenta o iniciar sesión con correo: cada uno en su pantalla */
@Composable
private fun ObAuthForm(signup: Boolean) {
    var email by remember { mutableStateOf("") }; var pw by remember { mutableStateOf("") }
    var st by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    if (signup) ObHead(Ic.mail, K_SOON, "Crea tu cuenta", "Solo necesitas tu correo y una contraseña. Es gratis y sin anuncios.")
    else ObHead(Ic.person, K_WATCHED, "Inicia sesión", "Entra con el correo y la contraseña de tu cuenta de Reelog.")
    Column {
        Field(email, { email = it }, "Correo", email = true)
        Field(pw, { pw = it }, if (signup) "Contraseña (mínimo 6 caracteres)" else "Contraseña", password = true)
        Box(Modifier.padding(top = 4.dp)) {
            ObMain(if (signup) "Crear cuenta" else "Entrar") {
                st = (if (signup) "Creando la cuenta…" else "Entrando…") to false
                Cloud0.launch {
                    val e = Cloud.auth(signup, email.trim(), pw)
                    st = when { e == null -> null; e.startsWith("OK:") -> e.drop(3) to false; else -> e to true }
                }
            }
        }
        Status(st?.first, st?.second == true)
        if (!signup) Text("¿Has olvidado la contraseña?", color = Color(0xFFA1A1A6), fontSize = 13.5.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp).clickable {
                st = "Enviando…" to false
                Cloud0.launch { val r = Cloud.forgot(email); st = if (r.startsWith("ERR:")) r.drop(4) to true else r to false }
            })
        Text(buildAnnotatedString {
            append(if (signup) "¿Ya tienes cuenta? " else "¿No tienes cuenta? ")
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append(if (signup) "Inicia sesión" else "Crea una") }
        }, color = C.dim, fontSize = 14.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp).clickable { Onb.mode = if (signup) "login" else "signup" }.padding(vertical = 4.dp))
        if (signup) ObLegal("Al crear la cuenta aceptas")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepImportar() {
    ObHead(Ic.data, K_SEASON, "¿Vienes de otra app?", "Trae tu historial en un momento: exporta tus datos desde la otra app y elige aquí el archivo (.csv, .zip o .json). Antes de añadir nada verás un resumen.")
    FlowRow(Modifier.fillMaxWidth().padding(bottom = 22.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Letterboxd", "IMDb", "TV Time", "Trakt", "Simkl", "SeriesGuide", "Moviebase").forEach { a ->
            val sh = RoundedCornerShape(16.dp)
            Text(a, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(sh).background(Color(0x14FFFFFF)).border(1.dp, Color(0x1FFFFFFF), sh).padding(horizontal = 13.dp, vertical = 7.dp))
        }
    }
    ObMain("Importar mis datos") { Ui.sheet = Sheet.Data }
    ObSkip("Empiezo de cero") { Onb.next() }
}

@Composable
private fun StepVisto() {
    val pool = obPool().take(18)
    if (pool.isEmpty()) {
        ObHead(Ic.check, K_WATCHED, "¿Qué has visto ya?", "Cargando títulos…", tight = true); Spin()
        return
    }
    ObHead(Ic.check, K_WATCHED, "¿Qué has visto ya?", "Toca las que hayas visto. Así «Para ti» te recomienda mejor desde el primer día.", tight = true)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 12.dp)) {
        pool.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { m -> Box(Modifier.weight(1f)) { ObPick(m) } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ObPick(m: Title) {
    val on = m.key in Onb.picks || m.key in Store.watched
    val sc by animateFloatAsState(if (on) 1.1f else 1f, spring(dampingRatio = .5f, stiffness = 500f), label = "obk")
    val sh = RoundedCornerShape(12.dp)
    Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).then(if (on) Modifier.border(2.5.dp, K_WATCHED, sh) else Modifier).clip(sh).background(Color(0xFF1A1A1D))
        .press({ if (m.key !in Store.watched) { Store.cache.putIfAbsent(m.key, m); if (!Onb.picks.remove(m.key)) Onb.picks.add(m.key) } }, .94f)) {
        Placeholder(m); Img(m.poster, Modifier.fillMaxSize())
        if (on) Box(Modifier.fillMaxSize().background(Color(0x73000000)))
        Text(m.title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD9000000)))).padding(start = 7.dp, end = 7.dp, top = 18.dp, bottom = 6.dp))
        Box(Modifier.align(Alignment.TopEnd).padding(7.dp).scale(sc).size(26.dp).clip(CircleShape).background(if (on) K_WATCHED else Color(0x73000000))
            .border(1.5.dp, if (on) K_WATCHED else Color(0x99FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
            if (on) Icon(Ic.check, null, tint = Color.Black, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun StepListo() {
    var nst by remember { mutableStateOf(Native.notifState()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(700); nst = Native.notifState() } }
    // Al aparecer el activable de notificaciones se pide el permiso (una sola vez) y queda activado
    LaunchedEffect(Unit) { if (!Store.notifAsked) { Store.notifAsked = true; Store.save(); kotlinx.coroutines.delay(600); Native.setNotif(true); nst = Native.notifState() } }
    ObHead(Ic.spark, K_RATED, "Últimos detalles", "Puedes cambiarlos cuando quieras en Ajustes.")
    Group(Modifier.padding(bottom = 20.dp), inSheet = true) {
        Row0(Ic.shield, "Escudo anti-spoilers", sub = "Difumina los títulos de episodios que no has visto", tile = Color(0xFF32ADE6), trail = { Toggle(Store.spoil) }) { Store.spoil = !Store.spoil; Store.save() }
        Row0(Ic.spark, "Valorar cada episodio", sub = "Reacción rápida y MVP al marcarlo", tile = Color(0xFFFF9F0A), trail = { Toggle(Store.epPoll) }) { Store.epPoll = !Store.epPoll; Store.save() }
        Row0(Ic.bell, "Notificaciones", sub = "Nuevos episodios y estrenos de lo que sigues", tile = Color(0xFFFF375F), trail = { Toggle(nst.first) }) {
            Store.notifAsked = true; Store.save(); Native.setNotif(!nst.first); nst = Native.notifState()
        }
    }
    ObMain("Empezar a usar Reelog") { Onb.close(); Ui.show("¡Todo listo! Busca una serie o película para empezar") }
}
