package com.xfire.tvhome;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Song search for the inbuilt home-screen player.
 *
 * Uses the iTunes Search API: no key, no account, real catalogue metadata,
 * square artwork and a 30-second preview stream per track. The preview is
 * what plays inside the launcher; the same result can also be handed to the
 * installed Spotify app ("open in Spotify") from the search list.
 */
public final class MusicSearch {

    private static final String UA = "LiquidTVLauncher/1.9 (Fire TV family launcher)";

    public static final class Track {
        public final String title;
        public final String artist;
        public final String album;
        public final String artUrl;
        public final String previewUrl;

        Track(String title, String artist, String album, String artUrl, String previewUrl) {
            this.title = title;
            this.artist = artist;
            this.album = album;
            this.artUrl = artUrl;
            this.previewUrl = previewUrl;
        }

        /** Query handed to Spotify's search screen for this track. */
        public String spotifyQuery() {
            return artist.isEmpty() ? title : title + " " + artist;
        }
    }

    private MusicSearch() {
    }

    /** Blocking (call from a worker thread). Returns an empty list on error. */
    public static List<Track> search(String query) {
        List<Track> out = new ArrayList<>();
        if (query == null || query.trim().isEmpty()) {
            return out;
        }
        String country = Locale.getDefault().getCountry();
        try {
            out = searchStore(query, country);
        } catch (Throwable ignored) {
        }
        if (out.isEmpty() && country != null && !country.isEmpty()) {
            try {
                out = searchStore(query, ""); // default store (US)
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private static List<Track> searchStore(String query, String country) throws Exception {
        StringBuilder url = new StringBuilder("https://itunes.apple.com/search?media=music&entity=song&limit=15&term=")
                .append(URLEncoder.encode(query, "UTF-8"));
        if (country != null && !country.isEmpty()) {
            url.append("&country=").append(URLEncoder.encode(country, "UTF-8"));
        }
        JSONObject root = new JSONObject(http(url.toString()));
        JSONArray results = root.optJSONArray("results");
        List<Track> out = new ArrayList<>();
        if (results == null) {
            return out;
        }
        for (int i = 0; i < results.length(); i++) {
            JSONObject r = results.optJSONObject(i);
            if (r == null) {
                continue;
            }
            String preview = r.optString("previewUrl");
            String title = r.optString("trackName");
            if (preview.isEmpty() || title.isEmpty()) {
                continue;
            }
            String art = r.optString("artworkUrl100");
            if (art.contains("100x100bb")) {
                art = art.replace("100x100bb", "300x300bb");
            }
            out.add(new Track(title, r.optString("artistName"),
                    r.optString("collectionName"), art, preview));
        }
        return out;
    }

    private static String http(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "application/json");
        try {
            if (c.getResponseCode() != 200) {
                throw new IllegalStateException("HTTP " + c.getResponseCode());
            }
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream(8192);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
                if (bos.size() > 1024 * 1024) {
                    break;
                }
            }
            in.close();
            return bos.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }
}
