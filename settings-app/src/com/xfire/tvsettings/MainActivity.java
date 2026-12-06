package com.xfire.tvsettings;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * TV Settings rescue app: one big, focusable list of system settings
 * shortcuts (including Accessibility, to turn off a misbehaving Home-button
 * redirect, and Developer Options). Pure framework Views, no permissions.
 */
public class MainActivity extends Activity {

    private static final String[][] OPTIONS = {
            {"Fire TV Settings", "special:firetv"},
            {"Accessibility", Settings.ACTION_ACCESSIBILITY_SETTINGS},
            {"Developer Options", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS},
            {"Network & Wi-Fi", Settings.ACTION_WIFI_SETTINGS},
            {"Display", Settings.ACTION_DISPLAY_SETTINGS},
            {"Sound", Settings.ACTION_SOUND_SETTINGS},
            {"Apps", Settings.ACTION_APPLICATION_SETTINGS},
            {"Storage", Settings.ACTION_INTERNAL_STORAGE_SETTINGS},
            {"Device Info", Settings.ACTION_DEVICE_INFO_SETTINGS},
            {"Date & Time", Settings.ACTION_DATE_SETTINGS},
    };

    private View firstRow;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0A1424"));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(48), dp(36), dp(48), dp(36));
        scroll.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = makeText(30, Color.WHITE, true);
        title.setText("TV Settings");
        col.addView(title);

        TextView sub = makeText(15, Color.parseColor("#AFC9EC"), false);
        sub.setText("Pick a settings page · BACK leaves");
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.setMargins(0, dp(6), 0, dp(24));
        sub.setLayoutParams(subParams);
        col.addView(sub);

        for (int i = 0; i < OPTIONS.length; i++) {
            final String label = OPTIONS[i][0];
            final String action = OPTIONS[i][1];
            TextView row = makeText(20, Color.WHITE, false);
            row.setText(label);
            row.setPadding(dp(24), dp(16), dp(24), dp(16));
            row.setFocusable(true);
            row.setBackground(rowSelector());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(12));
            row.setLayoutParams(lp);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    openOption(label, action);
                }
            });
            row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean hasFocus) {
                    v.animate().scaleX(hasFocus ? 1.03f : 1f)
                            .scaleY(hasFocus ? 1.03f : 1f).setDuration(150).start();
                }
            });
            if (firstRow == null) {
                firstRow = row;
            }
            col.addView(row);
        }

        setContentView(scroll);
        scroll.post(new Runnable() {
            @Override public void run() {
                if (firstRow != null) {
                    firstRow.requestFocus();
                }
            }
        });
    }

    private void openOption(String label, String action) {
        if ("special:firetv".equals(action)) {
            openFireTvSettings();
            return;
        }
        Intent i = new Intent(action);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            if (!getPackageManager().queryIntentActivities(i, 0).isEmpty()) {
                startActivity(i);
                return;
            }
        } catch (Exception ignored) {
        }
        // No handler for this specific page (common on TV skins): open main Settings instead.
        if (!openFireTvSettings()) {
            toast(label + " is not available on this TV");
        }
    }

    private boolean openFireTvSettings() {
        String[][] components = {
                {"com.amazon.tv.launcher", "com.amazon.tv.launcher.ui.MainSettingsActivity"},
                {"com.amazon.tv.launcher", "com.amazon.tv.launcher.ui.SettingsActivity"},
                {"com.amazon.tv.settings.v2", "com.amazon.tv.settings.v2.MainSettingsActivity"},
                {"com.amazon.tv.settings.v2", "com.amazon.tv.settings.v2.MainActivity"},
                {"com.amazon.tv.settings", "com.amazon.tv.settings.MainSettingsActivity"},
        };
        PackageManager pm = getPackageManager();
        for (String[] c : components) {
            try {
                ComponentName cn = new ComponentName(c[0], c[1]);
                if (!pm.getActivityInfo(cn, 0).exported) {
                    continue;
                }
                Intent i = new Intent();
                i.setComponent(cn);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return true;
            } catch (Exception ignored) {
            }
        }
        try {
            Intent i = new Intent(Settings.ACTION_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (!pm.queryIntentActivities(i, 0).isEmpty()) {
                startActivity(i);
                return true;
            }
        } catch (Exception ignored) {
        }
        // Discover any exported MAIN activity inside known TV settings packages.
        try {
            Intent q = new Intent(Intent.ACTION_MAIN);
            q.addCategory(Intent.CATEGORY_DEFAULT);
            List<ResolveInfo> infos = pm.queryIntentActivities(q, 0);
            String[] preferred = {"com.amazon.tv.settings", "com.android.tv.settings",
                    "com.xiaomi.mitv.settings", "com.mitv.settings",
                    "com.amazon.tv.launcher", "com.amazon.tv.quicksettings"};
            for (String prefix : preferred) {
                for (ResolveInfo ri : infos) {
                    if (ri.activityInfo == null || ri.activityInfo.packageName == null
                            || !ri.activityInfo.packageName.startsWith(prefix)
                            || !ri.activityInfo.exported) {
                        continue;
                    }
                    try {
                        Intent i = new Intent();
                        i.setComponent(new ComponentName(
                                ri.activityInfo.packageName, ri.activityInfo.name));
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(i);
                        return true;
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (Exception ignored) {
        }
        toast("Settings not available on this TV");
        return false;
    }

    private StateListDrawable rowSelector() {
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(Color.parseColor("#1B3A5F"));
        focused.setCornerRadius(dp(16));
        focused.setStroke(dp(2), Color.parseColor("#66B3FF"));
        GradientDrawable normal = new GradientDrawable();
        normal.setColor(Color.parseColor("#14263F"));
        normal.setCornerRadius(dp(16));
        normal.setStroke(dp(1), Color.parseColor("#334D7C"));
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, focused);
        s.addState(new int[]{}, normal);
        return s;
    }

    private TextView makeText(int sp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setShadowLayer(dp(6), 0, dp(2), Color.parseColor("#AA000000"));
        if (bold) {
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        }
        return tv;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
