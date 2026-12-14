package io.github.pablocousep.reelog

import android.app.job.JobParameters
import android.app.job.JobService

/** Tarea periódica del sistema: comprueba las novedades en segundo plano, aunque la app esté cerrada. */
class CheckService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread({
            try { Notifier.check(applicationContext) } catch (_: Throwable) { }
            try { jobFinished(params, false) } catch (_: Throwable) { }
        }, "reelog-check").start()
        return true   // el trabajo sigue en el hilo
    }

    override fun onStopJob(params: JobParameters): Boolean = true   // si Android la corta, que la repita más tarde
}
