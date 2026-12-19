package nz.hutwatch;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Runs about every 15 minutes as a safety net: if the alarm chain was lost, it restarts it. */
public class WatchdogJob extends JobService {
    @Override
    public boolean onStartJob(JobParameters params) {
        Store s = new Store(this);
        if (s.enabled() && s.nextAlarmMs() < System.currentTimeMillis() - 2 * 60_000L) {
            s.log("Watchdog: alarm was missed, restarting");
        }
        Scheduler.ensure(this);
        return false;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
