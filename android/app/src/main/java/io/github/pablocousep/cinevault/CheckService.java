package io.github.pablocousep.cinevault;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Tarea periódica del sistema: comprueba las novedades en segundo plano, aunque la app esté cerrada. */
public class CheckService extends JobService {

    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Notifier.check(getApplicationContext());
                } catch (Throwable ignored) {
                }
                try {
                    jobFinished(params, false);
                } catch (Throwable ignored) {
                }
            }
        }, "cinevault-check").start();
        return true;   // el trabajo sigue en el hilo
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;   // si Android la corta, que la repita más tarde
    }
}
