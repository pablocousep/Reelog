package io.github.pablocousep.reelog

import android.app.job.JobParameters
import android.app.job.JobService

/** Tarea periódica: comprueba novedades sin mantener abierta la interfaz. */
class CheckService : JobService() {
    @Volatile private var running = false

    override fun onStartJob(params: JobParameters): Boolean {
        running = true
        Thread({
            try { Notifier.check(applicationContext) } catch (_: Throwable) { }
            finally {
                running = false
                try { jobFinished(params, false) } catch (_: Throwable) { }
            }
        }, "reelog-check").start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running = false
        Notifier.cancelCurrentCheck()
        return true
    }
}
