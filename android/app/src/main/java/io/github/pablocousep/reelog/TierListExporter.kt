package io.github.pablocousep.reelog

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import org.json.JSONObject
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max

/**
 * Creates a shareable tier-list graphic from the persisted Reelog list schema.
 * It deliberately uses text cards so it does not depend on network poster downloads.
 */
internal object TierListExporter {
    private data class Entry(val key: String, val title: String, val kind: String)

    private val rows = listOf(
        "S" to 0xFFFF7F7F.toInt(),
        "A" to 0xFFFFBF7F.toInt(),
        "B" to 0xFFFFE17F.toInt(),
        "C" to 0xFFC4F07F.toInt(),
        "D" to 0xFF7FC8FF.toInt(),
        "" to 0xFF555B66.toInt()
    )

    fun render(list: JSONObject, libraryItems: JSONObject): Bitmap {
        require(list.optString("kind") == "tier") { "La colección no es una tier list." }
        val items = list.optJSONArray("items") ?: org.json.JSONArray()
        val assigned = list.optJSONObject("tiers") ?: JSONObject()
        val entries = (0 until items.length()).mapNotNull { index ->
            val key = items.optString(index)
            if (!key.matches(Regex("[mt]\\d+"))) return@mapNotNull null
            val stored = libraryItems.optJSONObject(key)
            val title = stored?.optString("title").orEmpty().ifBlank { key }
            val kind = if (key.startsWith("t")) "Serie" else "Película"
            Entry(key, title, kind)
        }
        require(entries.size <= 120) { "La exportación PNG admite hasta 120 títulos por imagen." }
        val grouped = rows.associate { (tier, _) ->
            tier to entries.filter { assigned.optString(it.key).let { value -> value == tier } }
        }
        val width = 1080
        val margin = 44f
        val labelWidth = 100f
        val contentX = margin + labelWidth + 26f
        val cardGap = 16f
        val columns = 3
        val cardWidth = (width - contentX - margin - cardGap * (columns - 1)) / columns
        val cardHeight = 126f
        val rowGap = 15f
        val rowHeights = rows.map { (tier, _) ->
            val count = grouped[tier]?.size ?: 0
            val lines = max(1, ceil(count.toDouble() / columns).toInt())
            max(150f, lines * (cardHeight + rowGap) + 24f)
        }
        val height = (260f + rowHeights.sum() + rowGap * rows.size + margin).toInt().coerceAtMost(24000)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFF08090B.toInt())

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 50f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        canvas.drawText(list.optString("name").ifBlank { "Mi tier list" }.take(30), margin, 78f, headerPaint)
        headerPaint.textSize = 24f
        headerPaint.color = 0xFF9298A3.toInt()
        headerPaint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        canvas.drawText("PELÍCULAS Y SERIES · REELOG", margin, 122f, headerPaint)

        var top = 158f
        rows.forEachIndexed { index, (tier, tierColor) ->
            val rowHeight = rowHeights[index]
            val rowRect = RectF(margin, top, width - margin, top + rowHeight)
            val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF15171B.toInt() }
            canvas.drawRoundRect(rowRect, 24f, 24f, rowPaint)

            val labelRect = RectF(margin + 14f, top + 22f, margin + 94f, top + 102f)
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tierColor }
            canvas.drawRoundRect(labelRect, 18f, 18f, labelPaint)
            val tierPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF08090B.toInt()
                textSize = 42f
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(if (tier.isBlank()) "—" else tier, labelRect.centerX(),
                labelRect.centerY() + 15f, tierPaint)

            val group = grouped[tier].orEmpty()
            if (group.isEmpty()) {
                val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFF9298A3.toInt()
                    textSize = 24f
                }
                canvas.drawText("Sin títulos", contentX + 10f, top + 75f, emptyPaint)
            } else {
                group.forEachIndexed { itemIndex, entry ->
                    val row = itemIndex / columns
                    val column = itemIndex % columns
                    val left = contentX + column * (cardWidth + cardGap)
                    val cardTop = top + 15f + row * (cardHeight + rowGap)
                    val cardRect = RectF(left, cardTop, left + cardWidth, cardTop + cardHeight)
                    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0xFF202329.toInt()
                    }
                    canvas.drawRoundRect(cardRect, 16f, 16f, cardPaint)
                    val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0xFF303640.toInt()
                        style = Paint.Style.STROKE
                        strokeWidth = 2f
                    }
                    canvas.drawRoundRect(cardRect, 16f, 16f, edgePaint)

                    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0xFFFFFFFF.toInt()
                        textSize = 25f
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    }
                    val title = entry.title.take(100)
                    val layout = StaticLayout.Builder.obtain(
                        title, 0, title.length, titlePaint, (cardWidth - 28f).toInt()
                    ).setAlignment(Layout.Alignment.ALIGN_CENTER)
                        .setMaxLines(3)
                        .setEllipsize(android.text.TextUtils.TruncateAt.END)
                        .setIncludePad(false)
                        .build()
                    canvas.save()
                    canvas.translate(left + 14f, cardTop + 26f)
                    layout.draw(canvas)
                    canvas.restore()

                    val kindPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0xFF9298A3.toInt()
                        textSize = 18f
                    }
                    canvas.drawText(entry.kind, left + 14f, cardTop + 108f, kindPaint)
                }
            }
            top += rowHeight + rowGap
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF666D78.toInt()
            textSize = 18f
        }
        canvas.drawText("Creado con Reelog", margin, height - 24f, footerPaint)
        return bitmap
    }

    fun saveToGallery(context: Context, bitmap: Bitmap, listName: String): Uri {
        require(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "Guardar PNG en la galería requiere Android 10 o superior."
        }
        val safeName = listName.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-").trim('-')
            .ifBlank { "tier-list" }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "reelog-$safeName.png")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Reelog")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("No se pudo crear el archivo PNG en la galería.")
        try {
            resolver.openOutputStream(uri, "w")?.use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    error("No se pudo codificar la imagen PNG.")
                }
            } ?: error("No se pudo escribir la imagen PNG.")
            val published = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, published, null, null)
            return uri
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            throw error
        }
    }
}
