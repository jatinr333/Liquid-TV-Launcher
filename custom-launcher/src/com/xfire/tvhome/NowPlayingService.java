package com.xfire.tvhome;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

/**
 * Reads Spotify's media notification so the home-screen player can show the
 * track that is playing in the Spotify app (title, artist, album art) while
 * its buttons control it with media key events.
 *
 * Enabling a notification listener normally needs the user to tick it in
 * Settings. This app holds WRITE_SECURE_SETTINGS (granted once over ADB), so
 * ensureEnabled() can add itself to the secure setting at start-up; on
 * firmwares that ignore that write the widget simply stays in its idle /
 * in-app-preview state.
 */
public class NowPlayingService extends NotificationListenerService {

    private static final String TAG = "LiquidTVNow";

    public static volatile String title;
    public static volatile String artist;
    public static volatile Bitmap art;
    public static volatile long updatedAt;

    static boolean isSpotify(String pkg) {
        return pkg != null && pkg.toLowerCase(java.util.Locale.US).contains("spotify");
    }

    /** Adds this listener to the enabled list (silently no-ops without the
     *  ADB-granted secure settings permission). */
    public static void ensureEnabled(Context ctx) {
        try {
            ComponentName me = new ComponentName(ctx, NowPlayingService.class);
            String flat = me.flattenToString();
            String cur = Settings.Secure.getString(ctx.getContentResolver(),
                    "enabled_notification_listeners");
            if (cur == null) {
                cur = "";
            }
            if (!cur.contains(flat) && !cur.contains(me.flattenToShortString())) {
                String next = cur.isEmpty() ? flat : cur + ":" + flat;
                Settings.Secure.putString(ctx.getContentResolver(),
                        "enabled_notification_listeners", next);
            }
            try {
                requestRebind(me);
            } catch (Exception ignored) {
            }
        } catch (Throwable t) {
            Log.d(TAG, "listener self-enable unavailable: " + t.getMessage());
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || !isSpotify(sbn.getPackageName())) {
            return;
        }
        try {
            Notification n = sbn.getNotification();
            if (n == null || n.extras == null) {
                return;
            }
            CharSequence t = n.extras.getCharSequence(Notification.EXTRA_TITLE);
            if (t == null) {
                t = n.extras.getCharSequence(Notification.EXTRA_TITLE_BIG);
            }
            CharSequence a = n.extras.getCharSequence(Notification.EXTRA_TEXT);
            if (a == null) {
                a = n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT);
            }
            Object big = n.extras.get(Notification.EXTRA_LARGE_ICON_BIG);
            if (!(big instanceof Bitmap)) {
                big = n.extras.get(Notification.EXTRA_LARGE_ICON);
            }
            if (t != null) {
                title = clean(t);
            }
            if (a != null) {
                artist = clean(a);
            }
            if (big instanceof Bitmap) {
                art = (Bitmap) big;
            }
            updatedAt = System.currentTimeMillis();
        } catch (Exception ignored) {
        }
    }

    private static String clean(CharSequence cs) {
        String s = cs == null ? "" : cs.toString().trim().replace('\n', ' ');
        return s.length() > 140 ? s.substring(0, 140) : s;
    }
}
