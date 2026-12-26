package io.github.pablocousep.reelog

import android.app.Activity
import android.util.Base64
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import io.github.pablocousep.reelog.data.Cloud
import io.github.pablocousep.reelog.ui.Native
import io.github.pablocousep.reelog.ui.Ui
import java.security.MessageDigest
import java.security.SecureRandom

/** Entrar con Google sin salir de la app: Credential Manager da un ID token y Supabase lo cambia por una sesión. */
object GoogleSignIn {
    private const val WEB_CLIENT_ID = "1769914864-mnt8ci2kav4kn3caqm81jo0t7tso7jr5.apps.googleusercontent.com"
    private var busy = false

    suspend fun run(a: Activity) {
        if (busy) return
        busy = true
        try {
            val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
            val nonce = Base64.encodeToString(raw, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val hashed = MessageDigest.getInstance("SHA-256").digest(nonce.toByteArray()).joinToString("") { "%02x".format(it) }
            val opt = GetGoogleIdOption.Builder().setFilterByAuthorizedAccounts(false).setServerClientId(WEB_CLIENT_ID)
                .setNonce(hashed).setAutoSelectEnabled(false).build()
            val cm = CredentialManager.create(a)
            val res = try { cm.getCredential(a, GetCredentialRequest.Builder().addCredentialOption(opt).build()) }
            catch (e: NoCredentialException) {
                // Ninguna cuenta lista: la ventana de «Iniciar sesión con Google» deja elegir o añadir una, sin salir de la app
                cm.getCredential(a, GetCredentialRequest.Builder().addCredentialOption(GetSignInWithGoogleOption.Builder(WEB_CLIENT_ID).setNonce(hashed).build()).build())
            }
            val c = res.credential
            if (c !is CustomCredential || (c.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL && c.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL)) { Ui.show("Google no devolvió una credencial válida."); return }
            val idToken = GoogleIdTokenCredential.createFrom(c.data).idToken
            Ui.show("Entrando…")
            val e = Cloud.googleIdToken(idToken, nonce)
            if (e != null) Ui.show(e)
            else { Ui.sheet = null; Ui.show("¡Hola${Cloud.user?.name?.split(" ")?.firstOrNull()?.takeIf { it.isNotEmpty() }?.let { ", $it" } ?: ""}! Tus datos están sincronizados") }
        } catch (e: GetCredentialCancellationException) {
            // cerró la ventana de cuentas: nada que hacer
        } catch (e: NoCredentialException) {
            // Sin Google en el móvil (sin servicios de Google Play): último recurso, la página de Google
            Native.openUrl(Cloud.googleUrl()); Ui.show("Termina de entrar en el navegador y vuelve a LogEmAll")
        } catch (e: Exception) {
            Ui.show("No se pudo abrir Google: ${e.message ?: e.javaClass.simpleName}")
        } finally { busy = false }
    }
}
