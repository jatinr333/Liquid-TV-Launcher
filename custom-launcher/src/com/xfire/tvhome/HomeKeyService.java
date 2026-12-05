package com.xfire.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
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
 */
public class HomeKeyService extends AccessibilityService {

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        int kc = event.getKeyCode();
        if (kc == KeyEvent.KEYCODE_ALL_APPS || kc == KeyEvent.KEYCODE_HOME) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                try {
                    Intent home = new Intent(this, MainActivity.class);
                    home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    startActivity(home);
                } catch (Exception ignored) {
                }
            }
            return true;
        }
        return false;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }
}
