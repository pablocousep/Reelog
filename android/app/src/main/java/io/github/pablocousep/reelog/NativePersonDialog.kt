package io.github.pablocousep.reelog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.pablocousep.reelog.data.MediaTitle
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class NativePersonCredit(
    val media: MediaTitle,
    val role: String
)

private fun parsePersonCredits(rows: JSONArray?, crew: Boolean): List<NativePersonCredit> {
    if (rows == null) return emptyList()
    val unique = linkedMapOf<String, NativePersonCredit>()
    for (index in 0 until rows.length()) {
        val row = rows.optJSONObject(index) ?: continue
        val mediaType = row.optString("media_type")
        val type = when (mediaType) {
            "movie" -> "movie"
            "tv" -> "tv"
            else -> continue
        }
        if (crew && row.optString("job") !in setOf("Director", "Creator") &&
            row.optString("department") != "Directing") continue
        val id = row.optInt("id")
        if (id <= 0) continue
        if (type == "tv") {
            val genres = row.optJSONArray("genre_ids") ?: JSONArray()
            if ((0 until genres.length()).any { genres.optInt(it) in setOf(10763, 10767) }) continue
        }
        val title = row.optString(if (type == "tv") "name" else "title")
            .ifBlank { row.optString(if (type == "tv") "original_name" else "original_title") }
        val poster = row.optString("poster_path").takeIf { it.isNotBlank() && it != "null" } ?: continue
        if (title.isBlank()) continue
        val media = MediaTitle(
            id = id,
            type = type,
            title = title,
            overview = row.optString("overview"),
            posterPath = poster,
            backdropPath = row.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" },
            releaseDate = row.optString(if (type == "tv") "first_air_date" else "release_date"),
            rating = row.optDouble("vote_average"),
            popularity = row.optDouble("popularity")
        )
        val role = if (crew) {
            row.optString("job").ifBlank { row.optString("department").ifBlank { "Equipo" } }
        } else row.optString("character").ifBlank { "Reparto" }
        if (!unique.containsKey(media.key)) unique[media.key] = NativePersonCredit(media, role)
    }
    return unique.values.sortedWith(
        compareByDescending<NativePersonCredit> { it.media.popularity }
            .thenByDescending { it.media.rating }
            .thenBy { it.media.title.lowercase() }
    ).take(30)
}

private fun displayPersonDate(value: String): String? =
    runCatching { LocalDate.parse(value).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale("es", "ES"))) }
        .getOrNull()

@Composable
internal fun NativePersonDialog(
    person: JSONObject?,
    loading: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onOpenMedia: (MediaTitle) -> Unit
) {
    if (person == null && !loading && error == null) return
    val personId = person?.optInt("id") ?: 0
    var section by remember(personId) {
        mutableStateOf(
            if (person?.optString("known_for_department") == "Directing") "Dirección"
            else "Interpretación"
        )
    }
    val combined = person?.optJSONObject("combined_credits")
    val acting = remember(person?.toString()) { parsePersonCredits(combined?.optJSONArray("cast"), crew = false) }
    val directing = remember(person?.toString()) {
        parsePersonCredits(combined?.optJSONArray("crew"), crew = true)
            .filter { it.role == "Director" || it.role == "Creator" || it.role == "Directing" }
    }
    val name = person?.optString("name").orEmpty()
    val biography = person?.optString("biography").orEmpty()
    val birthday = person?.optString("birthday").orEmpty()
    val deathday = person?.optString("deathday").orEmpty()
    val birth = displayPersonDate(birthday)
    val death = displayPersonDate(deathday)
    val age = runCatching {
        val start = LocalDate.parse(birthday)
        val end = if (deathday.isNotBlank()) LocalDate.parse(deathday) else LocalDate.now()
        Period.between(start, end).years.takeIf { it >= 0 }
    }.getOrNull()
    val currentCredits = when {
        section == "Dirección" && directing.isNotEmpty() -> directing
        acting.isNotEmpty() -> acting
        else -> directing
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(name.ifBlank { "Ficha de persona" }) },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 570.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                if (loading && person == null) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                if (error != null) Text(error, color = Color(0xFFFF8B80))
                if (person != null) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val profilePath = person.optString("profile_path")
                            .takeIf { it.isNotBlank() && it != "null" }
                        if (profilePath != null) {
                            AsyncImage(
                                model = "https://image.tmdb.org/t/p/w185$profilePath",
                                contentDescription = name,
                                modifier = Modifier.width(88.dp).height(104.dp),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                Modifier.width(88.dp).height(104.dp)
                                    .background(Color(0xFF252932), RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(name.take(1).ifBlank { "?" }, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val department = person.optString("known_for_department")
                            Text(
                                when (department) {
                                    "Acting" -> "Interpretación"
                                    "Directing" -> "Dirección"
                                    "Writing" -> "Guion"
                                    "Production" -> "Producción"
                                    else -> department
                                },
                                color = Color(0xFF9AA2AE), fontSize = 12.sp
                            )
                            if (birth != null) {
                                Text(
                                    buildString {
                                        append(birth)
                                        if (death != null) append(" – ").append(death)
                                        else if (age != null) append(" · ").append(age).append(" años")
                                    },
                                    color = Color(0xFF9AA2AE), fontSize = 12.sp
                                )
                            }
                            person.optString("place_of_birth").takeIf { it.isNotBlank() }?.let {
                                Text(it, color = Color(0xFF9AA2AE), fontSize = 11.sp)
                            }
                        }
                    }
                    if (biography.isNotBlank()) {
                        Text("Biografía", fontWeight = FontWeight.SemiBold)
                        Text(biography, color = Color(0xFFB8BEC8), fontSize = 13.sp, lineHeight = 19.sp)
                    }

                    if (acting.isNotEmpty() || directing.isNotEmpty()) {
                        Text("Filmografía", fontWeight = FontWeight.SemiBold)
                        if (acting.isNotEmpty() && directing.isNotEmpty()) {
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                listOf("Interpretación", "Dirección").forEach { tab ->
                                    FilterChip(
                                        selected = section == tab,
                                        onClick = { section = tab },
                                        label = { Text(tab) }
                                    )
                                }
                            }
                        } else {
                            Text(if (acting.isNotEmpty()) "Interpretación" else "Dirección",
                                color = Color(0xFF9AA2AE), fontSize = 12.sp)
                        }
                        currentCredits.forEach { credit ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable { onOpenMedia(credit.media) }
                                    .background(Color(0xFF15171B), RoundedCornerShape(11.dp))
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AsyncImage(
                                    model = credit.media.posterUrl,
                                    contentDescription = credit.media.title,
                                    modifier = Modifier.width(43.dp).height(64.dp),
                                    contentScale = ContentScale.Crop
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(credit.media.title, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                                    Text(credit.role, color = Color(0xFF9AA2AE), fontSize = 11.sp, maxLines = 2)
                                    val year = credit.media.releaseDate.take(4)
                                    if (year.length == 4) Text(year, color = Color(0xFF7F8793), fontSize = 10.sp)
                                }
                            }
                        }
                        if (currentCredits.isEmpty()) {
                            Text("No hay títulos disponibles en esta sección.", color = Color(0xFF9AA2AE), fontSize = 12.sp)
                        }
                    } else {
                        Text("No hay filmografía disponible.", color = Color(0xFF9AA2AE), fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}
