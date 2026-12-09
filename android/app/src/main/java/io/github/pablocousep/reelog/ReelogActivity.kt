package io.github.pablocousep.reelog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
import io.github.pablocousep.reelog.data.SupabaseClient
import io.github.pablocousep.reelog.data.TmdbRepository
import io.github.pablocousep.reelog.data.MediaTitle
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.security.SecureRandom
import android.util.Base64

private val Bg = Color(0xFF08090B)
private val Panel = Color(0xFF15171B)
private val Muted = Color(0xFF9298A3)
private val Accent = Color(0xFFFF453A)
private const val GOOGLE_WEB_CLIENT_ID = "1769914864-mnt8ci2kav4kn3caqm81jo0t7tso7jr5.apps.googleusercontent.com"

class ReelogActivity : ComponentActivity() {
    private lateinit var supabase: SupabaseClient
    private lateinit var library: LibraryStore
    private lateinit var catalog: TmdbRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supabase = SupabaseClient(this)
        library = LibraryStore(this, supabase)
        catalog = TmdbRepository()
        window.statusBarColor = android.graphics.Color.rgb(8, 9, 11)
        window.navigationBarColor = android.graphics.Color.rgb(8, 9, 11)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = Bg, surface = Panel, primary = Accent,
                onBackground = Color.White, onSurface = Color.White
            )) {
                ReelogRoot(supabase, library, catalog, { googleSignIn() })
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
    googleLogin: suspend () -> SupabaseClient.Session
) {
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf(supabase.session()) }
    var data by remember { mutableStateOf(library.local()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(session?.userId) {
        if (session != null) {
            busy = true
            try { data = library.sync(); message = null }
            catch (e: Exception) { message = e.message ?: "No se pudo sincronizar." }
            finally { busy = false }
        }
    }

    if (session == null) {
        NativeLoginScreen(busy, message,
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
            onGoogle = { scope.launch {
                busy = true; message = null
                try { session = googleLogin() }
                catch (e: GetCredentialException) { message = e.message ?: "Se canceló el inicio de sesión." }
                catch (e: Exception) { message = e.message ?: "No se pudo iniciar con Google." }
                finally { busy = false }
            } }
        )
    } else {
        NativeMainScreen(session!!, data, busy, message, catalog,
            onRefresh = { scope.launch {
                busy = true
                try { data = library.sync(); message = "Biblioteca sincronizada." }
                catch (e: Exception) { message = e.message }
                finally { busy = false }
            } },
            onSignOut = { supabase.signOut(); session = null; message = null },
            onLibraryAction = { media, collection, enabled ->
                library.setMembership(media, collection, enabled)
                data = library.local()
                scope.launch {
                    busy = true
                    try { data = library.sync(); message = "Biblioteca sincronizada." }
                    catch (e: Exception) { message = "Guardado localmente; se sincronizará más tarde." }
                    finally { busy = false }
                }
            }
        )
    }
}

@Composable
private fun NativeLoginScreen(
    busy: Boolean, message: String?, onLogin: (String, String) -> Unit,
    onSignUp: (String, String) -> Unit, onGoogle: () -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var createAccount by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = Bg) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 26.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center) {
            Spacer(Modifier.height(90.dp))
            Text("ree", fontSize = 42.sp, fontWeight = FontWeight.Black)
            Text("Tu universo de películas y series", color = Muted, fontSize = 14.sp)
            Spacer(Modifier.height(48.dp))
            Text(if (createAccount) "Crea tu cuenta" else "Bienvenido de nuevo",
                fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Text("Entra para tener tu biblioteca sincronizada.", color = Muted)
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(),
                label = { Text("Correo electrónico") }, singleLine = true)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(),
                label = { Text("Contraseña") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation())
            Spacer(Modifier.height(18.dp))
            Button(onClick = { if (createAccount) onSignUp(email, password) else onLogin(email, password) },
                enabled = !busy && email.contains("@") && password.length >= 6,
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
                Text(if (busy) "Conectando…" else if (createAccount) "Crear cuenta" else "Iniciar sesión")
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onGoogle, enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
                Text("Continuar con Google")
            }
            TextButton(onClick = { createAccount = !createAccount },
                modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(if (createAccount) "Ya tengo una cuenta" else "Crear una cuenta")
            }
            if (message != null) Text(message, color = Color(0xFFFF8B80))
            Spacer(Modifier.height(80.dp))
        }
    }
}

@Composable
private fun NativeMainScreen(
    session: SupabaseClient.Session, data: org.json.JSONObject, syncing: Boolean,
    message: String?, catalog: TmdbRepository, onRefresh: () -> Unit, onSignOut: () -> Unit,
    onLibraryAction: (MediaTitle, String, Boolean) -> Unit
) {
    var selected by remember { mutableStateOf("Inicio") }
    var query by remember { mutableStateOf("") }
    var titles by remember { mutableStateOf<List<MediaTitle>>(emptyList()) }
    var catalogBusy by remember { mutableStateOf(false) }
    var catalogError by remember { mutableStateOf<String?>(null) }
    var selectedMedia by remember { mutableStateOf<MediaTitle?>(null) }
    LaunchedEffect(selected, query) {
        if (selected == "Inicio" || selected == "Explorar") {
            catalogBusy = true; catalogError = null
            try { titles = if (query.isBlank()) catalog.trending() else catalog.search(query) }
            catch (e: Exception) { catalogError = e.message ?: "No se pudo cargar el catálogo." }
            finally { catalogBusy = false }
        }
    }
    val counts = remember(data.toString()) {
        listOf("Pendientes" to (data.optJSONArray("watchlist")?.length() ?: 0),
            "Vistas" to (data.optJSONArray("watched")?.length() ?: 0),
            "Favoritos" to (data.optJSONArray("favorites")?.length() ?: 0),
            "Listas" to (data.optJSONArray("lists")?.length() ?: 0))
    }
    Scaffold(containerColor = Bg, bottomBar = {
        NavigationBar(containerColor = Panel) {
            listOf("Inicio", "Explorar", "Biblioteca", "Series", "Ajustes").forEach { tab ->
                NavigationBarItem(selected == tab, { selected = tab },
                    icon = { Text(when(tab) { "Inicio" -> "⌂"; "Explorar" -> "⌕"; "Biblioteca" -> "▤"; "Series" -> "▣"; else -> "⚙" }, fontSize = 20.sp) },
                    label = { Text(tab) })
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Column { Text("ree", fontSize = 30.sp, fontWeight = FontWeight.Black)
                    Text("Tu universo de películas y series", color = Muted, fontSize = 12.sp) }
                Text(if (syncing) "Sincronizando…" else "●",
                    color = if (syncing) Muted else Color(0xFF75D69C))
            }
            Text(when(selected) { "Inicio" -> "Tu próxima historia."; "Explorar" -> "Explorar"
                "Biblioteca" -> "Tu biblioteca"; "Series" -> "Mis series"; else -> "Ajustes" },
                fontSize = 28.sp, fontWeight = FontWeight.Bold)
            when (selected) {
                "Inicio", "Biblioteca" -> {
                    Text(if (selected == "Inicio") "Tu actividad en Reelog" else "Tu colección personal", color = Muted)
                    counts.forEach { (label, count) ->
                        Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(label, fontSize = 16.sp)
                            Text(count.toString(), fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (counts.all { it.second == 0 }) Text(
                        "Tu biblioteca está lista. Cuando añadas películas o series, aparecerán aquí.",
                        color = Muted, lineHeight = 22.sp)
                }
                "Ajustes" -> {
                    Text(session.email ?: "Cuenta conectada", color = Muted)
                    Button(onClick = onRefresh, enabled = !syncing, modifier = Modifier.fillMaxWidth()) {
                        Text("Sincronizar biblioteca")
                    }
                    OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                        Text("Cerrar sesión")
                    }
                    Text("La importación estará disponible aquí como acción opcional. No se te preguntará al iniciar.",
                        color = Muted, lineHeight = 21.sp)
                }
                else -> Text("Esta sección está pendiente de migración nativa. Tu cuenta y biblioteca siguen conectadas.",
                    color = Muted, lineHeight = 22.sp)
            }
            if (message != null) Text(message, color = Muted, fontSize = 12.sp)
        }
    }
}
