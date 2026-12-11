package io.github.pablocousep.reelog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BorderStroke
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import io.github.pablocousep.reelog.data.MediaTitle
import io.github.pablocousep.reelog.data.PersonFilmography
import org.json.JSONObject
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PersonBg = Color(0xFF000000)
private val PersonPanel = Color(0xFF141414)
private val PersonElevated = Color(0xFF1F1F1F)
private val PersonLine = Color(0xFF2A2A2A)
private val PersonMuted = Color(0xFFA1A1A6)
private val PersonFaint = Color(0xFF6E6E73)
private val PersonAccent = Color(0xFFFF453A)
private val PersonStar = Color(0xFFF5C518)

private fun displayPersonDate(value: String): String? =
    runCatching {
        LocalDate.parse(value).format(
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale("es", "ES"))
        )
    }.getOrNull()

@Composable
internal fun NativePersonDialog(
    data: JSONObject,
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
            else "Actuación"
        )
    }
    var biographyExpanded by remember(personId) { mutableStateOf(false) }

    val combined = person?.optJSONObject("combined_credits")
    val acting = remember(person?.toString()) {
        PersonFilmography.acting(combined?.optJSONArray("cast"))
    }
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
    val department = when (person?.optString("known_for_department")) {
        "Acting" -> "Interpretación"
        "Directing" -> "Dirección"
        "Writing" -> "Guion"
        "Production" -> "Producción"
        else -> person?.optString("known_for_department").orEmpty()
    }
    val currentCredits = when {
        section == "Dirección" && directing.isNotEmpty() -> directing
        acting.isNotEmpty() -> acting
        else -> directing
    }
    val profilePath = person?.optString("profile_path")
        ?.takeIf { it.isNotBlank() && it != "null" }
    val watchedRows = data.optJSONArray("watched") ?: org.json.JSONArray()
    val watched = (0 until watchedRows.length()).map { watchedRows.optString(it) }.toSet()
    val episodeProgress = data.optJSONObject("eps")
    val watchedCredits = currentCredits.count { credit ->
        credit.media.key in watched ||
            (episodeProgress?.optJSONObject(credit.media.key)?.length() ?: 0) > 0
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier.fillMaxSize().background(Color(0x99000000)),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp).fillMaxHeight(0.9f),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = Color(0xFF151515),
                border = BorderStroke(1.dp, PersonLine),
                tonalElevation = 0.dp
            ) {
                Column(Modifier.fillMaxSize()) {
                    Box(
                        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier.width(38.dp).height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(0xFF48484D))
                        )
                    }

                    Row(
                        Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (profilePath != null) {
                            AsyncImage(
                                model = "https://image.tmdb.org/t/p/w185$profilePath",
                                contentDescription = name,
                                modifier = Modifier.size(84.dp).clip(CircleShape)
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                    .background(Color(0xFF2A2A2D)),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                Modifier.size(84.dp).clip(CircleShape)
                                    .background(Color(0xFF2A2A2D))
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    name.take(1).ifBlank { "?" },
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = PersonMuted
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                name.ifBlank { "Ficha de persona" },
                                fontSize = 21.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                department,
                                color = PersonMuted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (birth != null) {
                                Text(
                                    buildString {
                                        append(birth)
                                        if (death != null) append(" – ").append(death)
                                        else if (age != null) append(" · ").append(age).append(" años")
                                    },
                                    color = PersonMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                            person?.optString("place_of_birth")?.takeIf { it.isNotBlank() }?.let {
                                Text(it, color = PersonFaint, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(38.dp).clip(CircleShape)
                                .background(PersonPanel),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("×", fontSize = 24.sp, lineHeight = 24.sp, color = Color.White)
                        }
                    }

                    Box(Modifier.fillMaxWidth().height(1.dp).background(PersonLine))

                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (loading && person == null) {
                            Box(
                                Modifier.fillMaxWidth().padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = PersonAccent)
                            }
                        }
                        if (error != null) {
                            Text(error, color = Color(0xFFFF8B80), fontSize = 13.sp)
                        }
                        if (person != null) {
                            if (biography.isNotBlank()) {
                                Text("Biografía", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                Text(
                                    biography,
                                    color = Color(0xFFD1D1D6),
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    maxLines = if (biographyExpanded) Int.MAX_VALUE else 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                                TextButton(
                                    onClick = { biographyExpanded = !biographyExpanded },
                                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        if (biographyExpanded) "Leer menos" else "Leer más",
                                        color = PersonMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            if (acting.isNotEmpty() || directing.isNotEmpty()) {
                                Text("Filmografía", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                if (acting.isNotEmpty() && directing.isNotEmpty()) {
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .clip(CircleShape)
                                            .background(PersonPanel)
                                            .border(1.dp, PersonLine, CircleShape)
                                            .padding(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        listOf("Actuación", "Dirección").forEach { tab ->
                                            Box(
                                                Modifier.weight(1f).clip(CircleShape)
                                                    .background(
                                                        if (section == tab) PersonElevated else Color.Transparent
                                                    )
                                                    .clickable { section = tab }
                                                    .padding(vertical = 10.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    tab,
                                                    color = if (section == tab) Color.White else PersonMuted,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }

                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${currentCredits.size} títulos",
                                        color = PersonMuted,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        "Has visto $watchedCredits",
                                        color = PersonMuted,
                                        fontSize = 12.sp
                                    )
                                }

                                if (currentCredits.isEmpty()) {
                                    Text(
                                        "No hay títulos disponibles en esta sección.",
                                        color = PersonMuted,
                                        fontSize = 12.sp
                                    )
                                } else {
                                    currentCredits.chunked(3).forEach { rowCredits ->
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            rowCredits.forEach { credit ->
                                                Column(
                                                    Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Box(
                                                        Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .background(PersonElevated)
                                                            .clickable { onOpenMedia(credit.media) }
                                                    ) {
                                                        AsyncImage(
                                                            model = credit.media.posterUrl,
                                                            contentDescription = credit.media.title,
                                                            modifier = Modifier.fillMaxSize(),
                                                            contentScale = ContentScale.Crop
                                                        )
                                                        if (credit.media.rating > 0.0) {
                                                            Row(
                                                                Modifier.align(Alignment.TopEnd).padding(6.dp)
                                                                    .clip(RoundedCornerShape(7.dp))
                                                                    .background(Color(0x9E000000))
                                                                    .padding(horizontal = 5.dp, vertical = 3.dp),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Text("★", color = PersonStar, fontSize = 9.sp)
                                                                Text(
                                                                    String.format(Locale.US, "%.1f", credit.media.rating),
                                                                    color = Color.White,
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.Bold
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Text(
                                                        credit.media.title,
                                                        color = Color.White,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.clickable { onOpenMedia(credit.media) }
                                                    )
                                                    Text(
                                                        credit.media.releaseDate.take(4).ifBlank { credit.role },
                                                        color = PersonFaint,
                                                        fontSize = 10.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            repeat(3 - rowCredits.size) { Spacer(Modifier.weight(1f)) }
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    "No hay filmografía disponible.",
                                    color = PersonMuted,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                    }
                }
            }
        }
    }
}
