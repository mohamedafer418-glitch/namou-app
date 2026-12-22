package app.namou;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

public class PrayerRefreshJob extends JobService {
    static void enqueue(Context c) {
        if (!Reminders.prefs(c).getBoolean("prayerEnabled", false)) return;
        JobInfo job = new JobInfo.Builder(418, new ComponentName(c, PrayerRefreshJob.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build();
        c.getSystemService(JobScheduler.class).schedule(job);
    }
    @Override public boolean onStartJob(JobParameters params) {
        PrayerService.refresh(this, () -> jobFinished(params, false));
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) { return true; }
}
