package nz.hutwatch;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Alarms are wiped when the phone restarts or the app is updated; this re-arms them. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        new Store(app).log("Re-armed after " + (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()) ? "restart" : "update"));
        Scheduler.ensure(app);
    }
}
