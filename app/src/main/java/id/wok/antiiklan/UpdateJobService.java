package id.wok.antiiklan;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import java.util.concurrent.TimeUnit;

/** Android-scheduled periodic release check; Android may defer it for battery/network. */
public final class UpdateJobService extends JobService {
    private static final int JOB_ID = 2102;
    private volatile Thread worker;

    static void schedule(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler == null || scheduler.getPendingJob(JOB_ID) != null) return;
        scheduler.schedule(new JobInfo.Builder(JOB_ID,
                new ComponentName(context, UpdateJobService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(TimeUnit.HOURS.toMillis(12))
                .setPersisted(true).build());
    }

    @Override public boolean onStartJob(JobParameters params) {
        if(Preferences.deferBackgroundUpdates(this)&&getSystemService(android.os.PowerManager.class).isInteractive())return false;
        Thread task = new Thread(() -> {
            try {
                try { BlocklistStore.refresh(this,false); } catch (Exception ignored) {}
                try {ThreatFeed.refresh(this,false);}catch(Exception ignored){}
                if(Thread.currentThread().isInterrupted())return;
                UpdateManager.Release release = UpdateManager.check(this);
                if (release != null && !Thread.currentThread().isInterrupted())
                    UpdateManager.notifyAvailable(this, release);
            } catch (Exception ignored) {
                // Periodic polling will retry on the next eligible run.
            } finally {
                if (worker == Thread.currentThread()) {
                    worker = null;
                    jobFinished(params, false);
                }
            }
        }, "anti-ads-updates");
        worker = task;
        task.start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        Thread task = worker;
        worker = null;
        if (task != null) task.interrupt();
        return true;
    }
}
