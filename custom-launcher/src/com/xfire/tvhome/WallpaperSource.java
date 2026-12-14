package com.xfire.tvhome;

import android.content.Context;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Online wallpaper fetching for the slideshow: Wallhaven's public API (SFW
 * only, 16:9, at least 1920x1080) with Lorem Picsum as a no-key fallback when
 * the API is unreachable or returns nothing.
 *
 * Everything runs on a worker thread and lands in the app cache dir; the
 * caller keeps a small queue (3 deep) so a transition never waits for the
 * network.
 */
public final class WallpaperSource {

    public static final String[] THEMES = {"Nature", "Space", "City", "Abstract", "Any"};
    private static final String[] QUERIES = {
            "nature landscape", "space galaxy", "city skyline", "abstract", ""};

    private static final String UA =
            "LiquidTVLauncher/1.9 (Fire TV family launcher)";
    private static final int MAX_CACHE_FILES = 12;
    private static final long MAX_BYTES = 14L * 1024L * 1024L;

    private WallpaperSource() {
    }

    /** Fetch up to {@code count} wallpapers; never returns null. */
    public static List<File> fetch(Context ctx, int count, int theme) {
        List<File> out = new ArrayList<>();
        File dir = new File(ctx.getCacheDir(), "wallpapers");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            return out;
        }
        prune(dir);
        int t = Math.max(0, Math.min(theme, QUERIES.length - 1));

        try {
            for (String url : searchWallhaven(Math.max(count, 3), t)) {
                if (out.size() >= count) {
                    break;
                }
                File f = download(url, dir, "wh");
                if (f != null) {
                    out.add(f);
                }
            }
        } catch (Throwable ignored) {
            // Wallhaven down/rate-limited: fall through to Picsum.
        }

        int guard = 0;
        while (out.size() < count && guard++ < count + 3) {
            File f = download("https://picsum.photos/1920/1080?random="
                    + System.nanoTime(), dir, "picsum");
            if (f != null) {
                out.add(f);
            }
        }
        return out;
    }

    private static List<String> searchWallhaven(int count, int theme) throws Exception {
        int page = 1 + (int) (Math.random() * 3);
        StringBuilder url = new StringBuilder("https://wallhaven.cc/api/v1/search")
                .append("?sorting=random&atleast=1920x1080&ratios=16x9")
                .append("&purity=100&categories=100&page=").append(page);
        String q = QUERIES[theme];
        if (!q.isEmpty()) {
            url.append("&q=").append(URLEncoder.encode(q, "UTF-8"));
        }
        List<String> paths = new ArrayList<>();
        JSONObject root = new JSONObject(http(url.toString(), 12000));
        JSONArray data = root.optJSONArray("data");
        if (data != null) {
            for (int i = 0; i < data.length() && paths.size() < count; i++) {
                JSONObject item = data.optJSONObject(i);
                String path = item == null ? null : item.optString("path");
                if (path != null && path.startsWith("https://")) {
                    paths.add(path);
                }
            }
        }
        return paths;
    }

    private static String http(String url, int readTimeoutMs) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(readTimeoutMs);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "application/json,image/*,*/*");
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
                if (bos.size() > 512 * 1024) {
                    break; // JSON is tiny; never buffer a runaway response
                }
            }
            in.close();
            return bos.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    private static File download(String url, File dir, String prefix) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(9000);
            c.setReadTimeout(25000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "image/*,*/*");
            if (c.getResponseCode() != 200) {
                return null;
            }
            String type = c.getContentType();
            if (type != null && type.toLowerCase(Locale.US).startsWith("text/")) {
                return null;
            }
            File tmp = new File(dir, prefix + "_" + System.currentTimeMillis()
                    + "_" + (int) (Math.random() * 10000) + ".part");
            InputStream in = c.getInputStream();
            FileOutputStream out = new FileOutputStream(tmp);
            byte[] buf = new byte[32768];
            long total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_BYTES) {
                    break;
                }
                out.write(buf, 0, n);
            }
            try {
                out.flush();
                out.close();
            } catch (Exception ignored) {
            }
            in.close();
            if (total < 20 * 1024 || !isImage(tmp)) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                return null;
            }
            File dest = new File(dir, tmp.getName().replace(".part", ".jpg"));
            if (!tmp.renameTo(dest)) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                return null;
            }
            return dest;
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    private static boolean isImage(File f) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        return o.outWidth >= 800 && o.outHeight >= 400;
    }

    /** Keep the cache bounded: the newest MAX_CACHE_FILES survive. */
    private static void prune(File dir) {
        File[] files = dir.listFiles();
        if (files == null || files.length <= MAX_CACHE_FILES) {
            return;
        }
        Arrays.sort(files, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                return Long.compare(b.lastModified(), a.lastModified());
            }
        });
        for (int i = MAX_CACHE_FILES; i < files.length; i++) {
            //noinspection ResultOfMethodCallIgnored
            files[i].delete();
        }
    }
}
