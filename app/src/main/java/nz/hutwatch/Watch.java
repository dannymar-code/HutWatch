package nz.hutwatch;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** One thing to watch: some huts/campsites on one Great Walk, for a range of nights. */
public class Watch {
    public String id = UUID.randomUUID().toString();
    public int placeId;
    public String trackName = "";
    public List<Integer> siteIds = new ArrayList<>();
    public List<String> siteNames = new ArrayList<>();
    public LocalDate from;
    public LocalDate to;
    public int people = 1;
    public boolean paused;

    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    public boolean hasSite(int facilityId) {
        return siteIds.contains(facilityId);
    }

    public String title() {
        return String.join(", ", siteNames);
    }

    public String subtitle() {
        String who = people == 1 ? "1 person" : people + " people";
        return trackName + " · " + from.format(SHORT) + " – " + to.format(SHORT) + " · " + who
                + (paused ? " · PAUSED" : "");
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("placeId", placeId);
        o.put("trackName", trackName);
        o.put("siteIds", new JSONArray(siteIds));
        o.put("siteNames", new JSONArray(siteNames));
        o.put("from", from.toString());
        o.put("to", to.toString());
        o.put("people", people);
        o.put("paused", paused);
        return o;
    }

    public static Watch fromJson(JSONObject o) throws JSONException {
        Watch w = new Watch();
        w.id = o.optString("id", w.id);
        w.placeId = o.getInt("placeId");
        w.trackName = o.optString("trackName", "");
        JSONArray ids = o.getJSONArray("siteIds");
        for (int i = 0; i < ids.length(); i++) w.siteIds.add(ids.getInt(i));
        JSONArray names = o.optJSONArray("siteNames");
        if (names != null) for (int i = 0; i < names.length(); i++) w.siteNames.add(names.getString(i));
        w.from = LocalDate.parse(o.getString("from"));
        w.to = LocalDate.parse(o.getString("to"));
        w.people = o.optInt("people", 1);
        w.paused = o.optBoolean("paused", false);
        return w;
    }
}
