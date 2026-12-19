package nz.hutwatch;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

/**
 * The alarm chain: Android wakes CheckReceiver, which sets the next alarm and runs
 * one check. Nothing stays running in between, so there's nothing to get killed.
 * A 15-minute watchdog job re-arms the chain if an alarm is ever lost.
 */
public class Scheduler {
    static final int WATCHDOG_JOB_ID = 42;

    static PendingIntent alarmIntent(Context c) {
        Intent i = new Intent(c, CheckReceiver.class).setAction("nz.hutwatch.CHECK");
        return PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** Next check one interval from now. Called by CheckReceiver each time it fires. */
    static void scheduleNext(Context c) {
        setAlarm(c, System.currentTimeMillis() + new Store(c).intervalMin() * 60_000L);
        ensureWatchdog(c);
    }

    /**
     * Make sure the chain is alive (app opened, phone restarted, watchdog, settings changed).
     * Keeps an upcoming alarm where it is; if the alarm was missed or is too far off, checks in a few seconds.
     */
    static void ensure(Context c) {
        Store s = new Store(c);
        if (!s.enabled()) {
            cancel(c);
            return;
        }
        long now = System.currentTimeMillis();
        long next = s.nextAlarmMs();
        long interval = s.intervalMin() * 60_000L;
        long at = (next > now && next <= now + interval + 60_000L) ? next : now + 5_000L;
        setAlarm(c, at);
        ensureWatchdog(c);
    }

    static void setAlarm(Context c, long atMs) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = alarmIntent(c);
        if (am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi);
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi);
        }
        new Store(c).setNextAlarmMs(atMs);
    }

    static boolean exactAlarmsAllowed(Context c) {
        return c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }

    static void cancel(Context c) {
        c.getSystemService(AlarmManager.class).cancel(alarmIntent(c));
        c.getSystemService(JobScheduler.class).cancel(WATCHDOG_JOB_ID);
        c.getSystemService(NotificationManager.class).cancel(Notifier.STATUS_ID);
        new Store(c).setNextAlarmMs(0);
    }

    static void ensureWatchdog(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js.getPendingJob(WATCHDOG_JOB_ID) != null) return; // already scheduled; re-scheduling would reset its clock
        JobInfo job = new JobInfo.Builder(WATCHDOG_JOB_ID, new ComponentName(c, WatchdogJob.class))
                .setPeriodic(15 * 60_000L)
                .setPersisted(true)
                .build();
        js.schedule(job);
    }
}
