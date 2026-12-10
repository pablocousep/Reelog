package io.github.pablocousep.reelog

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import org.json.JSONObject
import java.time.YearMonth
import java.util.Locale

/** Creates a monthly diary poster from the exact records stored in the user's library. */
internal object DiaryImageExporter {
    private const val WIDTH = 1080
    private const val MARGIN = 58f
    private const val BACKGROUND = 0xFF08090B.toInt()
    private const val PANEL = 0xFF171A20.toInt()
    private const val ACCENT = 0xFF3B82F6.toInt()
    private const val WHITE = 0xFFF7F8FA.toInt()
    private const val MUTED = 0xFF9AA2AE.toInt()
    private const val GOLD = 0xFFFFD166.toInt()

    private data class Entry(
        val date: String,
        val title: String,
        val kind: String,
        val rating: Int,
        val note: String
    )

    fun render(data: JSONObject, month: YearMonth): Bitmap {
        val diary = data.optJSONArray("diary") ?: org.json.JSONArray()
        val items = data.optJSONObject("items") ?: JSONObject()
        val all = (0 until diary.length()).mapNotNull { diary.optJSONObject(it) }
            .filter { it.optString("d").take(7) == month.toString() }
            .sortedByDescending { it.optString("d") }
        require(all.isNotEmpty()) { "No hay visionados registrados en este mes." }

        val entries = all.take(40).map { record ->
            val key = record.optString("k")
            val item = items.optJSONObject(key) ?: JSONObject()
            Entry(
                date = record.optString("d").take(10),
                title = item.optString("title").ifBlank { key.ifBlank { "Título" } }.take(100),
                kind = if (key.startsWith("t")) "Serie" else "Película",
                rating = record.optInt("r").coerceIn(0, 5),
                note = record.optString("note").trim().take(240)
            )
        }
        val cardHeight = 170f
        val cardGap = 16f
        val headerHeight = 245f
        val footerHeight = 120f
        val height = (headerHeight + entries.size * (cardHeight + cardGap) + footerHeight)
            .toInt().coerceAtMost(12000)
        val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(BACKGROUND)

        val monthName = month.month.getDisplayName(java.time.format.TextStyle.FULL, Locale("es", "ES"))
            .replaceFirstChar { it.uppercase() }
        drawText(canvas, "Diario de Reelog", MARGIN, 82f, 48f, WHITE, bold = true)
        drawText(canvas, "$monthName ${month.year}", MARGIN, 132f, 36f, ACCENT, bold = true)
        drawText(canvas, "${all.size} visionados registrados", MARGIN, 178f, 22f, MUTED)
        if (all.size > entries.size) {
            drawText(canvas, "Se muestran los ${entries.size} más recientes de este mes.",
                MARGIN, 211f, 17f, MUTED)
        }

        entries.forEachIndexed { index, entry ->
            val top = headerHeight + index * (cardHeight + cardGap)
            drawRoundRect(canvas, RectF(MARGIN, top, WIDTH - MARGIN, top + cardHeight), 22f, PANEL)
            drawRoundRect(canvas, RectF(MARGIN + 18f, top + 20f, MARGIN + 160f, top + 62f),
                14f, ACCENT)
            drawText(canvas, entry.date, MARGIN + 32f, top + 48f, 19f, WHITE, bold = true)
            drawText(canvas, entry.kind, MARGIN + 184f, top + 48f, 18f, MUTED)
            if (entry.rating > 0) drawText(canvas, "★ ${entry.rating}/5",
                WIDTH - MARGIN - 150f, top + 48f, 20f, GOLD)
            drawText(canvas, entry.title, MARGIN + 24f, top + 100f, 26f, WHITE, bold = true)
            if (entry.note.isNotBlank()) {
                val notePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = MUTED
                    textSize = 18f
                    typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                }
                val note = entry.note
                val layout = StaticLayout.Builder.obtain(
                    note, 0, note.length, notePaint, (WIDTH - MARGIN * 2 - 48f).toInt()
                ).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setMaxLines(2)
                    .setEllipsize(android.text.TextUtils.TruncateAt.END)
                    .setIncludePad(false)
                    .build()
                canvas.save()
                canvas.translate(MARGIN + 24f, top + 116f)
                layout.draw(canvas)
                canvas.restore()
            }
        }

        drawText(canvas, "Creado con Reelog", MARGIN, height - 34f, 18f, MUTED)
        return bitmap
    }

    private fun drawRoundRect(canvas: Canvas, rect: RectF, radius: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    private fun drawText(
        canvas: Canvas,
        value: String,
        x: Float,
        y: Float,
        size: Float,
        color: Int,
        bold: Boolean = false
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        canvas.drawText(value, x, y, paint)
    }
}
