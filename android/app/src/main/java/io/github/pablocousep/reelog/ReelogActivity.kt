package io.github.pablocousep.reelog

import android.os.Bundle
import android.content.Intent
import android.provider.OpenableColumns
import android.os.Build
import android.Manifest
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.CustomCredential
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import io.github.pablocousep.reelog.data.LibraryStore
import io.github.pablocousep.reelog.data.LibraryAnalytics
import io.github.pablocousep.reelog.data.YearSummary
import io.github.pablocousep.reelog.data.LibraryBackupExporter
import io.github.pablocousep.reelog.data.LibraryFilterEngine
import io.github.pablocousep.reelog.data.LibraryCsvExporter
import io.github.pablocousep.reelog.data.ProviderPreferences
import io.github.pablocousep.reelog.data.WatchProvider
import io.github.pablocousep.reelog.data.SupabaseClient
import io.github.pablocousep.reelog.data.TmdbRepository
import io.github.pablocousep.reelog.data.MediaTitle
import io.github.pablocousep.reelog.data.ExternalImportParser
import io.github.pablocousep.reelog.data.SocialRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import android.util.Base64


/** Compresses a chosen profile image into the small data URL accepted by public.profiles.photo. */
@Composable
private fun NativeDiaryEntryDialog(
    entry: org.json.JSONObject?,
    date: String,
    onDateChange: (String) -> Unit,
    note: String,
    onNoteChange: (String) -> Unit,
    rating: Int,
    onRatingChange: (Int) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    if (entry == null) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar visionado") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = date, onValueChange = { onDateChange(it.take(10)) },
                    modifier = Modifier.fillMaxWidth(), label = { Text("Fecha · AAAA-MM-DD") },
                    singleLine = true
                ,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
                Text("Valoración", fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    (1..5).forEach { score ->
                        TextButton(onClick = { onRatingChange(if (rating == score) 0 else score) }) {
                            Text(if (score <= rating) "★" else "☆", color = Color(0xFFF5C518), fontSize = 21.sp)
                        }
                    }
                }
                OutlinedTextField(
                    value = note, onValueChange = { onNoteChange(it.take(1000)) },
                    modifier = Modifier.fillMaxWidth(), label = { Text("Reseña") },
                    minLines = 2, maxLines = 4
                ,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = date.isNotBlank()) { Text("Guardar") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Eliminar visionado") }
                TextButton(onClick = onDismiss) { Text("Cerrar") }
            }
        }
    )
}

internal data class NativeCalendarEvent(
    val date: String,
    val media: MediaTitle,
    val label: String,
    val detail: String = ""
)

private fun tmdbSeriesEpisodeTotal(details: org.json.JSONObject?): Int {
    val seasons = details?.optJSONArray("seasons") ?: return 0
    var total = 0
    for (index in 0 until seasons.length()) {
        val season = seasons.optJSONObject(index) ?: continue
        if (season.optInt("season_number") > 0) {
            total += season.optInt("episode_count").coerceAtLeast(0)
        }
    }
    return total
}

private fun readAvatarDataUrl(context: android.content.Context, uri: android.net.Uri): String {
    val sourceSize = context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
    require(sourceSize in 1..(12L * 1024 * 1024)) { "La imagen supera el límite de 12 MB." }
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use {
        android.graphics.BitmapFactory.decodeStream(it, null, bounds)
    } ?: error("No se pudo leer la imagen.")
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "El archivo no contiene una imagen válida." }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
    val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = context.contentResolver.openInputStream(uri)?.use {
        android.graphics.BitmapFactory.decodeStream(it, null, options)
    } ?: error("No se pudo decodificar la imagen.")
    val maxSide = maxOf(decoded.width, decoded.height)
    val scale = minOf(1f, 512f / maxSide)
    val bitmap = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(
        decoded, (decoded.width * scale).toInt().coerceAtLeast(1),
        (decoded.height * scale).toInt().coerceAtLeast(1), true
    ) else decoded
    if (bitmap !== decoded) decoded.recycle()
    try {
        for (quality in listOf(88, 80, 72, 64, 56, 48)) {
            val output = java.io.ByteArrayOutputStream()
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, output)
            if (output.size() <= 105_000) {
                val encoded = android.util.Base64.encodeToString(output.toByteArray(), android.util.Base64.NO_WRAP)
                return "data:image/jpeg;base64,$encoded"
            }
        }
        error("No se pudo reducir la foto a menos de 105 KB.")
    } finally {
        bitmap.recycle()
    }
}

private fun readImportBytes(context: android.content.Context, uri: android.net.Uri): ByteArray {
    val maxBytes = 50L * 1024 * 1024
    val output = java.io.ByteArrayOutputStream()
    context.contentResolver.openInputStream(uri)?.use { input ->
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= maxBytes) { "El archivo supera el límite de 50 MB." }
            output.write(buffer, 0, count)
        }
    } ?: error("No se pudo leer el archivo.")
    return output.toByteArray()
}

private val Bg = Color(0xFF000000)
private val Panel = Color(0xFF141414)
private val PanelElevated = Color(0xFF1F1F1F)
private val Line = Color(0xFF2A2A2A)
private val Muted = Color(0xFFA1A1A6)
private val Faint = Color(0xFF6E6E73)
private val Accent = Color(0xFFFF453A)
private val AccentBlue = Color(0xFF0A84FF)
private val ReelogOutlinedFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    disabledTextColor = Muted,
    focusedContainerColor = Panel,
    unfocusedContainerColor = Panel,
    disabledContainerColor = Panel,
    cursorColor = Accent,
    errorCursorColor = Accent,
    focusedBorderColor = Color(0xFF48484D),
    unfocusedBorderColor = Line,
    disabledBorderColor = Line,
    errorBorderColor = Accent,
    focusedLabelColor = Muted,
    unfocusedLabelColor = Faint,
    disabledLabelColor = Faint,
    errorLabelColor = Accent
)
private const val GOOGLE_WEB_CLIENT_ID = "1769914864-mnt8ci2kav4kn3caqm81jo0t7tso7jr5.apps.googleusercontent.com"

class ReelogActivity : ComponentActivity() {
    private lateinit var supabase: SupabaseClient
    private lateinit var library: LibraryStore
    private lateinit var catalog: TmdbRepository
    private lateinit var social: SocialRepository
    private lateinit var updater: Updater
    private var updateState by mutableStateOf<org.json.JSONObject?>(null)
    private var deepLinkOpen by mutableStateOf<String?>(null)
    private var deepLinkSearch by mutableStateOf(false)
    private var passwordRecovery by mutableStateOf(false)
    private var recoveryMessage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supabase = SupabaseClient(this)
        library = LibraryStore(this, supabase)
        catalog = TmdbRepository()
        social = SocialRepository(supabase)
        deepLinkOpen = intent.getStringExtra("open")
        deepLinkSearch = intent.getStringExtra("search") != null
        handleAuthIntent(intent)
        updater = Updater(this, object : Updater.Listener {
            override fun onUpdateState(json: String) {
                runOnUiThread { updateState = runCatching { org.json.JSONObject(json) }.getOrNull() }
            }
        })
        if (intent.action == Updater.ACTION_STATUS) updater.onStatus(intent) else updater.check(false)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Bg,
                    surface = Panel,
                    surfaceVariant = PanelElevated,
                    surfaceContainerLowest = Bg,
                    surfaceContainerLow = Panel,
                    surfaceContainer = Panel,
                    surfaceContainerHigh = Panel,
                    surfaceContainerHighest = PanelElevated,
                    surfaceDim = Bg,
                    surfaceBright = PanelElevated,
                    surfaceTint = Color.Transparent,
                    primary = Color.White,
                    secondary = AccentBlue,
                    tertiary = Accent,
                    secondaryContainer = Color.White,
                    onSecondaryContainer = Color.Black,
                    primaryContainer = Accent,
                    onPrimaryContainer = Color.White,
                    onPrimary = Color.Black,
                    onTertiary = Color.White,
                    onBackground = Color.White,
                    onSurface = Color.White,
                    onSurfaceVariant = Muted,
                    outline = Line,
                    outlineVariant = Line,
                    error = Color(0xFFFF6961)
                ),
                shapes = Shapes(
                    extraSmall = RoundedCornerShape(8.dp),
                    small = RoundedCornerShape(22.dp),
                    medium = RoundedCornerShape(24.dp),
                    large = RoundedCornerShape(28.dp),
                    extraLarge = RoundedCornerShape(28.dp)
                )
            ) {
                ReelogRoot(supabase, library, catalog, social, updateState, { updater.check(true) }, { updater.install() },
                    deepLinkOpen, deepLinkSearch, { googleSignIn() }, passwordRecovery, recoveryMessage,
                    { passwordRecovery = false; recoveryMessage = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Updater.ACTION_STATUS) updater.onStatus(intent)
        handleAuthIntent(intent)
        intent.getStringExtra("open")?.let { deepLinkOpen = it }
        if (intent.getStringExtra("search") != null) deepLinkSearch = true
    }
    private fun handleAuthIntent(intent: Intent) {
        val link = io.github.pablocousep.reelog.data.RecoveryLink.parse(intent.dataString) ?: return
        // A recovery link may belong to a different account than the one currently cached.
        Notifier.clearAccountData(this)
        lifecycleScope.launch {
            try {
                supabase.restoreRecoverySession(link.accessToken, link.refreshToken, link.expiresAt)
                recoveryMessage = null
                passwordRecovery = true
            } catch (failure: Exception) {
                passwordRecovery = false
                recoveryMessage = failure.message ?: "El enlace ha caducado. Solicita uno nuevo."
            }
        }
    }

    private suspend fun googleSignIn(): SupabaseClient.Session {
        val rawNonce = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val nonce = Base64.encodeToString(rawNonce, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val digest = MessageDigest.getInstance("SHA-256").digest(nonce.toByteArray(Charsets.UTF_8))
        val hashedNonce = digest.joinToString("") { "%02x".format(it) }
        val option = GetGoogleIdOption.Builder().setFilterByAuthorizedAccounts(false)
            .setServerClientId(GOOGLE_WEB_CLIENT_ID).setNonce(hashedNonce)
            .setAutoSelectEnabled(false).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = CredentialManager.create(this).getCredential(this, request).credential
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            error("Google no devolvió una credencial válida.")
        }
        return supabase.signInWithGoogle(GoogleIdTokenCredential.createFrom(credential.data).idToken, nonce)
    }
}

@Composable
private fun ReelogRoot(
    supabase: SupabaseClient, library: LibraryStore, catalog: TmdbRepository,
    social: SocialRepository, updateState: org.json.JSONObject?, onCheckUpdate: () -> Unit, onInstallUpdate: () -> Unit,
    initialOpen: String?, initialSearch: Boolean, googleLogin: suspend () -> SupabaseClient.Session,
    passwordRecovery: Boolean, recoveryMessage: String?, onRecoveryComplete: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var session by remember { mutableStateOf(supabase.session()) }
    var data by remember { mutableStateOf(library.local()) }
    var loadedLibraryUserId by remember { mutableStateOf(session?.userId) }
    var activeCheckIn by remember(session?.userId) { mutableStateOf(library.activeCheckIn()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(passwordRecovery) {
        if (passwordRecovery) session = supabase.session()
    }

    LaunchedEffect(session?.userId) {
        val userId = session?.userId
        if (userId == null) {
            data = org.json.JSONObject()
            activeCheckIn = null
            loadedLibraryUserId = null
        } else {
            // Switch the visible cache before starting network sync. A new account must
            // never briefly render or publish the previous account's library.
            data = library.local()
            activeCheckIn = library.activeCheckIn()
            loadedLibraryUserId = userId
            busy = true
            try { data = library.sync(); message = null }
            catch (e: Exception) {
                message = e.message ?: "No se pudo sincronizar."
                if (supabase.session() == null) session = null
            }
            finally { busy = false }
        }
    }

    if (passwordRecovery && session != null) {
        NativePasswordRecoveryScreen(
            busy = busy,
            message = message ?: recoveryMessage,
            onSave = { password -> scope.launch {
                busy = true
                message = null
                try {
                    supabase.updatePassword(password)
                    message = "Contraseña actualizada correctamente."
                    onRecoveryComplete()
                } catch (e: Exception) {
                    message = e.message ?: "No se pudo actualizar la contraseña."
                } finally { busy = false }
            } },
            onCancel = {
                scope.launch {
                    Notifier.clearAccountData(context)
                    supabase.signOut()
                    session = null
                    onRecoveryComplete()
                }
            }
        )
    } else if (session == null) {
        NativeLoginScreen(busy, message ?: recoveryMessage,
            onLogin = { email, password -> scope.launch {
                busy = true; message = null
                try { session = supabase.signIn(email.trim(), password) }
                catch (e: Exception) { message = e.message ?: "No se pudo iniciar sesión." }
                finally { busy = false }
            } },
            onSignUp = { email, password -> scope.launch {
                busy = true; message = null
                try {
                    val result = supabase.signUp(email.trim(), password)
                    if (result.has("access_token")) session = supabase.session()
                    else message = "Cuenta creada. Revisa tu correo para confirmar el registro."
                } catch (e: Exception) { message = e.message ?: "No se pudo crear la cuenta." }
                finally { busy = false }
            } },
            onForgot = { email -> scope.launch {
                busy = true
                message = null
                try {
                    supabase.sendPasswordRecovery(email, "reelog://auth")
                    message = "Si existe una cuenta con ese correo, recibirás un enlace para cambiar la contraseña."
                } catch (e: Exception) {
                    message = e.message ?: "No se pudo enviar el enlace de recuperación."
                } finally { busy = false }
            } },
            onGoogle = { scope.launch {
                busy = true; message = null
                try { session = googleLogin() }
                catch (e: GetCredentialException) { message = e.message ?: "Se canceló el inicio de sesión." }
                catch (e: Exception) { message = e.message ?: "No se pudo iniciar con Google." }
                finally { busy = false }
            } }
        )
    } else {
        NativeMainScreen(session!!, loadedLibraryUserId, data, busy, activeCheckIn, message, catalog, social, updateState, onCheckUpdate, onInstallUpdate, initialOpen, initialSearch,
            onRefresh = { scope.launch {
                busy = true
                try { data = library.sync(); message = "Biblioteca sincronizada." }
                catch (e: Exception) { message = e.message }
                finally { busy = false }
            } },
            onSignOut = {
                scope.launch {
                    Notifier.clearAccountData(context)
                    supabase.signOut()
                    session = null
                    message = null
                }
            },
            onDeleteAccount = {
                scope.launch {
                    busy = true
                    message = null
                    try {
                        supabase.request("/rest/v1/rpc/delete_my_account", method = "POST", body = org.json.JSONObject())
                        library.clearCurrentAccountLocalData()
                        library.saveActiveCheckIn(null)
                        Notifier.clearAccountData(context)
                        supabase.signOut()
                        session = null
                        activeCheckIn = null
                        data = org.json.JSONObject()
                        message = null
                    } catch (e: Exception) {
                        message = e.message ?: "No se pudo eliminar la cuenta."
                    } finally {
                        busy = false
                    }
                }
            },
            onExportStatistics = { analytics ->
                scope.launch {
                    var bitmap: android.graphics.Bitmap? = null
                    try {
                        bitmap = withContext(Dispatchers.IO) { StatisticsExporter.render(analytics) }
                        val uri = withContext(Dispatchers.IO) {
                            TierListExporter.saveToGallery(context, bitmap!!, "estadisticas")
                        }
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(share, "Compartir estadísticas"))
                        message = "Estadísticas guardadas en Imágenes/Reelog."
                    } catch (e: Exception) {
                        message = e.message ?: "No se pudieron exportar las estadísticas."
                    } finally {
                        bitmap?.recycle()
                    }
                }
            },
            onExportDiaryImage = { month ->
                scope.launch {
                    var bitmap: android.graphics.Bitmap? = null
                    try {
                        bitmap = withContext(Dispatchers.IO) { DiaryImageExporter.render(data, month) }
                        val uri = withContext(Dispatchers.IO) {
                            TierListExporter.saveToGallery(context, bitmap!!, "diario-$month")
                        }
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(share, "Compartir diario del mes"))
                        message = "Diario guardado en Imágenes/Reelog."
                    } catch (e: Exception) {
                        message = e.message ?: "No se pudo exportar el diario."
                    } finally {
                        bitmap?.recycle()
                    }
                }
            },
            onSaveActiveCheckIn = { current ->
                library.saveActiveCheckIn(current)
                activeCheckIn = current?.let { org.json.JSONObject(it.toString()) }
            },
            onLibraryAction = { media, collection, enabled ->
                library.setMembership(media, collection, enabled)
                data = library.local()
                scope.launch {
                    busy = true
                    try { data = library.sync(); message = "Biblioteca sincronizada." }
                    catch (e: Exception) { message = "Guardado localmente; se sincronizará más tarde." }
                    finally { busy = false }
                }
            },
            onRate = { media, rating ->
                library.setRating(media, rating)
                data = library.local()
                scope.launch {
                    try { data = library.sync() }
                    catch (_: Exception) { message = "Valoración guardada localmente; se sincronizará más tarde." }
                }
            },
            onDiaryNote = { key, note ->
                library.setDiaryNote(key, note)
                data = library.local()
                scope.launch { try { data = library.sync() } catch (_: Exception) { message = "Nota guardada localmente." } }
            },
            onDiaryDate = { key, date ->
                try {
                    library.setWatchedDate(key, date)
                    data = library.local()
                    scope.launch { try { data = library.sync(); message = "Fecha actualizada." } catch (_: Exception) { message = "Fecha guardada localmente." } }
                } catch (e: Exception) { message = e.message ?: "Fecha no válida." }
            },
            onAddDiaryEntry = { key, date, note ->
                try {
                    val rating = library.local().optJSONObject("ratings")?.optInt(key) ?: 0
                    library.addDiaryEntry(key, date, note, rating.coerceIn(0, 5))
                    data = library.local()
                    scope.launch { try { data = library.sync(); message = "Visionado añadido al diario." }
                        catch (_: Exception) { message = "Visionado guardado localmente." } }
                } catch (e: Exception) { message = e.message ?: "No se pudo añadir el visionado." }
            },
            onUpdateDiaryEntry = { id, date, note, rating ->
                try {
                    library.updateDiaryEntry(id, date, note, rating)
                    data = library.local()
                    scope.launch { try { data = library.sync(); message = "Visionado actualizado." }
                        catch (_: Exception) { message = "Visionado actualizado localmente." } }
                } catch (e: Exception) { message = e.message ?: "No se pudo actualizar el visionado." }
            },
            onDeleteDiaryEntry = { id ->
                try {
                    library.deleteDiaryEntry(id)
                    data = library.local()
                    scope.launch { try { data = library.sync(); message = "Visionado eliminado." }
                        catch (_: Exception) { message = "Visionado eliminado localmente." } }
                } catch (e: Exception) { message = e.message ?: "No se pudo eliminar el visionado." }
            },
            onEpisode = { key, season, episode, watched, watchedDate, totalEpisodes ->
                library.setEpisodeWatched(key, season, episode, watched, watchedDate, totalEpisodes)
                data = library.local()
                scope.launch { try { data = library.sync() } catch (_: Exception) { message = "Progreso guardado localmente." } }
            },
            onSetEpisodeVote = { key, season, episode, rating, mvp ->
                library.setEpisodeVote(key, season, episode, rating, mvp)
                data = library.local()
                scope.launch { try { data = library.sync() } catch (_: Exception) { message = "Valoración guardada localmente." } }
            },
            onCreateList = { name ->
                try {
                    library.createList(name)
                    data = library.local()
                    scope.launch { try { data = library.sync() } catch (_: Exception) { message = "Lista guardada localmente." } }
                } catch (e: Exception) { message = e.message }
            },
            onCreateTierList = { name ->
                try {
                    library.createList(name, tierList = true)
                    data = library.local()
                    scope.launch { try { data = library.sync() } catch (_: Exception) { message = "Tier list guardada localmente." } }
                } catch (e: Exception) { message = e.message }
            },
            onSetTier = { listId, key, tier ->
                try {
                    library.setTier(listId, key, tier)
                    data = library.local()
                    scope.launch { try { data = library.sync() } catch (_: Exception) { message = "Clasificación guardada localmente." } }
                } catch (e: Exception) { message = e.message }
            },
            onMoveListItem = { listId, key, delta ->
                try {
                    library.moveListItem(listId, key, delta)
                    data = library.local()
                    scope.launch { try { data = library.sync() } catch (_: Exception) { message = "Orden guardado localmente." } }
                } catch (e: Exception) { message = e.message }
            },
            onSetPreference = { key, value ->
                try {
                    library.setPreference(key, value)
                    data = library.local()
                    scope.launch { try { data = library.sync() } catch (_: Exception) { message = "Preferencia guardada localmente." } }
                } catch (e: Exception) { message = e.message }
            },
            onSetPreferredProviders = { ids ->
                try {
                    library.setPreferredProviders(ids)
                    data = library.local()
                    scope.launch { try { data = library.sync() }
                        catch (_: Exception) { message = "Plataformas guardadas localmente." } }
                } catch (e: Exception) { message = e.message }
            },
            onSetHomeBlocks = { blocks ->
                try {
                    library.setHomeBlocks(blocks)
                    data = library.local()
                    scope.launch { try { data = library.sync() }
                        catch (_: Exception) { message = "Personalización guardada localmente." } }
                } catch (e: Exception) { message = e.message }
            },
            onExportTierList = { listId ->
                scope.launch {
                    try {
                        val snapshot = library.local()
                        val lists = snapshot.optJSONArray("lists") ?: org.json.JSONArray()
                        val target = (0 until lists.length()).mapNotNull { lists.optJSONObject(it) }
                            .firstOrNull { it.optString("id") == listId && it.optString("kind") == "tier" }
                            ?: error("No se encontró la tier list.")
                        val bitmap = withContext(Dispatchers.IO) {
                            TierListExporter.render(target, snapshot.optJSONObject("items") ?: org.json.JSONObject())
                        }
                        val uri = withContext(Dispatchers.IO) {
                            TierListExporter.saveToGallery(context, bitmap, target.optString("name"))
                        }
                        bitmap.recycle()
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(share, "Compartir tier list"))
                        message = "PNG guardado en Imágenes/Reelog."
                    } catch (e: Exception) {
                        message = e.message ?: "No se pudo exportar la tier list."
                    }
                }
            },
            onAddToList = { listId, media ->
                try {
                    library.addToList(listId, media)
                    data = library.local()
                    scope.launch { try { data = library.sync() } catch (_: Exception) { message = "Título añadido localmente." } }
                } catch (e: Exception) { message = e.message }
            },
            onDeleteList = { listId ->
                library.deleteList(listId)
                data = library.local()
                scope.launch { try { data = library.sync() } catch (_: Exception) { message = "Lista eliminada localmente." } }
            },
            onImportBackup = { raw, fileName ->
                scope.launch {
                    busy = true
                    try {
                        val root = runCatching { org.json.JSONObject(raw) }.getOrNull()
                        if (root?.optString("app") == "reelog" || root?.optString("app") == "cinevault") {
                            library.importBackup(raw)
                            message = "Copia de Reelog importada."
                        } else {
                            val records = if (root?.optString("app") == "reelog-external-import") ExternalImportParser.decode(raw)
                                else ExternalImportParser.parse(fileName, raw)
                            val groups = records.groupBy { listOf(it.tmdbId ?: 0, it.type.orEmpty(), it.title.trim().lowercase(), it.year ?: 0).joinToString("|") }
                            var imported = 0
                            var unresolved = 0
                            for (group in groups.values) {
                                val first = group.first()
                                val media = if (first.tmdbId != null) {
                                    val kind = if (first.type == "tv") "t" else "m"
                                    catalog.byKey(kind + first.tmdbId)
                                } else {
                                    val matches = catalog.search(first.title)
                                    val normalized = first.title.lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "")
                                    matches.firstOrNull { candidate ->
                                        val candidateName = candidate.title.lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "")
                                        candidateName == normalized && (first.type == null || candidate.type == first.type) &&
                                            (first.year == null || candidate.releaseDate.take(4).toIntOrNull() == first.year)
                                    }
                                }
                                if (media == null) { unresolved++; continue }
                                group.forEach { library.applyImported(media, it) }
                                imported++
                            }
                            message = imported.toString() + " títulos importados" + if (unresolved > 0) " · " + unresolved + " sin coincidencia." else "."
                        }
                        data = library.sync()
                        message = (message ?: "Importación completada.") + " Biblioteca sincronizada."
                    } catch (e: Exception) { message = e.message ?: "No se pudo importar el archivo." }
                    finally { busy = false }
                }
            },
            onExportBackup = { library.exportBackup() },
            onRememberMetadata = { key, details ->
                val before = library.local().toString()
                library.rememberMetadata(key, details)
                val updated = library.local()
                data = updated
                if (updated.toString() != before) {
                    // Runtime/genre enrichment is part of the shared library snapshot,
                    // not a device-only statistics cache.
                    scope.launch {
                        try { data = library.sync() }
                        catch (_: Exception) { data = library.local() }
                    }
                }
            }
        )
    }
}

@Composable
private fun NativeLoginScreen(
    busy: Boolean, message: String?, onLogin: (String, String) -> Unit,
    onSignUp: (String, String) -> Unit, onForgot: (String) -> Unit, onGoogle: () -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var createAccount by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = Bg) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.fillMaxWidth().widthIn(max = 420.dp)
                    .padding(horizontal = 26.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center
            ) {
                Spacer(Modifier.height(42.dp))
                Text(
                    "reelog",
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1.5).sp,
                    color = Color.White
                )
                Box(
                    Modifier.padding(top = 10.dp).width(34.dp).height(4.dp)
                        .background(Accent, RoundedCornerShape(4.dp))
                )
                Spacer(Modifier.height(8.dp))
                Text("Tu universo de películas y series", color = Muted, fontSize = 14.sp)
                Spacer(Modifier.height(52.dp))
                Text(
                    if (createAccount) "Crea tu cuenta" else "Bienvenido de nuevo",
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                )
                Spacer(Modifier.height(7.dp))
                Text(
                    "Entra para tener tu biblioteca sincronizada.",
                    color = Muted,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(24.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Correo electrónico") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Accent,
                        focusedContainerColor = Color(0xFF161616),
                        unfocusedContainerColor = Color(0xFF161616),
                        focusedBorderColor = Color.White.copy(alpha = 0.24f),
                        unfocusedBorderColor = Line,
                        focusedLabelColor = Muted,
                        unfocusedLabelColor = Muted
                    )
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Contraseña") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Accent,
                        focusedContainerColor = Color(0xFF161616),
                        unfocusedContainerColor = Color(0xFF161616),
                        focusedBorderColor = Color.White.copy(alpha = 0.24f),
                        unfocusedBorderColor = Line,
                        focusedLabelColor = Muted,
                        unfocusedLabelColor = Muted
                    )
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = {
                        if (createAccount) onSignUp(email, password) else onLogin(email, password)
                    },
                    enabled = !busy && email.contains("@") && password.length >= 6,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black,
                        disabledContainerColor = Color.White.copy(alpha = 0.35f),
                        disabledContentColor = Color.Black.copy(alpha = 0.55f)
                    )
                ) {
                    Text(
                        if (busy) "Conectando…"
                        else if (createAccount) "Crear cuenta"
                        else "Iniciar sesión",
                        fontWeight = FontWeight.Bold
                    )
                }
                if (!createAccount) {
                    TextButton(
                        onClick = { onForgot(email.trim()) },
                        enabled = !busy && email.contains("@"),
                        modifier = Modifier.align(Alignment.End)
                    ) { Text("¿Has olvidado la contraseña?") }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onGoogle,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Text("Continuar con Google")
                }
                TextButton(
                    onClick = { createAccount = !createAccount },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        if (createAccount) "Ya tengo una cuenta" else "Crear una cuenta",
                        color = Muted
                    )
                }
                if (message != null) {
                    Text(message, color = Color(0xFFFF8B80), fontSize = 13.sp)
                }
                Spacer(Modifier.height(42.dp))
            }
        }
    }
}

@Composable
private fun NativeStatisticsTab(
    data: org.json.JSONObject,
    onBack: () -> Unit,
    onExportImage: (LibraryAnalytics) -> Unit
) {
    val analytics = remember(data.toString()) { LibraryAnalytics.from(data) }
    val years = remember(data.toString()) { YearSummary.availableYears(data) }
    var showYear by remember { mutableStateOf(false) }
    var selectedYear by remember(years) {
        mutableIntStateOf(years.firstOrNull() ?: java.time.LocalDate.now().year)
    }
    val yearSummary = remember(data.toString(), selectedYear) { YearSummary.from(data, selectedYear) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var yearExportNotice by remember { mutableStateOf<String?>(null) }
    val monthLabels = listOf("Ene", "Feb", "Mar", "Abr", "May", "Jun", "Jul", "Ago", "Sep", "Oct", "Nov", "Dic")

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(if (showYear) "Tu año en Reelog" else "Resumen de tu actividad", color = Muted)
            TextButton(onClick = { if (showYear) showYear = false else onBack() }) {
                Text(if (showYear) "Volver a estadísticas" else "Volver")
            }
        }

        if (showYear) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                years.forEach { year ->
                    NativeReelogFilterChip(
                        selected = selectedYear == year,
                        onClick = { selectedYear = year; yearExportNotice = null },
                        label = { Text(year.toString()) }
                    )
                }
            }
            Text("${selectedYear} delante de la pantalla", fontSize = 21.sp, fontWeight = FontWeight.Bold)
            OutlinedButton(
                onClick = {
                    scope.launch {
                        var bitmap: android.graphics.Bitmap? = null
                        try {
                            bitmap = withContext(Dispatchers.IO) { YearSummaryExporter.render(yearSummary) }
                            val uri = withContext(Dispatchers.IO) {
                                TierListExporter.saveToGallery(context, bitmap!!, "reelog-${yearSummary.year}")
                            }
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "image/png"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(share, "Compartir tu año en Reelog"))
                            yearExportNotice = "Imagen guardada en Imágenes/Reelog."
                        } catch (e: Exception) {
                            yearExportNotice = e.message ?: "No se pudo crear la imagen del resumen anual."
                        } finally {
                            bitmap?.recycle()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Crear imagen para compartir") }
            yearExportNotice?.let { Text(it, color = Muted, fontSize = 12.sp) }

            if (yearSummary.movieEntries == 0 && yearSummary.episodes == 0) {
                Text(
                    "Aún no hay visionados registrados en ${yearSummary.year}. Marca películas o episodios como vistos y aquí aparecerá tu resumen.",
                    color = Muted, lineHeight = 21.sp
                )
            } else {
                val metrics = listOf(
                    "Películas vistas" to yearSummary.movieEntries,
                    "Películas distintas" to yearSummary.uniqueMovies,
                    "Episodios" to yearSummary.episodes,
                    "Series" to yearSummary.seriesCount,
                    "Re-visionados" to yearSummary.rewatches
                )
                metrics.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { (label, value) ->
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(14.dp)
                            ) {
                                Text(value.toString(), fontSize = 25.sp, fontWeight = FontWeight.Bold)
                                Text(label, color = Muted, fontSize = 12.sp)
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }

                if (yearSummary.totalMinutes != null) {
                    val hours = yearSummary.totalMinutes / 60
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(14.dp)) {
                        Text("${hours} horas", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Text("Calculadas con las duraciones guardadas en tu biblioteca.", color = Muted, fontSize = 12.sp)
                    }
                } else {
                    Text("No mostramos horas estimadas porque faltan duraciones guardadas para algunos títulos.", color = Muted, fontSize = 11.sp)
                }

                if (yearSummary.topSeries.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Tu serie del año", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        yearSummary.topSeries.forEachIndexed { index, item ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                AsyncImage(
                                    model = item.poster, contentDescription = item.title,
                                    modifier = Modifier.width(42.dp).height(62.dp),
                                    contentScale = ContentScale.Crop
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(if (index == 0) item.title else "${index + 1}. ${item.title}",
                                        fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Medium)
                                    Text("${item.episodes} episodios", color = Muted, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                if (yearSummary.bestMovies.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Lo que más te gustó", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        yearSummary.bestMovies.forEach { item ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                AsyncImage(
                                    model = item.poster, contentDescription = item.title,
                                    modifier = Modifier.width(42.dp).height(62.dp),
                                    contentScale = ContentScale.Crop
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(item.title, fontWeight = FontWeight.Medium)
                                    Text("★".repeat(item.rating), color = Color(0xFFF5C518), fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }

                if (yearSummary.topGenres.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(14.dp)) {
                        Text("Tus géneros", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        Text(yearSummary.topGenres.joinToString(" · "), color = Muted)
                    }
                }

                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("Tu actividad por meses", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                    val maxMonthly = maxOf(1, yearSummary.monthly.maxOrNull() ?: 0)
                    yearSummary.monthly.forEachIndexed { index, count ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(monthLabels[index], color = Muted, fontSize = 11.sp, modifier = Modifier.width(34.dp))
                            Box(Modifier.weight(1f).height(9.dp).background(Bg, RoundedCornerShape(8.dp))) {
                                Box(
                                    Modifier.fillMaxWidth(count.toFloat() / maxMonthly).fillMaxHeight()
                                        .background(Accent, RoundedCornerShape(8.dp))
                                )
                            }
                            Text(count.toString(), fontSize = 11.sp, modifier = Modifier.width(24.dp))
                        }
                    }
                }

                yearSummary.firstMovie?.let { first ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(14.dp)) {
                        Text("La primera película del año", color = Muted, fontSize = 12.sp)
                        Text(first.title, fontWeight = FontWeight.SemiBold)
                        yearSummary.lastMovie?.takeIf { it.key != first.key || it.date != first.date }?.let { last ->
                            Spacer(Modifier.height(7.dp))
                            Text("La última película del año", color = Muted, fontSize = 12.sp)
                            Text(last.title, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else {
            OutlinedButton(onClick = { showYear = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Tu año en Reelog")
            }
            OutlinedButton(onClick = { onExportImage(analytics) }, modifier = Modifier.fillMaxWidth()) {
                Text("Exportar estadísticas como PNG")
            }
            val metricRows = listOf(
                listOf("Películas vistas" to analytics.moviesWatched, "Series vistas" to analytics.seriesWatched),
                listOf("Pendientes" to analytics.watchlist, "Favoritos" to analytics.favorites),
                listOf("Episodios vistos" to analytics.episodesWatched, "Días activos" to analytics.activeDays)
            )
            metricRows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (label, value) ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(14.dp)) {
                            Text(value.toString(), fontSize = 25.sp, fontWeight = FontWeight.Bold)
                            Text(label, color = Muted, fontSize = 12.sp)
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Valoraciones", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                val averageLabel = analytics.averageRating?.let {
                    "Media: " + String.format(java.util.Locale.getDefault(), "%.1f", it) +
                        " / 5 · " + analytics.ratedTitles + " títulos"
                } ?: "Todavía no has valorado ningún título."
                Text(averageLabel, color = Muted, fontSize = 13.sp)
                for (score in 5 downTo 1) {
                    val count = analytics.ratingDistribution[score] ?: 0
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("$score ★", color = Color(0xFFF5C518), modifier = Modifier.width(42.dp))
                        Box(Modifier.weight(1f).height(8.dp).background(Bg, RoundedCornerShape(8.dp))) {
                            val fraction = if (analytics.ratedTitles == 0) 0f else count.toFloat() / analytics.ratedTitles
                            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(Accent, RoundedCornerShape(8.dp)))
                        }
                        Text(count.toString(), color = Muted, modifier = Modifier.width(28.dp))
                    }
                }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Actividad de los últimos 12 meses", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                val maxMonthly = maxOf(1, analytics.monthly.maxOfOrNull { it.count } ?: 0)
                analytics.monthly.forEach { month ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(month.label, color = Muted, fontSize = 11.sp, modifier = Modifier.width(62.dp))
                        Box(Modifier.weight(1f).height(9.dp).background(Bg, RoundedCornerShape(8.dp))) {
                            Box(Modifier.fillMaxWidth(month.count.toFloat() / maxMonthly).fillMaxHeight()
                                .background(Accent, RoundedCornerShape(8.dp)))
                        }
                        Text(month.count.toString(), fontSize = 11.sp, modifier = Modifier.width(24.dp))
                    }
                }
            }
            Text(analytics.totalWatched.toString() + " títulos marcados como vistos · " +
                analytics.diaryEntries + " registros en el diario.", color = Muted, fontSize = 12.sp)
            Text("Las horas de reproducción y los géneros no se estiman: solo aparecerán cuando esos metadatos estén guardados en la biblioteca.",
                color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun NativeCalendarTab(
    data: org.json.JSONObject,
    calendarMonth: java.time.YearMonth,
    onCalendarMonthChange: (java.time.YearMonth) -> Unit,
    selectedCalendarDay: String?,
    onSelectedCalendarDayChange: (String?) -> Unit,
    calendarMode: String,
    onCalendarModeChange: (String) -> Unit,
    calendarEventsBusy: Boolean,
    calendarEventsError: String?,
    calendarSeriesEvents: List<NativeCalendarEvent>,
    calendarMovieEvents: List<NativeCalendarEvent>,
    onOpenKey: (String) -> Unit,
    onOpenMedia: (MediaTitle) -> Unit,
    onExportMonthImage: (java.time.YearMonth) -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Diario", "Series", "Películas").forEach { mode ->
                NativeReelogFilterChip(selected = calendarMode == mode, onClick = {
                    onCalendarModeChange(mode)
                }, label = { Text(mode) })
            }
        }
        if (calendarMode == "Diario") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { onCalendarMonthChange(calendarMonth.minusMonths(1)); onSelectedCalendarDayChange(null) }) { Text("‹") }
            Text(calendarMonth.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale("es", "ES")).replaceFirstChar { it.uppercase() } + " " + calendarMonth.year,
                fontWeight = FontWeight.Bold, fontSize = 18.sp)
            TextButton(onClick = { onCalendarMonthChange(calendarMonth.plusMonths(1)); onSelectedCalendarDayChange(null) }) { Text("›") }
        }
        val diary = data.optJSONArray("diary") ?: org.json.JSONArray()
        val allMonthEntries = (0 until diary.length()).mapNotNull { diary.optJSONObject(it) }
            .filter { it.optString("d").take(7) == calendarMonth.toString() }
        val activeDays = allMonthEntries.map { it.optString("d").take(10) }.filter { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }.toSet()
        if (allMonthEntries.isNotEmpty()) {
            OutlinedButton(onClick = { onExportMonthImage(calendarMonth) }, modifier = Modifier.fillMaxWidth()) {
                Text("Exportar los visionados del mes como PNG")
            }
        }
        val firstOffset = calendarMonth.atDay(1).dayOfWeek.value - 1
        val totalCells = ((firstOffset + calendarMonth.lengthOfMonth() + 6) / 7) * 7
        val cells = (0 until totalCells).map { index ->
            val day = index - firstOffset + 1
            if (day in 1..calendarMonth.lengthOfMonth()) calendarMonth.atDay(day) else null
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            listOf("L", "M", "X", "J", "V", "S", "D").forEach { label ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(label, color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                week.forEach { date ->
                    val dateKey = date?.toString()
                    val isSelected = dateKey != null && dateKey == selectedCalendarDay
                    val hasEntries = dateKey != null && dateKey in activeDays
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).padding(2.dp)
                            .background(if (isSelected) Accent.copy(alpha = 0.28f) else if (hasEntries) Accent.copy(alpha = 0.13f) else Panel, RoundedCornerShape(10.dp))
                            .clickable(enabled = date != null) { onSelectedCalendarDayChange(if (isSelected) null else dateKey) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (date != null) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(date.dayOfMonth.toString(), color = Color.White, fontWeight = if (isSelected || hasEntries) FontWeight.Bold else FontWeight.Normal, fontSize = 13.sp)
                            Box(Modifier.size(4.dp).background(if (hasEntries) Accent else Color.Transparent, RoundedCornerShape(50)))
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if (selectedCalendarDay == null) "Todos los visionados del mes" else "Visionados del $selectedCalendarDay", color = Muted, fontSize = 13.sp)
            TextButton(onClick = { onSelectedCalendarDayChange(null) }) { Text("Ver mes") }
        }
        val entries = allMonthEntries.filter { selectedCalendarDay == null || it.optString("d").take(10) == selectedCalendarDay }
            .sortedByDescending { it.optString("d") }
        val watched = data.optJSONArray("watched") ?: org.json.JSONArray()
        val days = activeDays.size
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Visionados" to entries.size, "Días activos" to days, "Total vistas" to watched.length()).forEach { (label, value) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(12.dp)) {
                    Text(value.toString(), fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    Text(label, color = Muted, fontSize = 11.sp)
                }
            }
        }
        if (entries.isEmpty()) Text(if (selectedCalendarDay == null) "No hay visionados registrados este mes." else "No hay visionados en este día.", color = Muted)
        entries.forEach { entry ->
            val item = data.optJSONObject("items")?.optJSONObject(entry.optString("k"))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp))
                .clickable { onOpenKey(entry.optString("k")) }
                .padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(item?.optString("poster")?.takeIf { it.isNotBlank() }, null, Modifier.width(48.dp).height(70.dp), contentScale = ContentScale.Crop)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(item?.optString("title").orEmpty().ifBlank { "Título" }, fontWeight = FontWeight.SemiBold)
                    Text(entry.optString("d"), color = Muted, fontSize = 12.sp)
                    if (entry.optString("note").isNotBlank()) Text(entry.optString("note"), color = Muted, fontSize = 12.sp, maxLines = 2)
                }
                if (entry.optInt("r") > 0) Text("★ ${entry.optInt("r")}", color = Color(0xFFF5C518))
            }
        }
        } else {
            if (calendarEventsBusy) CircularProgressIndicator(color = Accent)
            calendarEventsError?.let { Text(it, color = Color(0xFFFF8B80)) }
            val events = if (calendarMode == "Series") calendarSeriesEvents else calendarMovieEvents
            val emptyText = if (calendarMode == "Series") "No hay episodios o estrenos próximos para las series de tu biblioteca."
                else "No hay estrenos próximos para tus pendientes o el catálogo."
            if (!calendarEventsBusy && events.isEmpty() && calendarEventsError == null)
                Text(emptyText, color = Muted)
            events.forEach { event ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp))
                    .clickable { onOpenMedia(event.media) }
                    .padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(event.media.posterUrl, event.media.title,
                        Modifier.width(52.dp).height(76.dp), contentScale = ContentScale.Crop)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(event.media.title, fontWeight = FontWeight.SemiBold)
                        Text(event.label, color = Accent, fontSize = 11.sp)
                        if (event.detail.isNotBlank()) Text(event.detail, color = Muted, fontSize = 12.sp)
                        Text(event.date, color = Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun NativeLibraryTab(
    data: org.json.JSONObject,
    counts: List<Pair<String, Int>>,
    onShowListDialog: () -> Unit,
    selectedListId: String?,
    onSelectList: (String?) -> Unit,
    libraryFilter: String,
    onLibraryFilterChange: (String) -> Unit,
    libraryQuery: String,
    onLibraryQueryChange: (String) -> Unit,
    librarySort: String,
    onLibrarySortChange: (String) -> Unit,
    libraryMediaType: String,
    onLibraryMediaTypeChange: (String) -> Unit,
    libraryRatingMode: String,
    onLibraryRatingModeChange: (String) -> Unit,
    libraryMinRating: Int,
    onLibraryMinRatingChange: (Int) -> Unit,
    onDeleteList: (String) -> Unit,
    onSetTier: (String, String, String) -> Unit,
    onMoveListItem: (String, String, Int) -> Unit,
    onExportTierList: (String) -> Unit,
    onOpenKey: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedForExport by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectionMode by remember { mutableStateOf(false) }
    var pendingExportKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var exportNotice by remember { mutableStateOf<String?>(null) }
    val selectedBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val json = LibraryBackupExporter.selectedBackup(data, pendingExportKeys)
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    ?: error("No se pudo escribir la exportación seleccionada.")
                exportNotice = "Copia parcial exportada correctamente."
            } catch (e: Exception) {
                exportNotice = e.message ?: "No se pudo exportar la selección."
            }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Tu colección personal", color = Muted)
        OutlinedButton(onClick = onShowListDialog, modifier = Modifier.fillMaxWidth()) { Text("＋ Nueva lista") }
        val customLists = data.optJSONArray("lists") ?: org.json.JSONArray()
        for (i in 0 until customLists.length()) {
            val list = customLists.optJSONObject(i) ?: continue
            val count = list.optJSONArray("items")?.length() ?: 0
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp))
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    Modifier.weight(1f).clickable { onSelectList(list.optString("id")) },
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(list.optString("name"), fontWeight = FontWeight.SemiBold)
                    Text(
                        (if (list.optString("kind") == "tier") "Tier list" else "Lista") +
                            " · $count títulos · Abrir",
                        color = Muted,
                        fontSize = 12.sp
                    )
                }
                TextButton(
                    onClick = {
                        onDeleteList(list.optString("id"))
                        if (selectedListId == list.optString("id")) onSelectList(null)
                    }
                ) { Text("Eliminar", color = Accent) }
            }
        }
        selectedListId?.let { listId ->
            val activeList = (0 until customLists.length()).mapNotNull { customLists.optJSONObject(it) }
                .firstOrNull { it.optString("id") == listId }
            if (activeList != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(activeList.optString("name"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    TextButton(onClick = { onSelectList(null) }) { Text("Cerrar") }
                }
                if (activeList.optString("kind") == "tier") {
                    OutlinedButton(onClick = { onExportTierList(listId) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Exportar tier list como PNG")
                    }
                }
                val listItems = activeList.optJSONArray("items") ?: org.json.JSONArray()
                for (i in 0 until listItems.length()) {
                    val key = listItems.optString(i)
                    val item = data.optJSONObject("items")?.optJSONObject(key) ?: continue
                    val isTierList = activeList.optString("kind") == "tier"
                    val assignedTier = activeList.optJSONObject("tiers")?.optString(key).orEmpty()
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp))
                        .padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(item.optString("poster").takeIf { it.isNotBlank() }, null,
                            Modifier.width(44.dp).height(64.dp).clickable {
                                onOpenKey(key)
                            }, contentScale = ContentScale.Crop)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.optString("title"), fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    onOpenKey(key)
                                })
                            if (isTierList) {
                                Row(Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    listOf("S", "A", "B", "C", "D", "—").forEach { tier ->
                                        val tierValue = if (tier == "—") "" else tier
                                        NativeReelogFilterChip(selected = assignedTier == tierValue,
                                            onClick = { onSetTier(listId, key, tierValue) },
                                            label = { Text(tier, fontSize = 10.sp) })
                                    }
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.pointerInput(listId, key) {
                                var dragDistance = 0f
                                detectDragGestures(
                                    onDragStart = { dragDistance = 0f },
                                    onDragEnd = { dragDistance = 0f },
                                    onDragCancel = { dragDistance = 0f }
                                ) { change, amount ->
                                    change.consume()
                                    dragDistance += amount.y
                                    if (dragDistance <= -36f) {
                                        onMoveListItem(listId, key, -1)
                                        dragDistance = 0f
                                    } else if (dragDistance >= 36f) {
                                        onMoveListItem(listId, key, 1)
                                        dragDistance = 0f
                                    }
                                }
                            },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("↕", color = Muted, fontSize = 13.sp)
                            TextButton(onClick = { onMoveListItem(listId, key, -1) },
                                enabled = i > 0) { Text("↑") }
                            TextButton(onClick = { onMoveListItem(listId, key, 1) },
                                enabled = i < listItems.length() - 1) { Text("↓") }
                        }
                    }
                }
            }
        }
        counts.chunked(3).forEach { group ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                group.forEach { (label, count) ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                            .background(Panel).border(1.dp, Line, RoundedCornerShape(20.dp))
                            .padding(horizontal = 8.dp, vertical = 13.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            count.toString(),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            label,
                            fontSize = 10.sp,
                            color = Muted,
                            maxLines = 1
                        )
                    }
                }
                repeat(3 - group.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Todo", "Pendientes", "Vistas", "Favoritos").forEach { filter ->
                NativeReelogFilterChip(selected = libraryFilter == filter, onClick = { onLibraryFilterChange(filter) }, label = { Text(filter) })
            }
        }
        OutlinedTextField(
            value = libraryQuery,
            onValueChange = onLibraryQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Buscar en tu biblioteca") },
            leadingIcon = { Text("⌕") }
        ,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Añadidos", "Título", "Valoración", "Visionado").forEach { sort ->
                NativeReelogFilterChip(selected = librarySort == sort, onClick = { onLibrarySortChange(sort) }, label = { Text(sort) })
            }
        }
        Text("Tipo de contenido", color = Muted, fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Todo", "Películas", "Series").forEach { type ->
                NativeReelogFilterChip(selected = libraryMediaType == type,
                    onClick = { onLibraryMediaTypeChange(type) }, label = { Text(type) })
            }
        }
        Text("Valoración personal", color = Muted, fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Todas", "Valoradas", "Sin valorar").forEach { mode ->
                NativeReelogFilterChip(selected = libraryRatingMode == mode,
                    onClick = { onLibraryRatingModeChange(mode) }, label = { Text(mode) })
            }
        }
        if (libraryRatingMode == "Valoradas") {
            Text("Nota mínima: $libraryMinRating/5", color = Muted, fontSize = 12.sp)
            Slider(
                value = libraryMinRating.toFloat(),
                onValueChange = { onLibraryMinRatingChange(it.toInt()) },
                valueRange = 1f..5f,
                steps = 3,
                colors = SliderDefaults.colors(
                    thumbColor = Accent,
                    activeTrackColor = Accent,
                    inactiveTrackColor = Line,
                    activeTickColor = Accent,
                    inactiveTickColor = Line
                )
            )
        }
        val sortedKeys = LibraryFilterEngine.keys(
            data = data,
            status = libraryFilter,
            query = libraryQuery,
            mediaType = libraryMediaType,
            ratingMode = libraryRatingMode,
            minRating = libraryMinRating,
            sort = librarySort
        )
        if (selectionMode) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Seleccionados: ${selectedForExport.size}", color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        selectedForExport = if (
                            sortedKeys.isNotEmpty() && sortedKeys.all { it in selectedForExport }
                        ) selectedForExport - sortedKeys.toSet()
                        else selectedForExport + sortedKeys
                    }, enabled = sortedKeys.isNotEmpty()) {
                        Text("Seleccionar visibles")
                    }
                    TextButton(onClick = {
                        selectedForExport = emptySet()
                        selectionMode = false
                    }) { Text("Cancelar") }
                }
            }
            OutlinedButton(
                onClick = {
                    pendingExportKeys = selectedForExport
                    selectedBackupLauncher.launch("reelog-seleccion.json")
                },
                enabled = selectedForExport.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Exportar selección como copia JSON") }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${sortedKeys.size} títulos", color = Muted, fontSize = 12.sp)
                TextButton(onClick = {
                    selectionMode = true
                    selectedForExport = emptySet()
                }) { Text("Seleccionar") }
            }
        }
        exportNotice?.let { Text(it, color = Muted, fontSize = 12.sp) }
        val watchedRows = data.optJSONArray("watched") ?: org.json.JSONArray()
        val watchedKeys = (0 until watchedRows.length()).map { watchedRows.optString(it) }.toSet()
        val favoriteRows = data.optJSONArray("favorites") ?: org.json.JSONArray()
        val favoriteKeys = (0 until favoriteRows.length()).map { favoriteRows.optString(it) }.toSet()
        if (sortedKeys.isEmpty()) Text(
            if (libraryQuery.isBlank()) "No hay títulos en esta sección todavía." else "No hay resultados para «$libraryQuery».",
            color = Muted
        )
        NativePosterKeyGrid(
            keys = sortedKeys,
            data = data,
            onOpenKey = onOpenKey,
            selectedKeys = selectedForExport,
            onSelectionChange = if (selectionMode) {
                { key, checked ->
                    selectedForExport = if (checked) selectedForExport + key else selectedForExport - key
                }
            } else null
        ) { key, _ ->
            val status = when {
                key in watchedKeys -> "Vista"
                key in favoriteKeys -> "Favorito"
                else -> "Pendiente"
            }
            val rating = data.optJSONObject("ratings")?.optInt(key) ?: 0
            if (rating > 0) "$status · ★ $rating/5" else status
        }
    }
}

@Composable
internal fun NativeReelogFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit
) {
    val fill = if (selected) Color.White else Panel
    val foreground = if (selected) Color.Black else Color.White
    val chipTextStyle = LocalTextStyle.current.copy(
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold
    )
    Surface(
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick),
        shape = CircleShape,
        color = fill,
        contentColor = foreground,
        border = BorderStroke(1.dp, if (selected) Color.White else Line),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Box(Modifier.padding(horizontal = 13.dp, vertical = 7.dp)) {
            CompositionLocalProvider(
                LocalContentColor provides foreground,
                LocalTextStyle provides chipTextStyle
            ) {
                label()
            }
        }
    }
}

@Composable
private fun NativeReelogIcon(
    name: String,
    tint: Color = Color.White,
    modifier: Modifier = Modifier.size(24.dp)
) {
    Canvas(modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        fun p(x: Float, y: Float) = Offset(x * sx, y * sy)
        val stroke = 1.9f * ((sx + sy) / 2f)
        when (name) {
            "user" -> {
                drawCircle(tint, 4.2f * sx, p(12f, 7.6f))
                val shoulders = Path().apply {
                    moveTo(3f * sx, 21.5f * sy)
                    cubicTo(3f * sx, 16.7f * sy, 6.6f * sx, 14f * sy, 12f * sx, 14f * sy)
                    cubicTo(17.4f * sx, 14f * sy, 21f * sx, 16.7f * sy, 21f * sx, 21.5f * sy)
                    close()
                }
                drawPath(shoulders, tint)
            }
            "search" -> {
                drawCircle(
                    tint,
                    radius = 6.4f * sx,
                    center = p(10.3f, 10.3f),
                    style = Stroke(stroke)
                )
                drawLine(tint, p(15.1f, 15.1f), p(21f, 21f),
                    strokeWidth = stroke, cap = StrokeCap.Round)
            }
            "filters" -> {
                listOf(6f, 12f, 18f).forEachIndexed { index, y ->
                    drawLine(tint, p(3f, y), p(21f, y),
                        strokeWidth = stroke, cap = StrokeCap.Round)
                    val x = listOf(9f, 15f, 7f)[index]
                    drawCircle(Color(0xFF141414), 3f * sx, p(x, y))
                    drawCircle(tint, 3f * sx, p(x, y), style = Stroke(stroke))
                }
            }
            "chart" -> {
                val baseline = 20f
                drawLine(tint, p(3f, baseline), p(21f, baseline),
                    strokeWidth = stroke, cap = StrokeCap.Round)
                listOf(
                    Triple(5f, 13f, 4f),
                    Triple(11f, 8f, 4f),
                    Triple(17f, 4f, 4f)
                ).forEach { (x, top, width) ->
                    drawRoundRect(
                        color = tint,
                        topLeft = p(x, top),
                        size = Size(width * sx, (baseline - top) * sy),
                        cornerRadius = CornerRadius(1.2f * sx, 1.2f * sy)
                    )
                }
            }
            "settings" -> {
                drawCircle(tint, 7.3f * sx, p(12f, 12f), style = Stroke(stroke))
                drawCircle(tint, 2.7f * sx, p(12f, 12f), style = Stroke(stroke))
                for (i in 0 until 8) {
                    val angle = Math.toRadians(i * 45.0)
                    val x1 = 8.6f * kotlin.math.cos(angle).toFloat()
                    val y1 = 8.6f * kotlin.math.sin(angle).toFloat()
                    val x2 = 10.4f * kotlin.math.cos(angle).toFloat()
                    val y2 = 10.4f * kotlin.math.sin(angle).toFloat()
                    drawLine(tint, p(12f + x1, 12f + y1), p(12f + x2, 12f + y2),
                        strokeWidth = 2.1f * sx, cap = StrokeCap.Round)
                }
            }
            "home" -> {
                val roof = Path().apply {
                    moveTo(2.3f * sx, 11.2f * sy)
                    lineTo(12f * sx, 3.1f * sy)
                    lineTo(21.7f * sx, 11.2f * sy)
                    lineTo(19.2f * sx, 13.1f * sy)
                    lineTo(12f * sx, 7.1f * sy)
                    lineTo(4.8f * sx, 13.1f * sy)
                    close()
                }
                drawPath(roof, tint)
                drawRoundRect(
                    tint,
                    topLeft = p(5.2f, 11.2f),
                    size = Size(13.6f * sx, 10.3f * sy),
                    cornerRadius = CornerRadius(1.2f * sx, 1.2f * sy)
                )
                drawRoundRect(
                    Color(0xFF141414),
                    topLeft = p(10.1f, 15.7f),
                    size = Size(3.8f * sx, 5.8f * sy),
                    cornerRadius = CornerRadius(1.4f * sx, 1.4f * sy)
                )
            }
            "series" -> {
                drawRoundRect(
                    tint,
                    topLeft = p(2f, 3.8f),
                    size = Size(20f * sx, 13.6f * sy),
                    cornerRadius = CornerRadius(2.6f * sx, 2.6f * sy)
                )
                drawRoundRect(
                    tint,
                    topLeft = p(7f, 19.3f),
                    size = Size(10f * sx, 2.1f * sy),
                    cornerRadius = CornerRadius(1f * sx, 1f * sy)
                )
            }
            "movies" -> {
                drawRoundRect(
                    tint,
                    topLeft = p(3f, 11.4f),
                    size = Size(18f * sx, 9.2f * sy),
                    cornerRadius = CornerRadius(1.8f * sx, 1.8f * sy)
                )
                val slate = Path().apply {
                    moveTo(2.5f * sx, 8.7f * sy)
                    lineTo(19.3f * sx, 4.2f * sy)
                    lineTo(20.2f * sx, 7.5f * sy)
                    lineTo(3.4f * sx, 12f * sy)
                    close()
                }
                drawPath(slate, tint)
            }
            "activity" -> {
                drawCircle(tint, 3.7f * sx, p(9f, 7.8f))
                drawCircle(tint, 3f * sx, p(17.2f, 8.6f))
                val mainPerson = Path().apply {
                    moveTo(2.3f * sx, 20.2f * sy)
                    cubicTo(
                        2.3f * sx, 16.5f * sy,
                        5.3f * sx, 14.5f * sy,
                        9f * sx, 14.5f * sy
                    )
                    cubicTo(
                        12.7f * sx, 14.5f * sy,
                        15.7f * sx, 16.5f * sy,
                        15.7f * sx, 20.2f * sy
                    )
                    close()
                }
                val secondPerson = Path().apply {
                    moveTo(15.8f * sx, 14.3f * sy)
                    cubicTo(
                        18.8f * sx, 14.6f * sy,
                        21.2f * sx, 17.1f * sy,
                        21.2f * sx, 20.2f * sy
                    )
                    lineTo(17.6f * sx, 20.2f * sy)
                    cubicTo(
                        17.4f * sx, 17.8f * sy,
                        16.8f * sx, 16f * sy,
                        15.8f * sx, 14.3f * sy
                    )
                    close()
                }
                drawPath(mainPerson, tint)
                drawPath(secondPerson, tint)
            }
            "library" -> {
                drawRoundRect(
                    tint, topLeft = p(3.2f, 8.6f),
                    size = Size(17.6f * sx, 12.4f * sy),
                    cornerRadius = CornerRadius(3f * sx, 3f * sy)
                )
                drawRoundRect(
                    tint, topLeft = p(5.4f, 5f),
                    size = Size(13.2f * sx, 2.1f * sy),
                    cornerRadius = CornerRadius(1f * sx, 1f * sy)
                )
                drawRoundRect(
                    tint, topLeft = p(7.6f, 1.8f),
                    size = Size(8.8f * sx, 2.1f * sy),
                    cornerRadius = CornerRadius(1f * sx, 1f * sy)
                )
            }
            "heart" -> {
                val heart = Path().apply {
                    moveTo(12f * sx, 21f * sy)
                    cubicTo(10f * sx, 19.2f * sy, 3f * sx, 14f * sy, 3f * sx, 8.7f * sy)
                    cubicTo(3f * sx, 3.2f * sy, 9.2f * sx, 1.4f * sy, 12f * sx, 6.2f * sy)
                    cubicTo(14.8f * sx, 1.4f * sy, 21f * sx, 3.2f * sy, 21f * sx, 8.7f * sy)
                    cubicTo(21f * sx, 14f * sy, 14f * sx, 19.2f * sy, 12f * sx, 21f * sy)
                    close()
                }
                drawPath(heart, tint)
            }
            "bookmark" -> {
                val bookmark = Path().apply {
                    moveTo(6f * sx, 3f * sy)
                    lineTo(18f * sx, 3f * sy)
                    lineTo(18f * sx, 21f * sy)
                    lineTo(12f * sx, 16.8f * sy)
                    lineTo(6f * sx, 21f * sy)
                    close()
                }
                drawPath(bookmark, tint, style = Stroke(stroke))
            }
            "list" -> {
                listOf(6f, 12f, 18f).forEach { y ->
                    drawCircle(tint, 1.3f * sx, p(4.5f, y))
                    drawLine(tint, p(9f, y), p(20f, y), strokeWidth = stroke, cap = StrokeCap.Round)
                }
            }
            "star" -> {
                val star = Path()
                for (i in 0 until 10) {
                    val angle = Math.toRadians(-90.0 + i * 36.0)
                    val radius = if (i % 2 == 0) 10f else 4.3f
                    val point = p(12f + kotlin.math.cos(angle).toFloat() * radius,
                        12f + kotlin.math.sin(angle).toFloat() * radius)
                    if (i == 0) star.moveTo(point.x, point.y) else star.lineTo(point.x, point.y)
                }
                star.close()
                drawPath(star, tint)
            }
            "check" -> {
                drawLine(tint, p(4f, 12.5f), p(9.5f, 18f), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(tint, p(9.5f, 18f), p(20f, 6f), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            "play" -> {
                val triangle = Path().apply {
                    moveTo(6f * sx, 3f * sy)
                    lineTo(20f * sx, 12f * sy)
                    lineTo(6f * sx, 21f * sy)
                    close()
                }
                drawPath(triangle, tint)
            }
            "profile" -> {
                drawCircle(tint, 7.4f * sx, p(20f, 15.4f))
                val body = Path().apply {
                    moveTo(3.2f * sx, 40f * sy)
                    cubicTo(3.2f * sx, 33.6f * sy, 10.7f * sx, 27f * sy, 20f * sx, 27f * sy)
                    cubicTo(29.3f * sx, 27f * sy, 36.8f * sx, 33.6f * sy, 36.8f * sx, 40f * sy)
                    close()
                }
                drawPath(body, tint)
            }
        }
    }
}

@Composable
private fun NativeMediaQuickAction(
    modifier: Modifier = Modifier,
    icon: String,
    label: String,
    selected: Boolean = false,
    selectedTint: Color = Color.White,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        TextButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(58.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.13f), CircleShape),
            contentPadding = PaddingValues(0.dp)
        ) {
            NativeReelogIcon(
                icon,
                if (selected) selectedTint else Color.White,
                Modifier.size(24.dp)
            )
        }
        Text(
            label,
            color = if (selected) Color.White else Color(0xFFC7C7CC),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun reelogPosterModel(url: String?): Any? {
    val context = LocalContext.current
    return remember(url) {
        url?.takeIf { it.isNotBlank() }?.let {
            ImageRequest.Builder(context).data(it).crossfade(450).build()
        }
    }
}

@Composable
private fun NativePosterRatingBadge(rating: Double, modifier: Modifier = Modifier) {
    if (rating <= 0.0) return
    Row(
        modifier
            .clip(RoundedCornerShape(7.dp))
            .background(Color(0x9E000000))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text("★", color = Color(0xFFF5C518), fontSize = 10.sp, lineHeight = 12.sp)
        Text(
            String.format(java.util.Locale.US, "%.1f", rating),
            color = Color.White,
            fontSize = 11.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun NativePosterRail(
    title: String,
    items: List<MediaTitle>,
    onOpenMedia: (MediaTitle) -> Unit
) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            title,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.25).sp,
            modifier = Modifier
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            items.take(12).forEach { media ->
                Column(
                    Modifier.width(112.dp).clickable { onOpenMedia(media) },
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                            .shadow(7.dp, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .background(PanelElevated)
                    ) {
                        AsyncImage(
                            model = reelogPosterModel(media.posterUrl),
                            contentDescription = media.title,
                            modifier = Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop
                        )
                        NativePosterRatingBadge(
                            media.rating,
                            Modifier.align(Alignment.TopEnd).padding(7.dp)
                        )
                    }
                    Text(
                        media.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        media.releaseDate.take(4).ifBlank {
                            if (media.type == "tv") "Serie" else "Película"
                        },
                        fontSize = 11.5.sp,
                        color = Faint,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun NativeJsonPosterRail(
    title: String,
    keys: List<String>,
    data: org.json.JSONObject,
    onOpenKey: (String) -> Unit,
    supportingText: (String, org.json.JSONObject) -> String
) {
    if (keys.isEmpty()) return
    val items = data.optJSONObject("items")
    val validKeys = keys.filter { items?.optJSONObject(it) != null }
    if (validKeys.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            title,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.25).sp,
            modifier = Modifier
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            validKeys.take(12).forEach { key ->
                val item = items?.optJSONObject(key) ?: return@forEach
                Column(
                    Modifier.width(112.dp).clickable { onOpenKey(key) },
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                            .shadow(7.dp, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .background(PanelElevated)
                    ) {
                        AsyncImage(
                            model = reelogPosterModel(item.optString("poster").takeIf { it.isNotBlank() }),
                            contentDescription = item.optString("title"),
                            modifier = Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop
                        )
                        NativePosterRatingBadge(
                            item.optDouble("rating"),
                            Modifier.align(Alignment.TopEnd).padding(7.dp)
                        )
                    }
                    Text(
                        item.optString("title").ifBlank { "Título" },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        supportingText(key, item),
                        fontSize = 11.sp,
                        color = Muted,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun NativeHomeDashboard(
    data: org.json.JSONObject,
    titles: List<MediaTitle>,
    homeBlocks: List<Pair<String, Boolean>>,
    homeMovies: List<MediaTitle>,
    homeSeries: List<MediaTitle>,
    recommendations: org.json.JSONArray?,
    onOpenMedia: (MediaTitle) -> Unit,
    onOpenKey: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        homeBlocks.filter { it.second }.forEach { block ->
            when (block.first) {
                "hero" -> titles.firstOrNull()?.let { media ->
                    Box(
                        Modifier.fillMaxWidth()
                            .aspectRatio(16f / 10f)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable { onOpenMedia(media) }
                    ) {
                        AsyncImage(
                            model = reelogPosterModel(media.backdropUrl ?: media.posterUrl),
                            contentDescription = media.title,
                            modifier = Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            Modifier.matchParentSize().background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.42f to Color.Black.copy(alpha = 0.22f),
                                    1f to Color.Black.copy(alpha = 0.94f)
                                )
                            )
                        )
                        Column(
                            Modifier.align(Alignment.BottomStart).padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "DESTACADO DE LA SEMANA",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.1.sp
                            )
                            Text(
                                media.title,
                                fontSize = 24.sp,
                                lineHeight = 27.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2
                            )
                            Text(
                                (if (media.type == "tv") "Serie" else "Película") +
                                    "  ·  ★ " + String.format(java.util.Locale.US, "%.1f", media.rating),
                                color = Color.White.copy(alpha = 0.86f),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
                "cont" -> {
                    val eps = data.optJSONObject("eps")
                    val keys = eps?.keys()?.asSequence()?.toList().orEmpty()
                        .filter { eps?.optJSONObject(it)?.length()?.let { count -> count > 0 } == true }
                    NativeJsonPosterRail(
                        title = "Continuar viendo",
                        keys = keys,
                        data = data,
                        onOpenKey = onOpenKey
                    ) { key, _ -> "${eps?.optJSONObject(key)?.length() ?: 0} episodios" }
                }
                "wl" -> {
                    val watchlist = data.optJSONArray("watchlist") ?: org.json.JSONArray()
                    val keys = (0 until watchlist.length()).map { watchlist.optString(it) }.asReversed()
                    NativeJsonPosterRail(
                        title = "Pendiente de ver",
                        keys = keys,
                        data = data,
                        onOpenKey = onOpenKey
                    ) { key, _ -> if (key.startsWith("t")) "Serie" else "Película" }
                }
                "rec" -> {
                    val recs = recommendations
                    if (recs != null && recs.length() > 0) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Recomendaciones para ti",
                                fontWeight = FontWeight.Bold,
                                fontSize = 21.sp,
                                modifier = Modifier
                            )
                            Row(
                                Modifier.fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(end = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(11.dp)
                            ) {
                                for (i in 0 until minOf(recs.length(), 8)) {
                                    val rec = recs.optJSONObject(i) ?: continue
                                    val item = rec.optJSONObject("item")
                                    val title = item?.optString("title").orEmpty()
                                        .ifBlank { "Título recomendado" }
                                    val poster = item?.optString("poster")
                                        ?.takeIf { it.isNotBlank() }
                                    val key = rec.optString("k")
                                    Column(
                                        Modifier.width(112.dp)
                                            .clickable {
                                                if (key.matches(Regex("[mt]\\d+"))) onOpenKey(key)
                                            },
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            Modifier.fillMaxWidth()
                                                .aspectRatio(2f / 3f)
                                                .shadow(7.dp, RoundedCornerShape(12.dp))
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(PanelElevated)
                                        ) {
                                            if (poster != null) {
                                                AsyncImage(
                                                    model = reelogPosterModel(poster),
                                                    contentDescription = title,
                                                    modifier = Modifier.matchParentSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                            } else {
                                                Box(
                                                    Modifier.fillMaxSize().padding(10.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        title,
                                                        color = Color.White.copy(alpha = 0.9f),
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 13.sp,
                                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            title,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val note = rec.optString("note")
                                        if (note.isNotBlank()) {
                                            Text(
                                                note,
                                                color = Muted,
                                                fontSize = 11.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        } else {
                                            Text(
                                                item?.optString("type").orEmpty().ifBlank { "Recomendación" },
                                                color = Faint,
                                                fontSize = 11.5.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                "trend" -> NativePosterRail("Tendencias", titles.drop(1), onOpenMedia)
                "movies" -> NativePosterRail("Películas populares", homeMovies, onOpenMedia)
                "series" -> NativePosterRail("Series que arrasan", homeSeries, onOpenMedia)
            }
        }

    }
}

private fun isSupportedProfilePhoto(photo: String): Boolean =
    photo.isBlank() ||
        Regex("^data:image/(jpeg|png|webp);base64,[A-Za-z0-9+/=]+$").matches(photo) ||
        Regex("^https://[a-z0-9-]+\\.googleusercontent\\.com/").containsMatchIn(photo)

@Composable
private fun NativeMoviesTab(
    data: org.json.JSONObject,
    upcoming: List<NativeCalendarEvent>,
    upcomingBusy: Boolean,
    upcomingError: String?,
    onOpenKey: (String) -> Unit
) {
    var mode by remember { mutableStateOf("Mis películas") }
    val watchlist = data.optJSONArray("watchlist") ?: org.json.JSONArray()
    val watched = data.optJSONArray("watched") ?: org.json.JSONArray()
    val watchedAt = data.optJSONObject("watchedAt") ?: org.json.JSONObject()
    fun movieKeys(source: org.json.JSONArray): List<String> =
        (0 until source.length()).map { source.optString(it) }
            .filter { it.startsWith("m") }.distinct()
    val pending = movieKeys(watchlist).asReversed()
    val seen = movieKeys(watched).sortedByDescending { watchedAt.optString(it) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(PanelElevated)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Mis películas", "Calendario").forEach { tab ->
                val selected = mode == tab
                Box(
                    Modifier.weight(1f).height(38.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) Color.White else Color.Transparent)
                        .clickable { mode = tab },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        tab,
                        color = if (selected) Color.Black else Muted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (mode == "Mis películas") {
            if (pending.isNotEmpty()) {
                Text(
                    "Pendiente de ver · ${pending.size}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    modifier = Modifier
                )
                NativePosterKeyGrid(
                    keys = pending,
                    data = data,
                    onOpenKey = onOpenKey
                ) { key, item -> item.optString("year").ifBlank { "Pendiente" } }
            } else {
                Text(
                    "No tienes películas pendientes.",
                    color = Muted,
                    modifier = Modifier
                )
            }

            if (seen.isNotEmpty()) {
                Text(
                    "Vistas recientemente · ${seen.size}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    modifier = Modifier
                )
                NativePosterKeyGrid(
                    keys = seen.take(60),
                    data = data,
                    onOpenKey = onOpenKey
                ) { key, _ -> watchedAt.optString(key).ifBlank { "Vista" } }
            } else {
                Text(
                    "Todavía no has marcado películas como vistas.",
                    color = Muted,
                    modifier = Modifier
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Próximos estrenos de cine",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    modifier = Modifier
                )
                if (upcomingBusy) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Accent)
                    }
                }
                upcomingError?.let {
                    Text(it, color = Muted, modifier = Modifier)
                }
                if (!upcomingBusy && upcoming.isEmpty() && upcomingError == null) {
                    Text(
                        "No hay estrenos próximos disponibles.",
                        color = Muted,
                        modifier = Modifier
                    )
                }
                upcoming.forEach { event ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { onOpenKey(event.media.key) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            event.media.posterUrl,
                            event.media.title,
                            Modifier.width(72.dp).height(104.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(PanelElevated),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(Modifier.width(13.dp))
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(event.media.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(event.label, color = Muted, fontSize = 12.sp)
                            Text(event.date, color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text("›", color = Muted, fontSize = 25.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun NativePosterKeyGrid(
    keys: List<String>,
    data: org.json.JSONObject,
    onOpenKey: (String) -> Unit,
    selectedKeys: Set<String> = emptySet(),
    onSelectionChange: ((String, Boolean) -> Unit)? = null,
    supportingText: (String, org.json.JSONObject) -> String
) {
    val items = data.optJSONObject("items")
    val validKeys = keys.filter { items?.optJSONObject(it) != null }
    if (validKeys.isEmpty()) return
    val watchedRows = data.optJSONArray("watched") ?: org.json.JSONArray()
    val watchedKeys = (0 until watchedRows.length()).map { watchedRows.optString(it) }.toSet()
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        validKeys.chunked(3).forEach { rowKeys ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowKeys.forEach { key ->
                    val item = items?.optJSONObject(key) ?: return@forEach
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                                .shadow(7.dp, RoundedCornerShape(12.dp))
                                .clip(RoundedCornerShape(12.dp))
                                .background(PanelElevated)
                                .clickable { onOpenKey(key) }
                        ) {
                            AsyncImage(
                                model = reelogPosterModel(item.optString("poster").takeIf { it.isNotBlank() }),
                                contentDescription = item.optString("title"),
                                modifier = Modifier.matchParentSize(),
                                contentScale = ContentScale.Crop
                            )
                            NativePosterRatingBadge(
                                item.optDouble("rating"),
                                Modifier.align(Alignment.TopEnd).padding(7.dp)
                            )
                            if (key in watchedKeys) {
                                Text(
                                    "✓",
                                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                                    color = Accent,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Text(
                            item.optString("title").ifBlank { "Título" },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { onOpenKey(key) }
                        )
                        val detail = supportingText(key, item)
                        if (detail.isNotBlank() || onSelectionChange != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                if (onSelectionChange != null) {
                                    Checkbox(
                                        checked = key in selectedKeys,
                                        onCheckedChange = { onSelectionChange(key, it) },
                                        modifier = Modifier.size(25.dp),
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = Accent,
                                            uncheckedColor = Muted
                                        )
                                    )
                                }
                                Text(
                                    detail,
                                    fontSize = 11.sp,
                                    color = Muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                repeat(3 - rowKeys.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun NativeActivityTab(
    data: org.json.JSONObject,
    onOpenKey: (String) -> Unit,
    onOpenSocial: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableStateOf("Novedades") }
    var news by remember { mutableStateOf(Notifier.news(context)) }
    var newsBusy by remember { mutableStateOf(false) }
    var newsError by remember { mutableStateOf<String?>(null) }

    fun refreshNews(force: Boolean) {
        if (newsBusy) return
        scope.launch {
            newsBusy = true
            newsError = null
            try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    Notifier.checkIfDue(context, force = force, allowWhenDisabled = true)
                }
            } catch (e: Exception) {
                newsError = e.message ?: "No se pudieron comprobar las novedades."
            } finally {
                news = Notifier.news(context)
                newsBusy = false
            }
        }
    }

    LaunchedEffect(Unit) {
        news = Notifier.news(context)
        refreshNews(force = false)
    }

    val activity = data.optJSONArray("activity") ?: org.json.JSONArray()
    val items = data.optJSONObject("items") ?: org.json.JSONObject()
    val verbs = mapOf(
        "watched" to "Marcaste como vista",
        "unwatched" to "Quitaste de vistas",
        "rated" to "Cambiaste la valoración de",
        "ep" to "Viste un episodio de",
        "fav" to "Añadiste a favoritos",
        "unfav" to "Quitaste de favoritos",
        "added" to "Añadiste a pendientes",
        "removed" to "Quitaste de pendientes"
    )
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NativeReelogFilterChip(
                selected = selectedTab == "Novedades",
                onClick = { selectedTab = "Novedades" },
                label = { Text("Novedades") }
            )
            NativeReelogFilterChip(
                selected = selectedTab == "Tu actividad",
                onClick = { selectedTab = "Tu actividad" },
                label = { Text("Tu actividad") }
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onOpenSocial) { Text("Amigos") }
        }

        if (selectedTab == "Novedades") {
            val unread = news.count { !it.read }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Lo nuevo de tus títulos", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                    Text(
                        if (unread > 0) "${unread} sin leer · ${news.size} en el historial"
                        else "${news.size} novedades guardadas",
                        color = Muted, fontSize = 12.sp
                    )
                }
                TextButton(onClick = { refreshNews(force = true) }, enabled = !newsBusy) {
                    Text(if (newsBusy) "Comprobando…" else "Actualizar")
                }
            }
            if (unread > 0) {
                TextButton(onClick = {
                    Notifier.markNewsRead(context)
                    news = Notifier.news(context)
                }) { Text("Marcar todo como leído") }
            }
            newsError?.let { Text(it, color = Color(0xFFFF8B80), fontSize = 12.sp) }
            if (newsBusy && news.isEmpty()) CircularProgressIndicator(color = Accent)
            if (news.isEmpty() && !newsBusy) {
                Text(
                    "Todavía no hay novedades. Reelog comprobará episodios, temporadas, estrenos y plataformas disponibles para tus títulos.",
                    color = Muted, fontSize = 13.sp
                )
            }
            news.forEach { entry ->
                val date = if (entry.createdAt > 0) runCatching {
                    java.text.SimpleDateFormat("d MMM · HH:mm", java.util.Locale("es", "ES"))
                        .format(java.util.Date(entry.createdAt))
                }.getOrDefault("") else ""
                val poster = entry.posterPath.takeIf { it.isNotBlank() }
                    ?.let { "https://image.tmdb.org/t/p/w185${it}" }
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp))
                        .clickable {
                            if (!entry.read) {
                                Notifier.markNewsRead(context, entry.id)
                                news = Notifier.news(context)
                            }
                            onOpenKey(entry.mediaKey)
                        }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        poster, entry.title,
                        Modifier.width(46.dp).height(68.dp),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(entry.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(entry.message, color = Muted, fontSize = 12.sp)
                        if (date.isNotBlank()) Text(date, color = Muted, fontSize = 10.sp)
                    }
                    if (!entry.read) Text("●", color = Accent, fontSize = 12.sp)
                }
            }
        } else {
            Text("Tu actividad", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text("Tus últimos movimientos en Reelog.", color = Muted, fontSize = 12.sp)
            if (activity.length() == 0) {
                Text("Todavía no hay actividad. Cuando añadas películas, marques episodios o valores títulos, aparecerá aquí.",
                    color = Muted)
            }
            for (i in 0 until activity.length()) {
                val event = activity.optJSONObject(i) ?: continue
                val key = event.optString("k")
                val item = items.optJSONObject(key)
                val title = item?.optString("title").orEmpty().ifBlank { key.ifBlank { "Título" } }
                val verb = verbs[event.optString("verb")] ?: "Actualizaste"
                val timestamp = event.optLong("t")
                val date = if (timestamp > 0) runCatching {
                    java.text.SimpleDateFormat("d MMM yyyy · HH:mm", java.util.Locale("es", "ES"))
                        .format(java.util.Date(timestamp))
                }.getOrDefault("") else ""
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp))
                    .clickable(enabled = key.matches(Regex("[mt]\\d+"))) { onOpenKey(key) }
                    .padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(item?.optString("poster")?.takeIf { it.isNotBlank() }, null,
                        Modifier.width(42.dp).height(62.dp), contentScale = ContentScale.Crop)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(verb, color = Muted, fontSize = 12.sp)
                        if (date.isNotBlank()) Text(date, color = Muted, fontSize = 11.sp)
                    }
                    Text("›", color = Muted, fontSize = 22.sp)
                }
            }
        }
    }
}

@Composable
private fun NativeSocialTab(
    session: SupabaseClient.Session,
    social: SocialRepository,
    socialDashboard: SocialRepository.Dashboard?,
    onDashboardChange: (SocialRepository.Dashboard?) -> Unit,
    profileUsername: String,
    onProfileUsernameChange: (String) -> Unit,
    profileName: String,
    onProfileNameChange: (String) -> Unit,
    profilePhoto: String,
    onProfilePhotoChange: (String) -> Unit,
    editingProfile: Boolean,
    onEditingProfileChange: (Boolean) -> Unit,
    profilePhotoImportBusy: Boolean,
    onPickProfilePhoto: () -> Unit,
    socialBusy: Boolean,
    onSocialBusyChange: (Boolean) -> Unit,
    socialQuery: String,
    onSocialQueryChange: (String) -> Unit,
    socialResults: List<org.json.JSONObject>,
    onSocialResultsChange: (List<org.json.JSONObject>) -> Unit,
    socialNotice: String?,
    onSocialNotice: (String?) -> Unit,
    onSocialError: (String?) -> Unit,
    onOpenActivityThread: (String, String, String) -> Unit,
    onReportUser: (String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var viewedFriend by remember { mutableStateOf<org.json.JSONObject?>(null) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Encuentra amigos y comparte lo que estás viendo.", color = Muted)
        val myProfile = socialDashboard?.profile
        if (myProfile == null) {
            Text("Crea tu perfil para que tus amigos puedan encontrarte.", fontWeight = FontWeight.SemiBold)
            OutlinedTextField(profileUsername, { onProfileUsernameChange(it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch.code == 95 || ch.code == 46 }.take(20)) },
                Modifier.fillMaxWidth(), label = { Text("@Nombre de usuario") }, singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
            OutlinedTextField(profileName, { onProfileNameChange(it.take(60)) }, Modifier.fillMaxWidth(),
                label = { Text("Nombre (opcional)") }, singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
            if (profilePhoto.startsWith("data:image/")) {
                Text("Foto seleccionada y comprimida para Reelog.", color = Muted, fontSize = 12.sp)
                TextButton(onClick = { onProfilePhotoChange("") }) { Text("Quitar foto") }
            } else {
                OutlinedTextField(profilePhoto, { onProfilePhotoChange(it.take(2048)) }, Modifier.fillMaxWidth(),
                    label = { Text("URL de avatar de Google (opcional)") }, singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
            }
            OutlinedButton(onClick = { onPickProfilePhoto() },
                enabled = !profilePhotoImportBusy, modifier = Modifier.fillMaxWidth()) {
                Text(if (profilePhotoImportBusy) "Procesando foto…" else "Elegir foto de la galería")
            }
            Button(onClick = { scope.launch {
                onSocialBusyChange(true)
                try {
                    require(isSupportedProfilePhoto(profilePhoto)) { "Usa una foto de la galería o un avatar de Google." }
                    social.saveProfile(profileUsername, profileName, profilePhoto.takeIf { it.isNotBlank() })
                    onDashboardChange(social.load())
                    onSocialNotice("Perfil creado.")
                }
                catch (e: Exception) { onSocialNotice(e.message ?: "No se pudo guardar el perfil.") }
                finally { onSocialBusyChange(false) }
            } }, enabled = !socialBusy && profileUsername.length >= 3, modifier = Modifier.fillMaxWidth()) {
                Text(if (socialBusy) "Guardando…" else "Crear perfil")
            }
        } else {
            Text("${myProfile.optString("name").ifBlank { myProfile.optString("username") }} · @${myProfile.optString("username")}", fontWeight = FontWeight.SemiBold)
            TextButton(onClick = {
                onProfileUsernameChange(myProfile.optString("username"))
                onProfileNameChange(myProfile.optString("name"))
                onProfilePhotoChange(myProfile.optString("photo"))
                onEditingProfileChange(!editingProfile)
            }) { Text(if (editingProfile) "Cancelar edición" else "Editar perfil") }
            if (editingProfile) {
                OutlinedTextField(profileUsername, { onProfileUsernameChange(it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch.code == 95 || ch.code == 46 }.take(20)) },
                    Modifier.fillMaxWidth(), label = { Text("@Nombre de usuario") }, singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
                OutlinedTextField(profileName, { onProfileNameChange(it.take(60)) }, Modifier.fillMaxWidth(),
                    label = { Text("Nombre visible") }, singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
                if (profilePhoto.startsWith("data:image/")) {
                    Text("Foto seleccionada y comprimida para Reelog.", color = Muted, fontSize = 12.sp)
                    TextButton(onClick = { onProfilePhotoChange("") }) { Text("Quitar foto") }
                } else {
                    OutlinedTextField(profilePhoto, { onProfilePhotoChange(it.take(2048)) }, Modifier.fillMaxWidth(),
                        label = { Text("URL de avatar de Google") }, singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
                }
                OutlinedButton(onClick = { onPickProfilePhoto() },
                    enabled = !profilePhotoImportBusy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (profilePhotoImportBusy) "Procesando foto…" else "Elegir foto de la galería")
                }
                Button(onClick = { scope.launch {
                    onSocialBusyChange(true)
                    try {
                        require(isSupportedProfilePhoto(profilePhoto)) { "Usa una foto de la galería o un avatar de Google." }
                        social.saveProfile(profileUsername, profileName, profilePhoto.ifBlank { null })
                        onDashboardChange(social.load())
                        onEditingProfileChange(false)
                        onSocialNotice("Perfil actualizado.")
                    }
                    catch (e: Exception) { onSocialNotice(e.message) }
                    finally { onSocialBusyChange(false) }
                } }, enabled = !socialBusy && profileUsername.length >= 3) { Text("Guardar perfil") }
            }
        }
        OutlinedTextField(socialQuery, { onSocialQueryChange(it) }, Modifier.fillMaxWidth(), label = { Text("Buscar por @usuario") }, singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
        Button(onClick = { scope.launch {
            onSocialBusyChange(true)
            try {
                val found = social.searchProfiles(socialQuery)
                onSocialResultsChange((0 until found.length()).mapNotNull { found.optJSONObject(it) })
            } catch (e: Exception) { onSocialError(e.message) }
            finally { onSocialBusyChange(false) }
        } }, enabled = !socialBusy && socialQuery.trim().length >= 2, modifier = Modifier.fillMaxWidth()) {
            Text(if (socialBusy) "Buscando…" else "Buscar personas")
        }
        socialResults.forEach { person ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(person.optString("name").ifBlank { person.optString("username") }, fontWeight = FontWeight.SemiBold)
                    Text("@${person.optString("username")}", color = Muted, fontSize = 12.sp)
                }
                TextButton(onClick = { scope.launch {
                    try { social.requestFriend(person.optString("user_id")); onDashboardChange(social.load()); onSocialResultsChange(emptyList()) }
                    catch (e: Exception) { onSocialError(e.message) }
                } }) { Text("Añadir") }
            }
        }
        if (socialBusy && socialDashboard == null) CircularProgressIndicator(color = Accent)
        val dashboard = socialDashboard
        if (socialNotice != null) Text(socialNotice!!, color = Muted, fontSize = 12.sp)
        if (dashboard != null) {
            fun socialPerson(id: String): org.json.JSONObject? =
                (0 until dashboard.people.length()).mapNotNull { dashboard.people.optJSONObject(it) }
                    .firstOrNull { it.optString("user_id") == id }
            Text("Amigos", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            for (i in 0 until dashboard.friends.length()) {
                val friend = dashboard.friends.optJSONObject(i) ?: continue
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        friend.optString("photo").takeIf { it.isNotBlank() }, null,
                        Modifier.size(46.dp).clickable { viewedFriend = friend },
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).clickable { viewedFriend = friend }) {
                        Text(friend.optString("name").ifBlank { friend.optString("username") }, fontWeight = FontWeight.SemiBold)
                        Text("@${friend.optString("username")}", color = Muted, fontSize = 12.sp)
                        Text("Ver perfil", color = Accent, fontSize = 11.sp)
                    }
                    TextButton(onClick = { scope.launch {
                        try { social.removeFriend(friend.optString("user_id")); onDashboardChange(social.load()); onSocialNotice("Amistad eliminada.") }
                        catch (e: Exception) { onSocialNotice(e.message) }
                    } }) { Text("Eliminar") }
                    TextButton(onClick = { scope.launch {
                        try { social.block(friend.optString("user_id")); onDashboardChange(social.load()); onSocialNotice("Usuario bloqueado.") }
                        catch (e: Exception) { onSocialNotice(e.message) }
                    } }) { Text("Bloquear") }
                    TextButton(onClick = {
                        onReportUser(friend.optString("user_id"), friend.optString("username"))
                        
                    }) { Text("Denunciar") }
                }
            }
            val blocked = (0 until dashboard.friendships.length()).mapNotNull { dashboard.friendships.optJSONObject(it) }
                .filter { it.optString("requester") == session.userId && it.optString("status") == "blocked" }
            if (blocked.isNotEmpty()) {
                Text("Usuarios bloqueados", fontWeight = FontWeight.Bold)
                blocked.forEach { entry ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(16.dp)).padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        val person = socialPerson(entry.optString("addressee"))
                        Text(person?.let { it.optString("name").ifBlank { it.optString("username") } }
                            ?.ifBlank { entry.optString("addressee") } ?: entry.optString("addressee"),
                            color = Muted, fontSize = 12.sp)
                        TextButton(onClick = { scope.launch {
                            try { social.unblock(entry.optString("addressee")); onDashboardChange(social.load()); onSocialNotice("Usuario desbloqueado.") }
                            catch (e: Exception) { onSocialNotice(e.message) }
                        } }) { Text("Desbloquear") }
                    }
                }
            }
            val outgoing = (0 until dashboard.friendships.length()).mapNotNull { dashboard.friendships.optJSONObject(it) }
                .filter { it.optString("requester") == session.userId && it.optString("status") == "pending" }
            if (outgoing.isNotEmpty()) {
                Text("Solicitudes enviadas", fontWeight = FontWeight.Bold)
                outgoing.forEach { request ->
                    val target = request.optString("addressee")
                    val person = socialPerson(target)
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(16.dp)).padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(person?.let { it.optString("name").ifBlank { it.optString("username") } }?.ifBlank { target } ?: target)
                            Text("@${person?.optString("username").orEmpty()} · Pendiente", color = Muted, fontSize = 12.sp)
                        }
                        TextButton(onClick = { scope.launch {
                            try { social.removeFriend(target); onDashboardChange(social.load()); onSocialNotice("Solicitud cancelada.") }
                            catch (e: Exception) { onSocialNotice(e.message) }
                        } }) { Text("Cancelar") }
                    }
                }
            }
            val incoming = (0 until dashboard.friendships.length()).mapNotNull { dashboard.friendships.optJSONObject(it) }
                .filter { it.optString("addressee") == session.userId && it.optString("status") == "pending" }
            if (incoming.isNotEmpty()) {
                Text("Solicitudes recibidas", fontWeight = FontWeight.Bold)
                incoming.forEach { request ->
                    val requester = request.optString("requester")
                    val person = socialPerson(requester)
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(person?.let { it.optString("name").ifBlank { it.optString("username") } }?.ifBlank { "Solicitud pendiente" } ?: "Solicitud pendiente", color = Muted)
                        TextButton(onClick = { scope.launch {
                            try { social.acceptFriend(requester); onDashboardChange(social.load()) }
                            catch (e: Exception) { onSocialError(e.message) }
                        } }) { Text("Aceptar") }
                        TextButton(onClick = { scope.launch {
                            try { social.removeFriend(requester); onDashboardChange(social.load()); onSocialNotice("Solicitud rechazada.") }
                            catch (e: Exception) { onSocialError(e.message) }
                        } }) { Text("Rechazar") }
                    }
                }
            }
            Text("Actividad de tus amigos", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            for (i in 0 until dashboard.friends.length()) {
                val friend = dashboard.friends.optJSONObject(i) ?: continue
                val friendData = friend.optJSONObject("data") ?: org.json.JSONObject()
                val activity = friendData.optJSONArray("activity") ?: org.json.JSONArray()
                for (j in 0 until minOf(activity.length(), 5)) {
                    val event = activity.optJSONObject(j) ?: continue
                    val media = friendData.optJSONObject("items")?.optJSONObject(event.optString("k"))
                    if (media == null) continue
                    val verb = when (event.optString("verb")) {
                        "watched" -> "ha visto"
                        "rated" -> "ha valorado"
                        "ep" -> "ha visto un episodio"
                        "fav" -> "ha marcado como favorita"
                        "added" -> "ha añadido a pendientes"
                        else -> "ha actualizado"
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(media.optString("poster").takeIf { it.isNotBlank() }, null, Modifier.width(38.dp).height(54.dp), contentScale = ContentScale.Crop)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(media.optString("title"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(friend.optString("username") + " " + verb, color = Muted, fontSize = 11.sp)
                        }
                        TextButton(onClick = {
                            onOpenActivityThread(friend.optString("user_id"), event.optString("k"), media.optString("title"))
                        }) { Text("Conversación") }
                    }
                }
            }
            Text("Recomendaciones", fontWeight = FontWeight.Bold)
            for (i in 0 until dashboard.recommendations.length()) {
                val rec = dashboard.recommendations.optJSONObject(i) ?: continue
                val item = rec.optJSONObject("item")
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(12.dp)) {
                    Text(item?.optString("title").orEmpty().ifBlank { "Título recomendado" }, fontWeight = FontWeight.SemiBold)
                    if (rec.optString("note").isNotBlank()) Text(rec.optString("note"), color = Muted, fontSize = 12.sp)
                }
            }
        }
        viewedFriend?.let { friend ->
            val friendData = friend.optJSONObject("data") ?: org.json.JSONObject()
            val friendItems = friendData.optJSONObject("items") ?: org.json.JSONObject()
            val watched = friendData.optJSONArray("watched") ?: org.json.JSONArray()
            val watchlist = friendData.optJSONArray("watchlist") ?: org.json.JSONArray()
            val favorites = friendData.optJSONArray("favorites") ?: org.json.JSONArray()
            val diary = friendData.optJSONArray("diary") ?: org.json.JSONArray()
            val episodeCounts = friendData.optJSONObject("eps") ?: org.json.JSONObject()
            var episodeTotal = 0
            val episodeKeys = episodeCounts.keys()
            while (episodeKeys.hasNext()) episodeTotal += episodeCounts.optInt(episodeKeys.next())
            val recent = (0 until diary.length()).mapNotNull { diary.optJSONObject(it) }
                .sortedByDescending { it.optString("d") }.take(6)
            AlertDialog(
                onDismissRequest = { viewedFriend = null },
                title = { Text("Perfil de @${friend.optString("username")}") },
                text = {
                    Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AsyncImage(
                                friend.optString("photo").takeIf { it.isNotBlank() }, null,
                                Modifier.size(64.dp), contentScale = ContentScale.Crop
                            )
                            Column {
                                Text(friend.optString("name").ifBlank { friend.optString("username") },
                                    fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                Text("@${friend.optString("username")}", color = Muted, fontSize = 12.sp)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "Vistas" to watched.length(),
                                "Pendientes" to watchlist.length(),
                                "Favoritos" to favorites.length()
                            ).forEach { (label, value) ->
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(16.dp)).padding(9.dp)) {
                                    Text(value.toString(), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                                    Text(label, color = Muted, fontSize = 10.sp)
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Episodios vistos: $episodeTotal", color = Muted, fontSize = 12.sp)
                            Text("Diario: ${diary.length()} registros", color = Muted, fontSize = 12.sp)
                        }
                        if (recent.isNotEmpty()) {
                            Text("Actividad reciente", fontWeight = FontWeight.SemiBold)
                            recent.forEach { entry ->
                                val item = friendItems.optJSONObject(entry.optString("k"))
                                Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(9.dp)).padding(9.dp)) {
                                    Text(item?.optString("title").orEmpty().ifBlank { entry.optString("k") },
                                        fontWeight = FontWeight.Medium, fontSize = 13.sp)
                                    Text(entry.optString("d"), color = Muted, fontSize = 11.sp)
                                    if (entry.optString("note").isNotBlank())
                                        Text(entry.optString("note"), color = Muted, fontSize = 12.sp, maxLines = 2)
                                }
                            }
                        } else {
                            Text("Este amigo aún no tiene actividad en su diario.", color = Muted, fontSize = 12.sp)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { viewedFriend = null }) { Text("Cerrar") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        onReportUser(friend.optString("user_id"), friend.optString("username"))
                        viewedFriend = null
                    }) { Text("Denunciar") }
                }
            )
        }
    }
}

@Composable
private fun NativeSettingsTab(
    session: SupabaseClient.Session,
    data: org.json.JSONObject,
    syncing: Boolean,
    notificationsEnabled: Boolean,
    onNotificationsEnabledChange: (Boolean) -> Unit,
    updateState: org.json.JSONObject?,
    onRefresh: () -> Unit,
    onExportCopy: () -> Unit,
    onExportDiaryCsv: () -> Unit,
    onImportFile: () -> Unit,
    onSetPreference: (String, Boolean) -> Unit,
    providers: List<WatchProvider>,
    onSetPreferredProviders: (List<Int>) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onCheckUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onCustomizeHome: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    val context = LocalContext.current
    val savedProviderKey = data.optJSONObject("prefs")?.optJSONArray("myProv")?.toString().orEmpty()
    var selectedProviderIds by remember(savedProviderKey) {
        mutableStateOf(ProviderPreferences.ids(data).toSet())
    }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var deleteAccountConfirmation by remember { mutableStateOf("") }
    fun openLegalDocument(path: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW,
                android.net.Uri.parse("https://reelog.netlify.app/$path")))
        }.onFailure {
            android.widget.Toast.makeText(context, "No se pudo abrir el enlace.", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(session.email ?: "Cuenta conectada", color = Muted)
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Panel)
                .border(1.dp, Line, RoundedCornerShape(20.dp))
                .clickable(onClick = onCustomizeHome)
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("▦", color = Muted, fontSize = 21.sp)
            Spacer(Modifier.width(12.dp))
            Text("Personalizar Inicio", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Text("›", color = Muted, fontSize = 24.sp)
        }
        Button(onClick = onRefresh, enabled = !syncing, modifier = Modifier.fillMaxWidth()) { Text("Sincronizar biblioteca") }
        OutlinedButton(onClick = onExportCopy, modifier = Modifier.fillMaxWidth()) { Text("Exportar copia de seguridad") }
        OutlinedButton(onClick = onExportDiaryCsv, modifier = Modifier.fillMaxWidth()) {
            Text("Exportar diario CSV")
        }
        OutlinedButton(onClick = onImportFile, modifier = Modifier.fillMaxWidth()) { Text("Importar biblioteca (CSV / JSON)") }
        Text("El CSV incluye fechas y valoraciones de visionados; la copia JSON conserva también notas, listas y preferencias.",
            color = Muted, fontSize = 12.sp)
        Text("Importa archivos CSV, JSON o ZIP de Letterboxd, IMDb, Trakt, Simkl, SeriesGuide, Moviebase y otros formatos compatibles. También admite copias de Reelog. La importación se combina con tu biblioteca actual; no borra tus datos.",
            color = Muted, lineHeight = 21.sp)
        Text("Mis plataformas", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        Text("Elige los servicios que tienes contratados. Reelog los usará para filtrar el catálogo, destacar dónde puedes ver cada título y avisarte de novedades.",
            color = Muted, fontSize = 12.sp)
        if (providers.isEmpty()) {
            Text("No se pudo cargar el catálogo de plataformas de España.", color = Muted, fontSize = 12.sp)
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                providers.take(30).forEach { provider ->
                    NativeReelogFilterChip(
                        selected = provider.id in selectedProviderIds,
                        onClick = {
                            selectedProviderIds = selectedProviderIds.toMutableSet().also {
                                if (!it.add(provider.id)) it.remove(provider.id)
                            }
                        },
                        label = { Text(provider.name) }
                    )
                }
            }
            Text(selectedProviderIds.size.toString() + " plataformas seleccionadas",
                color = Muted, fontSize = 11.sp)
            OutlinedButton(
                onClick = { onSetPreferredProviders(selectedProviderIds.toList()) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Guardar plataformas") }
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Escudo anti-spoilers", fontWeight = FontWeight.SemiBold)
                Text("Oculta los nombres de episodios que todavía no has visto.",
                    color = Muted, fontSize = 12.sp)
            }
            Switch(
                checked = data.optJSONObject("prefs")?.optBoolean("spoil", false) == true,
                onCheckedChange = { onSetPreference("spoil", it) }
            ,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Accent,
                checkedTrackColor = Accent.copy(alpha = 0.28f),
                checkedBorderColor = Accent,
                uncheckedThumbColor = Muted,
                uncheckedTrackColor = PanelElevated,
                uncheckedBorderColor = Line
            )
)
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Valorar episodios", fontWeight = FontWeight.SemiBold)
                Text("Pregunta por una reacción y el personaje MVP al marcar un episodio como visto.",
                    color = Muted, fontSize = 12.sp)
            }
            Switch(
                checked = data.optJSONObject("prefs")?.optBoolean("epPoll", true) == true,
                onCheckedChange = { onSetPreference("epPoll", it) }
            ,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Accent,
                checkedTrackColor = Accent.copy(alpha = 0.28f),
                checkedBorderColor = Accent,
                uncheckedThumbColor = Muted,
                uncheckedTrackColor = PanelElevated,
                uncheckedBorderColor = Line
            )
)
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Avisos de novedades", fontWeight = FontWeight.SemiBold)
                Text("Episodios nuevos, temporadas y estrenos.", color = Muted, fontSize = 12.sp)
            }
            Switch(checked = notificationsEnabled, onCheckedChange = { enabled ->
                onNotificationsEnabledChange(enabled)
                val keys = LinkedHashSet<String>()
                listOf("watchlist", "watched", "favorites").forEach { field ->
                    val arr = data.optJSONArray(field) ?: org.json.JSONArray()
                    for (i in 0 until arr.length()) keys.add(arr.optString(i))
                }
                (data.optJSONObject("eps")?.keys()?.asSequence()?.toList() ?: emptyList()).forEach { keys.add(it) }
                val items = org.json.JSONArray()
                val pending = data.optJSONArray("watchlist") ?: org.json.JSONArray()
                val pendingKeys = (0 until pending.length()).map { pending.optString(it) }.toSet()
                keys.filter { it.matches(Regex("[mt]\\d+")) }.take(60).forEach { key ->
                    val item = data.optJSONObject("items")?.optJSONObject(key)
                    items.put(org.json.JSONObject().put("k", key).put("t", item?.optString("title").orEmpty())
                        .put("w", if (key in pendingKeys) 1 else 0))
                }
                Notifier.prefs(context).edit().putBoolean("enabled", enabled)
                    .putString("follow", org.json.JSONObject().put("key", TmdbRepository.API_KEY)
                        .put("prov", org.json.JSONArray(ProviderPreferences.ids(data)))
                        .put("items", items).toString()).apply()
                Notifier.channel(context)
                Notifier.schedule(context)
                if (enabled && Build.VERSION.SDK_INT >= 33 && !Notifier.permitted(context))
                    onRequestNotificationPermission()
            },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Accent,
                checkedTrackColor = Accent.copy(alpha = 0.28f),
                checkedBorderColor = Accent,
                uncheckedThumbColor = Muted,
                uncheckedTrackColor = PanelElevated,
                uncheckedBorderColor = Line
            )
)
        }
        if (notificationsEnabled) OutlinedButton(onClick = { Notifier.test(context) }, modifier = Modifier.fillMaxWidth()) { Text("Enviar notificación de prueba") }
        if (BuildConfig.SELF_UPDATE) {
            Text("Actualizaciones", fontWeight = FontWeight.SemiBold)
            val state = updateState?.optString("state").orEmpty()
            Text(when (state) {
                "checking" -> "Buscando una versión nueva…"
                "downloading" -> "Descargando actualización · ${updateState?.optInt("progress") ?: 0}%"
                "ready" -> "Actualización lista para instalar."
                "installing" -> "Abriendo el instalador de Android…"
                "error" -> updateState?.optString("error").orEmpty()
                else -> "Versión ${updateState?.optLong("current") ?: BuildConfig.VERSION_CODE}"
            }, color = Muted, fontSize = 12.sp)
            Button(onClick = onCheckUpdate, enabled = state != "checking" && state != "downloading" && state != "installing", modifier = Modifier.fillMaxWidth()) { Text("Buscar actualizaciones") }
            if (state == "ready") OutlinedButton(onClick = onInstallUpdate, modifier = Modifier.fillMaxWidth()) { Text("Instalar actualización") }
        }
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Text("Cerrar sesión") }
        Text("Información legal y cuenta", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        OutlinedButton(onClick = { openLegalDocument("privacidad.html") }, modifier = Modifier.fillMaxWidth()) {
            Text("Política de privacidad")
        }
        OutlinedButton(onClick = { openLegalDocument("condiciones.html") }, modifier = Modifier.fillMaxWidth()) {
            Text("Condiciones de uso")
        }
        OutlinedButton(
            onClick = { deleteAccountConfirmation = ""; showDeleteAccountDialog = true },
            enabled = !syncing,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Eliminar mi cuenta", color = Color(0xFFFF8B80)) }
        if (showDeleteAccountDialog) AlertDialog(
            onDismissRequest = {
                showDeleteAccountDialog = false
                deleteAccountConfirmation = ""
            },
            title = { Text("Eliminar cuenta definitivamente") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Se eliminarán tu cuenta, biblioteca sincronizada, perfil social y datos asociados. Esta acción no se puede deshacer.",
                        color = Color(0xFFFF8B80))
                    Text("Escribe ELIMINAR para confirmar.", color = Muted, fontSize = 12.sp)
                    OutlinedTextField(
                        value = deleteAccountConfirmation,
                        onValueChange = { deleteAccountConfirmation = it.take(20) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Confirmación") }
                    ,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = deleteAccountConfirmation.trim() == "ELIMINAR" && !syncing,
                    onClick = {
                        showDeleteAccountDialog = false
                        deleteAccountConfirmation = ""
                        onDeleteAccount()
                    }
                ) { Text("Eliminar cuenta definitivamente", color = Color(0xFFFF8B80)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDeleteAccountDialog = false
                    deleteAccountConfirmation = ""
                }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun NativePasswordRecoveryScreen(
    busy: Boolean,
    message: String?,
    onSave: (String) -> Unit,
    onCancel: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var validation by remember { mutableStateOf<String?>(null) }
    Surface(Modifier.fillMaxSize(), color = Bg) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 26.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(Modifier.height(90.dp))
            Text("ree", fontSize = 42.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(36.dp))
            Text("Contraseña nueva", fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Text("Elige una contraseña nueva para tu cuenta.", color = Muted)
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(
                value = password, onValueChange = { password = it; validation = null },
                modifier = Modifier.fillMaxWidth(), label = { Text("Nueva contraseña") },
                singleLine = true, visualTransformation = PasswordVisualTransformation()
            ,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = confirmation, onValueChange = { confirmation = it; validation = null },
                modifier = Modifier.fillMaxWidth(), label = { Text("Repite la contraseña") },
                singleLine = true, visualTransformation = PasswordVisualTransformation()
            ,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
            if (validation != null) Text(validation!!, color = Color(0xFFFF8B80))
            if (message != null) Text(message, color = Muted)
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = {
                    validation = when {
                        password.length < 6 -> "La contraseña debe tener al menos 6 caracteres."
                        password != confirmation -> "Las contraseñas no coinciden."
                        else -> null
                    }
                    if (validation == null) onSave(password)
                },
                enabled = !busy && password.length >= 6 && confirmation.length >= 6,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp)
            ) { Text(if (busy) "Guardando…" else "Guardar contraseña") }
            TextButton(onClick = onCancel, enabled = !busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Cancelar")
            }
            Spacer(Modifier.height(80.dp))
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun NativeMainScreen(
    session: SupabaseClient.Session, loadedLibraryUserId: String?, data: org.json.JSONObject, syncing: Boolean,
    activeCheckIn: org.json.JSONObject?, message: String?, catalog: TmdbRepository, social: SocialRepository,
    updateState: org.json.JSONObject?, onCheckUpdate: () -> Unit, onInstallUpdate: () -> Unit,
    initialOpen: String?, initialSearch: Boolean,
    onRefresh: () -> Unit, onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    onExportStatistics: (LibraryAnalytics) -> Unit,
    onExportDiaryImage: (java.time.YearMonth) -> Unit,
    onSaveActiveCheckIn: (org.json.JSONObject?) -> Unit,
    onLibraryAction: (MediaTitle, String, Boolean) -> Unit,
    onRate: (MediaTitle, Int) -> Unit,
    onDiaryNote: (String, String) -> Unit,
    onDiaryDate: (String, String) -> Unit,
    onAddDiaryEntry: (String, String, String) -> Unit,
    onUpdateDiaryEntry: (String, String, String, Int) -> Unit,
    onDeleteDiaryEntry: (String) -> Unit,
    onEpisode: (String, Int, Int, Boolean, String?, Int?) -> Unit,
    onSetEpisodeVote: (String, Int, Int, Int, String) -> Unit,
    onCreateList: (String) -> Unit,
    onCreateTierList: (String) -> Unit,
    onSetTier: (String, String, String) -> Unit,
    onMoveListItem: (String, String, Int) -> Unit,
    onSetPreference: (String, Boolean) -> Unit,
    onSetPreferredProviders: (List<Int>) -> Unit,
    onSetHomeBlocks: (List<Pair<String, Boolean>>) -> Unit,
    onExportTierList: (String) -> Unit,
    onAddToList: (String, MediaTitle) -> Unit,
    onDeleteList: (String) -> Unit,
    onImportBackup: (String, String) -> Unit,
    onExportBackup: () -> String,
    onRememberMetadata: (String, org.json.JSONObject) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val preferredProviderIds = remember(data.optJSONObject("prefs")?.optJSONArray("myProv")?.toString()) {
        ProviderPreferences.ids(data)
    }
    var catalogError by remember { mutableStateOf<String?>(null) }
    var checkInNotice by remember { mutableStateOf<String?>(null) }
    var clockNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pendingImport by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(data.toString()) { NextWidget.refreshFromLibrary(context, data) }
    LaunchedEffect(activeCheckIn?.optLong("startedAt") ?: 0L, activeCheckIn?.optLong("pausedAt") ?: 0L) {
        val current = activeCheckIn
        if (current != null && current.optLong("pausedAt") == 0L) {
            while (true) {
                clockNow = System.currentTimeMillis()
                delay(1000)
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val bytes = readImportBytes(context, uri)
                val fileName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else "export.csv" } ?: "export.csv"
                val raw = bytes.toString(Charsets.UTF_8)
                val app = runCatching { org.json.JSONObject(raw).optString("app") }.getOrNull()
                pendingImport = if (app == "reelog" || app == "cinevault") raw to fileName
                    else ExternalImportParser.encode(ExternalImportParser.parseBytes(fileName, bytes)) to fileName
            } catch (e: Exception) { catalogError = e.message ?: "No se pudo abrir el archivo." }
        }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) catalogError = "Permite las notificaciones en Ajustes de Android para recibir novedades."
    }
    var notificationsEnabled by remember { mutableStateOf(Notifier.enabled(context)) }
    LaunchedEffect(session?.userId, loadedLibraryUserId, data.toString(), notificationsEnabled, preferredProviderIds) {
        // Do not publish a previous account's follow list while the new user's local
        // cache is being loaded or when the app is signed out.
        if (session == null || loadedLibraryUserId != session?.userId) {
            Notifier.prefs(context).edit().remove("follow").apply()
            return@LaunchedEffect
        }
        // Keep the novelty source configured even when OS notifications are disabled:
        // the in-app Activity feed still uses the same TMDB change detector.
        val keys = LinkedHashSet<String>()
        listOf("watchlist", "watched", "favorites").forEach { field ->
            val arr = data.optJSONArray(field) ?: org.json.JSONArray()
            for (i in 0 until arr.length()) keys.add(arr.optString(i))
        }
        (data.optJSONObject("eps")?.keys()?.asSequence()?.toList() ?: emptyList()).forEach { keys.add(it) }
        val customLists = data.optJSONArray("lists") ?: org.json.JSONArray()
        for (index in 0 until customLists.length()) {
            val list = customLists.optJSONObject(index) ?: continue
            val listItems = list.optJSONArray("items") ?: org.json.JSONArray()
            for (itemIndex in 0 until listItems.length()) keys.add(listItems.optString(itemIndex))
        }
        val pending = data.optJSONArray("watchlist") ?: org.json.JSONArray()
        val pendingKeys = (0 until pending.length()).map { pending.optString(it) }.toSet()
        val items = org.json.JSONArray()
        keys.filter { it.matches(Regex("[mt]\\d+")) }.take(60).forEach { key ->
            val item = data.optJSONObject("items")?.optJSONObject(key)
            items.put(org.json.JSONObject().put("k", key).put("t", item?.optString("title").orEmpty())
                .put("w", if (key in pendingKeys) 1 else 0))
        }
        Notifier.prefs(context).edit().putString("follow",
            org.json.JSONObject().put("key", TmdbRepository.API_KEY)
                .put("prov", org.json.JSONArray(preferredProviderIds))
                .put("items", items).toString()).apply()
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) try {
            context.contentResolver.openOutputStream(uri)?.use { it.write(onExportBackup().toByteArray(Charsets.UTF_8)) }
                ?: error("No se pudo escribir la copia de seguridad.")
            catalogError = "Copia de seguridad exportada."
        } catch (e: Exception) { catalogError = e.message ?: "No se pudo exportar la copia." }
    }
    val diaryExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) try {
            val csv = LibraryCsvExporter.diaryCsv(data)
            context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                ?: error("No se pudo escribir el diario CSV.")
            catalogError = "Diario CSV exportado."
        } catch (e: Exception) { catalogError = e.message ?: "No se pudo exportar el diario." }
    }
    var selected by remember { mutableStateOf(if (initialSearch) "Explorar" else "Inicio") }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var calendarMonth by remember { mutableStateOf(java.time.YearMonth.now()) }
    var selectedCalendarDay by remember { mutableStateOf<String?>(null) }
    var calendarMode by remember { mutableStateOf("Diario") }
    var calendarSeriesEvents by remember { mutableStateOf<List<NativeCalendarEvent>>(emptyList()) }
    var calendarMovieEvents by remember { mutableStateOf<List<NativeCalendarEvent>>(emptyList()) }
    var calendarEventsBusy by remember { mutableStateOf(false) }
    var calendarEventsError by remember { mutableStateOf<String?>(null) }
    var showListDialog by remember { mutableStateOf(false) }
    var selectedListId by remember { mutableStateOf<String?>(null) }
    var libraryFilter by remember { mutableStateOf("Todo") }
    var libraryQuery by remember { mutableStateOf("") }
    var librarySort by remember { mutableStateOf("Añadidos") }
    var libraryMediaType by remember { mutableStateOf("Todo") }
    var libraryRatingMode by remember { mutableStateOf("Todas") }
    var libraryMinRating by remember { mutableIntStateOf(3) }
    var showHomeDialog by remember { mutableStateOf(false) }
    val defaultHomeBlocks = listOf(
        "hero" to "Destacado de la semana",
        "cont" to "Continuar viendo",
        "wl" to "Pendiente de ver",
        "rec" to "Para ti",
        "trend" to "Tendencias",
        "movies" to "Películas populares",
        "series" to "Series que arrasan"
    )
    var homeBlocks by remember(data.optJSONArray("home")?.toString()) {
        mutableStateOf(defaultHomeBlocks.map { block ->
            val saved = data.optJSONArray("home")
            val match = if (saved == null) null else (0 until saved.length())
                .mapNotNull { saved.optJSONObject(it) }.firstOrNull { it.optString("id") == block.first }
            block.first to (match?.optBoolean("on", true) ?: true)
        }.let { current ->
            val saved = data.optJSONArray("home")
            if (saved == null) current else {
                val order = (0 until saved.length()).mapNotNull { saved.optJSONObject(it) }
                    .map { it.optString("id") }.filter { id -> current.any { it.first == id } }
                order.mapNotNull { id -> current.firstOrNull { it.first == id } } +
                    current.filter { it.first !in order }
            }
        })
    }
    var newListName by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var titles by remember { mutableStateOf<List<MediaTitle>>(emptyList()) }
    var catalogPage by remember { mutableIntStateOf(1) }
    var catalogHasMore by remember { mutableStateOf(true) }
    var catalogBusy by remember { mutableStateOf(false) }
    var catalogType by remember { mutableStateOf("Todo") }
    var catalogSort by remember { mutableStateOf("Popularidad") }
    var catalogYear by remember { mutableStateOf("") }
    var catalogMinRating by remember { mutableFloatStateOf(0f) }
    var catalogMaxRuntime by remember { mutableIntStateOf(0) }
    var catalogProviders by remember { mutableStateOf<List<WatchProvider>>(emptyList()) }
    var catalogProviderId by remember { mutableStateOf<Int?>(null) }
    var catalogUseMyProviders by remember { mutableStateOf(false) }
    var homeMovies by remember { mutableStateOf<List<MediaTitle>>(emptyList()) }
    var homeSeries by remember { mutableStateOf<List<MediaTitle>>(emptyList()) }
    var selectedMedia by remember { mutableStateOf<MediaTitle?>(null) }
    var selectedPersonId by remember { mutableIntStateOf(0) }
    var selectedPerson by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var personBusy by remember { mutableStateOf(false) }
    var personError by remember { mutableStateOf<String?>(null) }
    var episodePoll by remember { mutableStateOf<Triple<String, Int, Int>?>(null) }
    var episodePollTitle by remember { mutableStateOf("") }
    var pendingEpisodeMark by remember { mutableStateOf<Triple<String, Int, Int>?>(null) }
    var episodeDateError by remember { mutableStateOf<String?>(null) }
    val episodeDateToday = remember { java.time.LocalDate.now() }
    val episodeDateTodayMillis = remember(episodeDateToday) {
        episodeDateToday.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val episodeDatePicker = androidx.compose.material3.rememberDatePickerState(
        initialSelectedDateMillis = episodeDateTodayMillis
    )
    var episodePollCast by remember { mutableStateOf<List<String>>(emptyList()) }
    var episodePollRating by remember { mutableIntStateOf(0) }
    var episodePollMvp by remember { mutableStateOf("") }
    var selectedSeason by remember { mutableIntStateOf(1) }
    var diaryDate by remember(selectedMedia?.key) {
        mutableStateOf((data.optJSONArray("diary") ?: org.json.JSONArray()).let { entries ->
            (0 until entries.length()).mapNotNull { entries.optJSONObject(it) }
                .filter { it.optString("k") == selectedMedia?.key }
                .maxByOrNull { it.optString("d") }?.optString("d")
                ?: data.optJSONObject("watchedAt")?.optString(selectedMedia?.key).orEmpty()
        })
    }
    var diaryNote by remember(selectedMedia?.key) {
        mutableStateOf((data.optJSONArray("diary") ?: org.json.JSONArray()).let { entries ->
            (0 until entries.length()).mapNotNull { entries.optJSONObject(it) }
                .filter { it.optString("k") == selectedMedia?.key }
                .maxByOrNull { it.optString("d") }?.optString("note").orEmpty()
        })
    }
    var editingDiaryEntry by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var editDiaryDate by remember(editingDiaryEntry?.optString("id")) {
        mutableStateOf(editingDiaryEntry?.optString("d").orEmpty())
    }
    var editDiaryNote by remember(editingDiaryEntry?.optString("id")) {
        mutableStateOf(editingDiaryEntry?.optString("note").orEmpty())
    }
    var editDiaryRating by remember(editingDiaryEntry?.optString("id")) {
        mutableIntStateOf(editingDiaryEntry?.optInt("r") ?: 0)
    }
    var seasonEpisodes by remember { mutableStateOf<org.json.JSONArray?>(null) }
    var mediaDetails by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var detailsBusy by remember { mutableStateOf(false) }
    var socialDashboard by remember { mutableStateOf<SocialRepository.Dashboard?>(null) }
    var socialQuery by remember { mutableStateOf("") }
    var socialResults by remember { mutableStateOf<List<org.json.JSONObject>>(emptyList()) }
    var socialBusy by remember { mutableStateOf(false) }
    var profileUsername by remember { mutableStateOf("") }
    var profileName by remember { mutableStateOf(session.name.orEmpty()) }
    var profilePhoto by remember { mutableStateOf("") }
    var editingProfile by remember { mutableStateOf(false) }
    var socialNotice by remember { mutableStateOf<String?>(null) }
    var profilePhotoImportBusy by remember { mutableStateOf(false) }
    val profilePhotoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            profilePhotoImportBusy = true
            try {
                profilePhoto = withContext(Dispatchers.IO) { readAvatarDataUrl(context, uri) }
                socialNotice = "Foto preparada. Guarda el perfil para publicarla."
            } catch (e: Exception) {
                socialNotice = e.message ?: "No se pudo preparar la foto."
            } finally { profilePhotoImportBusy = false }
        }
    }
    var selectedActivityThread by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var activityThread by remember { mutableStateOf<SocialRepository.ActivityThread?>(null) }
    var activityThreadBusy by remember { mutableStateOf(false) }
    var activityThreadError by remember { mutableStateOf<String?>(null) }
    var activityCommentDraft by remember { mutableStateOf("") }
    var activityReplyParentId by remember { mutableStateOf<String?>(null) }
    var reportTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var reportReason by remember { mutableStateOf("") }
    var reportBusy by remember { mutableStateOf(false) }
    val openActivityThread: (String, String, String) -> Unit = { owner, key, title ->
        selectedActivityThread = Triple(owner, key, title)
        activityThread = null
        activityThreadError = null
        activityCommentDraft = ""
        activityReplyParentId = null
        scope.launch {
            activityThreadBusy = true
            try { activityThread = social.loadActivityThread(owner, key) }
            catch (e: Exception) { activityThreadError = e.message ?: "No se pudo cargar la conversación." }
            finally { activityThreadBusy = false }
        }
    }
    val startCheckIn: (MediaTitle) -> Unit = { media ->
        scope.launch {
            try {
                checkInNotice = null
                val details = if (selectedMedia?.key == media.key && mediaDetails != null) {
                    mediaDetails!!
                } else catalog.details(media)
                var seasonNumber = 0
                var episodeNumber = 0
                var episodeName = ""
                val durationMinutes: Int
                if (media.type == "tv") {
                    val seasons = details.optJSONArray("seasons") ?: org.json.JSONArray()
                    val watchedEpisodes = data.optJSONObject("eps")?.optJSONObject(media.key) ?: org.json.JSONObject()
                    val lastAired = details.optJSONObject("last_episode_to_air")
                    val nextEpisode = SeriesNextEpisode.find(
                        seasons,
                        watchedEpisodes,
                        lastAired?.optInt("season_number")?.takeIf { it > 0 },
                        lastAired?.optInt("episode_number")?.takeIf { it > 0 }
                    ) ?: error("No hay episodios emitidos pendientes de ver.")
                    seasonNumber = nextEpisode.season
                    episodeNumber = nextEpisode.episode
                    val episodes = catalog.seasonDetails(media, seasonNumber).optJSONArray("episodes")
                        ?: org.json.JSONArray()
                    val episode = (0 until episodes.length()).mapNotNull { episodes.optJSONObject(it) }
                        .firstOrNull { it.optInt("episode_number") == episodeNumber }
                        ?: error("No se pudo recuperar el próximo episodio.")
                    episodeName = episode.optString("name")
                    val averageRuntime = details.optJSONArray("episode_run_time")?.optInt(0) ?: 0
                    durationMinutes = episode.optInt("runtime").takeIf { it > 0 }
                        ?: averageRuntime.takeIf { it > 0 } ?: 45
                } else {
                    durationMinutes = details.optInt("runtime").takeIf { it > 0 } ?: 110
                }
                val session = org.json.JSONObject()
                    .put("key", media.key)
                    .put("title", media.title)
                    .put("season", seasonNumber)
                    .put("episode", episodeNumber)
                    .put("episodeName", episodeName)
                    .put("durationMinutes", durationMinutes)
                    .put("startedAt", System.currentTimeMillis())
                    .put("pausedAt", 0L)
                    .put("pausedTotalMs", 0L)
                onSaveActiveCheckIn(session)
                checkInNotice = null
            } catch (e: Exception) {
                checkInNotice = e.message ?: "No se pudo iniciar el check-in."
            }
        }
    }
    val finishActiveCheckIn: () -> Unit = {
        val current = activeCheckIn
        if (current != null) scope.launch {
            try {
                val key = current.optString("key")
                val media = selectedMedia?.takeIf { it.key == key } ?: catalog.byKey(key)
                    ?: error("No se pudo recuperar el título del check-in.")
                val season = current.optInt("season")
                val episode = current.optInt("episode")
                if (season > 0 && episode > 0) {
                    val details = runCatching {
                        if (selectedMedia?.key == key && mediaDetails != null) mediaDetails!!
                        else catalog.details(media)
                    }.getOrNull()
                    onEpisode(
                        key, season, episode, true, null,
                        tmdbSeriesEpisodeTotal(details).takeIf { it > 0 }
                    )
                    if (data.optJSONObject("prefs")?.optBoolean("epPoll", true) == true) {
                        episodePoll = Triple(key, season, episode)
                        episodePollTitle = media.title
                        val savedVote = data.optJSONObject("epv")?.optJSONObject(key)
                            ?.optJSONObject("${season}x$episode")
                        episodePollRating = savedVote?.optInt("r") ?: 0
                        episodePollMvp = savedVote?.optString("mvp").orEmpty()
                        val castRows = details?.optJSONObject("credits")?.optJSONArray("cast")
                        episodePollCast = if (castRows == null) emptyList() else
                            (0 until minOf(castRows.length(), 12)).mapNotNull { castRows.optJSONObject(it) }
                                .map { it.optString("character").ifBlank { it.optString("name") } }
                                .filter { it.isNotBlank() }.distinct()
                    }
                    checkInNotice = "Episodio marcado como visto."
                } else {
                    onLibraryAction(media, "watched", true)
                    checkInNotice = "Película marcada como vista."
                }
                onSaveActiveCheckIn(null)
            } catch (e: Exception) {
                checkInNotice = e.message ?: "No se pudo finalizar el check-in."
            }
        }
    }
    LaunchedEffect(selected) {
        if (selected == "Explorar" || selected == "Ajustes") {
            if (catalogProviders.isEmpty()) try { catalogProviders = catalog.watchProviders() }
            catch (e: Exception) { catalogError = e.message ?: "No se pudieron cargar las plataformas." }
        }
        if (selected == "Inicio") {
            val enabled = homeBlocks.filter { it.second }.map { it.first }.toSet()
            if ("movies" in enabled && homeMovies.isEmpty()) runCatching { homeMovies = catalog.popularMovies(1) }
            if ("series" in enabled && homeSeries.isEmpty()) runCatching { homeSeries = catalog.popularSeries(1) }
            if ("rec" in enabled && socialDashboard == null) runCatching { socialDashboard = social.load() }
        }
    }
    LaunchedEffect(selected, calendarMode, data.toString()) {
        if ((selected == "Calendario" && calendarMode != "Diario") || selected == "Películas" || selected == "Series") {
            calendarEventsBusy = true
            calendarEventsError = null
            try {
                val today = java.time.LocalDate.now().toString()
                if (selected == "Películas" || calendarMode == "Películas") {
                    val watchlist = data.optJSONArray("watchlist") ?: org.json.JSONArray()
                    val ownPendingKeys = (0 until watchlist.length()).map { watchlist.optString(it) }
                        .filter { it.startsWith("m") }.take(20).toSet()
                    val ownPending = ownPendingKeys.mapNotNull { key ->
                        val item = catalog.byKey(key) ?: return@mapNotNull null
                        item.takeIf { it.releaseDate.length >= 10 && it.releaseDate >= today }
                            ?.let { NativeCalendarEvent(it.releaseDate, it, "De tus pendientes") }
                    }
                    val upcoming = catalog.upcomingMovies(1)
                        .filter { it.releaseDate.length >= 10 && it.releaseDate >= today }
                        .map { NativeCalendarEvent(it.releaseDate, it, "Próximo estreno en cines") }
                    calendarMovieEvents = (ownPending + upcoming)
                        .distinctBy { it.media.key }
                        .sortedBy { it.date }.take(40)
                } else {
                    val trackedKeys = SeriesLibraryProjection.entries(data).map { it.key }
                    val tracked = kotlinx.coroutines.coroutineScope {
                        trackedKeys.take(20).map { key ->
                            async {
                                runCatching {
                                    val media = catalog.byKey(key) ?: return@async emptyList<NativeCalendarEvent>()
                                    val next = catalog.details(media).optJSONObject("next_episode_to_air")
                                    val date = next?.optString("air_date").orEmpty()
                                    if (date.length < 10 || date < today) emptyList()
                                    else {
                                        val shield = data.optJSONObject("prefs")?.optBoolean("spoil", false) == true
                                        val detail = "T${next.optInt("season_number")} · E${next.optInt("episode_number")}" +
                                            if (shield) " · Episodio oculto"
                                            else next.optString("name").takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                                        listOf(NativeCalendarEvent(date, media, "De las series que sigues", detail))
                                    }
                                }.getOrElse { emptyList() }
                            }
                        }.awaitAll().flatten()
                    }
                    val seen = tracked.map { it.media.key }.toSet()
                    val premierePages = kotlinx.coroutines.coroutineScope {
                        (1..2).map { page ->
                            async { catalog.upcomingSeries(today, page) }
                        }.awaitAll().flatten()
                    }
                    val latestPremiereDate = java.time.LocalDate.parse(today).plusDays(150).toString()
                    val premieres = premierePages
                        .filter {
                            it.releaseDate.length >= 10 &&
                                it.releaseDate >= today &&
                                it.releaseDate <= latestPremiereDate &&
                                it.posterPath != null &&
                                it.key !in seen
                        }
                        .distinctBy { it.key }
                        .map { NativeCalendarEvent(it.releaseDate, it, "Estreno de serie") }
                    calendarSeriesEvents = (tracked + premieres).distinctBy { it.media.key }
                        .sortedBy { it.date }.take(40)
                }
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException)
                    calendarEventsError = e.message ?: "No se pudo cargar el calendario de estrenos."
            } finally { calendarEventsBusy = false }
        }
    }
    LaunchedEffect(selected, query) {
        if (selected == "Inicio" || selected == "Explorar") {
            // Debounce search input so typing quickly does not fire one TMDB request per character.
            if (selected == "Explorar" && query.isNotBlank()) kotlinx.coroutines.delay(350)
            catalogBusy = true
            catalogError = null
            try {
                catalogPage = 1
                val firstPage = when {
                    selected == "Explorar" && query.isNotBlank() -> catalog.search(query.trim(), 1)
                    selected == "Explorar" -> catalog.discover(
                        catalogType, catalogYear.toIntOrNull(), catalogMinRating.toDouble(),
                        catalogSort, catalogProviderId, 1, catalogMaxRuntime.takeIf { it > 0 },
                        if (catalogUseMyProviders) preferredProviderIds else emptyList()
                    )
                    else -> catalog.trending(1)
                }
                titles = firstPage
                catalogHasMore = firstPage.size >= 20
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException)
                    catalogError = e.message ?: "No se pudo cargar el catálogo."
            } finally {
                catalogBusy = false
            }
        }
    }
    LaunchedEffect(initialSearch) { if (initialSearch) selected = "Explorar" }
    LaunchedEffect(initialOpen) {
        val key = initialOpen
        if (!key.isNullOrBlank()) {
            try { selectedMedia = catalog.byKey(key) } catch (_: Exception) { catalogError = "No se pudo abrir el título." }
        }
    }
    LaunchedEffect(selectedMedia?.key) {
        val current = selectedMedia
        mediaDetails = null
        if (current != null) {
            detailsBusy = true
            try {
                val details = catalog.details(current)
                mediaDetails = details
                onRememberMetadata(current.key, details)
                if (socialDashboard == null) socialDashboard = social.load()
            } catch (_: Exception) { mediaDetails = null }
            finally { detailsBusy = false }
        }
    }
    LaunchedEffect(selectedMedia?.key, selectedSeason) {
        val current = selectedMedia
        seasonEpisodes = null
        if (current?.type == "tv") {
            try { seasonEpisodes = catalog.seasonDetails(current, selectedSeason).optJSONArray("episodes") }
            catch (_: Exception) { seasonEpisodes = null }
        }
    }

    val openPerson: (Int) -> Unit = { personId ->
        if (personId > 0) {
            selectedPersonId = personId
            selectedPerson = null
            personError = null
            personBusy = true
            scope.launch {
                try {
                    val details = catalog.personDetails(personId)
                    if (selectedPersonId == personId) selectedPerson = details
                } catch (e: Exception) {
                    if (selectedPersonId == personId) personError = e.message ?: "No se pudo cargar la ficha de esta persona."
                } finally {
                    if (selectedPersonId == personId) personBusy = false
                }
            }
        }
    }
    LaunchedEffect(selected) {
        if (selected == "Social") {
            socialBusy = true
            try {
                socialDashboard = social.load()
                social.markRecommendationsSeen()
                socialDashboard = social.load()
            }
            catch (e: Exception) { catalogError = e.message ?: "No se pudo cargar la parte social." }
            finally { socialBusy = false }
        }
    }
    val counts = remember(data.toString()) {
        val eps = data.optJSONObject("eps")
        val episodeCount = eps?.keys()?.asSequence()?.sumOf { eps.optJSONObject(it)?.length() ?: 0 } ?: 0
        listOf("Pendientes" to (data.optJSONArray("watchlist")?.length() ?: 0),
            "Vistas" to (data.optJSONArray("watched")?.length() ?: 0),
            "Favoritos" to (data.optJSONArray("favorites")?.length() ?: 0),
            "Episodios vistos" to episodeCount,
            "Listas" to (data.optJSONArray("lists")?.length() ?: 0))
    }
    Box(
        Modifier.fillMaxSize().background(Bg),
        contentAlignment = Alignment.TopCenter
    ) {
    Scaffold(
        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().fillMaxHeight(),
        containerColor = Bg,
        topBar = {
            Box(
                Modifier.fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.74f),
                            0.7f to Color.Black.copy(alpha = 0.38f),
                            1f to Color.Transparent
                        )
                    )
                    .statusBarsPadding()
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val headerAvatar = profilePhoto.takeIf {
                        it.startsWith("data:image/") || it.startsWith("https://")
                    } ?: socialDashboard?.profile?.optString("photo")
                        ?.takeIf { it.startsWith("https://") }
                    Box(
                        Modifier.size(42.dp).clip(CircleShape)
                            .background(Color(0xFF2A2A2D))
                            .clickable { showSettingsSheet = true },
                        contentAlignment = Alignment.Center
                    ) {
                        if (headerAvatar != null) {
                            AsyncImage(
                                model = headerAvatar,
                                contentDescription = "Foto de perfil",
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            NativeReelogIcon("user", Color(0xFF8E8E93), Modifier.size(28.dp))
                        }
                    }
                    Row(
                        Modifier.weight(1f).height(42.dp)
                            .clip(RoundedCornerShape(21.dp))
                            .background(Color(0x612C2C30))
                            .border(1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(21.dp))
                            .clickable { selected = "Explorar" }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        NativeReelogIcon("search", Color(0xFFD1D1D6), Modifier.size(20.dp))
                        Text("Buscar", color = Color(0xFF8E8E93), fontSize = 16.sp, maxLines = 1)
                    }
                    Box(
                        Modifier.size(42.dp).clip(CircleShape)
                            .background(Color(0x612C2C30))
                            .border(1.dp, Color.White.copy(alpha = 0.13f), CircleShape)
                            .clickable { selected = "Estadísticas" },
                        contentAlignment = Alignment.Center
                    ) {
                        NativeReelogIcon("chart", Color.White, Modifier.size(21.dp))
                    }
                    Box(
                        Modifier.size(42.dp).clip(CircleShape)
                            .background(Color(0x612C2C30))
                            .border(1.dp, Color.White.copy(alpha = 0.13f), CircleShape)
                            .clickable { showSettingsSheet = true },
                        contentAlignment = Alignment.Center
                    ) {
                        NativeReelogIcon("settings", Color.White, Modifier.size(21.dp))
                    }
                }
            }
        },
        bottomBar = {
        Box(
            Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                Modifier.fillMaxWidth().widthIn(max = 452.dp)
                    .shadow(20.dp, RoundedCornerShape(36.dp))
                    .clip(RoundedCornerShape(36.dp))
                    .background(Color(0x6B1E1E22), RoundedCornerShape(36.dp))
                    .background(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.13f),
                            0.34f to Color.White.copy(alpha = 0.03f),
                            0.62f to Color.Transparent
                        ),
                        RoundedCornerShape(36.dp)
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(36.dp))
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    "Inicio" to "home",
                    "Series" to "series",
                    "Películas" to "movies",
                    "Actividad" to "activity",
                    "Biblioteca" to "library"
                ).forEach { (tab, icon) ->
                    val active = selected == tab
                    Box(
                        Modifier.weight(1f).height(56.dp)
                            .clip(RoundedCornerShape(30.dp))
                            .background(if (active) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                            .border(
                                1.dp,
                                if (active) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                                RoundedCornerShape(30.dp)
                            )
                            .clickable { selected = tab },
                        contentAlignment = Alignment.Center
                    ) {
                        NativeReelogIcon(
                            icon,
                            if (active) Color.White else Color(0xFF8E8E93),
                            Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (selected != "Inicio") {
                Text(
                    when (selected) {
                        "Explorar" -> "Explorar"
                        "Biblioteca" -> "Biblioteca"
                        "Series" -> "Series"
                        "Películas" -> "Películas"
                        "Actividad" -> "Actividad"
                        "Calendario" -> "Calendario"
                        "Estadísticas" -> "Estadísticas"
                        "Social" -> "Comunidad"
                        else -> "Ajustes"
                    },
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp
                )
            }
            if (activeCheckIn != null) {
                val timer = activeCheckIn
                val startAt = timer.optLong("startedAt")
                val pausedAt = timer.optLong("pausedAt")
                val pausedTotal = timer.optLong("pausedTotalMs")
                val referenceTime = if (pausedAt > 0L) pausedAt else clockNow
                val elapsed = (referenceTime - startAt - pausedTotal).coerceAtLeast(0L)
                val total = timer.optLong("durationMinutes", 45L) * 60_000L
                val remaining = (total - elapsed).coerceAtLeast(0L)
                val seconds = remaining / 1000L
                val countdown = String.format(java.util.Locale.US, "%02d:%02d:%02d",
                    seconds / 3600, (seconds / 60) % 60, seconds % 60)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(24.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("VIENDO AHORA", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(if (pausedAt > 0L) "En pausa" else countdown, fontSize = 20.sp,
                            fontWeight = FontWeight.Bold, color = if (remaining == 0L) Color(0xFFFFC078) else Color.White)
                    }
                    Text(timer.optString("title"), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    if (timer.optInt("season") > 0) {
                        val hidden = data.optJSONObject("prefs")?.optBoolean("spoil", false) == true
                        val episodeLabel = if (hidden) "Episodio oculto"
                            else timer.optString("episodeName").ifBlank { "Episodio ${timer.optInt("episode")}" }
                        Text("T${timer.optInt("season")} · E${timer.optInt("episode")} · $episodeLabel",
                            color = Muted, fontSize = 12.sp)
                    }
                    checkInNotice?.let { Text(it, color = Muted, fontSize = 12.sp) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = {
                            val now = System.currentTimeMillis()
                            val updated = org.json.JSONObject(timer.toString())
                            if (pausedAt > 0L) {
                                updated.put("pausedTotalMs", pausedTotal + (now - pausedAt).coerceAtLeast(0L))
                                    .put("pausedAt", 0L)
                            } else updated.put("pausedAt", now)
                            onSaveActiveCheckIn(updated)
                        }, modifier = Modifier.weight(1f)) {
                            Text(if (pausedAt > 0L) "Reanudar" else "Pausar")
                        }
                        Button(onClick = finishActiveCheckIn, modifier = Modifier.weight(1f)) {
                            Text("Terminar")
                        }
                        TextButton(onClick = {
                            onSaveActiveCheckIn(null)
                            checkInNotice = "Check-in cancelado."
                        }) { Text("Cancelar") }
                    }
                }
            }
            when (selected) {
                "Inicio", "Explorar" -> {
                    if (selected == "Explorar") {
                        OutlinedTextField(query, { query = it },
                            Modifier.fillMaxWidth(), label = { Text("Buscar películas y series") }, singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
                        Text("Filtros del catálogo", fontWeight = FontWeight.SemiBold)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Todo", "Películas", "Series").forEach { type ->
                                NativeReelogFilterChip(selected = catalogType == type, onClick = { catalogType = type }, label = { Text(type) })
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = catalogYear, onValueChange = { catalogYear = it.filter(Char::isDigit).take(4) },
                                modifier = Modifier.weight(1f), label = { Text("Año") }, singleLine = true
                            ,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
                            Column(Modifier.weight(2f)) {
                                Text("Nota mínima " + String.format(java.util.Locale.US, "%.1f", catalogMinRating), color = Muted, fontSize = 12.sp)
                                Slider(
                                    value = catalogMinRating,
                                    onValueChange = { catalogMinRating = it },
                                    valueRange = 0f..9f,
                                    steps = 17,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Accent,
                                        activeTrackColor = Accent,
                                        inactiveTrackColor = Line,
                                        activeTickColor = Accent,
                                        inactiveTickColor = Line
                                    )
                                )
                            }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Popularidad", "Mejor valoradas", "Más recientes").forEach { sort ->
                                NativeReelogFilterChip(selected = catalogSort == sort, onClick = { catalogSort = sort }, label = { Text(sort) })
                            }
                        }
                        Text(if (catalogType == "Series") "Duración máxima por episodio"
                            else "Duración máxima", color = Muted, fontSize = 12.sp)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0, 90, 120, 150, 180, 240).forEach { minutes ->
                                NativeReelogFilterChip(selected = catalogMaxRuntime == minutes,
                                    onClick = { catalogMaxRuntime = minutes },
                                    label = { Text(if (minutes == 0) "Sin límite" else "≤ $minutes min") })
                            }
                        }
                        Text("Plataformas en España", color = Muted, fontSize = 12.sp)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            NativeReelogFilterChip(selected = catalogProviderId == null && !catalogUseMyProviders,
                                onClick = { catalogProviderId = null; catalogUseMyProviders = false },
                                label = { Text("Todas") })
                            if (preferredProviderIds.isNotEmpty()) {
                                NativeReelogFilterChip(selected = catalogUseMyProviders,
                                    onClick = { catalogUseMyProviders = !catalogUseMyProviders; catalogProviderId = null },
                                    label = { Text("Mis plataformas (" + preferredProviderIds.size + ")") })
                            }
                            catalogProviders.take(30).forEach { provider ->
                                NativeReelogFilterChip(selected = catalogProviderId == provider.id && !catalogUseMyProviders,
                                    onClick = {
                                        catalogUseMyProviders = false
                                        catalogProviderId = if (catalogProviderId == provider.id) null else provider.id
                                    },
                                    label = { Text(provider.name) })
                            }
                        }
                        if (query.isNotBlank()) {
                            Text("La búsqueda por título se muestra sin aplicar los filtros de descubrimiento.",
                                color = Muted, fontSize = 11.sp)
                        } else {
                            OutlinedButton(onClick = {
                                scope.launch {
                                    catalogBusy = true
                                    catalogError = null
                                    try {
                                        val year = catalogYear.toIntOrNull()?.takeIf { it in 1870..2100 }
                                        titles = catalog.discover(catalogType, year, catalogMinRating.toDouble(),
                                            catalogSort, catalogProviderId, 1, catalogMaxRuntime.takeIf { it > 0 },
                                            if (catalogUseMyProviders) preferredProviderIds else emptyList())
                                        catalogPage = 1
                                        catalogHasMore = titles.size >= 20
                                    } catch (e: Exception) {
                                        catalogError = e.message ?: "No se pudieron aplicar los filtros."
                                    } finally { catalogBusy = false }
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Aplicar filtros") }
                        }
                    } else Text(if (selected == "Series") "Descubre series y sigue tus temporadas." else "Descubre qué ver y guarda tus próximos títulos.", color = Muted)
                    if (catalogBusy) CircularProgressIndicator(color = Accent)
                    if (catalogError != null) Text(catalogError!!, color = Color(0xFFFF8B80))
                    if (selected == "Series") {
                        Text("Tus series", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        val tracked = (0 until (data.optJSONArray("watchlist")?.length() ?: 0)).map { data.optJSONArray("watchlist")!!.optString(it) } +
                            (0 until (data.optJSONArray("watched")?.length() ?: 0)).map { data.optJSONArray("watched")!!.optString(it) } +
                            (data.optJSONObject("eps")?.keys()?.asSequence()?.toList() ?: emptyList())
                        tracked.filter { it.startsWith("t") }.distinct().forEach { key ->
                            val item = data.optJSONObject("items")?.optJSONObject(key) ?: return@forEach
                            val progress = data.optJSONObject("eps")?.optJSONObject(key)
                            val episodeCount = progress?.length() ?: 0
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(22.dp)).clickable {
                                selectedMedia = MediaTitle(key.drop(1).toIntOrNull() ?: 0, "tv", item.optString("title"),
                                    item.optString("overview"), null, null, item.optString("date"), item.optDouble("rating"))
                            }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(item.optString("poster").takeIf { it.isNotBlank() }, null, Modifier.width(48.dp).height(70.dp), contentScale = ContentScale.Crop)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.optString("title"), fontWeight = FontWeight.SemiBold)
                                    Text("$episodeCount episodios vistos", color = Muted, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    if (selected == "Series") Text("Descubrir series", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    if (selected != "Inicio") titles.forEach { media ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(24.dp))
                            .clickable { selectedMedia = media }.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(model = reelogPosterModel(media.posterUrl), contentDescription = media.title,
                                modifier = Modifier.width(76.dp).height(112.dp), contentScale = ContentScale.Crop)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(media.title, fontWeight = FontWeight.SemiBold)
                                Text(if (media.type == "tv") "Serie" else "Película", color = Muted, fontSize = 12.sp)
                                Text(media.releaseDate.take(4), color = Muted, fontSize = 12.sp)
                                Text("★ " + "%.1f".format(media.rating), color = Color(0xFFF5C518), fontSize = 12.sp)
                            }
                            Text("＋", color = Color.White, fontSize = 23.sp)
                        }
                    }
                    if (catalogHasMore) {
                        OutlinedButton(
                            onClick = {
                                if (!catalogBusy) scope.launch {
                                    catalogBusy = true
                                    try {
                                        val next = catalogPage + 1
                                        val extra = when {
                                            selected == "Explorar" && query.isNotBlank() -> catalog.search(query.trim(), next)
                                            selected == "Explorar" -> catalog.discover(
                                                catalogType, catalogYear.toIntOrNull(), catalogMinRating.toDouble(),
                                                catalogSort, catalogProviderId, next, catalogMaxRuntime.takeIf { it > 0 },
                                                if (catalogUseMyProviders) preferredProviderIds else emptyList()
                                            )
                                            else -> catalog.trending(next)
                                        }
                                        titles = titles + extra
                                        catalogPage = next
                                        catalogHasMore = extra.size >= 20
                                    } catch (e: Exception) {
                                        catalogError = e.message ?: "No se pudieron cargar más resultados."
                                    } finally { catalogBusy = false }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !catalogBusy
                        ) { Text(if (catalogBusy) "Cargando…" else "Cargar más") }
                    }
if (selected == "Inicio") {
                        NativeHomeDashboard(
                            data = data,
                            titles = titles,
                            homeBlocks = homeBlocks,
                            homeMovies = homeMovies,
                            homeSeries = homeSeries,
                            recommendations = socialDashboard?.recommendations,
                            onOpenMedia = { selectedMedia = it },
                            onOpenKey = { key -> scope.launch { try { selectedMedia = catalog.byKey(key) } catch (e: Exception) { catalogError = e.message } } }
                        )
                    }
                }
"Series" -> NativeSeriesTab(
                    data = data,
                    catalog = catalog,
                    upcoming = calendarSeriesEvents,
                    upcomingBusy = calendarEventsBusy,
                    upcomingError = calendarEventsError,
                    onOpenKey = { key -> scope.launch { try { selectedMedia = catalog.byKey(key) } catch (e: Exception) { catalogError = e.message } } },
                    onMarkNextEpisode = { key, season, episode, date, totalEpisodes ->
                        scope.launch {
                            try {
                                val media = catalog.byKey(key) ?: error("No se pudo recuperar la serie.")
                                onEpisode(key, season, episode, true, date, totalEpisodes.takeIf { it > 0 })
                                if (data.optJSONObject("prefs")?.optBoolean("epPoll", true) == true) {
                                    episodePoll = Triple(key, season, episode)
                                    episodePollTitle = media.title
                                    episodePollRating = 0
                                    episodePollMvp = ""
                                    val details = if (selectedMedia?.key == key && mediaDetails != null)
                                        mediaDetails!! else catalog.details(media)
                                    val castRows = details.optJSONObject("credits")?.optJSONArray("cast")
                                    episodePollCast = if (castRows == null) emptyList() else
                                        (0 until minOf(castRows.length(), 12)).mapNotNull { castRows.optJSONObject(it) }
                                            .map { it.optString("character").ifBlank { it.optString("name") } }
                                            .filter { it.isNotBlank() }.distinct()
                                }
                                checkInNotice = "T$season · E$episode marcado como visto."
                            } catch (e: Exception) {
                                checkInNotice = e.message ?: "No se pudo marcar el siguiente episodio."
                            }
                        }
                    }
                )
                "Películas" -> NativeMoviesTab(
                    data = data,
                    upcoming = calendarMovieEvents,
                    upcomingBusy = calendarEventsBusy,
                    upcomingError = calendarEventsError,
                    onOpenKey = { key -> scope.launch { try { selectedMedia = catalog.byKey(key) } catch (e: Exception) { catalogError = e.message } } }
                )
                "Actividad" -> NativeActivityTab(
                    data = data,
                    onOpenKey = { key -> scope.launch { try { selectedMedia = catalog.byKey(key) } catch (e: Exception) { catalogError = e.message } } },
                    onOpenSocial = { selected = "Social" }
                )
                "Biblioteca" -> NativeLibraryTab(
                    data = data,
                    counts = counts,
                    onShowListDialog = { showListDialog = true },
                    selectedListId = selectedListId,
                    onSelectList = { selectedListId = it },
                    libraryFilter = libraryFilter,
                    onLibraryFilterChange = { libraryFilter = it },
                    libraryQuery = libraryQuery,
                    onLibraryQueryChange = { libraryQuery = it },
                    librarySort = librarySort,
                    onLibrarySortChange = { librarySort = it },
                    libraryMediaType = libraryMediaType,
                    onLibraryMediaTypeChange = { libraryMediaType = it },
                    libraryRatingMode = libraryRatingMode,
                    onLibraryRatingModeChange = { libraryRatingMode = it },
                    libraryMinRating = libraryMinRating,
                    onLibraryMinRatingChange = { libraryMinRating = it.coerceIn(1, 5) },
                    onDeleteList = onDeleteList,
                    onSetTier = onSetTier,
                    onMoveListItem = onMoveListItem,
                    onExportTierList = onExportTierList,
                    onOpenKey = { key -> scope.launch { try { selectedMedia = catalog.byKey(key) } catch (e: Exception) { catalogError = e.message } } }
                )
"Calendario" -> NativeCalendarTab(
                    data = data,
                    calendarMonth = calendarMonth,
                    onCalendarMonthChange = { calendarMonth = it },
                    selectedCalendarDay = selectedCalendarDay,
                    onSelectedCalendarDayChange = { selectedCalendarDay = it },
                    calendarMode = calendarMode,
                    onCalendarModeChange = { calendarMode = it; calendarEventsError = null },
                    calendarEventsBusy = calendarEventsBusy,
                    calendarEventsError = calendarEventsError,
                    calendarSeriesEvents = calendarSeriesEvents,
                    calendarMovieEvents = calendarMovieEvents,
                    onOpenKey = { key -> scope.launch { try { selectedMedia = catalog.byKey(key) } catch (e: Exception) { catalogError = e.message } } },
                    onOpenMedia = { selectedMedia = it },
                    onExportMonthImage = onExportDiaryImage
                )
"Estadísticas" -> NativeStatisticsTab(
                    data = data,
                    onBack = { selected = "Inicio" },
                    onExportImage = onExportStatistics
                )
                "Social" -> NativeSocialTab(
                    session = session,
                    social = social,
                    socialDashboard = socialDashboard,
                    onDashboardChange = { socialDashboard = it },
                    profileUsername = profileUsername,
                    onProfileUsernameChange = { profileUsername = it },
                    profileName = profileName,
                    onProfileNameChange = { profileName = it },
                    profilePhoto = profilePhoto,
                    onProfilePhotoChange = { profilePhoto = it },
                    editingProfile = editingProfile,
                    onEditingProfileChange = { editingProfile = it },
                    profilePhotoImportBusy = profilePhotoImportBusy,
                    onPickProfilePhoto = { profilePhotoLauncher.launch(arrayOf("image/*")) },
                    socialBusy = socialBusy,
                    onSocialBusyChange = { socialBusy = it },
                    socialQuery = socialQuery,
                    onSocialQueryChange = { socialQuery = it },
                    socialResults = socialResults,
                    onSocialResultsChange = { socialResults = it },
                    socialNotice = socialNotice,
                    onSocialNotice = { socialNotice = it },
                    onSocialError = { catalogError = it },
                    onOpenActivityThread = openActivityThread,
                    onReportUser = { userId, username -> reportTarget = userId to username; reportReason = "" }
                )
                "Ajustes" -> NativeSettingsTab(
                    session = session,
                    onCustomizeHome = { showHomeDialog = true },
                    data = data,
                    syncing = syncing,
                    notificationsEnabled = notificationsEnabled,
                    onNotificationsEnabledChange = { enabled -> notificationsEnabled = enabled },
                    updateState = updateState,
                    onRefresh = onRefresh,
                    onExportCopy = { exportLauncher.launch("reelog-copia.json") },
                    onExportDiaryCsv = { diaryExportLauncher.launch("reelog-diario.csv") },
                    onImportFile = {
                        importLauncher.launch(arrayOf(
                            "text/csv", "text/comma-separated-values", "application/json", "text/plain", "*/*"
                        ))
                    },
                    onSetPreference = onSetPreference,
                    providers = catalogProviders,
                    onSetPreferredProviders = onSetPreferredProviders,
                    onRequestNotificationPermission = {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                    onCheckUpdate = onCheckUpdate,
                    onInstallUpdate = onInstallUpdate,
                    onSignOut = onSignOut,
                    onDeleteAccount = onDeleteAccount
                )
                else -> Text("Esta sección está pendiente de migración nativa. Tu cuenta y biblioteca siguen conectadas.",
                    color = Muted, lineHeight = 22.sp)
            }
            if (message != null) Text(message, color = Muted, fontSize = 12.sp)
        }
    }
    }


    if (showSettingsSheet) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showSettingsSheet = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                Modifier.fillMaxSize().background(Color(0x99000000)),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp).fillMaxHeight(0.9f),
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = Color(0xFF151515),
                    border = BorderStroke(1.dp, Line),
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
                            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Ajustes", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            TextButton(
                                onClick = { showSettingsSheet = false },
                                modifier = Modifier.size(38.dp).clip(CircleShape)
                                    .background(Panel),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("×", fontSize = 24.sp, lineHeight = 24.sp)
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val settingsAvatar = profilePhoto.takeIf {
                                it.startsWith("data:image/") || it.startsWith("https://")
                            }
                            Box(
                                Modifier.size(64.dp).clip(CircleShape)
                                    .background(Color(0xFF2A2A2D)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (settingsAvatar != null) {
                                    AsyncImage(
                                        model = settingsAvatar,
                                        contentDescription = "Foto de perfil",
                                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    NativeReelogIcon("user", Color(0xFF8E8E93), Modifier.size(42.dp))
                                }
                            }
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    profileName.ifBlank { session.name.orEmpty().ifBlank { "Tu perfil" } },
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Text(
                                    session.email ?: "Cuenta conectada",
                                    color = Muted,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        }
                        Divider(color = Line)
                        Column(
                            Modifier.weight(1f).verticalScroll(rememberScrollState())
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            NativeSettingsTab(
                    session = session,
                    onCustomizeHome = { showHomeDialog = true },
                    data = data,
                    syncing = syncing,
                    notificationsEnabled = notificationsEnabled,
                    onNotificationsEnabledChange = { enabled -> notificationsEnabled = enabled },
                    updateState = updateState,
                    onRefresh = onRefresh,
                    onExportCopy = { exportLauncher.launch("reelog-copia.json") },
                    onExportDiaryCsv = { diaryExportLauncher.launch("reelog-diario.csv") },
                    onImportFile = {
                        importLauncher.launch(arrayOf(
                            "text/csv", "text/comma-separated-values", "application/json", "text/plain", "*/*"
                        ))
                    },
                    onSetPreference = onSetPreference,
                    providers = catalogProviders,
                    onSetPreferredProviders = onSetPreferredProviders,
                    onRequestNotificationPermission = {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                    onCheckUpdate = onCheckUpdate,
                    onInstallUpdate = onInstallUpdate,
                    onSignOut = onSignOut,
                    onDeleteAccount = onDeleteAccount
                )
                        }
                    }
                }
            }
        }
    }

    pendingImport?.let { (raw, fileName) ->
        val app = runCatching { org.json.JSONObject(raw).optString("app") }.getOrNull()
        val backup = app == "reelog" || app == "cinevault"
        val preview = if (app == "reelog-external-import") runCatching { ExternalImportParser.decode(raw) }.getOrNull()
            else if (backup) null else runCatching { ExternalImportParser.parse(fileName, raw) }.getOrNull()
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Revisar importación") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(fileName, color = Muted)
                    if (backup) {
                        Text("Se ha detectado una copia de Reelog. Se combinará con la biblioteca actual.")
                    } else if (preview != null) {
                        Text(preview.size.toString() + " registros detectados.")
                        Text(preview.count { it.watched }.toString() + " visionados · " +
                            preview.count { it.watchlist }.toString() + " pendientes · " +
                            preview.count { it.favorite }.toString() + " favoritos · " +
                            preview.count { it.rating != null }.toString() + " valoraciones · " +
                            preview.count { it.season != null && it.episode != null }.toString() + " episodios")
                        Text("Los títulos se buscarán en TMDB. Los que no tengan coincidencia se omitirán.", color = Muted, fontSize = 12.sp)
                    } else {
                        Text("No se reconoce el formato o no contiene títulos compatibles.", color = Color(0xFFFF8B80))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    onImportBackup(raw, fileName)
                }, enabled = backup || preview != null) { Text("Importar") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancelar") } }
        )
    }
    if (showListDialog) AlertDialog(
        onDismissRequest = { showListDialog = false },
        title = { Text("Crear una colección") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(newListName, { newListName = it.take(60) },
                    label = { Text("Nombre") }, singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
                Text("Una lista normal agrupa títulos. Una tier list permite clasificarlos por niveles S, A, B, C y D.",
                    color = Muted, fontSize = 12.sp)
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = {
                    onCreateList(newListName); newListName = ""; showListDialog = false
                }, enabled = newListName.isNotBlank()) { Text("Crear lista") }
                TextButton(onClick = {
                    onCreateTierList(newListName); newListName = ""; showListDialog = false
                }, enabled = newListName.isNotBlank()) { Text("Crear tier list") }
            }
        },
        dismissButton = { TextButton(onClick = { showListDialog = false }) { Text("Cancelar") } }
    )
    pendingEpisodeMark?.let { target ->
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = {
                pendingEpisodeMark = null
                episodeDateError = null
            },
            confirmButton = {
                TextButton(onClick = {
                    val millis = episodeDatePicker.selectedDateMillis ?: episodeDateTodayMillis
                    val chosenDate = java.time.Instant.ofEpochMilli(millis)
                        .atZone(java.time.ZoneOffset.UTC).toLocalDate()
                    if (chosenDate.isAfter(episodeDateToday)) {
                        episodeDateError = "No puedes registrar episodios en una fecha futura."
                    } else {
                        val media = selectedMedia?.takeIf { it.key == target.first }
                        if (media == null) {
                            episodeDateError = "Vuelve a abrir la ficha de la serie."
                        } else {
                            onEpisode(
                                target.first, target.second, target.third, true, chosenDate.toString(),
                                tmdbSeriesEpisodeTotal(mediaDetails).takeIf { it > 0 }
                            )
                            if (data.optJSONObject("prefs")?.optBoolean("epPoll", true) == true) {
                                episodePoll = target
                                episodePollTitle = media.title
                                val epKey = "${target.second}x${target.third}"
                                val savedVote = data.optJSONObject("epv")?.optJSONObject(target.first)
                                    ?.optJSONObject(epKey)
                                episodePollRating = savedVote?.optInt("r") ?: 0
                                episodePollMvp = savedVote?.optString("mvp").orEmpty()
                                val castRows = mediaDetails?.optJSONObject("credits")?.optJSONArray("cast")
                                episodePollCast = if (castRows == null) emptyList() else
                                    (0 until minOf(castRows.length(), 12)).mapNotNull { castRows.optJSONObject(it) }
                                        .map { it.optString("character").ifBlank { it.optString("name") } }
                                        .filter { it.isNotBlank() }.distinct()
                            }
                            pendingEpisodeMark = null
                            episodeDateError = null
                        }
                    }
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingEpisodeMark = null
                    episodeDateError = null
                }) { Text("Cancelar") }
            }
        ) {
            Column {
                MaterialTheme(
                    colorScheme = MaterialTheme.colorScheme.copy(
                        primary = Accent,
                        onPrimary = Color.White,
                        secondary = Accent,
                        onSecondary = Color.White
                    )
                ) {
                    androidx.compose.material3.DatePicker(state = episodeDatePicker)
                }
                episodeDateError?.let {
                    Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                }
            }
        }
    }
    episodePoll?.let { target ->
        AlertDialog(
            onDismissRequest = { episodePoll = null },
            title = { Text("¿Qué tal el episodio?") },
            text = {
                Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${episodePollTitle} · T${target.second} · E${target.third}", color = Muted, fontSize = 12.sp)
                    val reactions = listOf("😴" to "Flojo", "😐" to "Normal", "🙂" to "Bien", "😮" to "Muy bueno", "🤯" to "Brutal")
                    reactions.forEachIndexed { index, reaction ->
                        NativeReelogFilterChip(
                            selected = episodePollRating == index + 1,
                            onClick = { episodePollRating = if (episodePollRating == index + 1) 0 else index + 1 },
                            label = { Text("${reaction.first}  ${reaction.second}") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (episodePollCast.isNotEmpty()) {
                        Text("MVP del episodio", fontWeight = FontWeight.SemiBold)
                        episodePollCast.forEach { candidate ->
                            NativeReelogFilterChip(
                                selected = episodePollMvp == candidate,
                                onClick = { episodePollMvp = if (episodePollMvp == candidate) "" else candidate },
                                label = { Text(candidate) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetEpisodeVote(target.first, target.second, target.third, episodePollRating, episodePollMvp)
                    episodePoll = null
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { episodePoll = null }) { Text("Ahora no") } }
        )
    }
    if (showHomeDialog) AlertDialog(
        onDismissRequest = { showHomeDialog = false },
        title = { Text("Personalizar Inicio") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Activa, oculta y ordena los módulos de tu pantalla principal.",
                    color = Muted, fontSize = 12.sp)
                homeBlocks.forEachIndexed { index, block ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(16.dp)).padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            TextButton(onClick = {
                                if (index > 0) homeBlocks = homeBlocks.toMutableList().apply {
                                    val value = this[index - 1]; this[index - 1] = this[index]; this[index] = value
                                }
                            }, enabled = index > 0) { Text("↑") }
                            TextButton(onClick = {
                                if (index < homeBlocks.lastIndex) homeBlocks = homeBlocks.toMutableList().apply {
                                    val value = this[index + 1]; this[index + 1] = this[index]; this[index] = value
                                }
                            }, enabled = index < homeBlocks.lastIndex) { Text("↓") }
                        }
                        Text(defaultHomeBlocks.first { it.first == block.first }.second,
                            modifier = Modifier.weight(1f), fontSize = 13.sp)
                        Switch(checked = block.second, onCheckedChange = { enabled ->
                            homeBlocks = homeBlocks.toMutableList().also { it[index] = block.first to enabled }
                        },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Accent,
                checkedTrackColor = Accent.copy(alpha = 0.28f),
                checkedBorderColor = Accent,
                uncheckedThumbColor = Muted,
                uncheckedTrackColor = PanelElevated,
                uncheckedBorderColor = Line
            )
)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSetHomeBlocks(homeBlocks)
                showHomeDialog = false
            }) { Text("Guardar") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { homeBlocks = defaultHomeBlocks.map { it.first to true } }) { Text("Restablecer") }
                TextButton(onClick = { showHomeDialog = false }) { Text("Cancelar") }
            }
        }
    )
    reportTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { reportTarget = null; reportReason = "" },
            title = { Text("Denunciar a @${target.second}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("La denuncia se enviará de forma privada para su revisión.",
                        color = Muted, fontSize = 12.sp)
                    OutlinedTextField(
                        value = reportReason,
                        onValueChange = { reportReason = it.take(500) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Motivo de la denuncia") },
                        minLines = 3,
                        maxLines = 5
                    ,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
                }
            },
            confirmButton = {
                TextButton(enabled = reportReason.isNotBlank() && !reportBusy, onClick = {
                    scope.launch {
                        reportBusy = true
                        try {
                            social.reportUser(target.first, reportReason)
                            socialNotice = "Denuncia enviada."
                            reportTarget = null
                            reportReason = ""
                        } catch (e: Exception) {
                            socialNotice = e.message ?: "No se pudo enviar la denuncia."
                        } finally { reportBusy = false }
                    }
                }) { Text(if (reportBusy) "Enviando…" else "Enviar denuncia") }
            },
            dismissButton = { TextButton(onClick = { reportTarget = null; reportReason = "" }) { Text("Cancelar") } }
        )
    }
    selectedActivityThread?.let { thread ->
        AlertDialog(
            onDismissRequest = { selectedActivityThread = null; activityThread = null },
            title = { Text(thread.third) },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (activityThreadBusy) CircularProgressIndicator(color = Accent)
                    activityThreadError?.let { Text(it, color = Color(0xFFFF8B80)) }
                    val current = activityThread
                    if (current != null) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                scope.launch {
                                    activityThreadBusy = true
                                    try {
                                        social.toggleActivityLike(thread.first, thread.second)
                                        activityThread = social.loadActivityThread(thread.first, thread.second)
                                    } catch (e: Exception) {
                                        activityThreadError = e.message ?: "No se pudo actualizar el me gusta."
                                    } finally { activityThreadBusy = false }
                                }
                            }, enabled = !activityThreadBusy) {
                                Text(if (current.likedByMe) "♥ Te gusta" else "♡ Me gusta")
                            }
                            Text("${current.likes.length()} me gusta", color = Muted, fontSize = 12.sp)
                            Text("${current.comments.length()} comentarios", color = Muted, fontSize = 12.sp)
                        }
                        if (current.comments.length() == 0) Text("Todavía no hay comentarios.", color = Muted)
                        for (i in 0 until current.comments.length()) {
                            val comment = current.comments.optJSONObject(i) ?: continue
                            val authorId = comment.optString("user_id")
                            val author = if (authorId == session.userId) "Tú" else {
                                val people = socialDashboard?.people ?: org.json.JSONArray()
                                (0 until people.length()).mapNotNull { people.optJSONObject(it) }
                                    .firstOrNull { it.optString("user_id") == authorId }
                                    ?.let { "@${it.optString("username")}" } ?: "Usuario"
                            }
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(16.dp)).padding(10.dp)) {
                                Text(author, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                Text(comment.optString("body"), fontSize = 13.sp)
                                TextButton(onClick = {
                                    activityReplyParentId = comment.optString("id").takeIf { it.isNotBlank() }
                                    activityCommentDraft = ""
                                }) { Text("Responder") }
                            }
                        }
                        if (activityReplyParentId != null) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Respondiendo a un comentario", color = Muted, fontSize = 12.sp)
                                TextButton(onClick = { activityReplyParentId = null }) { Text("Cancelar respuesta") }
                            }
                        }
                        OutlinedTextField(
                            value = activityCommentDraft,
                            onValueChange = { activityCommentDraft = it.take(1000) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Escribe un comentario") },
                            minLines = 2,
                            maxLines = 4
                        ,
            shape = RoundedCornerShape(14.dp),
            colors = ReelogOutlinedFieldColors
)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            social.commentActivity(thread.first, thread.second, activityCommentDraft, activityReplyParentId)
                            activityCommentDraft = ""
                            activityReplyParentId = null
                            activityThread = social.loadActivityThread(thread.first, thread.second)
                            activityThreadError = null
                        } catch (e: Exception) {
                            activityThreadError = e.message ?: "No se pudo enviar el comentario."
                        }
                    }
                }, enabled = activityCommentDraft.isNotBlank() && !activityThreadBusy) { Text("Enviar") }
            },
            dismissButton = { TextButton(onClick = { selectedActivityThread = null; activityThread = null }) { Text("Cerrar") } }
        )
    }
    NativeDiaryEntryDialog(
        entry = editingDiaryEntry,
        date = editDiaryDate,
        onDateChange = { editDiaryDate = it },
        note = editDiaryNote,
        onNoteChange = { editDiaryNote = it },
        rating = editDiaryRating,
        onRatingChange = { editDiaryRating = it },
        onSave = {
            val target = editingDiaryEntry
            if (target != null) {
                onUpdateDiaryEntry(target.optString("id"), editDiaryDate, editDiaryNote, editDiaryRating)
                editingDiaryEntry = null
            }
        },
        onDelete = {
            val target = editingDiaryEntry
            if (target != null) {
                onDeleteDiaryEntry(target.optString("id"))
                editingDiaryEntry = null
            }
        },
        onDismiss = { editingDiaryEntry = null }
    )
    if (selectedPersonId > 0) {
        NativePersonDialog(
            person = selectedPerson,
            loading = personBusy,
            error = personError,
            onDismiss = {
                selectedPersonId = 0
                selectedPerson = null
                personError = null
            },
            onOpenMedia = { media ->
                selectedPersonId = 0
                selectedPerson = null
                selectedMedia = media
            }
        )
    }
    selectedMedia?.takeIf { selectedPersonId == 0 }?.let { media ->
        var showMediaLists by remember(media.key) { mutableStateOf(false) }
        var showRatingPicker by remember(media.key) { mutableStateOf(false) }
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { selectedMedia = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                Modifier.fillMaxSize().background(Bg),
                contentAlignment = Alignment.TopCenter
            ) {
                Surface(
                    modifier = Modifier.fillMaxHeight().widthIn(max = 480.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(0.dp),
                    color = Bg,
                    tonalElevation = 0.dp
                ) {
                    Box(Modifier.fillMaxSize()) {
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                        Box(
                                            Modifier.fillMaxWidth().aspectRatio(16f / 13f)
                                                .background(PanelElevated)
                                        ) {
                                            if (media.backdropUrl != null) {
                                                AsyncImage(
                                                    model = media.backdropUrl,
                                                    contentDescription = null,
                                                    modifier = Modifier.matchParentSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                            } else if (media.posterUrl != null) {
                                                AsyncImage(
                                                    model = reelogPosterModel(media.posterUrl),
                                                    contentDescription = null,
                                                    modifier = Modifier.matchParentSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                            }
                                            Box(
                                                Modifier.matchParentSize().background(
                                                    Brush.verticalGradient(
                                                        0f to Color.Black.copy(alpha = 0.08f),
                                                        0.42f to Color.Black.copy(alpha = 0.20f),
                                                        1f to Color.Black.copy(alpha = 0.94f)
                                                    )
                                                )
                                            )
                                            Column(
                                                Modifier.align(Alignment.BottomStart).padding(16.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    if (media.type == "tv") "SERIE" else "PELÍCULA",
                                                    color = Color.White.copy(alpha = 0.76f),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 1.2.sp
                                                )
                                                Text(
                                                    media.title,
                                                    fontSize = 25.sp,
                                                    lineHeight = 28.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    maxLines = 2
                                                )
                                                Text(
                                                    listOf(
                                                        media.releaseDate.take(4),
                                                        "★ " + String.format(java.util.Locale.US, "%.1f", media.rating)
                                                    ).filter { it.isNotBlank() }.joinToString("  ·  "),
                                                    color = Color.White.copy(alpha = 0.84f),
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                        val watchedRows = data.optJSONArray("watched") ?: org.json.JSONArray()
                        val pendingRows = data.optJSONArray("watchlist") ?: org.json.JSONArray()
                        val favoriteRows = data.optJSONArray("favorites") ?: org.json.JSONArray()
                        val isWatched = (0 until watchedRows.length()).any { watchedRows.optString(it) == media.key }
                        val isPending = (0 until pendingRows.length()).any { pendingRows.optString(it) == media.key }
                        val isFavorite = (0 until favoriteRows.length()).any { favoriteRows.optString(it) == media.key }
                        val currentRating = data.optJSONObject("ratings")?.optInt(media.key) ?: 0
                        val mediaLists = data.optJSONArray("lists") ?: org.json.JSONArray()
                        val mediaListCount = (0 until mediaLists.length()).count { listIndex ->
                            val rows = mediaLists.optJSONObject(listIndex)?.optJSONArray("items") ?: org.json.JSONArray()
                            (0 until rows.length()).any { rows.optString(it) == media.key }
                        }
                        val friends = socialDashboard?.friends

                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onLibraryAction(media, "watchlist", !isPending) },
                                modifier = Modifier.weight(1f).height(54.dp)
                                    .border(
                                        1.dp,
                                        if (isPending) Color.White else Color.White.copy(alpha = 0.14f),
                                        RoundedCornerShape(27.dp)
                                    ),
                                shape = RoundedCornerShape(27.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isPending) Color.White else Color.White.copy(alpha = 0.08f),
                                    contentColor = if (isPending) Color.Black else Color.White
                                )
                            ) {
                                NativeReelogIcon(if (isPending) "check" else "bookmark",
                                    if (isPending) Color.Black else Color.White, Modifier.size(19.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (isPending) "En pendientes" else "Pendiente",
                                    fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            Button(
                                onClick = { onLibraryAction(media, "watched", !isWatched) },
                                modifier = Modifier.weight(1f).height(54.dp)
                                    .border(
                                        1.dp,
                                        if (isWatched) Color.White else Color.White.copy(alpha = 0.14f),
                                        RoundedCornerShape(27.dp)
                                    ),
                                shape = RoundedCornerShape(27.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isWatched) Color.White else Color.White.copy(alpha = 0.08f),
                                    contentColor = if (isWatched) Color.Black else Color.White
                                )
                            ) {
                                NativeReelogIcon("check", if (isWatched) Color.Black else Color.White, Modifier.size(19.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (isWatched) "Vista" else "Marcar vista",
                                    fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            NativeMediaQuickAction(
                                modifier = Modifier.weight(1f),
                                icon = "heart",
                                label = "Favorito",
                                selected = isFavorite,
                                selectedTint = Accent,
                                onClick = { onLibraryAction(media, "favorites", !isFavorite) }
                            )
                            NativeMediaQuickAction(
                                modifier = Modifier.weight(1f),
                                icon = "list",
                                label = when {
                                    showMediaLists -> "Cerrar listas"
                                    mediaListCount == 1 -> "En 1 lista"
                                    mediaListCount > 1 -> "En $mediaListCount listas"
                                    else -> "Listas"
                                },
                                selected = showMediaLists || mediaListCount > 0,
                                selectedTint = Accent,
                                onClick = { showMediaLists = !showMediaLists }
                            )
                            NativeMediaQuickAction(
                                modifier = Modifier.weight(1f),
                                icon = "star",
                                label = if (currentRating > 0) "$currentRating de 5" else "Valorar",
                                selected = currentRating > 0 || showRatingPicker,
                                selectedTint = Color(0xFFF5C518),
                                onClick = { showRatingPicker = !showRatingPicker }
                            )
                            NativeMediaQuickAction(
                                modifier = Modifier.weight(1f),
                                icon = "play",
                                label = if (activeCheckIn?.optString("key") == media.key) {
                                    if (media.type == "tv") "Viéndola" else "Viéndolo"
                                } else "Viendo ahora",
                                selected = activeCheckIn?.optString("key") == media.key,
                                enabled = activeCheckIn?.optString("key") != media.key,
                                onClick = { startCheckIn(media) }
                            )
                        }
                        if (showMediaLists) {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Añadir a lista", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                if (mediaLists.length() == 0) {
                                    Text("Todavía no tienes listas creadas.", color = Muted, fontSize = 12.sp)
                                } else {
                                    Row(
                                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        for (i in 0 until mediaLists.length()) {
                                            val list = mediaLists.optJSONObject(i) ?: continue
                                            val rows = list.optJSONArray("items") ?: org.json.JSONArray()
                                            val alreadyInList = (0 until rows.length()).any { rows.optString(it) == media.key }
                                            NativeReelogFilterChip(
                                                selected = alreadyInList,
                                                onClick = {
                                                    if (!alreadyInList) onAddToList(list.optString("id"), media)
                                                },
                                                label = { Text(list.optString("name")) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (showRatingPicker) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                (1..5).forEach { score ->
                                    TextButton(
                                        onClick = { onRate(media, score); showRatingPicker = false },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            if (score <= currentRating) "★" else "☆",
                                            color = Color(0xFFF5C518),
                                            fontSize = 28.sp
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = { onRate(media, 0); showRatingPicker = false },
                                    contentPadding = PaddingValues(horizontal = 6.dp)
                                ) { Text("Quitar", color = Muted, fontSize = 12.sp) }
                            }
                        }
                        if (friends != null && friends.length() > 0) {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Text("Recomendar a un amigo", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Row(
                                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    for (i in 0 until friends.length()) {
                                        val friend = friends.optJSONObject(i) ?: continue
                                        NativeReelogFilterChip(
                                            selected = false,
                                            onClick = {
                                                scope.launch {
                                                    try {
                                                        val recommendation = org.json.JSONObject()
                                                            .put("key", media.key)
                                                            .put("title", media.title)
                                                            .put("poster", media.posterUrl ?: "")
                                                            .put("backdrop", media.backdropUrl ?: "")
                                                            .put("type", if (media.type == "tv") "serie" else "película")
                                                        social.sendRecommendation(
                                                            listOf(friend.optString("user_id")),
                                                            media.key,
                                                            recommendation
                                                        )
                                                        socialNotice = "Recomendación enviada."
                                                    } catch (e: Exception) {
                                                        socialNotice = e.message ?: "No se pudo enviar la recomendación."
                                                    }
                                                }
                                            },
                                            label = { Text("@${friend.optString("username")}") }
                                        )
                                    }
                                }
                            }
                        }
                        Column(
                                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text("Sinopsis", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                        Text(media.overview.ifBlank { "Sin sinopsis disponible." }, color = Color(0xFFD1D1D6),
                                            lineHeight = 21.sp)
                                        val videos = mediaDetails?.optJSONObject("videos")?.optJSONArray("results")
                                        val trailer = videos?.let { rows -> (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
                                            .firstOrNull { it.optString("site") == "YouTube" && it.optString("type") == "Trailer" }?.optString("key") }
                                        if (!trailer.isNullOrBlank()) {
                                            OutlinedButton(
                                                onClick = {
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent(
                                                                Intent.ACTION_VIEW,
                                                                android.net.Uri.parse("https://www.youtube.com/watch?v=" + trailer)
                                                            )
                                                        )
                                                    }
                                                },
                                                modifier = Modifier.height(46.dp),
                                                shape = RoundedCornerShape(24.dp),
                                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    containerColor = Color.White.copy(alpha = 0.08f),
                                                    contentColor = Color.White
                                                )
                                            ) { Text("Ver tráiler", fontWeight = FontWeight.SemiBold) }
                                        }
                                        Text("Valoración TMDB: " + "%.1f".format(media.rating))
                                        if (media.type == "tv") {
                                            val seasons = mediaDetails?.optJSONArray("seasons")
                                            if (seasons != null) {
                                                val seriesProgress = data.optJSONObject("eps")?.optJSONObject(media.key) ?: org.json.JSONObject()
                                                val watchedEpisodes = seriesProgress.length()
                                                val totalEpisodes = tmdbSeriesEpisodeTotal(mediaDetails)
                                                val overallProgress = if (totalEpisodes == 0) 0f
                                                    else (watchedEpisodes.toFloat() / totalEpisodes).coerceIn(0f, 1f)
                                                Text("Progreso de la serie · $watchedEpisodes / $totalEpisodes episodios",
                                                    color = Muted, fontSize = 12.sp)
                                                Box(Modifier.fillMaxWidth().height(8.dp).background(Panel, RoundedCornerShape(8.dp))) {
                                                    Box(Modifier.fillMaxWidth(overallProgress).fillMaxHeight()
                                                        .background(Accent, RoundedCornerShape(8.dp)))
                                                }
                                                Text("Temporadas", fontWeight = FontWeight.SemiBold)
                                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    for (i in 0 until seasons.length()) {
                                                        val number = seasons.optJSONObject(i)?.optInt("season_number") ?: 0
                                                        if (number > 0) NativeReelogFilterChip(selected = selectedSeason == number,
                                                            onClick = { selectedSeason = number }, label = { Text("T$number") })
                                                    }
                                                }
                                                val episodes = seasonEpisodes
                                                if (episodes != null) {
                                                    val seasonWatched = (0 until episodes.length()).count { episodeIndex ->
                                                        val number = episodes.optJSONObject(episodeIndex)?.optInt("episode_number") ?: 0
                                                        number > 0 && data.optJSONObject("eps")?.optJSONObject(media.key)?.has("${selectedSeason}x$number") == true
                                                    }
                                                    Text("Temporada $selectedSeason · $seasonWatched / ${episodes.length()} episodios vistos",
                                                        color = Muted, fontSize = 12.sp)
                                                    val fraction = if (episodes.length() == 0) 0f else seasonWatched.toFloat() / episodes.length()
                                                    Box(Modifier.fillMaxWidth().height(6.dp).background(Panel, RoundedCornerShape(8.dp))) {
                                                        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight()
                                                            .background(Accent, RoundedCornerShape(8.dp)))
                                                    }
                                                    for (i in 0 until episodes.length()) {
                                                    val episode = episodes.optJSONObject(i) ?: continue
                                                    val number = episode.optInt("episode_number")
                                                    val episodeKey = "${selectedSeason}x${number}"
                                                    val watched = data.optJSONObject("eps")?.optJSONObject(media.key)?.has(episodeKey) == true
                                                    val shield = data.optJSONObject("prefs")?.optBoolean("spoil", false) == true
                                                    val existingVote = data.optJSONObject("epv")?.optJSONObject(media.key)?.optJSONObject(episodeKey)
                                                    val episodeVote = existingVote?.optInt("r") ?: 0
                                                    val episodeMvp = existingVote?.optString("mvp").orEmpty()
                                                    val episodeName = if (shield && !watched) "Episodio oculto"
                                                        else episode.optString("name", "Episodio $number")
                                                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                                        verticalAlignment = Alignment.CenterVertically) {
                                                        val toggleEpisode: (Boolean) -> Unit = { next ->
                                                            if (next) {
                                                                pendingEpisodeMark = Triple(media.key, selectedSeason, number)
                                                                episodeDateError = null
                                                            } else {
                                                                onEpisode(media.key, selectedSeason, number, false, null,
                                                                    totalEpisodes.takeIf { it > 0 })
                                                            }
                                                        }
                                                        Checkbox(checked = watched, onCheckedChange = toggleEpisode,
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = Accent,
                                        checkmarkColor = Color.White,
                                        uncheckedColor = Muted
                                    )
                        )
                                                        Column(Modifier.weight(1f)) {
                                                            Text("E$number · $episodeName", fontSize = 12.sp,
                                                                modifier = Modifier.clickable { toggleEpisode(!watched) })
                                                            if (episodeVote > 0 || episodeMvp.isNotBlank()) {
                                                                Text((if (episodeVote > 0) listOf("😴", "😐", "🙂", "😮", "🤯")[episodeVote - 1] + " " else "") +
                                                                    episodeMvp, color = Muted, fontSize = 10.sp, maxLines = 1)
                                                            }
                                                        }
                                                    }
                                                }
                                                }
                                            }
                                        }
                                        if (detailsBusy) LinearProgressIndicator(
                                            modifier = Modifier.fillMaxWidth(),
                                            color = Accent,
                                            trackColor = Line
                                        )
                                        if (media.type == "tv") {
                                            val nextEpisode = mediaDetails?.optJSONObject("next_episode_to_air")
                                            if (nextEpisode != null && !nextEpisode.isNull("air_date")) {
                                                val shield = data.optJSONObject("prefs")?.optBoolean("spoil", false) == true
                                                val episodeTitle = if (shield) " · Episodio oculto"
                                                    else nextEpisode.optString("name").takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                                                Text("Próximo episodio: T${nextEpisode.optInt("season_number")} · E${nextEpisode.optInt("episode_number")}$episodeTitle",
                                                    fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                                Text("Fecha prevista: ${nextEpisode.optString("air_date")}", color = Muted, fontSize = 12.sp)
                                            }
                                        }
                                        val cast = mediaDetails?.optJSONObject("credits")?.optJSONArray("cast")
                                        if (cast != null && cast.length() > 0) {
                                            Text("Reparto", fontWeight = FontWeight.SemiBold)
                                            Row(
                                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                for (index in 0 until minOf(cast.length(), 14)) {
                                                    val person = cast.optJSONObject(index) ?: continue
                                                    val personId = person.optInt("id")
                                                    val personName = person.optString("name")
                                                    if (personId <= 0 || personName.isBlank()) continue
                                                    val photoPath = person.optString("profile_path")
                                                        .takeIf { it.isNotBlank() && it != "null" }
                                                    Column(
                                                        Modifier.width(78.dp).clickable { openPerson(personId) },
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        if (photoPath != null) {
                                                            AsyncImage(
                                                                model = "https://image.tmdb.org/t/p/w185$photoPath",
                                                                contentDescription = personName,
                                                                modifier = Modifier.width(66.dp).height(82.dp),
                                                                contentScale = ContentScale.Crop
                                                            )
                                                        } else {
                                                            Box(
                                                                Modifier.width(66.dp).height(82.dp)
                                                                    .clip(RoundedCornerShape(16.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(16.dp)),
                                                                contentAlignment = Alignment.Center
                                                            ) { Text(personName.take(1), fontWeight = FontWeight.Bold, fontSize = 22.sp) }
                                                        }
                                                        Text(personName, fontSize = 11.sp, fontWeight = FontWeight.Medium,
                                                            maxLines = 2, minLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                                        Text(person.optString("character"), color = Muted, fontSize = 10.sp,
                                                            maxLines = 2, minLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                                    }
                                                }
                                            }
                                        }
                                        val directors = if (media.type == "tv") {
                                            mediaDetails?.optJSONArray("created_by")
                                        } else {
                                            mediaDetails?.optJSONObject("credits")?.optJSONArray("crew")
                                        }
                                        val selectedCrew = directors?.let { rows ->
                                            (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
                                                .filter { media.type == "tv" || it.optString("job") == "Director" || it.optString("department") == "Directing" }
                                                .distinctBy { it.optInt("id") }
                                                .take(3)
                                        }.orEmpty()
                                        if (selectedCrew.isNotEmpty()) {
                                            Text(if (media.type == "tv") "Creación" else "Dirección", fontWeight = FontWeight.SemiBold)
                                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                selectedCrew.forEach { creator ->
                                                    val id = creator.optInt("id")
                                                    val name = creator.optString("name")
                                                    if (id > 0 && name.isNotBlank()) {
                                                        NativeReelogFilterChip(selected = false, onClick = { openPerson(id) }, label = { Text(name) })
                                                    }
                                                }
                                            }
                                        }
                                        val providers = mediaDetails?.optJSONObject("watch/providers")?.optJSONObject("results")?.optJSONObject("ES")
                                        if (providers != null) {
                                            val names = mutableListOf<String>()
                                            val includedRows = mutableListOf<org.json.JSONObject>()
                                            listOf("flatrate", "free", "ads", "rent", "buy").forEach { kind ->
                                                val rows = providers.optJSONArray(kind)
                                                if (rows != null) for (i in 0 until rows.length()) {
                                                    val provider = rows.optJSONObject(i) ?: continue
                                                    val name = provider.optString("provider_name")
                                                    if (name.isNotBlank()) names.add(name)
                                                    if (kind in setOf("flatrate", "free", "ads")) includedRows.add(provider)
                                                }
                                            }
                                            val mine = includedRows.filter { it.optInt("provider_id") in preferredProviderIds }
                                                .distinctBy { it.optInt("provider_id") }
                                                .map { it.optString("provider_name") }
                                            if (mine.isNotEmpty()) {
                                                Text("Disponible en tus plataformas", color = Accent, fontWeight = FontWeight.SemiBold)
                                                Text(mine.joinToString(" · "), color = Accent, fontSize = 12.sp)
                                            }
                                            if (names.isNotEmpty()) {
                                                Text("Dónde verla", fontWeight = FontWeight.SemiBold)
                                                Text(names.distinct().joinToString(" · "), color = Muted, fontSize = 12.sp)
                                            }
                                        }
                                        val recommendations = mediaDetails?.optJSONObject("recommendations")?.optJSONArray("results")
                                            ?: mediaDetails?.optJSONObject("similar")?.optJSONArray("results")
                                        if (recommendations != null && recommendations.length() > 0) {
                                            Text("También te puede gustar", fontWeight = FontWeight.SemiBold)
                                            for (i in 0 until minOf(recommendations.length(), 8)) {
                                                val suggestion = recommendations.optJSONObject(i) ?: continue
                                                val suggestionTitle = suggestion.optString(if (media.type == "tv") "name" else "title")
                                                Row(Modifier.fillMaxWidth().clickable {
                                                    scope.launch {
                                                        try { selectedMedia = catalog.byKey((if (media.type == "tv") "t" else "m") + suggestion.optInt("id")) }
                                                        catch (e: Exception) { catalogError = e.message }
                                                    }
                                                }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    AsyncImage("https://image.tmdb.org/t/p/w185" + suggestion.optString("poster_path"), null,
                                                        Modifier.width(36.dp).height(52.dp), contentScale = ContentScale.Crop)
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(suggestionTitle, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                                }
                                            }
                                        }
                                        if (media.type == "tv") {
                                            val seasons = mediaDetails?.optJSONArray("seasons")
                                            if (seasons != null) Text("${seasons.length()} temporadas", color = Muted, fontSize = 12.sp)
                                        }
                                        Text("Fecha de visionado", fontWeight = FontWeight.SemiBold)
                                        OutlinedTextField(diaryDate, { diaryDate = it.take(10) }, Modifier.fillMaxWidth(),
                                            label = { Text("AAAA-MM-DD") }, singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ReelogOutlinedFieldColors
                        )
                                        TextButton(onClick = { onDiaryDate(media.key, diaryDate) }, modifier = Modifier.align(Alignment.End)) { Text("Actualizar fecha existente") }
                                        Text("Tu reseña", fontWeight = FontWeight.SemiBold)
                                        OutlinedTextField(diaryNote, { diaryNote = it.take(2000) }, Modifier.fillMaxWidth(),
                                            label = { Text("Añade una nota a tu diario") }, minLines = 2, maxLines = 5,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ReelogOutlinedFieldColors
                        )
                                        TextButton(onClick = { onDiaryNote(media.key, diaryNote) }, modifier = Modifier.align(Alignment.End)) { Text("Guardar nota") }
                                        Button(onClick = { onAddDiaryEntry(media.key, diaryDate, diaryNote) },
                                            modifier = Modifier.fillMaxWidth()) { Text("Añadir un nuevo visionado al diario") }
                                        val diaryHistory = data.optJSONArray("diary") ?: org.json.JSONArray()
                                        val mediaHistory = (0 until diaryHistory.length()).mapNotNull { diaryHistory.optJSONObject(it) }
                                            .filter { it.optString("k") == media.key }
                                            .sortedByDescending { it.optString("d") }
                                        if (mediaHistory.isNotEmpty()) {
                                            Text("Historial de visionados", fontWeight = FontWeight.SemiBold)
                                            mediaHistory.take(10).forEach { entry ->
                                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(16.dp)).padding(10.dp)) {
                                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Text(entry.optString("d"), fontWeight = FontWeight.Medium)
                                                        if (entry.optInt("r") > 0) Text("★ ${entry.optInt("r")}/5", color = Color(0xFFF5C518))
                                                    }
                                                    if (entry.optString("note").isNotBlank()) Text(entry.optString("note"), color = Muted, fontSize = 12.sp)
                                                    TextButton(onClick = { editingDiaryEntry = org.json.JSONObject(entry.toString()) },
                                                        modifier = Modifier.align(Alignment.End)) { Text("Editar") }
                                                }
                                            }
                                        }
                                    }
                        Spacer(Modifier.height(32.dp))
                        }
                        TextButton(
                            onClick = { selectedMedia = null },
                            modifier = Modifier.align(Alignment.TopStart)
                                .statusBarsPadding().padding(14.dp).size(38.dp)
                                .clip(CircleShape)
                                .background(Color(0x80202020))
                                .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("×", fontSize = 25.sp, color = Color.White, lineHeight = 25.sp)
                        }
                    }
                }
            }
        }
    }
}
