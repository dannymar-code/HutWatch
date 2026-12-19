package nz.hutwatch;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Woken by the alarm. Arms the next alarm first (so the chain never breaks), then checks. */
public class CheckReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        if (!new Store(app).enabled()) return;
        Scheduler.scheduleNext(app);
        final PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                Checker.run(app, "");
            } finally {
                pending.finish();
            }
        }).start();
    }
}
