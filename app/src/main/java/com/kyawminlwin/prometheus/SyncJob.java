package com.kyawminlwin.prometheus;

import android.app.job.*;

public final class SyncJob extends JobService {
    @Override public boolean onStartJob(JobParameters params){
        DriveSync.worker.execute(()->{
            boolean ok=DriveSync.sync(getApplicationContext());
            jobFinished(params,!ok);
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters params){return DriveSync.enabled(this);}
}
