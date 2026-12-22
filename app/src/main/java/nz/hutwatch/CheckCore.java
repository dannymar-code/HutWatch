package nz.hutwatch;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The availability check itself. Plain Java, no Android, so it can be tested anywhere. */
public class CheckCore {

    public static class Opening {
        public final String watchId;
        public final String site;
        public final LocalDate night;
        public final int spots;
        Opening(String watchId, String site, LocalDate night, int spots) {
            this.watchId = watchId; this.site = site; this.night = night; this.spots = spots;
        }

        private static final DateTimeFormatter F = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
        public String line() { return site + ": " + night.format(F) + " – " + spots + " left"; }
    }

    public static class Result {
        /** "facilityId|yyyy-mm-dd" -> spots, for every matching night open right now. */
        public final Map<String, Integer> openNow = new LinkedHashMap<>();
        /** Openings that weren't open at the previous check. */
        public final List<Opening> fresh = new ArrayList<>();
        /**
         * Per watch id: has DOC released any of the watched nights for booking yet?
         * DOC marks nights it hasn't released with IsAvailable=false; a fully booked night
         * is IsAvailable=true with 0 spots.
         */
        public final Map<String, Boolean> released = new LinkedHashMap<>();
    }

    /** Lets tests skip the polite pause between requests. */
    public static long pauseMs = 800;

    public static Result run(List<Watch> watches, Set<String> previouslyOpen, LocalDate today) throws Exception {
        Result r = new Result();
        boolean firstRequest = true;
        for (Watch w : watches) {
            if (w.paused || w.siteIds.isEmpty()) continue;
            LocalDate start = w.from.isBefore(today) ? today : w.from;
            if (start.isAfter(w.to)) continue; // this window is over

            boolean anyReleased = false;
            LocalDate cursor = start;
            while (!cursor.isAfter(w.to)) {
                int daysLeft = (int) ChronoUnit.DAYS.between(cursor, w.to) + 1;
                int nights = Math.max(1, Math.min(Api.MAX_NIGHTS_PER_QUERY, daysLeft - 1));
                if (!firstRequest && pauseMs > 0) Thread.sleep(pauseMs); // be gentle with DOC's server
                firstRequest = false;

                JSONObject data = Api.availability(w.placeId, cursor, nights);
                JSONArray facilities = data.optJSONArray("GreatWalkFacilityData");
                if (facilities == null) throw new Exception("Unexpected reply from DOC (no facility data)");

                for (int i = 0; i < facilities.length(); i++) {
                    JSONObject fac = facilities.getJSONObject(i);
                    int facId = fac.getInt("FacilityId");
                    if (!w.hasSite(facId)) continue;
                    String name = fac.optString("FacilityName", "Site " + facId);
                    JSONArray days = fac.optJSONArray("GreatWalkFacilityDateData");
                    if (days == null) continue;
                    for (int j = 0; j < days.length(); j++) {
                        JSONObject day = days.getJSONObject(j);
                        LocalDate night = LocalDate.parse(day.getString("ArrivalDate").substring(0, 10));
                        if (night.isBefore(start) || night.isAfter(w.to)) continue;
                        if (!w.nightAllowed(night)) continue;
                        boolean bookable = day.optBoolean("IsAvailable", true) && day.optBoolean("IsSeasonAvailable", true);
                        if (bookable) anyReleased = true;
                        int spots = bookable ? day.optInt("TotalAvailable", 0) : 0;
                        if (spots < w.people) continue;
                        String key = facId + "|" + night;
                        if (r.openNow.containsKey(key)) continue; // two watches overlapping
                        r.openNow.put(key, spots);
                        if (!previouslyOpen.contains(key)) r.fresh.add(new Opening(w.id, name, night, spots));
                    }
                }
                cursor = cursor.plusDays(nights + 1);
            }
            r.released.put(w.id, anyReleased);
        }
        r.fresh.sort(Comparator.comparing((Opening o) -> o.night).thenComparing(o -> o.site));
        return r;
    }
}
