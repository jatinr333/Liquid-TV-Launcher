package com.xfire.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Opens Xfire when the remote's Home button is pressed.
 *
 * Some remotes (e.g. Xiaomi Mi TV Stick aquaman) send KEYCODE_ALL_APPS (284)
 * for Home instead of KEYCODE_HOME. Android 9 routes that key only to the
 * system-image launcher, so with the stock launcher replaced the button does
 * nothing unless an accessibility service filters the key. Enable over ADB:
 *   settings put secure enabled_accessibility_services com.xfire.tvhome/.HomeKeyService
 *   settings put secure accessibility_enabled 1
 *
 * Fire OS 8 (Fire TV) handles HOME in the window manager before accessibility,
 * so the Amazon launcher wins the race. On a short Home press we relaunch
 * Xfire a fraction of a second later, which puts it back on top. Holding Home
 * for 700ms is the escape hatch: it leaves the Amazon launcher in front.
 */
public class HomeKeyService extends AccessibilityService {

    private static final String TAG = "XfireHome";
    private static final long LONG_PRESS_MS = 700;
    private static final long RELAUNCH_DELAY_MS = 350;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private long homeDownAt;
    private boolean homeHeldLong;

    private final Runnable relaunch = new Runnable() {
        @Override public void run() {
            launchXfire();
        }
    };

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        int kc = event.getKeyCode();
        if (kc != KeyEvent.KEYCODE_ALL_APPS && kc != KeyEvent.KEYCODE_HOME) {
            return false;
        }
        Log.d(TAG, "key=" + kc + " action=" + event.getAction());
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
            if (homeHeldLong || held >= LONG_PRESS_MS) {
                Log.d(TAG, "long press -> leave Amazon in front");
                return true;
            }
            handler.removeCallbacks(relaunch);
            handler.postDelayed(relaunch, RELAUNCH_DELAY_MS);
            return true;
        }
        return true;
    }

    private void launchXfire() {
        try {
            Intent home = new Intent(this, MainActivity.class);
            home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(home);
            Log.d(TAG, "launched Xfire");
        } catch (Exception e) {
            Log.w(TAG, "launch failed", e);
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            Log.d(TAG, "window=" + event.getPackageName() + "/" + event.getClassName());
        }
    }

    @Override
    public void onInterrupt() {
    }
}
