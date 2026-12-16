package io.github.pablocousep.reelog.ui

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Respuesta háptica: una vibración muy corta al tocar, como en las apps del sistema.
 * Va por la vista de la app, así que respeta el ajuste «Respuesta táctil» del móvil: si está apagado, no vibra.
 */
object Haptic {
    /** La vista de la app (la pone AppRoot) */
    var view: View? = null
    private var last = 0L

    private fun fire(c: Int) {
        val now = SystemClock.uptimeMillis()
        if (now - last < 90) return   // dos seguidas (el toque y lo que hace) se notan como una
        last = now
        try { view?.performHapticFeedback(c) } catch (e: Exception) { }
    }

    /** Toque de botón */
    fun tap() = fire(HapticFeedbackConstants.KEYBOARD_TAP)

    /** Cambio de pestaña, sección, opción o interruptor */
    fun tick() = fire(if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK)

    /** Algo hecho: añadido, marcado, valorado */
    fun ok() = fire(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
}
