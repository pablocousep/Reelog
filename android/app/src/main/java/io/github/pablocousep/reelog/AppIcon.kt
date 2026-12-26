package io.github.pablocousep.reelog

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/** El icono de la app en el móvil: crema o negro. Cada uno es un acceso del manifiesto y solo hay uno activado. */
object AppIcon {
    private const val PKG = "io.github.pablocousep.reelog"
    private val accesos = linkedMapOf("crema" to "$PKG.MainActivity", "negro" to "$PKG.IconoNegro")

    /** El que está puesto lo dice Android */
    private fun puesto(c: Context) =
        if (c.packageManager.getComponentEnabledSetting(ComponentName(c, accesos["negro"]!!)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) "negro" else "crema"
    private fun prefs(c: Context) = c.getSharedPreferences("icono", Context.MODE_PRIVATE)

    /** El elegido: el que espera a que salgas de la app o, si no hay cambio pendiente, el puesto */
    fun elegido(c: Context): String = prefs(c).getString("pendiente", null) ?: puesto(c)

    /** Android cierra la app al cambiar su icono, así que aquí solo se apunta y se cambia al salir (aplicar) */
    fun elegir(c: Context, id: String) {
        if (id !in accesos) return
        prefs(c).edit().apply { if (id == puesto(c)) remove("pendiente") else putString("pendiente", id) }.apply()
    }

    /** Al salir de la app. Primero activa el nuevo y luego apaga el otro, para que nunca se quede sin icono */
    fun aplicar(c: Context) {
        val id = prefs(c).getString("pendiente", null) ?: return
        prefs(c).edit().remove("pendiente").commit()
        if (id !in accesos || id == puesto(c)) return
        fun estado(k: String, on: Boolean) = c.packageManager.setComponentEnabledSetting(ComponentName(c, accesos[k]!!),
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        estado(id, true)
        accesos.keys.filter { it != id }.forEach { estado(it, false) }
    }
}
