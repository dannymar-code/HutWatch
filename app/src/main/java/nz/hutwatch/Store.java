package nz.hutwatch;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Everything the app remembers, kept in SharedPreferences. */
public class Store {
    private final SharedPreferences p;

    public Store(Context c) {
        p = c.getApplicationContext().getSharedPreferences("hutwatch", Context.MODE_PRIVATE);
        if (!p.getBoolean("seeded", false)) seed();
    }

    /** First launch: start with Lake Mackenzie Campsite, late March 2027. */
    private void seed() {
        Watch w = new Watch();
        w.placeId = 874;
        w.trackName = "Routeburn Track";
        w.siteIds.add(2860);
        w.siteNames.add("Lake Mackenzie Campsite");
        w.from = LocalDate.of(2027, 3, 20);
        w.to = LocalDate.of(2027, 3, 31);
        w.people = 2;
        List<Watch> list = new ArrayList<>();
        list.add(w);
        saveWatches(list);
        p.edit().putBoolean("seeded", true).apply();
    }

    // --- settings ---------------------------------------------------------
    public boolean enabled() { return p.getBoolean("enabled", true); }
    public void setEnabled(boolean v) { p.edit().putBoolean("enabled", v).apply(); }

    public int intervalMin() { return p.getInt("interval_min", 5); }
    public void setIntervalMin(int v) { p.edit().putInt("interval_min", v).apply(); }

    public boolean statusNotification() { return p.getBoolean("status_notif", true); }
    public void setStatusNotification(boolean v) { p.edit().putBoolean("status_notif", v).apply(); }

    // --- watches ----------------------------------------------------------
    public List<Watch> watches() {
        List<Watch> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(p.getString("watches", "[]"));
            for (int i = 0; i < arr.length(); i++) out.add(Watch.fromJson(arr.getJSONObject(i)));
        } catch (Exception ignored) { }
        return out;
    }

    public void saveWatches(List<Watch> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Watch w : list) arr.put(w.toJson());
        } catch (Exception ignored) { }
        p.edit().putString("watches", arr.toString()).apply();
    }

    // --- check state ------------------------------------------------------
    public Set<String> openKeys() {
        Set<String> out = new HashSet<>();
        try {
            JSONArray arr = new JSONArray(p.getString("open_keys", "[]"));
            for (int i = 0; i < arr.length(); i++) out.add(arr.getString(i));
        } catch (Exception ignored) { }
        return out;
    }

    public void setOpenKeys(Collection<String> keys) {
        p.edit().putString("open_keys", new JSONArray(keys).toString()).apply();
    }

    public void clearOpenKeys() { p.edit().remove("open_keys").apply(); }

    /** Per watch id: had DOC released any of its nights at the last successful check? */
    public java.util.Map<String, Boolean> released() {
        java.util.Map<String, Boolean> out = new java.util.HashMap<>();
        try {
            org.json.JSONObject o = new org.json.JSONObject(p.getString("released", "{}"));
            java.util.Iterator<String> keys = o.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                out.put(k, o.getBoolean(k));
            }
        } catch (Exception ignored) { }
        return out;
    }

    public void setReleased(java.util.Map<String, Boolean> map) {
        p.edit().putString("released", new org.json.JSONObject(map).toString()).apply();
    }

    public int failures() { return p.getInt("failures", 0); }
    public boolean warned() { return p.getBoolean("warned", false); }
    public void setFailures(int n, boolean warned) {
        p.edit().putInt("failures", n).putBoolean("warned", warned).apply();
    }

    public long lastCheckMs() { return p.getLong("last_check_ms", 0); }
    public String lastResult() { return p.getString("last_result", "Not checked yet"); }
    public void setLastCheck(long ms, String result) {
        p.edit().putLong("last_check_ms", ms).putString("last_result", result).apply();
    }

    public long nextAlarmMs() { return p.getLong("next_alarm_ms", 0); }
    public void setNextAlarmMs(long ms) { p.edit().putLong("next_alarm_ms", ms).apply(); }

    // --- small history so you can see how often checks really run ---------
    private static final DateTimeFormatter LOG_TIME = DateTimeFormatter.ofPattern("EEE HH:mm", Locale.ENGLISH);

    public synchronized void log(String msg) {
        List<String> lines = history();
        lines.add(0, LocalDateTime.now().format(LOG_TIME) + "  " + msg);
        while (lines.size() > 40) lines.remove(lines.size() - 1);
        p.edit().putString("history", new JSONArray(lines).toString()).apply();
    }

    public List<String> history() {
        List<String> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(p.getString("history", "[]"));
            for (int i = 0; i < arr.length(); i++) out.add(arr.getString(i));
        } catch (Exception ignored) { }
        return out;
    }
}
