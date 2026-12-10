package io.github.pablocousep.reelog

import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import org.json.JSONObject
import androidx.compose.ui.graphics.Color

private val SeriesMuted = Color(0xFF9298A3)
private val SeriesPanel = Color(0xFF15171B)

@Composable
internal fun NativeSeriesTab(
    data: JSONObject,
    upcoming: List<NativeCalendarEvent>,
    upcomingBusy: Boolean,
    upcomingError: String?,
    onOpenKey: (String) -> Unit
) {
    var mode by remember { mutableStateOf("Siguiendo") }
    val sorted = remember(data.toString()) { SeriesLibraryProjection.entries(data) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Siguiendo", "Próximos episodios").forEach { tab ->
                FilterChip(selected = mode == tab, onClick = { mode = tab }, label = { Text(tab) })
            }
        }

        if (mode == "Siguiendo") {
            Text("Mis series · ${sorted.size}", fontWeight = FontWeight.Bold, fontSize = 19.sp)
            if (sorted.isEmpty()) {
                Text("Todavía no sigues ninguna serie. Añade una desde Explorar y aparecerá aquí.", color = SeriesMuted)
            }
            sorted.forEach { item ->
                val key = item.key
                val episodeCount = item.episodeCount
                val isPending = item.pending
                val isWatched = item.watched
                val isFavorite = item.favorite
                Row(
                    Modifier.fillMaxWidth().background(SeriesPanel, RoundedCornerShape(14.dp))
                        .clickable { onOpenKey(key) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        item.poster, null,
                        Modifier.width(54.dp).height(78.dp), contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(item.title, fontWeight = FontWeight.SemiBold)
                        Text(
                            when {
                                isWatched -> "Serie marcada como vista"
                                isPending -> "En tu lista de pendientes"
                                else -> "En seguimiento"
                            },
                            color = SeriesMuted, fontSize = 12.sp
                        )
                        Text(
                            "$episodeCount episodios registrados" +
                                if (isFavorite) " · Favorita" else "",
                            color = SeriesMuted, fontSize = 11.sp
                        )
                    }
                    Text("›", color = SeriesMuted, fontSize = 23.sp)
                }
            }
        } else {
            Text("Próximos episodios", fontWeight = FontWeight.Bold, fontSize = 19.sp)
            if (upcomingBusy) CircularProgressIndicator()
            if (upcomingError != null) Text(upcomingError, color = SeriesMuted)
            if (!upcomingBusy && upcoming.isEmpty() && upcomingError == null) {
                Text("No hay próximos episodios anunciados para tus series.", color = SeriesMuted)
            }
            upcoming.forEach { event ->
                Row(
                    Modifier.fillMaxWidth().background(SeriesPanel, RoundedCornerShape(14.dp))
                        .clickable { onOpenKey(event.media.key) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        event.media.posterUrl, event.media.title,
                        Modifier.width(54.dp).height(78.dp), contentScale = ContentScale.Crop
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
}
