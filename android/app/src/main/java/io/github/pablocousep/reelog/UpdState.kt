package io.github.pablocousep.reelog

/** Estado del actualizador que ve la interfaz (el Updater está en src/github y, vacío, en src/play) */
data class UpdState(val state: String = "none", val remote: Long = 0, val progress: Int = 0, val error: String = "")
