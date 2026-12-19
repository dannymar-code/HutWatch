package nz.hutwatch;

import android.content.Context;

import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.LocalDate;

/** Runs one check and records/announces the result. Safe to call from any background thread. */
public class Checker {
    private static final Object LOCK = new Object();
    /** Warn after about 30 minutes of failures, but never after fewer than 2 checks in a row. */
    static int failuresBeforeWarning(int intervalMin) {
        return Math.max(2, 30 / Math.max(1, intervalMin));
    }

    public static String run(Context ctx, String trigger) {
        synchronized (LOCK) {
            Store s = new Store(ctx);
            long now = System.currentTimeMillis();
            String result;
            try {
                CheckCore.Result r = CheckCore.run(s.watches(), s.openKeys(), LocalDate.now());
                s.setOpenKeys(r.openNow.keySet()); // anything that filled up is forgotten, so it re-alerts later
                if (s.warned()) s.log("Checks are working again");
                s.setFailures(0, false);
                if (!r.fresh.isEmpty()) {
                    Notifier.spotsOpen(ctx, r.fresh);
                    for (CheckCore.Opening o : r.fresh) s.log("OPEN  " + o.line());
                    result = r.fresh.size() == 1 ? "1 new opening!" : r.fresh.size() + " new openings!";
                } else if (r.openNow.isEmpty()) {
                    result = "Nothing open";
                } else {
                    result = "Nothing new (" + r.openNow.size() + " open night(s) already alerted)";
                }
            } catch (Exception e) {
                int failures = s.failures() + 1;
                boolean warned = s.warned();
                String why = describe(e);
                result = "Check failed: " + why;
                if (failures >= failuresBeforeWarning(s.intervalMin()) && !warned) {
                    Notifier.failing(ctx, failures, why);
                    warned = true;
                }
                s.setFailures(failures, warned);
            }
            s.setLastCheck(now, result);
            s.log(result + (trigger == null || trigger.isEmpty() ? "" : "  (" + trigger + ")"));
            Notifier.status(ctx);
            return result;
        }
    }

    static String describe(Exception e) {
        if (e instanceof UnknownHostException) return "no internet";
        if (e instanceof SocketTimeoutException) return "DOC didn't answer in time";
        String m = e.getMessage();
        return (m == null || m.isEmpty()) ? e.getClass().getSimpleName() : m;
    }
}
