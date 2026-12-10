package io.github.pablocousep.reelog

import android.app.job.JobParameters
import android.app.job.JobService

/** Tarea periódica: comprueba novedades sin mantener abierta la interfaz. */
class CheckService : JobService() {
    private val jobGeneration = NotificationGeneration()

    override fun onStartJob(params: JobParameters): Boolean {
        // A JobService may be stopped while its worker thread is still waiting on TMDB.
        // Each start owns a generation so an old worker cannot finish a newer job.
        jobGeneration.invalidate()
        val generation = jobGeneration.snapshot()
        Thread({
            try {
                Notifier.check(applicationContext)
            } catch (_: Throwable) {
                // Notifier stores recoverable errors itself; the job must still finish.
            } finally {
                if (jobGeneration.isCurrent(generation)) {
                    try { jobFinished(params, false) } catch (_: Throwable) { }
                }
            }
        }, "reelog-check").start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        jobGeneration.invalidate()
        Notifier.cancelCurrentCheck()
        return true
    }
}
