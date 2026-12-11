package io.github.pablocousep.reelog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import org.json.JSONObject
import org.json.JSONArray
import io.github.pablocousep.reelog.data.TmdbRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.graphics.Color

private val SeriesMuted = Color(0xFFA1A1A6)
private val SeriesPanel = Color(0xFF141414)
private val SeriesLine = Color(0xFF2A2A2A)
private val SeriesAccent = Color(0xFFFF453A)

private data class SeriesScreenMetadata(
    val key: String,
    val title: String,
    val posterUrl: String?,
    val seasons: JSONArray,
    val totalEpisodes: Int,
    val airedEpisodes: Int,
    val lastAiredSeason: Int?,
    val lastAiredEpisode: Int?
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun NativeSeriesTab(
    data: JSONObject,
    catalog: TmdbRepository,
    upcoming: List<NativeCalendarEvent>,
    upcomingBusy: Boolean,
    upcomingError: String?,
    onOpenKey: (String) -> Unit,
    onMarkNextEpisode: (String, Int, Int, String, Int) -> Unit
) {
    var mode by remember { mutableStateOf("Mis series") }
    val sorted = remember(data.toString()) { SeriesLibraryProjection.entries(data) }
    val seriesKeys = remember(sorted.map { it.key }) { sorted.map { it.key } }
    var metadata by remember { mutableStateOf<Map<String, SeriesScreenMetadata>>(emptyMap()) }
    var metadataBusy by remember { mutableStateOf(false) }
    LaunchedEffect(seriesKeys) {
        metadataBusy = true
        try {
            val loaded = linkedMapOf<String, SeriesScreenMetadata>()
            seriesKeys.chunked(5).forEach { batch ->
                val batchMetadata = coroutineScope {
                    batch.map { key ->
                        async {
                            try {
                            val details = catalog.seriesDetails(key)
                        val seasons = JSONArray()
                        val sourceSeasons = details.optJSONArray("seasons") ?: JSONArray()
                        for (index in 0 until sourceSeasons.length()) {
                            val season = sourceSeasons.optJSONObject(index) ?: continue
                            if (season.optInt("season_number") > 0 && season.optInt("episode_count") > 0) {
                                seasons.put(JSONObject()
                                    .put("season_number", season.optInt("season_number"))
                                    .put("episode_count", season.optInt("episode_count")))
                            }
                        }
                        val total = (0 until seasons.length()).sumOf {
                            seasons.optJSONObject(it)?.optInt("episode_count")?.coerceAtLeast(0) ?: 0
                        }
                        val last = details.optJSONObject("last_episode_to_air")
                        val lastSeason = last?.optInt("season_number")?.takeIf { it >= 0 }
                        val lastEpisode = last?.optInt("episode_number")?.takeIf { it > 0 }
                        val aired = if (lastSeason != null && lastEpisode != null) {
                            (0 until seasons.length()).sumOf { index ->
                                val season = seasons.optJSONObject(index) ?: return@sumOf 0
                                val number = season.optInt("season_number")
                                when {
                                    number < lastSeason -> season.optInt("episode_count").coerceAtLeast(0)
                                    number == lastSeason -> minOf(
                                        season.optInt("episode_count").coerceAtLeast(0), lastEpisode
                                    )
                                    else -> 0
                                }
                            }
                        } else 0
                            val title = details.optString("name").takeIf { it.isNotBlank() } ?: key
                        val posterPath = details.optString("poster_path")
                            .takeIf { it.isNotBlank() && it != "null" }
                        val posterUrl = posterPath?.let { "https://image.tmdb.org/t/p/w500$it" }
                        SeriesScreenMetadata(key, title, posterUrl, seasons, total, aired, lastSeason, lastEpisode)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                            }
                        }
                    }.awaitAll().filterNotNull()
                }
                loaded.putAll(batchMetadata.associateBy { it.key })
                metadata = loaded.toMap()
            }
        } finally {
            metadataBusy = false
        }
    }
    var selectedMarkKey by remember { mutableStateOf<String?>(null) }
    var markDateError by remember { mutableStateOf<String?>(null) }
    val today = remember { java.time.LocalDate.now() }
    val todayMillis = remember(today) {
        today.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Mis series", "Calendario").forEach { tab ->
                NativeReelogFilterChip(selected = mode == tab, onClick = { mode = tab }, label = { Text(tab) })
            }
        }

        if (mode == "Mis series") {
            Text("Mis series · ${sorted.size}", fontWeight = FontWeight.Bold, fontSize = 19.sp)
            if (sorted.isNotEmpty()) Text("Toca «Siguiente» para marcar el próximo episodio visto.", color = SeriesMuted, fontSize = 12.sp)
            if (metadataBusy) Text("Cargando progreso de episodios…", color = SeriesMuted, fontSize = 11.sp)
            if (sorted.isEmpty()) {
                Text("Todavía no sigues ninguna serie. Añade una desde Explorar y aparecerá aquí.", color = SeriesMuted)
            }
            sorted.forEach { item ->
                val key = item.key
                val episodeCount = item.episodeCount
                val isPending = item.pending
                val episodeProgress = data.optJSONObject("eps")?.optJSONObject(key) ?: JSONObject()
                val metadataForSeries = metadata[key]
                val nextEpisode = metadataForSeries?.let {
                    SeriesNextEpisode.find(
                        it.seasons, episodeProgress, it.lastAiredSeason, it.lastAiredEpisode
                    )
                }
                val watchedCount = episodeProgress.length()
                val isWatched = item.watched
                val isFavorite = item.favorite
                val displayTitle = metadataForSeries?.title?.takeIf { it != key } ?: item.title
                val displayPoster = item.poster ?: metadataForSeries?.posterUrl
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(SeriesPanel)
                        .border(1.dp, SeriesLine, RoundedCornerShape(22.dp))
                        .clickable { onOpenKey(key) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        displayPoster, displayTitle,
                        Modifier.width(56.dp).height(84.dp).clip(RoundedCornerShape(9.dp))
                            .background(Color(0xFF1A1A1D)), contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(displayTitle, fontWeight = FontWeight.SemiBold)
                        Text(
                            when {
                                nextEpisode != null -> "Siguiente: T${nextEpisode.season} · E${nextEpisode.episode}"
                                metadataForSeries != null && watchedCount > 0 -> "Al día"
                                isWatched -> "Serie marcada como vista"
                                isPending -> "En tu lista de pendientes"
                                metadataForSeries != null -> "Sin episodios emitidos"
                                else -> "En seguimiento"
                            },
                            color = SeriesMuted, fontSize = 12.sp
                        )
                        if (metadataForSeries != null && metadataForSeries.airedEpisodes > 0) {
                            val fraction = (watchedCount.toFloat() / metadataForSeries.airedEpisodes)
                                .coerceIn(0f, 1f)
                            androidx.compose.foundation.layout.Box(
                                Modifier.fillMaxWidth().height(5.dp)
                                    .background(SeriesLine, RoundedCornerShape(8.dp))
                            ) {
                                androidx.compose.foundation.layout.Box(
                                    Modifier.fillMaxWidth(fraction).height(5.dp)
                                        .background(SeriesAccent, RoundedCornerShape(8.dp))
                                )
                            }
                            Text(
                                "$watchedCount de ${metadataForSeries.airedEpisodes} episodios" +
                                    if (isFavorite) " · Favorita" else "",
                                color = SeriesMuted, fontSize = 11.sp
                            )
                        } else {
                            Text(
                                "$episodeCount episodios registrados" +
                                    if (isFavorite) " · Favorita" else "",
                                color = SeriesMuted, fontSize = 11.sp
                            )
                        }
                    }
                    if (nextEpisode != null) {
                        TextButton(
                            onClick = { selectedMarkKey = key; markDateError = null },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) { Text("Siguiente", fontSize = 11.sp) }
                    }
                    Text("›", color = SeriesMuted, fontSize = 23.sp)
                }
            }
        } else {
            Text("Calendario de series", fontWeight = FontWeight.Bold, fontSize = 19.sp)
            if (upcomingBusy) CircularProgressIndicator()
            if (upcomingError != null) Text(upcomingError, color = SeriesMuted)
            if (!upcomingBusy && upcoming.isEmpty() && upcomingError == null) {
                Text("No hay próximos episodios anunciados para tus series.", color = SeriesMuted)
            }
            upcoming.forEach { event ->
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(SeriesPanel)
                        .border(1.dp, SeriesLine, RoundedCornerShape(22.dp))
                        .clickable { onOpenKey(event.media.key) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        event.media.posterUrl, event.media.title,
                        Modifier.width(56.dp).height(84.dp).clip(RoundedCornerShape(9.dp))
                            .background(Color(0xFF1A1A1D)), contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(event.media.title, fontWeight = FontWeight.SemiBold)
                        Text(event.detail.ifBlank { event.label }, color = SeriesMuted, fontSize = 12.sp)
                        Text(event.date, color = SeriesMuted, fontSize = 11.sp)
                    }
                    Text("›", color = SeriesMuted, fontSize = 23.sp)
                }
            }
        }
    }

    selectedMarkKey?.let { key ->
        androidx.compose.runtime.key(key) {
            val markDatePicker = androidx.compose.material3.rememberDatePickerState(
                initialSelectedDateMillis = todayMillis
            )
            DatePickerDialog(
            onDismissRequest = { selectedMarkKey = null; markDateError = null },
            confirmButton = {
                TextButton(onClick = {
                    val millis = markDatePicker.selectedDateMillis ?: todayMillis
                    val selectedDate = java.time.Instant.ofEpochMilli(millis)
                        .atZone(java.time.ZoneOffset.UTC).toLocalDate()
                    if (selectedDate.isAfter(today)) {
                        markDateError = "No puedes registrar episodios en una fecha futura."
                    } else {
                        val next = metadata[key]?.let { summary ->
                            SeriesNextEpisode.find(
                                summary.seasons,
                                data.optJSONObject("eps")?.optJSONObject(key) ?: JSONObject(),
                                summary.lastAiredSeason,
                                summary.lastAiredEpisode
                            )
                        }
                        if (next == null) {
                            markDateError = "No quedan episodios emitidos pendientes de marcar."
                        } else {
                            onMarkNextEpisode(key, next.season, next.episode, selectedDate.toString(), metadata[key]?.totalEpisodes ?: 0)
                            selectedMarkKey = null
                            markDateError = null
                        }
                    }
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { selectedMarkKey = null; markDateError = null }) {
                    Text("Cancelar")
                }
            }
        ) {
            Column {
                androidx.compose.material3.MaterialTheme(
                    colorScheme = androidx.compose.material3.MaterialTheme.colorScheme.copy(
                        primary = SeriesAccent,
                        onPrimary = Color.White,
                        secondary = SeriesAccent,
                        onSecondary = Color.White
                    )
                ) {
                    DatePicker(state = markDatePicker)
                }
                markDateError?.let {
                    Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                }
            }
        }
        }
    }
}
