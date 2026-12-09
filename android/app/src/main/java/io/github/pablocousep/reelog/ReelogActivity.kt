package io.github.pablocousep.reelog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ReelogBackground = Color(0xFF090A0C)
private val ReelogSurface = Color(0xFF15171B)
private val ReelogMuted = Color(0xFF9298A3)
private val ReelogAccent = Color(0xFFFF6A2B)

class ReelogActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(9, 10, 12)
        window.navigationBarColor = android.graphics.Color.rgb(9, 10, 12)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = ReelogBackground,
                surface = ReelogSurface,
                primary = ReelogAccent,
                onBackground = Color.White,
                onSurface = Color.White
            )) {
                ReelogHomeScreen()
            }
        }
    }
}

/**
 * Primera pantalla Compose de la migración nativa.
 * No incluye el onboarding antiguo ni pregunta desde qué aplicación viene el usuario.
 * La importación será una acción voluntaria dentro de Ajustes, nunca un paso obligatorio.
 */
@Composable
private fun ReelogHomeScreen() {
    Surface(modifier = Modifier.fillMaxSize(), color = ReelogBackground) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 28.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(30.dp)
                            .background(ReelogAccent, RoundedCornerShape(4.dp))
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("ree", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text("Tu universo de películas y series", fontSize = 12.sp, color = ReelogMuted)
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tu próxima historia.", fontSize = 32.sp, lineHeight = 37.sp,
                        fontWeight = FontWeight.Bold, color = Color.White)
                    Text(
                        "Aquí tendrás tu biblioteca, tus series en curso y todo lo que quieres ver.",
                        fontSize = 14.sp, lineHeight = 21.sp, color = ReelogMuted
                    )
                }
            }
            item {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .background(ReelogSurface, RoundedCornerShape(20.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Biblioteca", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text("La experiencia Android nativa está en construcción.",
                        fontSize = 13.sp, color = ReelogMuted)
                }
            }
            item {
                Text("PARA ESTA MIGRACIÓN", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    color = ReelogAccent, letterSpacing = 1.2.sp)
                Text(
                    "• Sin cuestionario inicial ni pregunta sobre la app anterior.\n" +
                    "• Importar será opcional y estará disponible desde la propia aplicación.\n" +
                    "• Inicio de sesión y sincronización se conectarán directamente con Supabase.",
                    fontSize = 13.sp, lineHeight = 21.sp, color = ReelogMuted
                )
            }
        }
    }
}
