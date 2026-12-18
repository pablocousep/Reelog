package io.github.pablocousep.reelog.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Los iconos propios de la web (SVG de 24×24), convertidos a vectores de Compose */
private class SP(val d: String, val stroke: Float = 0f, val fillToo: Boolean = false, val eo: Boolean = false)

private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r},${cy}a$r,$r 0 1,0 ${2 * r},0a$r,$r 0 1,0 ${-2 * r},0z"
private fun rect(x: Float, y: Float, w: Float, h: Float, rx: Float) =
    "M${x + rx},${y}h${w - 2 * rx}a$rx,$rx 0 0 1 $rx,$rx" + "v${h - 2 * rx}a$rx,$rx 0 0 1 ${-rx},$rx" + "h${-(w - 2 * rx)}a$rx,$rx 0 0 1 ${-rx},${-rx}" + "v${-(h - 2 * rx)}a$rx,$rx 0 0 1 $rx,${-rx}z"

private fun icon(name: String, vararg ps: SP, size: Float = 24f): ImageVector {
    val b = ImageVector.Builder(name, 24.dp, 24.dp, size, size)
    ps.forEach { p ->
        if (p.stroke > 0f && p.fillToo) b.addPath(addPathNodes(p.d), fill = SolidColor(Color.White), stroke = SolidColor(Color.White), strokeLineWidth = p.stroke, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        else if (p.stroke > 0f) b.addPath(addPathNodes(p.d), stroke = SolidColor(Color.White), strokeLineWidth = p.stroke, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        else b.addPath(addPathNodes(p.d), fill = SolidColor(Color.White), pathFillType = if (p.eo) androidx.compose.ui.graphics.PathFillType.EvenOdd else androidx.compose.ui.graphics.PathFillType.NonZero)
    }
    return b.build()
}

object Ic {
    val search = icon("search", SP(circle(11f, 11f, 7f), 2.2f), SP("M21 21l-4-4", 2.2f))
    val bell = icon("bell", SP("M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9", 2f), SP("M13.7 21a2 2 0 0 1-3.4 0", 2f))
    val plus = icon("plus", SP("M12 5v14M5 12h14", 2.4f))
    val check = icon("check", SP("M20 6L9 17l-5-5", 2.8f))
    val checks = icon("checks", SP("M1.8 12.8l4.3 4.3L14.8 8.4", 2.5f), SP("M11.6 15.8l1.3 1.3 8.7-8.7", 2.5f))
    val star = icon("star", SP("M12 2l2.9 6.3 6.9.8-5.1 4.7 1.4 6.8L12 17.8 5.9 20.6l1.4-6.8L2.2 9.1l6.9-.8z"))
    val bookmark = icon("bookmark", SP("M6 2h12a1 1 0 0 1 1 1v18l-7-4-7 4V3a1 1 0 0 1 1-1z"))
    val chev = icon("chev", SP("M9 6l6 6-6 6", 2.4f))
    val back = icon("back", SP("M15 6l-6 6 6 6", 2.4f))
    val down = icon("down", SP("M6 9l6 6 6-6", 2.2f))
    val info = icon("info", SP(circle(12f, 12f, 9f), 2f), SP("M12 11v6M12 7.5v.5", 2f))
    val home = icon("home", SP("M12 3.6 3.2 11.1h2.3V20.2h13V11.1h2.3z", 1.6f, fillToo = true))
    val tv = icon("tv", SP(rect(2f, 3.8f, 20f, 13.6f, 2.6f)), SP(rect(7f, 19.4f, 10f, 2.1f, 1.05f)))
    val clap = icon("clap", SP("M3 11.4h18V19a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"), SP("M2.5 8.7 19.3 4.2l.9 3.3L3.4 12z"))
    val people = icon("people", SP(circle(9f, 7.8f, 3.7f)), SP("M2.3 20.2a6.7 6.7 0 0 1 13.4 0z"), SP(circle(17.2f, 8.6f, 3f)), SP("M15.8 14.3c3 .3 5.4 2.8 5.4 5.9h-3.6a8.4 8.4 0 0 0-1.8-5.9z"))
    val lib = icon("lib", SP(rect(3.2f, 8.6f, 17.6f, 12.4f, 3f)), SP(rect(5.4f, 5f, 13.2f, 2.1f, 1.05f)), SP(rect(7.6f, 1.8f, 8.8f, 2.1f, 1.05f)))
    val heartF = icon("heartF", SP("M12 20.8s-7.6-4.5-9.9-9C.6 8.9 2.1 5 5.8 4.4c2.4-.4 4.6.9 6.2 3 1.6-2.1 3.8-3.4 6.2-3 3.7.6 5.2 4.5 3.7 7.4-2.3 4.5-9.9 9-9.9 9z"))
    val list = icon("list", SP("M9 6h12M9 12h12M9 18h12", 2.4f), SP(circle(4f, 6f, 1.5f)), SP(circle(4f, 12f, 1.5f)), SP(circle(4f, 18f, 1.5f)))
    val chart = icon("chart", SP(rect(3.8f, 10f, 4.2f, 10.2f, 1.7f)), SP(rect(9.9f, 3.8f, 4.2f, 16.4f, 1.7f)), SP(rect(16f, 13f, 4.2f, 7.2f, 1.7f)))
    val gear = icon("gear", SP(circle(12f, 12f, 3.2f), 2.1f), SP("M19.4 15a1.7 1.7 0 0 0 .3 1.9l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.9-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.9.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.9 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.9l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.9.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.9-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.9V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z", 2.1f))
    val person = icon("person", SP(circle(20f, 15.4f, 7.4f)), SP("M3.2 44c0-10.4 7.5-17 16.8-17s16.8 6.6 16.8 17z"), size = 40f)
    val grip = icon("grip", *listOf(9f to 6f, 15f to 6f, 9f to 12f, 15f to 12f, 9f to 18f, 15f to 18f).map { (x, y) -> SP(circle(x, y, 1.7f)) }.toTypedArray())
    val dots = icon("dots", SP(circle(5f, 12f, 2f)), SP(circle(12f, 12f, 2f)), SP(circle(19f, 12f, 2f)))
    val data = icon("data", SP("M12 3v12M7 10l5 5 5-5", 2.2f), SP("M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2", 2.2f))
    val clock = icon("clock", SP(circle(12f, 12f, 9f), 2.2f), SP("M12 7v5l3.2 2", 2.2f))
    val cal = icon("cal", SP(rect(3.5f, 5f, 17f, 15.5f, 2.5f), 1.9f), SP("M3.5 10h17M8 3v4M16 3v4", 1.9f))
    val calEdit = icon("calEdit", SP(rect(3.5f, 5f, 17f, 15.5f, 2.5f), 2f), SP("M3.5 10h17M8 3v4M16 3v4", 2f), SP("M9.5 16.8l.4-1.8 4-4 1.4 1.4-4 4z", 2f))
    val x = icon("x", SP("M6.5 6.5l11 11M17.5 6.5l-11 11", 2.6f))
    val sliders = icon("sliders", SP("M4 7h10M18 7h2M4 17h2M10 17h10", 2f), SP(circle(16f, 7f, 2f), 2f), SP(circle(8f, 17f, 2f), 2f))
    val play = icon("play", SP("M8 5v14l11-7z"))
    val pause = icon("pause", SP(rect(6.5f, 5f, 4f, 14f, 1.3f)), SP(rect(13.5f, 5f, 4f, 14f, 1.3f)))
    val shield = icon("shield", SP("M12 3l7.5 3v5.6c0 4.6-3.2 8.2-7.5 9.4-4.3-1.2-7.5-4.8-7.5-9.4V6z", 2f), SP("M8.6 12.2l2.3 2.3 4.6-4.6", 2f))
    val spark = icon("spark", SP("M12 2.5l2.2 6.3 6.3 2.2-6.3 2.2L12 19.5l-2.2-6.3L3.5 11l6.3-2.2z"), SP(circle(19f, 19f, 1.8f)))
    val layout = icon("layout", SP(rect(3.5f, 3.5f, 17f, 7f, 2f), 2f), SP(rect(3.5f, 13.5f, 7.5f, 7f, 2f), 2f), SP(rect(13f, 13.5f, 7.5f, 7f, 2f), 2f))
    val cloud = icon("cloud", SP("M7 18.5h10.5a4 4 0 0 0 .5-7.97A6 6 0 0 0 6.4 12 3.3 3.3 0 0 0 7 18.5z", 2f), SP("M12 15.5v-5M9.8 12.6 12 10.4l2.2 2.2", 2f))
    val mail = icon("mail", SP(rect(3f, 5f, 18f, 14f, 2.5f), 2f), SP("M3.5 6.5l8.5 6.5 8.5-6.5", 2f))
    val logout = icon("logout", SP("M15 4h3a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3", 2f), SP("M10 17l-5-5 5-5M5 12h11", 2f))
    val book = icon("book", SP("M5 4.5A1.5 1.5 0 0 1 6.5 3H19v15H6.5A1.5 1.5 0 0 0 5 19.5z", 2f), SP("M5 19.5A1.5 1.5 0 0 0 6.5 21H19", 2f), SP("M9 7.5h6M9 11h4", 2f))
    val rewatch = icon("rewatch", SP("M4 12a8 8 0 0 1 13.7-5.6L20 8.7", 2.2f), SP("M20 4v4.7h-4.7", 2.2f), SP("M20 12a8 8 0 0 1-13.7 5.6L4 15.3", 2.2f), SP("M4 20v-4.7h4.7", 2.2f))
    val folder = icon("folder", SP("M2 6.6A2.6 2.6 0 0 1 4.6 4h4.1c.7 0 1.4.3 1.9.8L12.3 6.6h7.1A2.6 2.6 0 0 1 22 9.2v8.2a2.6 2.6 0 0 1-2.6 2.6H4.6A2.6 2.6 0 0 1 2 17.4z"))
    val torii = icon("torii", SP("M1.5 3.4Q12 6.3 22.5 3.4v2.9Q12 9 1.5 6.3z"), SP("M5.5 7.6h2.4V21H5.5zM16.1 7.6h2.4V21h-2.4zM2.8 10.2h18.4v2.3H2.8zM10.9 8.2h2.2v2.2h-2.2z"))
    val pad = icon("pad", SP("M7.2 6.5h9.6a5 5 0 0 1 4.9 5.9l-.9 4.9a2.7 2.7 0 0 1-4.7 1.3l-1.6-2.1H9.5l-1.6 2.1a2.7 2.7 0 0 1-4.7-1.3l-.9-4.9a5 5 0 0 1 4.9-5.9z" +
        "M6.6 9.6h1.6v1.6h1.6v1.6H8.2v1.6H6.6v-1.6H5v-1.6h1.6z" + circle(15.8f, 10.6f, 1.1f) + circle(17.8f, 12.8f, 1.1f), eo = true))
    val trophy = icon("trophy", SP("M7 3.5h10v6a5 5 0 0 1-10 0z", 2f), SP("M7 5.5H4.5v1.5A3 3 0 0 0 7.4 10M17 5.5h2.5v1.5a3 3 0 0 1-2.9 3M12 14.5v3.5M8.5 20.5h7", 2f))
    val share = icon("share", SP("M12 3v12", 2f), SP("M7 8l5-5 5 5", 2f), SP("M5 12v7a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-7", 2f))
    val userPlus = icon("userPlus", SP(circle(9f, 8f, 4f), 2f), SP("M2 21a7 7 0 0 1 14 0", 2f), SP("M19 8v6M16 11h6", 2f))
    val grid = icon("grid", SP(rect(3.5f, 3.5f, 17f, 17f, 2.5f), 2f), SP("M3.5 9.2h17M3.5 14.8h17M9.2 3.5v17M14.8 3.5v17", 2f))
    val cam = icon("cam", SP("M4 8h3l2-3h6l2 3h3v11H4z", 2f), SP(circle(12f, 13f, 3.5f), 2f))
    val lock = icon("lock", SP(rect(4f, 11f, 16f, 10f, 2f), 2f), SP("M8 11V7a4 4 0 0 1 8 0v4", 2f))
    val bookmarkO = icon("bookmarkO", SP("M6 3h12v18l-6-4-6 4z", 2f))
    val send = icon("send", SP("M21.5 2.5 10.6 13.4", 2f), SP("M21.5 2.5 14.6 21.5l-4-8.1-8.1-4z", 2f))
    val phone = icon("phone", SP("M8.5 2h7A2.5 2.5 0 0 1 18 4.5v15a2.5 2.5 0 0 1-2.5 2.5h-7A2.5 2.5 0 0 1 6 19.5v-15A2.5 2.5 0 0 1 8.5 2zm1.5 16.6a.8.8 0 0 0 0 1.6h4a.8.8 0 0 0 0-1.6z"))
}
