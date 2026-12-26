package io.github.pablocousep.reelog.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pablocousep.reelog.R
import io.github.pablocousep.reelog.data.Sec
import kotlinx.coroutines.delay

/** Un valor que cambia durante el ciclo: en el momento [u] (de 0 a 1) vale [v], y va al siguiente con la curva [e] */
private class P(val u: Float, val v: Float, val e: Easing = LinearEasing)
private class Track(vararg val p: P) {
    fun at(u: Float): Float {
        if (u <= p[0].u) return p[0].v
        for (i in 1 until p.size) if (u <= p[i].u) { val a = p[i - 1]; val b = p[i]; return a.v + (b.v - a.v) * a.e.transform((u - a.u) / (b.u - a.u)) }
        return p.last().v
    }
}
private val IO = CubicBezierEasing(.42f, 0f, .58f, 1f); private val IN = CubicBezierEasing(.42f, 0f, 1f, 1f); private val OUT = CubicBezierEasing(0f, 0f, .58f, 1f)
private val FALL = CubicBezierEasing(.45f, 0f, .9f, .6f); private val POP = CubicBezierEasing(.2f, .9f, .3f, 1f); private val GULP = CubicBezierEasing(.5f, -.2f, .8f, .5f)

/* Los mismos tiempos que la web (@keyframes lmb, lml, lmp, lmd, lmi y lmg de index.html). Empieza y acaba en la postura del logo */
private object M {
    const val T = 1200
    // Cuerpo: se estira al mirar, se aplasta con el golpe, se inclina a por ello y se lo traga
    val sx = Track(P(0f, 1f, IO), P(.2f, .985f, IN), P(.34f, 1f, OUT), P(.4f, 1.06f, IO), P(.5f, .97f, IO), P(.58f, 1f, IO), P(.68f, 1f, IO), P(.8f, 1.07f, IO), P(.9f, .985f, IO), P(1f, 1f))
    val sy = Track(P(0f, 1f, IO), P(.2f, 1.025f, IN), P(.34f, 1f, OUT), P(.4f, .9f, IO), P(.5f, 1.04f, IO), P(.58f, 1f, IO), P(.68f, 1f, IO), P(.8f, 1.03f, IO), P(.9f, 1.01f, IO), P(1f, 1f))
    val rot = Track(P(.58f, 0f, IO), P(.68f, 5f, IO), P(.8f, -1.5f, IO), P(.9f, 0f))
    // Ojos: hacia dónde miran y cuánto se abren
    val ex = Track(P(0f, 0f, OUT), P(.1f, 18f, IN), P(.34f, 18f), P(.58f, 18f, IO), P(.74f, 6f, IO), P(1f, 0f))
    val ey = Track(P(0f, 0f, OUT), P(.1f, -32f, IN), P(.34f, 0f), P(.58f, 0f, IO), P(.74f, 8f, IO), P(1f, 0f))
    val lid = Track(P(.34f, 1f), P(.38f, .45f), P(.46f, 1f), P(.7f, 1f), P(.76f, .14f), P(.84f, .14f), P(.92f, 1f))
    // Chispas: se recogen y saltan con el golpe
    val dx = Track(P(0f, 0f, IN), P(.1f, -26f), P(.33f, -26f, POP), P(.43f, 13f, IO), P(.54f, 0f))
    val dsx = Track(P(0f, 1f, IN), P(.1f, .2f), P(.33f, .2f, POP), P(.43f, 1.25f, IO), P(.54f, 1f))
    val dsy = Track(P(0f, 1f, IN), P(.1f, .6f), P(.33f, .6f, POP), P(.43f, 1.05f, IO), P(.54f, 1f))
    val da = Track(P(0f, 1f, IN), P(.1f, 0f), P(.33f, 0f, POP), P(.43f, 1f))
    // Lo que cae: baja girando, bota y se mete en la L
    val ix = Track(P(0f, 520f, FALL), P(.34f, 456f, OUT), P(.46f, 454f, IN), P(.58f, 452f), P(.64f, 452f, GULP), P(.8f, 290f))
    val iy = Track(P(0f, 20f, FALL), P(.34f, 318f, OUT), P(.46f, 290f, IN), P(.58f, 318f), P(.64f, 318f, GULP), P(.8f, 350f))
    val ir = Track(P(0f, 38f, FALL), P(.34f, 0f, OUT), P(.46f, -7f, IN), P(.58f, 0f), P(.64f, 0f, GULP), P(.8f, -70f))
    val iz = Track(P(0f, .7f, FALL), P(.34f, 1f), P(.64f, 1f, GULP), P(.8f, .22f), P(.824f, .1f))
    val ia = Track(P(0f, 0f), P(.08f, 1f), P(.8f, 1f), P(.824f, 0f))
    val glow = Track(P(.32f, 0f), P(.42f, .34f), P(.8f, .2f), P(1f, 0f))
    val sparks = listOf(Triple(396f, 152f, -68f), Triple(427f, 179f, -32f), Triple(435f, 220f, 8f))
}

/** La mascota mientras llega el catálogo: caza una cosa de cada sección, empezando por la que está abierta. [solo]: no hay nada más en la pantalla */
@Composable
fun Loader(solo: Boolean, modifier: Modifier = Modifier) {
    val secs = listOf(Sec.CINE to Ic.clap, Sec.ANIME to Ic.torii, Sec.GAMES to Ic.pad, Sec.BOOKS to Ic.book)
    val first = remember { secs.indexOfFirst { it.first == Ui.sec }.coerceAtLeast(0) }
    val icons = secs.map { rememberVectorPainter(it.second) }
    val body = painterResource(R.drawable.mascota)
    // Con las animaciones del móvil apagadas se queda en 1: la postura del logo
    val t by rememberInfiniteTransition(label = "mascota").animateFloat(0f, 1f, infiniteRepeatable(tween(M.T * 4, easing = LinearEasing)), label = "t")
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(7000); slow = true }
    val msg by animateFloatAsState(if (slow) 1f else 0f, tween(500), label = "aviso")
    val box = if (solo) Modifier.fillMaxWidth().height((LocalConfiguration.current.screenHeightDp * .62f).dp) else Modifier.fillMaxWidth().aspectRatio(16f / 10f)
    Column(modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 8.dp).then(box).semantics(mergeDescendants = true) { contentDescription = "Cargando" },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Canvas(Modifier.size(if (solo) 230.dp else 190.dp)) {
            val c = (t * 4f); val u = if (c >= 4f) 0f else c % 1f; val n = (c.toInt() + first) % 4
            val k = size.height / 540f; val tint = SEC_COLOR.getValue(secs[n].first)
            withTransform({ translate((size.width - 500f * k) / 2f, 0f); scale(k, k, Offset.Zero); translate(-84f, 0f) }) {
                val g = M.glow.at(u)
                if (g > 0f) drawCircle(Brush.radialGradient(listOf(tint, tint.copy(alpha = 0f)), Offset(345f, 340f), 290f), 290f, Offset(345f, 340f), alpha = g)
                withTransform({ rotate(M.rot.at(u), Offset(300f, 503f)); scale(M.sx.at(u), M.sy.at(u), Offset(300f, 503f)) }) {
                    withTransform({ translate(104f, 65f) }) { with(body) { draw(Size(470f, 470f)) } }
                    withTransform({ translate(M.ex.at(u), M.ey.at(u)); scale(1f, M.lid.at(u), Offset(270f, 307f)) }) {
                        for (x in EYES) drawRoundRect(EYE, Offset(x, 284f), Size(24f, 46f), CornerRadius(11f))
                    }
                }
                val a = M.da.at(u)
                if (a > 0f) for ((x, y, r) in M.sparks) withTransform({ translate(x, y); rotate(r, Offset.Zero); translate(M.dx.at(u), 0f); scale(M.dsx.at(u), M.dsy.at(u), Offset.Zero) }) {
                    drawRoundRect(CORAL, Offset(-20f, -9.5f), Size(40f, 19f), CornerRadius(7f), alpha = a)
                }
                val o = M.ia.at(u)
                if (o > 0f) withTransform({ translate(M.ix.at(u), M.iy.at(u)); rotate(M.ir.at(u), Offset.Zero); val z = M.iz.at(u); scale(z, z, Offset.Zero); translate(-54f, -54f) }) {
                    with(icons[n]) { draw(Size(108f, 108f), o, ColorFilter.tint(tint)) }
                }
            }
        }
        Text("Está tardando un poco más de lo normal…", color = C.dim, fontSize = 13.5.sp, modifier = Modifier.padding(top = 2.dp).alpha(msg))
    }
}
private val EYES = floatArrayOf(233f, 284f)
private val EYE = Color(0xFF0B0B0D)
private val CORAL = Color(0xFFFF5147)
