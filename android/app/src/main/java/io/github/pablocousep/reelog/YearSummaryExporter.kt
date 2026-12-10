package io.github.pablocousep.reelog

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import io.github.pablocousep.reelog.data.YearSummary
import kotlin.math.max

/** Creates a shareable annual recap without inventing runtime or metadata that is not stored. */
internal object YearSummaryExporter {
    private const val WIDTH = 1080
    private const val HEIGHT = 1920
    private const val MARGIN = 64f
    private const val BACKGROUND = 0xFF08090B.toInt()
    private const val PANEL = 0xFF171A20.toInt()
    private const val TRACK = 0xFF292E37.toInt()
    private const val ACCENT = 0xFF3B82F6.toInt()
    private const val WHITE = 0xFFF7F8FA.toInt()
    private const val MUTED = 0xFF9AA2AE.toInt()
    private const val GOLD = 0xFFFFD166.toInt()

    fun render(summary: YearSummary): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(BACKGROUND)
        drawText(canvas, "Reelog", MARGIN, 100f, 42f, WHITE, bold = true)
        drawText(canvas, "TU AÑO EN PANTALLA", MARGIN, 170f, 26f, MUTED, bold = true)
        drawText(canvas, summary.year.toString(), MARGIN, 300f, 122f, WHITE, bold = true)

        val gap = 18f
        val cardWidth = (WIDTH - MARGIN * 2 - gap) / 2f
        val cards = listOf(
            "Películas" to summary.movieEntries,
            "Episodios" to summary.episodes,
            "Series" to summary.seriesCount,
            "Re-visionados" to summary.rewatches
        )
        cards.forEachIndexed { index, item ->
            val left = MARGIN + (index % 2) * (cardWidth + gap)
            val top = 360f + (index / 2) * 156f
            drawCard(canvas, left, top, cardWidth, 132f)
            drawText(canvas, item.second.toString(), left + 24f, top + 66f, 48f, WHITE, bold = true)
            drawText(canvas, item.first, left + 24f, top + 105f, 20f, MUTED)
        }

        summary.totalMinutes?.let { minutes ->
            val hours = minutes / 60
            val top = 708f
            drawCard(canvas, MARGIN, top, WIDTH - MARGIN * 2, 112f)
            drawText(canvas, "$hours horas registradas", MARGIN + 26f, top + 69f, 34f, WHITE, bold = true)
        }

        val seriesTop = 850f
        drawCard(canvas, MARGIN, seriesTop, WIDTH - MARGIN * 2, 280f)
        drawText(canvas, "TUS SERIES DESTACADAS", MARGIN + 24f, seriesTop + 43f, 23f, MUTED, bold = true)
        if (summary.topSeries.isEmpty()) {
            drawText(canvas, "Aún no hay episodios registrados este año.", MARGIN + 24f, seriesTop + 105f, 24f, WHITE)
        } else {
            summary.topSeries.forEachIndexed { index, item ->
                val y = seriesTop + 102f + index * 54f
                drawText(canvas, "${index + 1}.", MARGIN + 28f, y, 24f, ACCENT, bold = true)
                drawText(canvas, item.title.take(34), MARGIN + 86f, y, 24f, WHITE, bold = index == 0)
                val count = "${item.episodes} episodios"
                drawText(canvas, count, WIDTH - MARGIN - 210f, y, 20f, MUTED)
            }
        }

        val movieTop = 1155f
        drawCard(canvas, MARGIN, movieTop, WIDTH - MARGIN * 2, 220f)
        drawText(canvas, "LO QUE MÁS TE GUSTÓ", MARGIN + 24f, movieTop + 43f, 23f, MUTED, bold = true)
        if (summary.bestMovies.isEmpty()) {
            drawText(canvas, "Todavía no hay películas con 4 o 5 estrellas.", MARGIN + 24f, movieTop + 105f, 22f, WHITE)
        } else {
            summary.bestMovies.forEachIndexed { index, item ->
                val y = movieTop + 99f + index * 42f
                drawText(canvas, item.title.take(40), MARGIN + 28f, y, 23f, WHITE)
                drawText(canvas, "★".repeat(item.rating), WIDTH - MARGIN - 210f, y, 20f, GOLD)
            }
        }

        val monthsTop = 1410f
        drawCard(canvas, MARGIN, monthsTop, WIDTH - MARGIN * 2, 360f)
        drawText(canvas, "TU ACTIVIDAD POR MESES", MARGIN + 24f, monthsTop + 42f, 23f, MUTED, bold = true)
        val peak = summary.monthly.maxOrNull() ?: 0
        val monthLabels = listOf("Ene", "Feb", "Mar", "Abr", "May", "Jun", "Jul", "Ago", "Sep", "Oct", "Nov", "Dic")
        summary.monthly.forEachIndexed { index, count ->
            val left = MARGIN + 28f + index * 78f
            val baseY = monthsTop + 288f
            val barHeight = if (peak == 0) 4f else max(4f, count.toFloat() / peak * 150f)
            drawRoundRect(canvas, RectF(left, baseY - 150f, left + 42f, baseY), 10f, TRACK)
            drawRoundRect(canvas, RectF(left, baseY - barHeight, left + 42f, baseY), 10f, ACCENT)
            drawText(canvas, count.toString(), left + 4f, baseY - barHeight - 14f, 17f, WHITE)
            drawText(canvas, monthLabels[index], left - 2f, baseY + 28f, 16f, MUTED)
        }

        val footer = summary.topGenres.takeIf { it.isNotEmpty() }?.joinToString(" · ")
        if (footer != null) drawText(canvas, "Géneros: $footer", MARGIN, 1810f, 18f, MUTED)
        else drawText(canvas, "Creado con Reelog", MARGIN, 1810f, 18f, MUTED)
        return bitmap
    }

    private fun drawCard(canvas: Canvas, left: Float, top: Float, width: Float, height: Float) {
        drawRoundRect(canvas, RectF(left, top, left + width, top + height), 24f, PANEL)
    }

    private fun drawRoundRect(canvas: Canvas, rect: RectF, radius: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    private fun drawText(
        canvas: Canvas, value: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = false
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        canvas.drawText(value, x, y, paint)
    }
}
