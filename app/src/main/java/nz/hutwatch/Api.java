package nz.hutwatch;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Talks to the same JSON service the DOC booking website uses
 * (bookings.doc.govt.nz loads its availability grid from here).
 */
public class Api {
    public static final String BASE = "https://prod-nz-rdr.recreation-management.tylerapp.com/nzrdr/rdr/";
    public static final String BOOKING_URL = "https://bookings.doc.govt.nz/Web/Default.aspx#!greatwalk-result";
    /** Opens DOC's Great Walks search with this track already selected (as DOC's own track pages do). */
    public static String bookingUrl(int placeId) {
        return placeId > 0 ? BOOKING_URL + "?place_id=" + placeId : BOOKING_URL;
    }

    public static final int MAX_NIGHTS_PER_QUERY = 12; // the site's limit; one query returns 13 days

    /** Lets tests swap in recorded responses instead of the real network. */
    public interface Transport {
        String send(String path, String jsonBodyOrNull) throws IOException;
    }

    public static Transport transport = Api::http;

    public static class Item {
        public final int id;
        public final String name;
        Item(int id, String name) { this.id = id; this.name = name; }
        @Override public String toString() { return name; }
    }

    /** Every Great Walk (PlaceId + name). */
    public static List<Item> tracks() throws Exception {
        JSONObject d = new JSONObject(transport.send("search/getgreatwalkplaces/false/isCashier", null));
        JSONArray arr = d.getJSONArray("GWPlaceData");
        List<Item> out = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject p = arr.getJSONObject(i);
            out.add(new Item(p.getInt("PlaceId"), p.getString("Name")));
        }
        return out;
    }

    /** Every hut/campsite on a track (FacilityId + name). */
    public static List<Item> sites(int placeId) throws Exception {
        JSONObject d = availability(placeId, LocalDate.now().plusDays(1), 1);
        JSONArray arr = d.optJSONArray("GreatWalkFacilityData");
        List<Item> out = new ArrayList<>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject f = arr.getJSONObject(i);
                out.add(new Item(f.getInt("FacilityId"), f.getString("FacilityName")));
            }
        }
        return out;
    }

    /** Availability grid for one track: `start` plus `nights` more days. */
    public static JSONObject availability(int placeId, LocalDate start, int nights) throws Exception {
        JSONObject body = new JSONObject();
        body.put("accomodation", "");  // (sic) - that's the site's spelling
        body.put("placeId", placeId);
        body.put("customerClassificationId", 0);
        body.put("arrivalDate", start.toString());
        body.put("nights", nights);
        return new JSONObject(transport.send("search/greatwalkplacefacility", body.toString()));
    }

    private static String http(String path, String body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + path).openConnection();
        try {
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)");
            c.setRequestProperty("Origin", "https://bookings.doc.govt.nz");
            c.setRequestProperty("Referer", "https://bookings.doc.govt.nz/");
            if (body != null) {
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                try (OutputStream os = c.getOutputStream()) {
                    os.write(body.getBytes(StandardCharsets.UTF_8));
                }
            }
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("DOC server replied " + code);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) > 0) buf.write(b, 0, n);
                return buf.toString("UTF-8");
            }
        } finally {
            c.disconnect();
        }
    }
}
