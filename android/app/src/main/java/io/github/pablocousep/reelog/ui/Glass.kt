package io.github.pablocousep.reelog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeSourceSelection
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.unit.Dp
import dev.chrisbanes.haze.hazeSource

/**
 * Cristal líquido, como el de la web (backdrop-filter: blur + saturate + brillo de borde).
 * El contenido que se ve detrás se marca con [hazeSource]; los elementos flotantes usan [glass].
 * Donde no hay nada que desenfocar ([LocalGlass] nulo: hojas, contenido de las listas) se dibuja el relleno opaco.
 */
val LocalGlass = staticCompositionLocalOf<HazeState?> { null }

/** backdrop-filter: saturate(s) brightness(b) */
private fun filterOf(sat: Float, bright: Float): ColorFilter {
    val m = ColorMatrix().apply { setToSaturation(sat) }
    if (bright != 1f) m.timesAssign(ColorMatrix(floatArrayOf(bright, 0f, 0f, 0f, 0f, 0f, bright, 0f, 0f, 0f, 0f, 0f, bright, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
    return ColorFilter.colorMatrix(m)
}

/**
 * Igual que el CSS de la web: background: tint; backdrop-filter: blur(blur) saturate(sat) brightness(bright);
 * border: 1px solid border; box-shadow: inset 0 1px 0 rgba(255,255,255,hi)
 */
@Composable
fun Modifier.glass(
    shape: RoundedCornerShape,
    tint: Color = Color(0x6B1E1E22),
    fallback: Color = Color(0xF01E1E22),
    border: Color = Color(0x24FFFFFF),
    blur: Dp = 20.dp,
    sat: Float = 1.5f,
    bright: Float = 1f,
    hi: Float = .16f,
): Modifier {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val st = LocalGlass.current
    if (st == null) return this.clip(shape).background(fallback).border(1.dp, border, shape)
    val style = remember(tint, blur, sat, bright) {
        HazeBlurStyle {
            blurRadius(blur * 1.73f)  // blur() de CSS es sigma; el radio de Android ≈ sigma / 0.577
            noiseFactor(0f)
            colorEffects(listOf(HazeColorEffect.colorFilter(filterOf(sat, bright)), HazeColorEffect.tint(tint)))
            fallbackColorEffect(HazeColorEffect.tint(fallback))
        }
    }
    // Al montarse a la vez que su fondo (cambio de pestaña), el cristal se quedaba sin capa que desenfocar:
    // pasados dos fotogramas, ya con el fondo dibujado, se le da una entrada nueva para que la vuelva a buscar
    var gen by remember(st) { mutableIntStateOf(0) }
    LaunchedEffect(st) { repeat(2) { withFrameNanos { } }; gen = 1 }
    val input = remember(st, gen) { HazeInput.Sources(st, if (gen == 0) HazeSourceSelection.All else HazeSourceSelection.All.where { true }) }
    return this.clip(shape)
        .hazeBlur(input, style)
        .topLight(hi, shape)
        .border(1.dp, border, shape)
}

/** Marca este contenido como fondo del cristal; lo de dentro no lleva cristal (no puede desenfocarse a sí mismo) */
@Composable
fun Modifier.glassSource(zIndex: Float = 0f): Modifier {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val st = LocalGlass.current ?: return this
    return this.hazeSource(st, zIndex)
}

@Composable
fun NoGlass(content: @Composable () -> Unit) = CompositionLocalProvider(LocalGlass provides null, content = content)

/** Alto de la barra superior fija (sin la barra de estado) */
val TOP_H = 66.dp

/**
 * Página de pestaña: lista que pasa por debajo de una barra superior fija de cristal (position: sticky en la web)
 */
@Composable
fun TabPage(state: LazyListState = rememberLazyListState(), top: @Composable () -> Unit = { TopBar() }, z: Float = 0f, content: LazyListScope.() -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val glass = LocalGlass.current
    Box(Modifier.fillMaxSize()) {
        NoGlass {
            // La fuente lleva su propio fondo opaco: sin él la captura es transparente y, a través del cristal,
            // se veía nítido el contenido de debajo en vez del desenfocado
            LazyColumn(state = state, modifier = Modifier.fillMaxSize().then(if (glass != null) Modifier.hazeSource(glass, z) else Modifier).background(C.bg),
                contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + TOP_H, bottom = 130.dp)) {
                // Leer Bus.rev aquí hace que la lista se rearme (y recalcule sus valores) con cada cambio
                io.github.pablocousep.reelog.data.Bus.rev.intValue; RevScope(this).content()
            }
        }
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth()) { top() }
    }
}

/** box-shadow: inset 0 1px 0 rgba(255,255,255,a): línea de luz justo bajo el borde superior */
fun Modifier.topLight(a: Float, shape: androidx.compose.ui.graphics.Shape): Modifier = if (a <= 0f) this else this.drawWithCache {
    // Como box-shadow: inset 0 1px 0 de la web: el interior (dentro del borde) menos ese mismo interior bajado 1 dp.
    // Así la luz sigue la curva de las esquinas y se afina hacia los lados (una raya recta se cortaba en las esquinas
    // y el borde de arriba parecía recortado)
    val b = 1.dp.toPx()
    val inner = Path().apply {
        addOutline(shape.createOutline(Size(size.width - 2 * b, size.height - 2 * b), layoutDirection, this@drawWithCache))
        translate(Offset(b, b))
    }
    val lower = Path().apply { addPath(inner, Offset(0f, b)) }
    val light = Path().apply { op(inner, lower, PathOperation.Difference) }
    val col = Color.White.copy(alpha = a)
    onDrawWithContent { drawContent(); drawPath(light, col) }
}

/**
 * Cada fila de la lista lee [Bus.rev]: así se vuelve a pintar cuando cambian los datos (Store muta en sitio).
 * Sin esto, una fila cuyo contenido no captura variables (p. ej. «Mis listas») no se enteraba de los cambios.
 */
private class RevScope(private val d: LazyListScope) : LazyListScope by d {
    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) =
        d.item(key, contentType) { io.github.pablocousep.reelog.data.Bus.rev.intValue; content() }
    override fun items(count: Int, key: ((Int) -> Any)?, contentType: (Int) -> Any?, itemContent: @Composable LazyItemScope.(Int) -> Unit) =
        d.items(count, key, contentType) { io.github.pablocousep.reelog.data.Bus.rev.intValue; itemContent(it) }
}
