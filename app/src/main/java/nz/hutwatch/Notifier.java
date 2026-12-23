package nz.hutwatch;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Icon;
import android.net.Uri;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public class Notifier {
    static final String CH_ALERT = "alerts";
    static final String CH_STATUS = "status";
    static final int STATUS_ID = 1;
    static final int FAILING_ID = 2;

    static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel alert = new NotificationChannel(CH_ALERT, "Spot alerts", NotificationManager.IMPORTANCE_HIGH);
        alert.setDescription("When a hut or campsite you're watching opens up");
        alert.enableVibration(true);
        alert.setVibrationPattern(new long[]{0, 400, 200, 400, 200, 800});
        NotificationChannel status = new NotificationChannel(CH_STATUS, "Last checked", NotificationManager.IMPORTANCE_MIN);
        status.setDescription("A quiet notification showing when the last check ran");
        status.setShowBadge(false);
        nm.createNotificationChannel(alert);
        nm.createNotificationChannel(status);
    }

    /** Opens DOC's booking page with the track pre-selected (placeId 0 = no track). */
    static PendingIntent openBooking(Context c, int placeId) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(Api.bookingUrl(placeId)));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        // A different request code per track, so alerts for different walks keep their own links.
        return PendingIntent.getActivity(c, 1000 + placeId, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c, 11, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void spotsOpen(Context c, List<CheckCore.Opening> list, int placeId) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size() && i < 10; i++) {
            if (i > 0) sb.append('\n');
            sb.append(list.get(i).line());
        }
        if (list.size() > 10) sb.append("\n…and ").append(list.size() - 10).append(" more");
        String title = list.size() == 1 ? "Spot open: " + list.get(0).site : list.size() + " spots open!";

        Notification n = new Notification.Builder(c, CH_ALERT)
                .setSmallIcon(R.drawable.ic_notify)
                .setColor(MainActivity.DOC_GREEN)
                .setContentTitle(title)
                .setContentText(list.get(0).line())
                .setStyle(new Notification.BigTextStyle().bigText(sb.toString()))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(openBooking(c, placeId))
                .setAutoCancel(true)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(c, R.drawable.ic_notify), "Book now", openBooking(c, placeId)).build())
                .build();
        post(c, 100 + (int) (System.currentTimeMillis() % 1_000_000L), n);
    }

    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    /** DOC has released nights that were "not open yet" - time to rush and book. */
    static void bookingsOpen(Context c, List<Watch> watches) {
        StringBuilder sb = new StringBuilder();
        for (Watch w : watches) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(w.title()).append(": ").append(w.from.format(DMY)).append(" – ").append(w.to.format(DMY));
        }
        String title = watches.size() == 1
                ? "Bookings are open: " + watches.get(0).trackName
                : "Bookings are open for " + watches.size() + " of your watches";
        Notification n = new Notification.Builder(c, CH_ALERT)
                .setSmallIcon(R.drawable.ic_notify)
                .setColor(MainActivity.DOC_GREEN)
                .setContentTitle(title)
                .setContentText("Your dates can now be booked. Be quick!")
                .setStyle(new Notification.BigTextStyle().bigText(sb + "\nYour dates can now be booked. Be quick!"))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(openBooking(c, watches.get(0).placeId))
                .setAutoCancel(true)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(c, R.drawable.ic_notify), "Book now", openBooking(c, watches.get(0).placeId)).build())
                .build();
        post(c, 100 + (int) (System.currentTimeMillis() % 1_000_000L), n);
    }

    static void failing(Context c, int failures, String why) {
        Notification n = new Notification.Builder(c, CH_ALERT)
                .setSmallIcon(R.drawable.ic_notify)
                .setColor(MainActivity.ALERT_RED)
                .setContentTitle("Hut Watch can't reach DOC")
                .setContentText(failures + " checks in a row failed: " + why)
                .setStyle(new Notification.BigTextStyle().bigText(failures + " checks in a row failed: " + why
                        + "\nIf this keeps happening the DOC site may have changed."))
                .setContentIntent(openApp(c))
                .setAutoCancel(true)
                .build();
        post(c, FAILING_ID, n);
    }

    static void test(Context c) {
        Notification n = new Notification.Builder(c, CH_ALERT)
                .setSmallIcon(R.drawable.ic_notify)
                .setColor(MainActivity.DOC_GREEN)
                .setContentTitle("Spot open: Test Hut")
                .setContentText("This is what an alert looks like. Tap to open DOC bookings.")
                .setContentIntent(openBooking(c, 0))
                .setAutoCancel(true)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(c, R.drawable.ic_notify), "Book now", openBooking(c, 0)).build())
                .build();
        post(c, 99, n);
    }

    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

    static String time(long ms) {
        return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(HM).toLowerCase(Locale.ENGLISH);
    }

    /** The quiet "last checked" notification, so you can see at a glance that it's still running. */
    static void status(Context c) {
        Store s = new Store(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (!s.enabled() || !s.statusNotification()) {
            nm.cancel(STATUS_ID);
            return;
        }
        String when = s.lastCheckMs() == 0 ? "not yet" : time(s.lastCheckMs());
        Notification n = new Notification.Builder(c, CH_STATUS)
                .setSmallIcon(R.drawable.ic_notify)
                .setColor(MainActivity.DOC_GREEN)
                .setContentTitle("Hut Watch · last checked " + when)
                .setContentText(s.lastResult())
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setContentIntent(openApp(c))
                .build();
        post(c, STATUS_ID, n);
    }

    static boolean allowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private static void post(Context c, int id, Notification n) {
        if (!allowed(c)) return;
        c.getSystemService(NotificationManager.class).notify(id, n);
    }
}
