package com.xfire.tvhome;

import android.content.Context;
import android.provider.Settings;
import android.util.Log;

/**
 * Keeps Liquid TV Launcher's accessibility service enabled.
 *
 * Fire OS 8 clears enabled_accessibility_services on reboot, on app updates
 * and when the app is force-stopped, which silently kills the Home redirect.
 * With WRITE_SECURE_SETTINGS granted once over ADB, Xfire can re-arm itself:
 *   adb shell pm grant com.xfire.tvhome android.permission.WRITE_SECURE_SETTINGS
 */
final class A11yEnabler {

    private static final String TAG = "LiquidTVHome";
    private static final String SERVICE = "com.xfire.tvhome/.HomeKeyService";

    private A11yEnabler() {
    }

    static void ensureEnabled(Context ctx) {
        try {
            String current = Settings.Secure.getString(
                    ctx.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (current == null) {
                current = "";
            }
            boolean present = false;
            for (String part : current.split(":")) {
                if (part.trim().equalsIgnoreCase(SERVICE)) {
                    present = true;
                    break;
                }
            }
            if (!present) {
                String next = current.isEmpty() ? SERVICE : current + ":" + SERVICE;
                Settings.Secure.putString(ctx.getContentResolver(),
                        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, next);
                HomeKeyService.d("a11y service added: " + next);
            }
            if (Settings.Secure.getInt(ctx.getContentResolver(),
                    Settings.Secure.ACCESSIBILITY_ENABLED, 0) != 1) {
                Settings.Secure.putInt(ctx.getContentResolver(),
                        Settings.Secure.ACCESSIBILITY_ENABLED, 1);
                HomeKeyService.d("accessibility enabled");
            }
        } catch (Exception e) {
            Log.e(TAG, "cannot re-arm a11y (grant WRITE_SECURE_SETTINGS)", e);
        }
    }
}
