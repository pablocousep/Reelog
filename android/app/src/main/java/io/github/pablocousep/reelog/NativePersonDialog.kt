package io.github.pablocousep.reelog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.pablocousep.reelog.data.MediaTitle
import io.github.pablocousep.reelog.data.PersonFilmography
import org.json.JSONObject
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.util.Locale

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
    val acting = remember(person?.toString()) { PersonFilmography.acting(combined?.optJSONArray("cast")) }
    val directing = remember(person?.toString()) {
        PersonFilmography.directing(combined?.optJSONArray("crew"))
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
    val profilePath = person?.optString("profile_path")
        ?.takeIf { it.isNotBlank() && it != "null" }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        shape = RoundedCornerShape(28.dp),
        containerColor = Color(0xFF000000),
        tonalElevation = 0.dp,
        title = {
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF141414))
                    .border(1.dp, Color(0xFF2A2A2A), RoundedCornerShape(20.dp))
                    .padding(13.dp),
                horizontalArrangement = Arrangement.spacedBy(13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (profilePath != null) {
                    AsyncImage(
                        model = "https://image.tmdb.org/t/p/w185$profilePath",
                        contentDescription = name,
                        modifier = Modifier.width(78.dp).height(104.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1A1A1D)),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        Modifier.width(78.dp).height(104.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1F1F1F)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(name.take(1).ifBlank { "?" }, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        name.ifBlank { "Ficha de persona" },
                        fontSize = 22.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        when (person?.optString("known_for_department")) {
                            "Acting" -> "Interpretación"
                            "Directing" -> "Dirección"
                            "Writing" -> "Guion"
                            "Production" -> "Producción"
                            else -> person?.optString("known_for_department").orEmpty()
                        },
                        color = Color(0xFFFF453A),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (birth != null) {
                        Text(
                            buildString {
                                append(birth)
                                if (death != null) append(" – ").append(death)
                                else if (age != null) append(" · ").append(age).append(" años")
                            },
                            color = Color(0xFFA1A1A6),
                            fontSize = 11.sp,
                            lineHeight = 14.sp
                        )
                    }
                    person?.optString("place_of_birth")?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = Color(0xFF6E6E73), fontSize = 10.sp, maxLines = 2)
                    }
                }
            }
        },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                if (loading && person == null) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                if (error != null) Text(error, color = Color(0xFFFF8B80))
                if (person != null) {

                    if (biography.isNotBlank()) {
                        Text("Biografía", fontWeight = FontWeight.SemiBold)
                        Text(biography, color = Color(0xFFD1D1D6), fontSize = 13.sp, lineHeight = 19.sp)
                    }

                    if (acting.isNotEmpty() || directing.isNotEmpty()) {
                        Text("Filmografía", fontWeight = FontWeight.SemiBold)
                        if (acting.isNotEmpty() && directing.isNotEmpty()) {
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                listOf("Interpretación", "Dirección").forEach { tab ->
                                    NativeReelogFilterChip(
                                        selected = section == tab,
                                        onClick = { section = tab },
                                        label = { Text(tab) }
                                    )
                                }
                            }
                        } else {
                            Text(if (acting.isNotEmpty()) "Interpretación" else "Dirección",
                                color = Color(0xFFA1A1A6), fontSize = 12.sp)
                        }
                        currentCredits.forEach { credit ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable { onOpenMedia(credit.media) }
                                    .background(Color(0xFF141414), RoundedCornerShape(11.dp))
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
                                    Text(credit.role, color = Color(0xFFA1A1A6), fontSize = 11.sp, maxLines = 2)
                                    val year = credit.media.releaseDate.take(4)
                                    if (year.length == 4) Text(year, color = Color(0xFF6E6E73), fontSize = 10.sp)
                                }
                            }
                        }
                        if (currentCredits.isEmpty()) {
                            Text("No hay títulos disponibles en esta sección.", color = Color(0xFFA1A1A6), fontSize = 12.sp)
                        }
                    } else {
                        Text("No hay filmografía disponible.", color = Color(0xFFA1A1A6), fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}
