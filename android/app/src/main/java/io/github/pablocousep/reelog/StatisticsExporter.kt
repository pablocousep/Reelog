package io.github.pablocousep.reelog

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import io.github.pablocousep.reelog.data.LibraryAnalytics
import java.util.Locale
import kotlin.math.max

/** Renders a shareable PNG using only values actually persisted in the library. */
internal object StatisticsExporter {
    private const val WIDTH = 1080
    private const val HEIGHT = 1780
    private const val MARGIN = 58f
    private const val BACKGROUND = 0xFF08090B.toInt()
    private const val PANEL = 0xFF171A20.toInt()
    private const val TRACK = 0xFF292E37.toInt()
    private const val ACCENT = 0xFF3B82F6.toInt()
    private const val WHITE = 0xFFF7F8FA.toInt()
    private const val MUTED = 0xFF9AA2AE.toInt()
    private const val GOLD = 0xFFFFD166.toInt()

    fun render(analytics: LibraryAnalytics): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(BACKGROUND)
        drawText(canvas, "Resumen de Reelog", MARGIN, 82f, 48f, WHITE, bold = true)
        drawText(canvas, "Tu biblioteca · Actividad de los últimos 12 meses", MARGIN, 126f, 22f, MUTED)

        val metrics = listOf(
            "Títulos vistos" to analytics.totalWatched,
            "Películas" to analytics.moviesWatched,
            "Series" to analytics.seriesWatched,
            "Episodios vistos" to analytics.episodesWatched,
            "Días activos" to analytics.activeDays,
            "Favoritos" to analytics.favorites
        )
        val cardGap = 18f
        val cardWidth = (WIDTH - MARGIN * 2 - cardGap) / 2
        val cardHeight = 132f
        metrics.forEachIndexed { index, metric ->
            val left = MARGIN + (index % 2) * (cardWidth + cardGap)
            val top = 168f + (index / 2) * (cardHeight + cardGap)
            drawCard(canvas, left, top, cardWidth, cardHeight)
            drawText(canvas, metric.second.toString(), left + 24f, top + 64f, 42f, WHITE, bold = true)
            drawText(canvas, metric.first, left + 24f, top + 104f, 20f, MUTED)
        }

        val ratingsTop = 636f
        drawCard(canvas, MARGIN, ratingsTop, WIDTH - MARGIN * 2, 300f)
        drawText(canvas, "Valoraciones", MARGIN + 24f, ratingsTop + 43f, 28f, WHITE, bold = true)
        val average = analytics.averageRating?.let { String.format(Locale.US, "%.1f / 5", it) }
            ?: "Sin valoraciones"
        drawText(canvas, "Media: $average · ${analytics.ratedTitles} títulos",
            MARGIN + 24f, ratingsTop + 78f, 20f, MUTED)
        val maxRating = max(1, analytics.ratingDistribution.values.maxOrNull() ?: 0)
        for (score in 5 downTo 1) {
            val count = analytics.ratingDistribution[score] ?: 0
            val top = ratingsTop + 108f + (5 - score) * 34f
            drawText(canvas, "$score ★", MARGIN + 24f, top + 18f, 19f, GOLD)
            val trackLeft = MARGIN + 112f
            val trackRight = WIDTH - MARGIN - 90f
            val trackTop = top + 2f
            val trackBottom = top + 20f
            drawRoundRect(canvas, RectF(trackLeft, trackTop, trackRight, trackBottom), 9f, TRACK)
            val fraction = count.toFloat() / maxRating
            if (fraction > 0f) drawRoundRect(canvas, RectF(trackLeft, trackTop,
                trackLeft + (trackRight - trackLeft) * fraction, trackBottom), 9f, ACCENT)
            drawText(canvas, count.toString(), trackRight + 14f, top + 18f, 18f, MUTED)
        }

        val monthsTop = 968f
        drawCard(canvas, MARGIN, monthsTop, WIDTH - MARGIN * 2, 620f)
        drawText(canvas, "Actividad mensual", MARGIN + 24f, monthsTop + 43f, 28f, WHITE, bold = true)
        drawText(canvas, "Registros en el diario por mes", MARGIN + 24f, monthsTop + 75f, 18f, MUTED)
        val maxMonthly = max(1, analytics.monthly.maxOfOrNull { it.count } ?: 0)
        analytics.monthly.takeLast(12).forEachIndexed { index, month ->
            val top = monthsTop + 104f + index * 40f
            drawText(canvas, month.label, MARGIN + 24f, top + 19f, 17f, MUTED)
            val barLeft = MARGIN + 150f
            val barRight = WIDTH - MARGIN - 70f
            val barTop = top + 2f
            val barBottom = top + 21f
            drawRoundRect(canvas, RectF(barLeft, barTop, barRight, barBottom), 9f, TRACK)
            if (month.count > 0) {
                val fraction = month.count.toFloat() / maxMonthly
                drawRoundRect(canvas, RectF(barLeft, barTop,
                    barLeft + (barRight - barLeft) * fraction, barBottom), 9f, ACCENT)
            }
            drawText(canvas, month.count.toString(), barRight + 12f, top + 19f, 17f, WHITE)
        }

        drawText(canvas, "${analytics.diaryEntries} registros · ${analytics.watchlist} pendientes",
            MARGIN, 1665f, 18f, MUTED)
        drawText(canvas, "Creado con Reelog · No se estiman horas ni géneros no guardados",
            MARGIN, 1710f, 16f, MUTED)
        return bitmap
    }

    private fun drawCard(canvas: Canvas, left: Float, top: Float, width: Float, height: Float) {
        drawRoundRect(canvas, RectF(left, top, left + width, top + height), 22f, PANEL)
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
