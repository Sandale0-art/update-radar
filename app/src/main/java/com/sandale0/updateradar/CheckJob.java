package com.sandale0.updateradar;

import android.app.job.JobParameters;
import android.app.job.JobService;

public class CheckJob extends JobService {
    @Override
    public boolean onStartJob(final JobParameters p) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    Checker.run(CheckJob.this, true);
                } catch (Exception e) {
                    // ignore
                }
                jobFinished(p, false);
            }
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters p) {
        return true;
    }
}
