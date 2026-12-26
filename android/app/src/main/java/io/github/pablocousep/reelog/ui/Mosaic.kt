package io.github.pablocousep.reelog.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pablocousep.reelog.data.Title

/** Hueco del mosaico: columna, fila, ancho y alto, contados en carteles pequeños */
private class Cell(val c: Int, val r: Int, val w: Int, val h: Int) {
    val big get() = w == 2 && h == 2
    val wide get() = w > h
}
private class Block(val rows: Int, vararg val cells: Cell)
private class Tile(val m: Title, val rate: Int, val at: Cell)

// Cada bloque ocupa todo el ancho sin dejar huecos; se encadenan uno debajo de otro. Igual que mosaic() en la web.
private val M3 = listOf(
    Block(2, Cell(0, 0, 2, 2), Cell(2, 0, 1, 1), Cell(2, 1, 1, 1)),
    Block(1, Cell(0, 0, 1, 1), Cell(1, 0, 2, 1)),
    Block(2, Cell(0, 0, 1, 1), Cell(1, 0, 2, 2), Cell(0, 1, 1, 1)),
    Block(1, Cell(0, 0, 2, 1), Cell(2, 0, 1, 1)))
private val M6 = listOf(
    Block(3, Cell(0, 0, 2, 2), Cell(2, 0, 1, 1), Cell(3, 0, 3, 1), Cell(2, 1, 1, 1), Cell(3, 1, 1, 1), Cell(4, 1, 2, 2), Cell(0, 2, 3, 1), Cell(3, 2, 1, 1)),
    Block(2, Cell(0, 0, 1, 1), Cell(1, 0, 1, 1), Cell(2, 0, 2, 2), Cell(4, 0, 2, 1), Cell(0, 1, 2, 1), Cell(4, 1, 1, 1), Cell(5, 1, 1, 1)),
    Block(2, Cell(0, 0, 2, 2), Cell(2, 0, 1, 1), Cell(3, 0, 1, 1), Cell(4, 0, 2, 2), Cell(2, 1, 1, 1), Cell(3, 1, 1, 1)),
    Block(1, Cell(0, 0, 1, 1), Cell(1, 0, 1, 1), Cell(2, 0, 2, 1), Cell(4, 0, 1, 1), Cell(5, 0, 1, 1)),
    Block(1, Cell(0, 0, 1, 1), Cell(1, 0, 2, 1), Cell(3, 0, 1, 1), Cell(4, 0, 2, 1)),
    Block(1, Cell(0, 0, 2, 1), Cell(2, 0, 1, 1), Cell(3, 0, 3, 1)),
    Block(1, Cell(0, 0, 3, 1), Cell(3, 0, 3, 1)))
private val ONE = Block(2, Cell(0, 0, 2, 2))

/** Reparte los títulos para que la última fila siempre quede llena. En cada bloque, el hueco grande es para lo mejor
 *  valorado, y los apaisados para lo que tiene imagen de fondo (los libros no la tienen). */
private fun mosaic(l: List<Pair<Title, Int>>, six: Boolean): Pair<List<Tile>, Int> {
    val out = ArrayList<Tile>(); val set = if (six) M6 else M3; val turn = if (six) 2 else 4
    var i = 0; var k = 0; var row = 0
    while (i < l.size) {
        val rem = l.size - i
        fun fits(b: Block) = b.cells.size.let { it <= rem && rem - it != 1 }
        val b = if (rem == 1) ONE else (0 until turn).map { set[(k + it) % turn] }.firstOrNull(::fits) ?: set.drop(turn).first(::fits)
        k = set.indexOf(b).coerceAtLeast(0) + 1
        val x = l.subList(i, i + b.cells.size).toMutableList()
        fun swap(a: Int, c: Int) { val t = x[a]; x[a] = x[c]; x[c] = t }
        b.cells.forEachIndexed { a, cell -> if (cell.big) x.indices.filter { !b.cells[it].big && x[it].second > x[a].second }.maxByOrNull { x[it].second }?.let { swap(a, it) } }
        b.cells.forEachIndexed { a, cell -> if (cell.wide && x[a].first.backdrop == null) x.indices.firstOrNull { !b.cells[it].big && !b.cells[it].wide && x[it].first.backdrop != null }?.let { swap(a, it) } }
        b.cells.forEachIndexed { a, cell -> out.add(Tile(x[a].first, x[a].second, Cell(cell.c, cell.r + row, cell.w, cell.h))) }
        i += b.cells.size; row += b.rows
    }
    return out to row
}

/** El mismo cartel con más resolución, para los huecos grandes */
private fun hd(u: String?): String? = u?.replace("/t/p/w342/", "/t/p/w500/")?.replace("/t_cover_big/", "/t_cover_big_2x/")

/** Lo que ha visto alguien, en un mosaico de tamaños distintos y sin huecos */
@Composable
fun Mosaic(l: List<Pair<Title, Int>>, onOpen: (Title) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val six = maxWidth >= 700.dp; val n = if (six) 6 else 3; val gap = if (six) 12.dp else 8.dp
    val u = (maxWidth - gap * (n - 1)) / n; val rh = u * 1.5f
    val (tiles, rows) = remember(l.map { Triple(it.first.key, it.second, it.first.backdrop != null) }, six) { mosaic(l, six) }
    val shape = RoundedCornerShape(if (six) 18.dp else 16.dp)
    Box(Modifier.fillMaxWidth().height(rh * rows + gap * (rows - 1).coerceAtLeast(0))) {
        tiles.forEach { t -> val at = t.at; val m = t.m
            androidx.compose.runtime.key(m.key) {
                Box(Modifier.offset((u + gap) * at.c, (rh + gap) * at.r).size(u * at.w + gap * (at.w - 1), rh * at.h + gap * (at.h - 1)).press({ onOpen(m) }, .97f)
                    .clip(shape).background(Color(0xFF1C1C1E)).border(1.dp, Color(0x1FFFFFFF), shape).topLight(.18f, shape)) {
                    val cover = at.wide && m.backdrop == null
                    Placeholder(m)
                    if (cover) {
                        // Sin imagen apaisada (libros): la portada entera, sobre ella misma desenfocada
                        Img(m.poster, Modifier.fillMaxSize().then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(24.dp) else Modifier))
                        Box(Modifier.fillMaxSize().background(Color(0x8C000000)))
                        Row(Modifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Img(m.poster, Modifier.fillMaxHeight().aspectRatio(2f / 3f).clip(RoundedCornerShape(9.dp)))
                            Text(m.title, color = Color.White, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 4, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(start = 12.dp))
                        }
                    } else Img(if (at.wide) m.backdrop else if (at.big) hd(m.poster) else m.poster, Modifier.fillMaxSize())
                    if (at.wide && !cover) Text(m.title, color = Color.White, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xC7000000))))
                            .padding(start = 12.dp, end = if (t.rate > 0) 52.dp else 12.dp, top = 34.dp, bottom = 10.dp))
                    if (t.rate > 0) Text("★ ${t.rate}", color = C.star, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(if (at.wide) Alignment.BottomEnd else Alignment.BottomStart).padding(8.dp)
                            .clip(RoundedCornerShape(9.dp)).background(Color(0x99000000)).padding(horizontal = 7.dp, vertical = 2.dp))
                }
            }
        }
    }
}
