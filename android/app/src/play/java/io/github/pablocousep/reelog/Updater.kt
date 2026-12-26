package io.github.pablocousep.reelog

import android.app.Activity

/** En Google Play las actualizaciones las pone la tienda: aquí no hay nada que comprobar ni que instalar. */
@Suppress("UNUSED_PARAMETER")
class Updater(act: Activity) {
    companion object { fun enabled() = false }

    val ui = UpdState()
    var asked = false
    fun check(force: Boolean) {}
    fun installQuiet() {}
    fun install() {}
}
