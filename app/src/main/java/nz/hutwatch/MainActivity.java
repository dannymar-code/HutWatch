package nz.hutwatch;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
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
import android.widget.DatePicker;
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

/**
 * The app screen. Styled after the DOC website: dark green header under a yellow strip,
 * charcoal section headings in a slab-serif font, white square-cornered cards on an
 * off-white page, and yellow call-to-action buttons.
 */
public class MainActivity extends Activity {
    private static final int[] INTERVALS = {5, 10, 15, 30, 60, 120, 240};

    // DOC website palette (sampled from doc.govt.nz)
    static final int DOC_GREEN = 0xFF184037;   // header
    static final int DOC_YELLOW = 0xFFFFC41C;  // top strip, "Book online" buttons
    static final int CHARCOAL = 0xFF394046;    // section heading boxes
    static final int ALERT_RED = 0xFFDF1936;   // alert banners
    static final int PAGE = 0xFFF5F4F2;        // page background
    static final int CARD = 0xFFFFFFFF;        // content cards
    static final int TEXT = 0xFF2A2D32;        // headings and body text
    static final int MUTED = 0xFF4C5552;       // secondary text
    static final int LINE = 0xFFE2E0DB;        // card borders
    static final int SOFT_GREY = 0xFFE7E7E5;   // secondary buttons
    static final int WHITE = 0xFFFFFFFF;

    static String intervalLabel(int minutes) {
        if (minutes < 60) return minutes + " minutes";
        return minutes == 60 ? "1 hour" : (minutes / 60) + " hours";
    }

    private Store store;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout watchList, setupBox;
    private TextView statusText, historyText, statusTag;
    private Switch enabledSwitch;
    private Spinner intervalSpinner;
    private CheckBox statusCheck;
    private Typeface slab;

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
        slab = getResources().getFont(R.font.zilla_slab);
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

    // ------------------------------------------------------------------ building blocks

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** Square-cornered box, optionally with a 1dp border (DOC uses no rounded corners). */
    private GradientDrawable box(int color, int borderColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        if (borderColor != 0) g.setStroke(dp(1), borderColor);
        return g;
    }

    private TextView text(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private TextView bold(TextView t) {
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** DOC-style section heading: white slab-serif text in a charcoal box. */
    private TextView heading(String s) {
        TextView t = text(s, 22, WHITE);
        t.setTypeface(slab);
        t.setBackground(box(CHARCOAL, 0));
        t.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = dp(22);
        t.setLayoutParams(lp);
        return t;
    }

    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(16), dp(16), dp(16));
        l.setBackground(box(CARD, LINE));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        l.setLayoutParams(lp);
        return l;
    }

    /** Yellow "call to action" button with dark text and an arrow, like DOC's "Book online". */
    private Button primary(String label, View.OnClickListener click) {
        return button(label + "   →", DOC_YELLOW, TEXT, click);
    }

    /** Plain light-grey button with dark text, for everything else. */
    private Button secondary(String label, View.OnClickListener click) {
        return button(label, SOFT_GREY, TEXT, click);
    }

    private Button button(String label, int bg, int fg, View.OnClickListener click) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextColor(fg);
        btn.setTextSize(15);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        btn.setStateListAnimator(null);
        btn.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), box(bg, 0), null));
        btn.setPadding(dp(18), dp(14), dp(18), dp(14));
        btn.setOnClickListener(click);
        return btn;
    }

    private LinearLayout.LayoutParams fullWidth(int topMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(topMarginDp);
        return lp;
    }

    private LinearLayout row(View... views) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < views.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i < views.length - 1) lp.setMarginEnd(dp(8));
            r.addView(views[i], lp);
        }
        return r;
    }

    // ------------------------------------------------------------------ layout

    private void buildUi() {
        // Fixed yellow strip under the status bar, then everything else scrolls (like doc.govt.nz).
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(PAGE);
        View yellow = new View(this);
        yellow.setBackgroundColor(DOC_YELLOW);
        page.addView(yellow, new LinearLayout.LayoutParams(-1, dp(6)));
        ScrollView scroll = new ScrollView(this);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(page);

        // Android 15 draws apps edge-to-edge: the yellow strip grows to sit behind the status bar.
        page.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
            yellow.getLayoutParams().height = bars.top + dp(6);
            yellow.requestLayout();
            v.setPadding(bars.left, 0, bars.right, bars.bottom);
            return WindowInsets.CONSUMED;
        });

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(root);

        // Green header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackgroundColor(DOC_GREEN);
        header.setPadding(dp(20), dp(22), dp(20), dp(22));
        TextView title = text("Hut Watch", 32, WHITE);
        title.setTypeface(slab);
        header.addView(title);
        TextView sub = text("Great Walk hut and campsite alerts", 15, 0xCCFFFFFF);
        sub.setPadding(0, dp(2), 0, dp(14));
        header.addView(sub);
        statusTag = bold(text("", 13, WHITE));
        statusTag.setPadding(dp(10), dp(6), dp(10), dp(6));
        header.addView(statusTag, new LinearLayout.LayoutParams(-2, -2));
        root.addView(header);

        // Content column
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(16), dp(16), dp(32));
        root.addView(body);

        // Status card
        LinearLayout status = card();
        enabledSwitch = new Switch(this);
        enabledSwitch.setText("Watching for spots");
        enabledSwitch.setTextSize(17);
        enabledSwitch.setTextColor(TEXT);
        enabledSwitch.setTypeface(Typeface.DEFAULT_BOLD);
        int[][] checkedStates = {{android.R.attr.state_checked}, {}};
        enabledSwitch.setThumbTintList(new ColorStateList(checkedStates, new int[]{DOC_GREEN, 0xFF9AA09D}));
        enabledSwitch.setTrackTintList(new ColorStateList(checkedStates, new int[]{0x66184037, 0x449AA09D}));
        status.addView(enabledSwitch);
        statusText = text("", 14, MUTED);
        statusText.setPadding(0, dp(8), 0, dp(14));
        status.addView(statusText);
        status.addView(primary("Book on the DOC website",
                v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(Api.bookingUrl(watchedTrack()))))),
                fullWidth(0));
        status.addView(secondary("Check now", v -> checkNow()), fullWidth(8));
        body.addView(status);

        // Setup checklist (only shows what still needs doing)
        setupBox = new LinearLayout(this);
        setupBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(setupBox);

        // Watches
        body.addView(heading("Your watches"));
        watchList = new LinearLayout(this);
        watchList.setOrientation(LinearLayout.VERTICAL);
        watchList.setPadding(0, dp(10), 0, 0);
        body.addView(watchList);
        body.addView(primary("Add a watch", v -> addWatch()), fullWidth(0));

        // Settings
        body.addView(heading("Settings"));
        LinearLayout settings = card();
        ((LinearLayout.LayoutParams) settings.getLayoutParams()).topMargin = dp(10);
        settings.addView(bold(text("Check every", 15, TEXT)));
        intervalSpinner = new Spinner(this);
        List<String> labels = new ArrayList<>();
        for (int m : INTERVALS) labels.add(intervalLabel(m));
        intervalSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
        settings.addView(intervalSpinner);
        statusCheck = new CheckBox(this);
        statusCheck.setText("Show a quiet \"last checked\" notification");
        statusCheck.setTextColor(TEXT);
        statusCheck.setButtonTintList(ColorStateList.valueOf(DOC_GREEN));
        settings.addView(statusCheck);
        LinearLayout buttons = row(
                secondary("Test alert", v -> {
                    Notifier.test(this);
                    if (!Notifier.allowed(this)) toast("Notifications are turned off for Hut Watch");
                }),
                secondary("Re-alert all", v -> confirmReset()));
        settings.addView(buttons, fullWidth(10));
        body.addView(settings);

        // History
        body.addView(heading("Recent checks"));
        LinearLayout hist = card();
        ((LinearLayout.LayoutParams) hist.getLayoutParams()).topMargin = dp(10);
        historyText = text("", 12, MUTED);
        historyText.setTypeface(Typeface.MONOSPACE);
        historyText.setTextIsSelectable(true);
        historyText.setLineSpacing(dp(2), 1f);
        hist.addView(historyText);
        body.addView(hist);

        TextView foot = text("Checks the same availability data the DOC booking site uses. "
                + "Alerts only: you book on the DOC site yourself. Not affiliated with DOC.", 12, MUTED);
        foot.setPadding(dp(2), dp(10), dp(2), 0);
        body.addView(foot);

        TextView version = text("Hut Watch v" + BuildConfig.VERSION_NAME, 12, MUTED);
        version.setPadding(dp(2), dp(10), dp(2), dp(4));
        version.setOnClickListener(v -> versionTapped());
        body.addView(version);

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

    /** The walk to pre-select on DOC's booking page: the one all your active watches share, if any. */
    private int watchedTrack() {
        int track = 0;
        for (Watch w : store.watches()) {
            if (w.paused || w.to.isBefore(LocalDate.now())) continue;
            if (track == 0) track = w.placeId;
            else if (track != w.placeId) return 0; // more than one walk: let DOC's page ask
        }
        return track;
    }

    // Easter egg: tap the version 7 times, like Android's own "Build number".
    private int versionTaps;
    private long lastVersionTap;

    private void versionTapped() {
        long now = System.currentTimeMillis();
        versionTaps = (now - lastVersionTap < 1500) ? versionTaps + 1 : 1;
        lastVersionTap = now;
        if (versionTaps >= 3 && versionTaps < 7) {
            int left = 7 - versionTaps;
            toast(left == 1 ? "1 more tap…" : left + " more taps…");
        } else if (versionTaps == 7) {
            versionTaps = 0;
            new AlertDialog.Builder(this)
                    .setTitle("🥾  You found the secret hut!")
                    .setMessage("Hut Watch v" + BuildConfig.VERSION_NAME + " (build " + BuildConfig.VERSION_CODE + ")\n"
                            + "Built " + BuildConfig.BUILD_DATE + " from commit " + BuildConfig.GIT_COMMIT + "\n\n"
                            + "Hut book entry: \"Came for the views, stayed because the sandflies "
                            + "wouldn't let me leave.\"\n\n"
                            + "Pack your raincoat, sign the hut book, and leave it as you found it.")
                    .setPositiveButton("Kia pai tō hīkoi!", null)
                    .show();
        }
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

        // Status tag in the header
        if (!on) {
            setTag("Paused", 0x33FFFFFF);
        } else if (store.failures() > 0) {
            setTag("⚠  Can't reach DOC", ALERT_RED);
        } else {
            setTag("Watching · every " + intervalLabel(store.intervalMin()), 0x33FFFFFF);
        }

        // Status text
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

        // Setup checklist, shown as DOC-style red alert banners
        setupBox.removeAllViews();
        if (!Notifier.allowed(this)) {
            setupAlert("Notifications are off, so you won't hear about openings.",
                    "Allow notifications", v -> openAppNotificationSettings());
        }
        PowerManager pm = getSystemService(PowerManager.class);
        if (!pm.isIgnoringBatteryOptimizations(getPackageName())) {
            setupAlert("Battery usage isn't \"Unrestricted\". Checks may be skipped while the phone sleeps.",
                    "Set to Unrestricted", v -> {
                        Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:" + getPackageName()));
                        startActivity(i);
                    });
        }
        if (!Scheduler.exactAlarmsAllowed(this)) {
            setupAlert("Exact alarms aren't allowed, so checks may run late.",
                    "Allow alarms", v -> startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + getPackageName()))));
        }

        // Watches
        watchList.removeAllViews();
        List<Watch> watches = store.watches();
        java.util.Map<String, Boolean> released = store.released();
        if (watches.isEmpty()) {
            TextView none = text("Nothing watched yet.", 14, MUTED);
            none.setPadding(dp(2), 0, 0, dp(10));
            watchList.addView(none);
        }
        for (Watch w : watches) {
            boolean past = w.to.isBefore(LocalDate.now());
            boolean active = !w.paused && !past;

            LinearLayout c = card();
            c.setOrientation(LinearLayout.HORIZONTAL);
            View strip = new View(this);
            strip.setBackgroundColor(active ? DOC_GREEN : 0xFFB9BDBB);
            LinearLayout.LayoutParams stripLp = new LinearLayout.LayoutParams(dp(4), -1);
            stripLp.setMarginEnd(dp(14));
            c.addView(strip, stripLp);

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            TextView t = text(w.title(), 20, active ? TEXT : MUTED);
            t.setTypeface(slab);
            info.addView(t);
            TextView s = text(w.subtitle(), 13, MUTED);
            s.setPadding(0, dp(4), 0, 0);
            info.addView(s);
            if (past) info.addView(text("These dates have passed.", 13, MUTED));
            if (active && Boolean.FALSE.equals(released.get(w.id))) {
                TextView wait = bold(text("Bookings not open yet. You'll get an alert when they open.", 13, DOC_GREEN));
                wait.setPadding(0, dp(6), 0, 0);
                info.addView(wait);
            }
            c.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));
            c.setOnClickListener(v -> editWatch(w));
            watchList.addView(c);
        }

        // History
        List<String> h = store.history();
        historyText.setText(h.isEmpty() ? "No checks yet." : String.join("\n", h.subList(0, Math.min(25, h.size()))));
    }

    private void setTag(String label, int bg) {
        statusTag.setText(label);
        statusTag.setBackground(box(bg, 0));
    }

    /** Like DOC's red track-alert banners: white text on red, with a white button. */
    private void setupAlert(String message, String action, View.OnClickListener click) {
        LinearLayout c = card();
        c.setBackground(box(ALERT_RED, 0));
        c.addView(bold(text("⚠  " + message, 15, WHITE)));
        c.addView(button(action + "   →", WHITE, TEXT, click), fullWidth(12));
        setupBox.addView(c);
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

    private interface DateCallback { void done(LocalDate date); }

    /**
     * A date picker with a proper heading. (Android's own DatePickerDialog hides its title on
     * Android 12+, so this puts a DatePicker inside a normal dialog that does show one.)
     */
    private void askDate(String title, String message, LocalDate initial, LocalDate earliest, DateCallback cb) {
        DatePicker picker = new DatePicker(this);
        picker.setMinDate(epochMs(earliest));
        picker.updateDate(initial.getYear(), initial.getMonthValue() - 1, initial.getDayOfMonth());
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setView(picker)
                .setPositiveButton("Next", (d, w) ->
                        cb.done(LocalDate.of(picker.getYear(), picker.getMonth() + 1, picker.getDayOfMonth())))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void pickFirstNight(Watch watch) {
        askDate("Earliest night you could stay",
                "Hut Watch looks for openings from this night onwards.",
                LocalDate.now().plusDays(1), LocalDate.now(), date -> {
                    watch.from = date;
                    pickLastNight(watch);
                });
    }

    private void pickLastNight(Watch watch) {
        askDate("Latest night you could stay",
                "Openings are checked up to and including this night. "
                        + "Pick the same date to watch just one night.",
                watch.from, watch.from, date -> {
                    watch.to = date;
                    // Only worth asking about nights of the week when the range covers a whole week.
                    if (java.time.temporal.ChronoUnit.DAYS.between(watch.from, watch.to) >= 6) {
                        askDays(watch.days, mask -> {
                            watch.days = mask;
                            pickPeople(watch);
                        });
                    } else {
                        pickPeople(watch);
                    }
                });
    }

    private static final String[] DAY_FULL = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};

    /** Which nights of the week? All ticked (the default) means every night. */
    private void askDays(int currentMask, IntCallback cb) {
        boolean[] ticked = new boolean[7];
        for (int i = 0; i < 7; i++) ticked[i] = currentMask == 0 || (currentMask & (1 << i)) != 0;
        new AlertDialog.Builder(this)
                .setTitle("Which nights of the week?")
                .setMultiChoiceItems(DAY_FULL, ticked, (d, which, isChecked) -> ticked[which] = isChecked)
                .setPositiveButton("Next", (d, w) -> {
                    int mask = 0;
                    for (int i = 0; i < 7; i++) if (ticked[i]) mask |= 1 << i;
                    if (mask == 0) {
                        toast("Tick at least one night");
                        askDays(currentMask, cb);
                    } else {
                        cb.done(mask == 0x7F ? 0 : mask); // every night ticked = no filter
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Re-pick the huts/campsites on an existing watch, with its current ones ticked. */
    private void changeSites(Watch w) {
        background("Loading huts and campsites…", () -> {
            List<Api.Item> sites = Api.sites(w.placeId);
            ui.post(() -> {
                String[] names = new String[sites.size()];
                boolean[] ticked = new boolean[sites.size()];
                for (int i = 0; i < names.length; i++) {
                    names[i] = sites.get(i).name;
                    ticked[i] = w.hasSite(sites.get(i).id);
                }
                new AlertDialog.Builder(this)
                        .setTitle("Which huts / campsites?")
                        .setMultiChoiceItems(names, ticked, (d, which, isChecked) -> ticked[which] = isChecked)
                        .setPositiveButton("Save", (d, which) -> {
                            List<Integer> ids = new ArrayList<>();
                            List<String> chosen = new ArrayList<>();
                            for (int i = 0; i < ticked.length; i++) {
                                if (ticked[i]) {
                                    ids.add(sites.get(i).id);
                                    chosen.add(sites.get(i).name);
                                }
                            }
                            if (ids.isEmpty()) {
                                toast("Tick at least one");
                                return;
                            }
                            update(w.id, x -> {
                                x.siteIds = ids;
                                x.siteNames = chosen;
                            });
                            checkNow();
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            });
        });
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
        String[] options = {"Change huts / campsites", "Change dates", "Change nights of the week",
                "Change number of people", w.paused ? "Resume" : "Pause", "Delete"};
        new AlertDialog.Builder(this)
                .setTitle(w.title())
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        changeSites(w);
                    } else if (which == 1) {
                        changeDates(w);
                    } else if (which == 2) {
                        askDays(w.days, mask -> {
                            update(w.id, x -> x.days = mask);
                            checkNow();
                        });
                    } else if (which == 3) {
                        askPeople("How many people?", w.people, n -> update(w.id, x -> x.people = n));
                    } else if (which == 4) {
                        update(w.id, x -> x.paused = !x.paused);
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

    /** Same two date steps as adding a watch, starting from the watch's current dates. */
    private void changeDates(Watch w) {
        LocalDate today = LocalDate.now();
        LocalDate firstShown = w.from.isBefore(today) ? today : w.from;
        askDate("Earliest night you could stay",
                "Hut Watch looks for openings from this night onwards.",
                firstShown, today, from -> {
                    LocalDate lastShown = w.to.isBefore(from) ? from : w.to;
                    askDate("Latest night you could stay",
                            "Openings are checked up to and including this night. "
                                    + "Pick the same date to watch just one night.",
                            lastShown, from, to -> {
                                update(w.id, x -> {
                                    x.from = from;
                                    x.to = to;
                                });
                                checkNow(); // check the new dates straight away
                            });
                });
    }

    private interface Change { void apply(Watch w); }

    private void update(String id, Change change) {
        List<Watch> list = store.watches();
        for (Watch x : list) if (x.id.equals(id)) change.apply(x);
        store.saveWatches(list);
        refresh();
    }
}
