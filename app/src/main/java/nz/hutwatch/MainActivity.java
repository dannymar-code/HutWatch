package nz.hutwatch;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final int[] INTERVALS = {5, 10, 15, 30};

    private Store store;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout watchList, setupBox;
    private TextView statusText, historyText;
    private Switch enabledSwitch;
    private Spinner intervalSpinner;
    private CheckBox statusCheck;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            refresh();
            ui.postDelayed(this, 30_000);
        }
    };

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        Notifier.channels(this);
        buildUi();
        if (!Notifier.allowed(this)) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (store.enabled()) Scheduler.ensure(this);
        ui.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(ticker);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        refresh();
        Notifier.status(this);
    }

    // ------------------------------------------------------------------ layout

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView text(String s, float size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView heading(String s) {
        TextView t = text(s, 18, true);
        t.setPadding(0, dp(20), 0, dp(6));
        return t;
    }

    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(0x1A808080);
        l.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        l.setLayoutParams(lp);
        return l;
    }

    private Button button(String label, View.OnClickListener click) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setOnClickListener(click);
        return btn;
    }

    private LinearLayout row(View... views) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        for (View v : views) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMarginEnd(dp(6));
            r.addView(v, lp);
        }
        return r;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(16), dp(20), dp(32));
        scroll.addView(root);
        setContentView(scroll);

        // Android 15 draws apps edge-to-edge: keep content clear of the status and navigation bars.
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsets.CONSUMED;
        });

        root.addView(text("Hut Watch", 30, true));
        TextView sub = text("Great Walk hut & campsite alerts", 14, false);
        sub.setAlpha(0.7f);
        sub.setPadding(0, 0, 0, dp(14));
        root.addView(sub);

        // Status card
        LinearLayout status = card();
        enabledSwitch = new Switch(this);
        enabledSwitch.setText("Watching for spots");
        enabledSwitch.setTextSize(17);
        status.addView(enabledSwitch);
        statusText = text("", 14, false);
        statusText.setPadding(0, dp(8), 0, dp(8));
        status.addView(statusText);
        status.addView(row(
                button("Check now", v -> checkNow()),
                button("Open DOC bookings", v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(Api.BOOKING_URL))))));
        root.addView(status);

        // Setup checklist (only shows what still needs doing)
        setupBox = new LinearLayout(this);
        setupBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(setupBox);

        // Watches
        root.addView(heading("Your watches"));
        watchList = new LinearLayout(this);
        watchList.setOrientation(LinearLayout.VERTICAL);
        root.addView(watchList);
        root.addView(button("+  Add a watch", v -> addWatch()));

        // Settings
        root.addView(heading("Settings"));
        LinearLayout settings = card();
        TextView every = text("Check every", 15, false);
        settings.addView(every);
        intervalSpinner = new Spinner(this);
        List<String> labels = new ArrayList<>();
        for (int m : INTERVALS) labels.add(m + " minutes");
        intervalSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
        settings.addView(intervalSpinner);
        statusCheck = new CheckBox(this);
        statusCheck.setText("Show a quiet \"last checked\" notification");
        settings.addView(statusCheck);
        settings.addView(row(
                button("Test alert", v -> {
                    Notifier.test(this);
                    if (!Notifier.allowed(this)) toast("Notifications are turned off for Hut Watch");
                }),
                button("Re-alert all", v -> confirmReset())));
        root.addView(settings);

        // History
        root.addView(heading("Recent checks"));
        LinearLayout hist = card();
        historyText = text("", 12, false);
        historyText.setTypeface(Typeface.MONOSPACE);
        historyText.setTextIsSelectable(true);
        hist.addView(historyText);
        root.addView(hist);

        TextView foot = text("Checks the same availability data the DOC booking site uses. "
                + "Alerts only - you book on the DOC site yourself.", 12, false);
        foot.setAlpha(0.6f);
        foot.setPadding(0, dp(8), 0, 0);
        root.addView(foot);

        // Fill in current values first, then attach listeners, so loading the screen doesn't trigger them.
        refresh();

        enabledSwitch.setOnCheckedChangeListener((v, on) -> {
            store.setEnabled(on);
            if (on) {
                Scheduler.ensure(this);
                toast("Watching. First check in a few seconds.");
            } else {
                Scheduler.cancel(this);
            }
            refresh();
        });
        intervalSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (INTERVALS[pos] != store.intervalMin()) {
                    store.setIntervalMin(INTERVALS[pos]);
                    Scheduler.ensure(MainActivity.this);
                    refresh();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        statusCheck.setOnCheckedChangeListener((v, on) -> {
            store.setStatusNotification(on);
            Notifier.status(this);
        });
    }

    // ------------------------------------------------------------------ refresh

    private void refresh() {
        boolean on = store.enabled();
        if (enabledSwitch.isChecked() != on) enabledSwitch.setChecked(on);
        for (int i = 0; i < INTERVALS.length; i++) {
            if (INTERVALS[i] == store.intervalMin() && intervalSpinner.getSelectedItemPosition() != i) {
                intervalSpinner.setSelection(i);
            }
        }
        if (statusCheck.isChecked() != store.statusNotification()) statusCheck.setChecked(store.statusNotification());

        // Status
        StringBuilder sb = new StringBuilder();
        if (!on) {
            sb.append("Paused - no checks are running.");
        } else {
            long last = store.lastCheckMs();
            if (last == 0) {
                sb.append("Not checked yet.");
            } else {
                long mins = (System.currentTimeMillis() - last) / 60_000L;
                sb.append("Last checked ").append(mins < 1 ? "just now" : mins + " min ago")
                        .append(" (").append(Notifier.time(last)).append(")\n").append(store.lastResult());
            }
            long next = store.nextAlarmMs();
            if (next > System.currentTimeMillis()) sb.append("\nNext check about ").append(Notifier.time(next));
        }
        statusText.setText(sb.toString());

        // Setup checklist
        setupBox.removeAllViews();
        if (!Notifier.allowed(this)) {
            setupBox.addView(setupItem("Notifications are off, so you won't hear about openings.",
                    "Allow notifications", v -> openAppNotificationSettings()));
        }
        PowerManager pm = getSystemService(PowerManager.class);
        if (!pm.isIgnoringBatteryOptimizations(getPackageName())) {
            setupItemAdd("Battery usage isn't \"Unrestricted\". Checks may be skipped while the phone sleeps.",
                    "Set to Unrestricted", v -> {
                        Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:" + getPackageName()));
                        startActivity(i);
                    });
        }
        if (!Scheduler.exactAlarmsAllowed(this)) {
            setupItemAdd("Exact alarms aren't allowed, so checks may run late.",
                    "Allow alarms", v -> startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + getPackageName()))));
        }

        // Watches
        watchList.removeAllViews();
        List<Watch> watches = store.watches();
        if (watches.isEmpty()) {
            TextView none = text("Nothing watched yet. Tap \"Add a watch\".", 14, false);
            none.setAlpha(0.7f);
            watchList.addView(none);
        }
        for (Watch w : watches) {
            LinearLayout c = card();
            c.addView(text(w.title(), 16, true));
            TextView s = text(w.subtitle(), 13, false);
            s.setAlpha(0.75f);
            c.addView(s);
            if (w.to.isBefore(LocalDate.now())) {
                TextView past = text("These dates have passed.", 13, false);
                past.setAlpha(0.75f);
                c.addView(past);
            }
            c.setOnClickListener(v -> editWatch(w));
            watchList.addView(c);
        }

        // History
        List<String> h = store.history();
        historyText.setText(h.isEmpty() ? "No checks yet." : String.join("\n", h.subList(0, Math.min(25, h.size()))));
    }

    private View setupItem(String message, String action, View.OnClickListener click) {
        LinearLayout c = card();
        TextView t = text("⚠  " + message, 14, false);
        c.addView(t);
        Button b = button(action, click);
        c.addView(b, new LinearLayout.LayoutParams(-2, -2));
        return c;
    }

    private void setupItemAdd(String message, String action, View.OnClickListener click) {
        setupBox.addView(setupItem(message, action, click));
    }

    private void openAppNotificationSettings() {
        Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
        i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        startActivity(i);
    }

    // ------------------------------------------------------------------ actions

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private interface Work { void run() throws Exception; }

    /** Runs network work off the main thread, with a small "please wait" dialog. */
    private void background(String waiting, Work work) {
        AlertDialog dlg = new AlertDialog.Builder(this).setMessage(waiting).setCancelable(false).show();
        new Thread(() -> {
            try {
                work.run();
                ui.post(dlg::dismiss);
            } catch (Exception e) {
                ui.post(() -> {
                    dlg.dismiss();
                    new AlertDialog.Builder(this)
                            .setTitle("Couldn't reach DOC")
                            .setMessage(Checker.describe(e))
                            .setPositiveButton("OK", null)
                            .show();
                });
            }
        }).start();
    }

    private void checkNow() {
        background("Checking…", () -> {
            String result = Checker.run(getApplicationContext(), "manual");
            ui.post(() -> {
                refresh();
                toast(result);
            });
        });
    }

    private void confirmReset() {
        new AlertDialog.Builder(this)
                .setTitle("Re-alert everything?")
                .setMessage("You'll get an alert again for every matching spot that's open right now.")
                .setPositiveButton("Re-alert", (d, w) -> {
                    store.clearOpenKeys();
                    checkNow();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // --- add a watch: track -> sites -> first night -> last night -> people

    private void addWatch() {
        background("Loading Great Walks…", () -> {
            List<Api.Item> tracks = Api.tracks();
            ui.post(() -> pickTrack(tracks));
        });
    }

    private void pickTrack(List<Api.Item> tracks) {
        String[] names = new String[tracks.size()];
        for (int i = 0; i < names.length; i++) names[i] = tracks.get(i).name;
        new AlertDialog.Builder(this)
                .setTitle("Which Great Walk?")
                .setItems(names, (d, which) -> {
                    Api.Item track = tracks.get(which);
                    background("Loading huts and campsites…", () -> {
                        List<Api.Item> sites = Api.sites(track.id);
                        ui.post(() -> pickSites(track, sites));
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void pickSites(Api.Item track, List<Api.Item> sites) {
        String[] names = new String[sites.size()];
        boolean[] ticked = new boolean[sites.size()];
        for (int i = 0; i < names.length; i++) names[i] = sites.get(i).name;
        new AlertDialog.Builder(this)
                .setTitle("Which huts / campsites?")
                .setMultiChoiceItems(names, ticked, (d, which, isChecked) -> ticked[which] = isChecked)
                .setPositiveButton("Next", (d, w) -> {
                    Watch watch = new Watch();
                    watch.placeId = track.id;
                    watch.trackName = track.name;
                    for (int i = 0; i < ticked.length; i++) {
                        if (ticked[i]) {
                            watch.siteIds.add(sites.get(i).id);
                            watch.siteNames.add(sites.get(i).name);
                        }
                    }
                    if (watch.siteIds.isEmpty()) {
                        toast("Tick at least one");
                        pickSites(track, sites);
                    } else {
                        pickFirstNight(watch);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private long epochMs(LocalDate d) {
        return d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private void pickFirstNight(Watch watch) {
        LocalDate start = LocalDate.now().plusDays(1);
        DatePickerDialog dp = new DatePickerDialog(this, (view, y, m, d) -> {
            watch.from = LocalDate.of(y, m + 1, d);
            pickLastNight(watch);
        }, start.getYear(), start.getMonthValue() - 1, start.getDayOfMonth());
        dp.setTitle("First night you'd stay");
        dp.getDatePicker().setMinDate(epochMs(LocalDate.now()));
        dp.show();
        toast("Pick the FIRST night");
    }

    private void pickLastNight(Watch watch) {
        LocalDate start = watch.from;
        DatePickerDialog dp = new DatePickerDialog(this, (view, y, m, d) -> {
            watch.to = LocalDate.of(y, m + 1, d);
            pickPeople(watch);
        }, start.getYear(), start.getMonthValue() - 1, start.getDayOfMonth());
        dp.setTitle("Last night you'd stay");
        dp.getDatePicker().setMinDate(epochMs(start));
        dp.show();
        toast("Now pick the LAST night");
    }

    private void pickPeople(Watch watch) {
        askPeople("How many people?", 2, n -> {
            watch.people = n;
            List<Watch> list = store.watches();
            list.add(watch);
            store.saveWatches(list);
            refresh();
            checkNow();
        });
    }

    private interface IntCallback { void done(int n); }

    private void askPeople(String title, int initial, IntCallback cb) {
        NumberPicker np = new NumberPicker(this);
        np.setMinValue(1);
        np.setMaxValue(12);
        np.setValue(initial);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setGravity(Gravity.CENTER);
        wrap.addView(np);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage("You'll only be alerted when at least this many spots are free on a night.")
                .setView(wrap)
                .setPositiveButton("Save", (d, w) -> cb.done(np.getValue()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    // --- edit a watch

    private void editWatch(Watch w) {
        String[] options = {w.paused ? "Resume" : "Pause", "Change number of people", "Delete"};
        new AlertDialog.Builder(this)
                .setTitle(w.title())
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        update(w.id, x -> x.paused = !x.paused);
                    } else if (which == 1) {
                        askPeople("How many people?", w.people, n -> update(w.id, x -> x.people = n));
                    } else {
                        new AlertDialog.Builder(this)
                                .setTitle("Delete this watch?")
                                .setMessage(w.title() + "\n" + w.subtitle())
                                .setPositiveButton("Delete", (d2, w2) -> {
                                    List<Watch> list = store.watches();
                                    list.removeIf(x -> x.id.equals(w.id));
                                    store.saveWatches(list);
                                    refresh();
                                })
                                .setNegativeButton("Cancel", null)
                                .show();
                    }
                })
                .show();
    }

    private interface Change { void apply(Watch w); }

    private void update(String id, Change change) {
        List<Watch> list = store.watches();
        for (Watch x : list) if (x.id.equals(id)) change.apply(x);
        store.saveWatches(list);
        refresh();
    }
}
