package com.xfire.tvhome;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Re-arms the Home redirect after a reboot or an app update, when Fire OS
 * clears the accessibility setting.
 */
public class BootReceiver extends BroadcastReceiver {

    private static final String TAG = "XfireHome";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || "android.intent.action.QUICKBOOT_POWERON".equals(action)) {
            Log.e(TAG, "boot receiver: " + action);
            A11yEnabler.ensureEnabled(context);
        }
    }
}
