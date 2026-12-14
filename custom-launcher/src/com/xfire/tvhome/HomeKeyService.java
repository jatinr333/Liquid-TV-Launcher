package com.xfire.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * Opens Liquid TV Launcher when the remote's Home button is pressed.
 *
 * Some remotes (e.g. Xiaomi Mi TV Stick aquaman) send KEYCODE_ALL_APPS (284)
 * for Home instead of KEYCODE_HOME. Android 9 routes that key only to the
 * system-image launcher, so with the stock launcher replaced the button does
 * nothing unless an accessibility service filters the key. Enable over ADB:
 *   settings put secure enabled_accessibility_services com.xfire.tvhome/.HomeKeyService
 *   settings put secure accessibility_enabled 1
 *
 * Fire OS 8 handles HOME in the window manager before accessibility, so the
 * Amazon launcher wins the key race. Two mechanisms cover that:
 *  1. If a Home key does reach us, relaunch Xfire shortly after the press.
 *  2. Launcher hijack: when the Amazon launcher window appears, bring Xfire
 *     back on top. This is how Fire TV launcher replacements normally work.
 * Holding Home for 700ms is the escape hatch: it leaves the Amazon launcher
 * in front.
 */
public class HomeKeyService extends AccessibilityService {

    private static final String TAG = "LiquidTVHome";
    /** Flip to true when debugging the Home redirect; off by default so the
     *  service does not log every accessibility event on a 2 GB TV. */
    private static final boolean DEBUG = false;
    private static final String AMAZON_LAUNCHER = "com.amazon.tv.launcher";
    private static final long LONG_PRESS_MS = 700;
    private static final long RELAUNCH_DELAY_MS = 180;
    // Short: a second Home press soon after a hijack must still hijack.
    // (Multi-fire bursts for the same Amazon appearance are handled by
    // removeCallbacks + the Xfire-foreground re-arm in onAccessibilityEvent.)
    private static final long HIJACK_DEBOUNCE_MS = 700;

    private static final long TAP_WINDOW_MS = 420;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private long homeDownAt;
    private boolean homeHeldLong;
    private long lastLaunchAt;
    private long lastVeneziaAtMs;
    private static volatile long suppressUntil;

    // Multi-tap button mapper state (see ButtonMapper).
    private int pendingKey = -1;
    private int tapCount;

    private final Runnable tapTimeout = new Runnable() {
        @Override public void run() {
            if (pendingKey == -1 || tapCount <= 0) {
                return;
            }
            int kc = pendingKey;
            int n = tapCount;
            pendingKey = -1;
            tapCount = 0;
            fireMapped(kc, n);
        }
    };

    /** If Amazon Home is still front after suppression expires (e.g. an
     *  Appstore trampoline renewed it), hijack then — otherwise a stale
     *  suppression window can leave the user stuck on stock Home forever. */
    private final Runnable forceCheck = new Runnable() {
        @Override public void run() {
            if (SystemClock.uptimeMillis() < suppressUntil) {
                handler.postDelayed(forceCheck, 1200);
                return;
            }
            try {
                AccessibilityNodeInfo root = getRootInActiveWindow();
                if (root != null && isAmazonHome(root.getPackageName(),
                        root.getClassName())) {
                    launchXfire("force");
                }
            } catch (Exception ignored) {
            }
        }
    };

    /** Debug-only logging; the routine chatter is off unless DEBUG. */
    static void d(String msg) {
        if (DEBUG) {
            Log.d(TAG, msg);
        }
    }

    /** Let Settings open without the Home redirect pulling it back to Xfire. */
    public static void suppressRedirect(long ms) {
        suppressUntil = SystemClock.uptimeMillis() + ms;
    }

    private final Runnable relaunch = new Runnable() {
        @Override public void run() {
            launchXfire("key");
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        d("service connected");
        // After boot or a settings refresh the Amazon launcher may already be
        // in front, so no window-change event will fire. Check once explicitly.
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                checkLauncherForeground();
            }
        }, 800);
    }

    private void checkLauncherForeground() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            CharSequence pkg = root == null ? null : root.getPackageName();
            d("connected, active=" + pkg);
            if (AMAZON_LAUNCHER.contentEquals(pkg)) {
                launchXfire("connect");
            }
        } catch (Exception e) {
            Log.e(TAG, "active window check failed", e);
        }
    }

    /**
     * Fire OS puts the real Settings screen in the Amazon launcher package.
     * Only hijack the launcher's Home activity; otherwise opening
     * com.amazon.tv.launcher/.ui.MainSettingsActivity gets bounced straight
     * back to Xfire after ~180 ms.
     */
    private static boolean isAmazonHome(CharSequence pkg, CharSequence cls) {
        // TYPE_WINDOWS_CHANGED events often carry a null package:
        // String.contentEquals(null) throws — this crashed the service.
        if (pkg == null || cls == null) {
            return false;
        }
        if (!AMAZON_LAUNCHER.contentEquals(pkg)) {
            return false;
        }
        return cls.toString().contains("HomeActivity");
    }

    private SharedPreferences mapperPrefs() {
        return getSharedPreferences(ButtonMapper.PREFS, MODE_PRIVATE);
    }

    private boolean homeTapPending() {
        return pendingKey == KeyEvent.KEYCODE_HOME || pendingKey == KeyEvent.KEYCODE_ALL_APPS;
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        int kc = event.getKeyCode();
        boolean homeKey = kc == KeyEvent.KEYCODE_ALL_APPS || kc == KeyEvent.KEYCODE_HOME;
        SharedPreferences sp = mapperPrefs();
        // Only intercept keys that are actually mapped (Home / All Apps are
        // managed by default); everything else — including D-pad navigation —
        // passes straight through to whatever app is in front.
        if (!homeKey && !ButtonMapper.isManaged(sp, kc)) {
            return false;
        }
        d("key=" + kc + " action=" + event.getAction());
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getRepeatCount() == 0) {
                homeDownAt = SystemClock.uptimeMillis();
                homeHeldLong = false;
            } else if (SystemClock.uptimeMillis() - homeDownAt >= LONG_PRESS_MS) {
                homeHeldLong = true;
            }
            return true;
        }
        if (event.getAction() == KeyEvent.ACTION_UP) {
            long held = SystemClock.uptimeMillis() - homeDownAt;
            boolean longPress = homeHeldLong || held >= LONG_PRESS_MS;
            if (homeKey) {
                if (longPress) {
                    d("long press -> leave Amazon in front");
                    // Also suppress the window-state hijack for a few seconds,
                    // otherwise it relaunches Xfire over the escape hatch.
                    suppressRedirect(4000);
                    pendingKey = -1;
                    tapCount = 0;
                    handler.removeCallbacks(tapTimeout);
                    return true;
                }
                handleTap(sp, kc);
                return true;
            }
            if (longPress) {
                // Holding a mapped non-Home button fires its 1× action once.
                if (tapCount == 0) {
                    fireMapped(kc, 1);
                }
                return true;
            }
            handleTap(sp, kc);
            return true;
        }
        return true;
    }

    /** Tap-count bookkeeping: fires immediately when no 2×/3× mapping exists,
     *  otherwise waits TAP_WINDOW_MS for the sequence to complete. */
    private void handleTap(SharedPreferences sp, int kc) {
        if (pendingKey != -1 && pendingKey != kc) {
            handler.removeCallbacks(tapTimeout);
            pendingKey = -1;
            tapCount = 0;
        }
        boolean multi = ButtonMapper.hasMultiTap(sp, kc);
        if (!multi) {
            handler.removeCallbacks(tapTimeout);
            pendingKey = -1;
            tapCount = 0;
            fireMapped(kc, 1);
            return;
        }
        pendingKey = kc;
        tapCount++;
        int max = ButtonMapper.maxTaps(sp, kc);
        if (tapCount >= max) {
            int n = tapCount;
            pendingKey = -1;
            tapCount = 0;
            handler.removeCallbacks(tapTimeout);
            fireMapped(kc, n);
        } else {
            handler.removeCallbacks(tapTimeout);
            handler.postDelayed(tapTimeout, TAP_WINDOW_MS);
        }
    }

    private void fireMapped(int kc, int taps) {
        SharedPreferences sp = mapperPrefs();
        String action = ButtonMapper.get(sp, kc, taps);
        d("mapped " + kc + " x" + taps + " -> " + action);
        dispatchAction(action);
    }

    /** Runs a mapped action from inside the accessibility service (works
     *  over any app, not just Xfire). Launcher panels are opened by starting
     *  MainActivity with an EXTRA_PANEL hint. */
    private void dispatchAction(String action) {
        if (action == null || ButtonMapper.ACTION_NONE.equals(action)) {
            return;
        }
        if (ButtonMapper.ACTION_HOME.equals(action)) {
            handler.removeCallbacks(relaunch);
            handler.postDelayed(relaunch, RELAUNCH_DELAY_MS);
            return;
        }
        if (ButtonMapper.ACTION_BACK.equals(action)) {
            performGlobalAction(GLOBAL_ACTION_BACK);
            return;
        }
        if (ButtonMapper.ACTION_NOTIFICATIONS.equals(action)) {
            suppressRedirect(1300);
            performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
            return;
        }
        if (ButtonMapper.ACTION_RECENTS.equals(action)) {
            suppressRedirect(1300);
            performGlobalAction(GLOBAL_ACTION_RECENTS);
            return;
        }
        if (ButtonMapper.ACTION_PLAY_PAUSE.equals(action)
                || ButtonMapper.ACTION_NEXT.equals(action)
                || ButtonMapper.ACTION_PREV.equals(action)) {
            int code = ButtonMapper.ACTION_PLAY_PAUSE.equals(action)
                    ? KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                    : ButtonMapper.ACTION_NEXT.equals(action)
                    ? KeyEvent.KEYCODE_MEDIA_NEXT
                    : KeyEvent.KEYCODE_MEDIA_PREVIOUS;
            try {
                AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                if (am != null) {
                    long t = SystemClock.uptimeMillis();
                    am.dispatchMediaKeyEvent(new KeyEvent(t, t,
                            KeyEvent.ACTION_DOWN, code, 0));
                    am.dispatchMediaKeyEvent(new KeyEvent(t, t,
                            KeyEvent.ACTION_UP, code, 0));
                }
            } catch (Exception e) {
                Log.e(TAG, "media key failed", e);
            }
            return;
        }
        if (action.startsWith(ButtonMapper.ACTION_LAUNCH_PREFIX)) {
            String pkg = action.substring(ButtonMapper.ACTION_LAUNCH_PREFIX.length());
            try {
                Intent launch = getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
                if (launch == null) {
                    launch = getPackageManager().getLaunchIntentForPackage(pkg);
                }
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                    if ("com.amazon.venezia".contentEquals(pkg)) {
                        suppressRedirect(120000);
                    } else {
                        suppressRedirect(1200);
                    }
                    startActivity(launch);
                }
            } catch (Exception e) {
                Log.e(TAG, "launch mapped app failed", e);
            }
            return;
        }
        if (ButtonMapper.ACTION_TV_SETTINGS.equals(action)) {
            suppressRedirect(10000);
            String[][] components = {
                    {"com.amazon.tv.launcher", "com.amazon.tv.launcher.ui.MainSettingsActivity"},
                    {"com.amazon.tv.launcher", "com.amazon.tv.launcher.ui.SettingsActivity"},
                    {"com.amazon.tv.settings.v2", "com.amazon.tv.settings.v2.MainSettingsActivity"},
                    {"com.amazon.tv.settings", "com.amazon.tv.settings.MainSettingsActivity"},
            };
            for (String[] c : components) {
                try {
                    Intent i = new Intent();
                    i.setComponent(new ComponentName(c[0], c[1]));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                    return;
                } catch (Exception ignored) {
                }
            }
            try {
                Intent i = new Intent(android.provider.Settings.ACTION_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Exception e) {
                Log.e(TAG, "settings failed", e);
            }
            return;
        }
        // Launcher panels: open Xfire with the panel hint applied onNewIntent.
        try {
            Intent panel = new Intent(this, MainActivity.class);
            panel.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            panel.putExtra(MainActivity.EXTRA_PANEL, action);
            startActivity(panel);
        } catch (Exception e) {
            Log.e(TAG, "panel action failed", e);
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        CharSequence pkg = event.getPackageName();
        CharSequence cls = event.getClassName();
        if (pkg == null) {
            return; // WINDOWS_CHANGED events can carry a null package
        }
        d("event=" + event.getEventType() + " " + pkg + "/" + cls);
        long nowMs = SystemClock.uptimeMillis();
        if ("com.amazon.venezia".contentEquals(pkg)) {
            lastVeneziaAtMs = nowMs;
        }
        if (isAmazonHome(pkg, cls)) {
            // Ensure a delayed hijack even if suppression currently blocks
            // the immediate one (checked again when suppression expires).
            // Skip it entirely when the user remapped Home away from Xfire:
            // the mapped action (button mapper) is in charge then.
            if (ButtonMapper.isHomeMappedToHome(mapperPrefs())) {
                handler.removeCallbacks(forceCheck);
                handler.postDelayed(forceCheck, 2600);
            }
        }
        if (SystemClock.uptimeMillis() < suppressUntil) {
            handler.removeCallbacks(relaunch);
            return;
        }
        // Re-arm the hijack debounce whenever Xfire itself is foreground:
        // the next Home press (even <1s later) must hijack again instead
        // of being swallowed by the previous launch's debounce window.
        if ("com.xfire.tvhome".contentEquals(pkg)) {
            lastLaunchAt = 0;
        }
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (isAmazonHome(pkg, cls)) {
                // Launcher hijack: Amazon's Home got the Home press; take
                // over — unless an Appstore (venezia) window just appeared,
                // in which case this Amazon Home is the Appstore trampoline
                // and the forceCheck scheduled above will re-evaluate once
                // the trampoline settles (venezia front = leave it alone).
                // While a 2×/3× Home tap sequence is pending, wait for it to
                // resolve (it either fires Home or a mapped action).
                if (homeTapPending()) {
                    handler.removeCallbacks(relaunch);
                } else if (ButtonMapper.isHomeMappedToHome(mapperPrefs())
                        && nowMs - lastVeneziaAtMs >= 2500) {
                    handler.removeCallbacks(relaunch);
                    handler.postDelayed(relaunch, RELAUNCH_DELAY_MS);
                } else if (!ButtonMapper.isHomeMappedToHome(mapperPrefs())) {
                    handler.removeCallbacks(relaunch);
                }
            } else if (AMAZON_LAUNCHER.contentEquals(pkg)
                    || "com.amazon.tv.settings".contentEquals(pkg)
                    || "com.amazon.tv.settings.v2".contentEquals(pkg)
                    || "com.amazon.venezia".contentEquals(pkg)) {
                // Settings shares the Amazon launcher package on Fire OS, and
                // ACTION_SETTINGS briefly trampolines through HomeActivity_vNext.
                // Cancel any redirect that the trampoline scheduled.
                // Appstore also trampolines through Amazon Home and its tab can
                // take a while to load: renew the suppression whenever its
                // window appears so the hijack does not cut it short.
                // (Venezia recency is handled via lastVeneziaAtMs above;
                // no blanket suppression renewal — that left Home stuck
                // on stock long after the Appstore trampoline finished.)
                handler.removeCallbacks(relaunch);
            }
        }
    }

    private void launchXfire(String why) {
        long now = SystemClock.uptimeMillis();
        if (now < suppressUntil) {
            d("launch suppressed (" + why + ")");
            return;
        }
        if (now - lastLaunchAt < HIJACK_DEBOUNCE_MS) {
            return;
        }
        lastLaunchAt = now;
        try {
            Intent home = new Intent(this, MainActivity.class);
            home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(home);
            d("launched Liquid TV (" + why + ")");
        } catch (Exception e) {
            Log.e(TAG, "launch failed", e);
        }
    }

    @Override
    public void onInterrupt() {
    }
}
