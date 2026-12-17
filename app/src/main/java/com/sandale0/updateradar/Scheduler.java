package com.sandale0.updateradar;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;

public class Scheduler {
    public static void schedule(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js.getPendingJob(1) != null) return;
            JobInfo ji = new JobInfo.Builder(1, new ComponentName(c, CheckJob.class))
                    .setPeriodic(Checker.intervalMs(c))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build();
            js.schedule(ji);
        } catch (Exception e) {
            // ignore
        }
    }
}
