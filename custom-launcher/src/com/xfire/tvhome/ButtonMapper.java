package com.xfire.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Multi-tap remote button mapper (1x / 2x / 3x), modelled on tvOS Launcher's
 * AccessibilityService ScanCode mapper.
 *
 * Mappings live in the launcher's SharedPreferences so the accessibility
 * service can read them without crossing process boundaries. A key is only
 * intercepted when it has a mapping; every other key (and D-pad navigation
 * by default) passes through untouched.
 */
public final class ButtonMapper {

    public static final String PREFS = "xfire";
    private static final String KEY_PREFIX = "bm_";

    /** Buttons a TV remote can expose that Android delivers to accessibility. */
    public static final int[] KEYS = {
            KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_ALL_APPS,
            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_GUIDE,
            KeyEvent.KEYCODE_SETTINGS,
            KeyEvent.KEYCODE_TV_INPUT,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS,
    };
    public static final String[] KEY_LABELS = {
            "Home", "All Apps button", "Menu", "Back",
            "D-pad Up", "D-pad Down", "D-pad Left", "D-pad Right", "OK / Select",
            "Guide / TV", "Settings button", "TV Input",
            "Media Play / Pause", "Media Next", "Media Previous",
    };

    public static final String ACTION_NONE = "none";
    public static final String ACTION_HOME = "home";
    public static final String ACTION_SETTINGS = "open_settings";
    public static final String ACTION_APPS = "apps";
    public static final String ACTION_INPUTS = "inputs";
    public static final String ACTION_FIRETV = "firetv";
    public static final String ACTION_TV_SETTINGS = "tv_settings";
    public static final String ACTION_BACK = "back";
    public static final String ACTION_NOTIFICATIONS = "notifications";
    public static final String ACTION_RECENTS = "recents";
    public static final String ACTION_PLAY_PAUSE = "play_pause";
    public static final String ACTION_NEXT = "next";
    public static final String ACTION_PREV = "prev";
    public static final String ACTION_LAUNCH_PREFIX = "launch:";

    /** Built-in actions shown in the picker. "Launch app…" is appended by UI. */
    public static final String[] ACTIONS = {
            ACTION_NONE, ACTION_HOME, ACTION_SETTINGS, ACTION_APPS,
            ACTION_INPUTS, ACTION_FIRETV, ACTION_TV_SETTINGS,
            ACTION_BACK, ACTION_NOTIFICATIONS, ACTION_RECENTS,
            ACTION_PLAY_PAUSE, ACTION_NEXT, ACTION_PREV,
    };
    public static final String[] ACTION_LABELS = {
            "None", "Liquid TV Home", "Liquid TV Settings", "All Apps",
            "TV Inputs", "Fire TV panel", "Fire TV Settings",
            "Back", "Notifications", "Recent apps",
            "Play / Pause", "Next track", "Previous track",
    };

    private ButtonMapper() {
    }

    private static String key(SharedPreferences p, int keyCode, int taps) {
        String stored = p.getString(KEY_PREFIX + keyCode + "_" + taps, null);
        if (stored != null) {
            return stored;
        }
        // Default: Home / All Apps keep bringing the launcher up (same behaviour the
        // accessibility service had before the mapper existed).
        if (taps == 1
                && (keyCode == KeyEvent.KEYCODE_HOME
                || keyCode == KeyEvent.KEYCODE_ALL_APPS)) {
            return ACTION_HOME;
        }
        return ACTION_NONE;
    }

    public static String get(SharedPreferences p, int keyCode, int taps) {
        if (taps < 1) {
            return ACTION_NONE;
        }
        return key(p, keyCode, Math.min(taps, 3));
    }

    public static void set(SharedPreferences p, int keyCode, int taps, String action) {
        if (taps < 1 || taps > 3) {
            return;
        }
        p.edit().putString(KEY_PREFIX + keyCode + "_" + taps,
                action == null ? ACTION_NONE : action).apply();
    }

    /** Clears every tap slot for a key so it falls back to defaults. */
    public static void reset(SharedPreferences p, int keyCode) {
        SharedPreferences.Editor ed = p.edit();
        for (int t = 1; t <= 3; t++) {
            ed.remove(KEY_PREFIX + keyCode + "_" + t);
        }
        ed.apply();
    }

    public static boolean hasMultiTap(SharedPreferences p, int keyCode) {        return !ACTION_NONE.equals(key(p, keyCode, 2))
                || !ACTION_NONE.equals(key(p, keyCode, 3));
    }

    /** Highest configured tap count for this key (1 when no multi-tap). */
    public static int maxTaps(SharedPreferences p, int keyCode) {
        if (!ACTION_NONE.equals(key(p, keyCode, 3))) {
            return 3;
        }
        if (!ACTION_NONE.equals(key(p, keyCode, 2))) {
            return 2;
        }
        return 1;
    }

    /** True when any tap of this key is mapped (so the service intercepts it). */
    public static boolean isManaged(SharedPreferences p, int keyCode) {
        for (int t = 1; t <= 3; t++) {
            if (!ACTION_NONE.equals(key(p, keyCode, t))) {
                return true;
            }
        }
        return false;
    }

    public static boolean isHomeMappedToHome(SharedPreferences p) {
        return ACTION_HOME.equals(key(p, KeyEvent.KEYCODE_HOME, 1))
                || ACTION_HOME.equals(key(p, KeyEvent.KEYCODE_ALL_APPS, 1));
    }

    public static String keyLabel(int keyCode) {
        for (int i = 0; i < KEYS.length; i++) {
            if (KEYS[i] == keyCode) {
                return KEY_LABELS[i];
            }
        }
        return "Key " + keyCode;
    }

    public static String actionLabel(Context ctx, String action) {
        if (action == null) {
            return "None";
        }
        if (action.startsWith(ACTION_LAUNCH_PREFIX)) {
            String pkg = action.substring(ACTION_LAUNCH_PREFIX.length());
            String label = pkg;
            try {
                PackageManager pm = ctx.getPackageManager();
                CharSequence cs = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
                if (cs != null) {
                    label = cs.toString();
                }
            } catch (Exception ignored) {
            }
            return "App: " + label;
        }
        for (int i = 0; i < ACTIONS.length; i++) {
            if (ACTIONS[i].equals(action)) {
                return ACTION_LABELS[i];
            }
        }
        return "None";
    }

    /** Compact one-line description for the button list row. */
    public static String summary(Context ctx, SharedPreferences p, int keyCode) {
        StringBuilder sb = new StringBuilder();
        for (int t = 1; t <= 3; t++) {
            String a = key(p, keyCode, t);
            if (ACTION_NONE.equals(a)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(" · ");
            }
            sb.append(t).append("× ").append(actionLabel(ctx, a));
        }
        return sb.length() == 0 ? "Not mapped" : sb.toString();
    }

    /** Launchable TV apps for the "Launch app…" picker, sorted by label. */
    public static final class AppChoice {
        public final String label;
        public final String pkg;

        AppChoice(String label, String pkg) {
            this.label = label;
            this.pkg = pkg;
        }
    }

    public static List<AppChoice> launchableApps(Context ctx) {
        List<AppChoice> out = new ArrayList<>();
        try {
            PackageManager pm = ctx.getPackageManager();
            List<ResolveInfo> acts = pm.queryIntentActivities(
                    new android.content.Intent(android.content.Intent.ACTION_MAIN)
                            .addCategory(android.content.Intent.CATEGORY_LEANBACK_LAUNCHER), 0);
            if (acts.isEmpty()) {
                acts = pm.queryIntentActivities(
                        new android.content.Intent(android.content.Intent.ACTION_MAIN)
                                .addCategory(android.content.Intent.CATEGORY_LAUNCHER), 0);
            }
            java.util.HashSet<String> seen = new java.util.HashSet<>();
            for (ResolveInfo ri : acts) {
                if (ri.activityInfo == null) {
                    continue;
                }
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(ctx.getPackageName()) || !seen.add(pkg)) {
                    continue;
                }
                CharSequence cs = ri.loadLabel(pm);
                String label = cs == null ? pkg : cs.toString();
                out.add(new AppChoice(label, pkg));
            }
            java.util.Collections.sort(out, new java.util.Comparator<AppChoice>() {
                @Override public int compare(AppChoice a, AppChoice b) {
                    return String.CASE_INSENSITIVE_ORDER.compare(a.label, b.label);
                }
            });
        } catch (Exception ignored) {
        }
        return out;
    }
}
