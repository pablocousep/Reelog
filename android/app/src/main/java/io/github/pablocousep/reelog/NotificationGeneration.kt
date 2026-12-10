package io.github.pablocousep.reelog

/** Invalidates background notification checks when the active account changes. */
internal class NotificationGeneration {
    @Volatile private var value = 0L

    fun snapshot(): Long = value

    fun isCurrent(snapshot: Long): Boolean = snapshot == value

    fun invalidate() {
        value++
    }
}
