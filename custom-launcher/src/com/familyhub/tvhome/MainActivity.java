package com.familyhub.tvhome;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * FamilyHub — a PS5-inspired home screen for Fire TV Edition sets:
 * animated aurora background, family-photo slideshow, a bottom dock of
 * large focus-glow app cards, an all-apps drawer and a small settings page.
 *
 * Fire OS pins Amazon's launcher as HOME, so this screen is opened by a
 * Home-button redirector (FireStick Fixer / Home on Fire) configured with
 * this package as its target. Plain framework Views only: no AndroidX,
 * no network permission, sized for 32-bit 2 GB televisions.
 */
public class MainActivity extends Activity {

    private static final String PREFS = "familyhub";
    private static final String KEY_PINNED = "pinned_order";
    private static final String KEY_HIDDEN = "hidden_apps";
    private static final String KEY_PHOTO_SECS = "photo_secs";
    private static final String KEY_LABELS = "label_mode";
    private static final String KEY_PARTICLES = "particles";
    private static final String KEY_SOUNDS = "ui_sounds";

    private static final int[] PHOTO_SECS = {0, 30, 60, 300, 3600};
    private static final String[] PHOTO_SECS_LABELS = {"Off", "30 sec", "1 min", "5 min", "1 hour"};
    private static final String[] LABEL_MODES = {"Always", "Focused only", "Never"};

    private final String[] DEFAULT_DOCK = {
            "com.netflix.ninja",
            "com.google.android.youtube.tv",
            "com.amazon.avod.thirdpartyclient",
            "com.disney.disneyplus",
            "com.spotify.tv.android",
            "com.apple.atve.androidtv.appletv",
    };

    private static final String[] FIRE_TV_TITLES = {
            "HDMI Inputs", "Live TV", "TV Settings", "Amazon Home", "About this TV"
    };
    private static final String[] FIRE_TV_SUBS = {
            "HDMI 1/2/3 · Composite", "Built-in tuner & guide", "Fire TV settings grid",
            "Switch back to Amazon home", "Device info & storage"
    };

    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private AuroraView aurora;
    private ImageView photoA;
    private ImageView photoB;
    private boolean showingB;
    private int photoPos = -1;
    private boolean photoShown;

    private TextView greetingTv;
    private TextView clockTv;
    private TextView dateTv;
    private HorizontalScrollView dockScroll;
    private LinearLayout dockRow;
    private FrameLayout drawerPanel;
    private FrameLayout settingsPanel;
    private FrameLayout fireTvPanel;
    private GridView drawerGrid;
    private GridView fireTvGrid;
    private DrawerAdapter drawerAdapter;

    private TextView photoRowValue;
    private TextView labelsRowValue;
    private TextView particlesRowValue;
    private TextView soundsRowValue;

    private short[] tickPcm;
    private short[] selectPcm;
    private short[] backPcm;
    private AudioTrack audioTrack;
    private final Object soundLock = new Object();
    private long lastSoundMs;

    private final List<AppItem> allApps = new ArrayList<>();
    private final List<AppItem> dockApps = new ArrayList<>();
    private final List<AppItem> drawerApps = new ArrayList<>();
    private int appsLoadGen;
    private volatile boolean photoLoading;

    private static final class AppItem {
        String pkg;
        String label;
        Drawable art;
    }

    private static final class Holder {
        ImageView image;
        TextView label;
    }

    private static final class FireTvHolder {
        TextView title;
        TextView sub;
    }

    // ------------------------------------------------------------------ setup

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        aurora = new AuroraView(this);
        aurora.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(aurora);

        photoA = makePhotoView();
        photoB = makePhotoView();
        root.addView(photoA);
        root.addView(photoB);
        photoA.setAlpha(0f);
        photoB.setAlpha(0f);

        // Top bar: greeting/clock left, pill buttons right.
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.TOP);
        FrameLayout.LayoutParams topParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        topParams.setMargins(dp(48), dp(36), dp(48), 0);
        root.addView(topBar, topParams);

        LinearLayout clockCol = new LinearLayout(this);
        clockCol.setOrientation(LinearLayout.VERTICAL);
        greetingTv = makeText(19, Color.parseColor("#B9D2F2"), false);
        clockTv = makeText(56, Color.WHITE, true);
        dateTv = makeText(18, Color.parseColor("#D7E6FA"), false);
        clockCol.addView(greetingTv);
        clockCol.addView(clockTv);
        clockCol.addView(dateTv);
        LinearLayout.LayoutParams clockParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(clockCol, clockParams);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.RIGHT);
        buttons.addView(makePill("All Apps", new View.OnClickListener() {
            @Override public void onClick(View v) { openDrawer(); }
        }));
        buttons.addView(makePill("Next Photo", new View.OnClickListener() {
            @Override public void onClick(View v) { showNextPhoto(); scheduleSlideshow(); }
        }));
        buttons.addView(makePill("Fire TV", new View.OnClickListener() {
            @Override public void onClick(View v) { openFireTv(); }
        }));
        buttons.addView(makePill("Settings", new View.OnClickListener() {
            @Override public void onClick(View v) { openSettings(); }
        }));
        topBar.addView(buttons);

        // Bottom dock.
        FrameLayout dockWrap = new FrameLayout(this);
        FrameLayout.LayoutParams dockParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(250));
        dockParams.gravity = Gravity.BOTTOM;
        dockParams.setMargins(0, 0, 0, dp(34));
        GradientDrawable dockScrim = new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xE6000000, 0x00000000});
        dockWrap.setBackground(dockScrim);
        root.addView(dockWrap, dockParams);

        TextView hint = makeText(13, Color.parseColor("#AFC9EC"), false);
        hint.setText("Hold OK on a card to pin/unpin  ·  MENU opens Settings");
        FrameLayout.LayoutParams hintParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintParams.gravity = Gravity.BOTTOM | Gravity.LEFT;
        hintParams.setMargins(dp(56), 0, 0, dp(296));
        root.addView(hint, hintParams);

        dockScroll = new HorizontalScrollView(this);
        dockScroll.setHorizontalScrollBarEnabled(false);
        dockRow = new LinearLayout(this);
        dockRow.setOrientation(LinearLayout.HORIZONTAL);
        dockRow.setGravity(Gravity.CENTER_VERTICAL);
        dockRow.setPadding(dp(56), 0, dp(56), 0);
        dockScroll.addView(dockRow, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        dockWrap.addView(dockScroll);

        root.addView(buildDrawerPanel());
        root.addView(buildFireTvPanel());
        root.addView(buildSettingsPanel());

        setContentView(root);
        applyParticlePref();
        initSounds();
    }

    private ImageView makePhotoView() {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return iv;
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

    private TextView makePill(String label, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(16);
        tv.setTextColor(Color.WHITE);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(22), dp(10), dp(22), dp(10));
        tv.setFocusable(true);
        tv.setBackground(pillSelector());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(6), 0, dp(6), 0);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                playSelect();
                click.onClick(v);
            }
        });
        tv.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) {
                    playTick();
                }
                v.animate().scaleX(hasFocus ? 1.10f : 1f)
                        .scaleY(hasFocus ? 1.10f : 1f).setDuration(120).start();
            }
        });
        return tv;
    }

    // ------------------------------------------------------------- drawables

    private GradientDrawable rounded(int fill, int strokeColor, int strokeDp, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) {
            g.setStroke(dp(strokeDp), strokeColor);
        }
        return g;
    }

    private StateListDrawable cardSelector() {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused},
                rounded(Color.parseColor("#E61B3A5F"), Color.parseColor("#66B3FF"), 3, 20));
        s.addState(new int[]{android.R.attr.state_pressed},
                rounded(Color.parseColor("#E61B3A5F"), Color.parseColor("#66B3FF"), 3, 20));
        s.addState(new int[]{},
                rounded(Color.parseColor("#C20F2033"), Color.parseColor("#33000000"), 1, 20));
        return s;
    }

    private StateListDrawable pillSelector() {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused},
                rounded(Color.parseColor("#E6144475"), Color.parseColor("#66B3FF"), 2, 24));
        s.addState(new int[]{},
                rounded(Color.parseColor("#990A1826"), Color.parseColor("#33FFFFFF"), 1, 24));
        return s;
    }

    private GradientDrawable panelDrawable() {
        return rounded(Color.parseColor("#F20C1B31"), Color.parseColor("#334D7C"), 1, 24);
    }

    /** Dark pill behind card labels so names stay readable over bright photos. */
    private GradientDrawable labelBackground() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x99040A18);
        g.setCornerRadius(dp(12));
        return g;
    }

    int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    // ----------------------------------------------------------------- sounds

    private boolean soundOn() {
        return prefs.getBoolean(KEY_SOUNDS, true);
    }

    private void initSounds() {
        tickPcm = tone(1900f, 0f, 70, 0.45f);      // short high blip: focus move
        selectPcm = tone(880f, 1320f, 150, 0.50f); // two-note rise: open/confirm
        backPcm = tone(620f, 420f, 110, 0.45f);    // two-note fall: back/close
    }

    private short[] tone(float f1, float f2, int ms, float vol) {
        int rate = 44100;
        int n = rate * ms / 1000;
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            float freq = (f2 > 0 && i > n / 2) ? f2 : f1;
            double env = Math.exp(-3.0 * i / n);
            double s = Math.sin(2 * Math.PI * freq * i / rate) * env * vol;
            out[i] = (short) Math.max(-32767, Math.min(32767, s * 32767));
        }
        return out;
    }

    private void playPcm(final short[] pcm) {
        if (pcm == null || !soundOn()) {
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastSoundMs < 45) {
            return;
        }
        lastSoundMs = now;
        // Track creation and the blocking write both happen off the UI thread.
        new Thread(new Runnable() {
            @Override public void run() {
                synchronized (soundLock) {
                    try {
                        ensureAudioTrack();
                        if (audioTrack == null) {
                            return;
                        }
                        if (audioTrack.getPlayState() != AudioTrack.PLAYSTATE_PLAYING) {
                            audioTrack.play();
                        }
                        audioTrack.write(pcm, 0, pcm.length);
                    } catch (Exception ignored) {
                    }
                }
            }
        }).start();
    }

    /** Caller must hold soundLock. */
    private void ensureAudioTrack() {
        if (audioTrack != null) {
            return;
        }
        // USAGE_MEDIA: follows the same volume the remote controls for TV apps.
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        AudioFormat fmt = new AudioFormat.Builder()
                .setSampleRate(44100)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build();
        int minBuf = AudioTrack.getMinBufferSize(44100,
                AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int bufSize = Math.max(minBuf, 8192);
        audioTrack = new AudioTrack(attrs, fmt, bufSize,
                AudioTrack.MODE_STREAM, 0); // session 0 = generate a new session
    }

    private void playTick() { playPcm(tickPcm); }
    private void playSelect() { playPcm(selectPcm); }
    private void playBack() { playPcm(backPcm); }

    // ------------------------------------------------------------------ apps

    private void buildAppLists(final List<AppItem> outAll, final List<AppItem> outDrawer) {
        PackageManager pm = getPackageManager();
        Map<String, AppItem> byPkg = new LinkedHashMap<>();

        Intent leanback = new Intent(Intent.ACTION_MAIN);
        leanback.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);

        for (Intent query : new Intent[]{leanback, launcher}) {
            List<ResolveInfo> resolved;
            try {
                resolved = pm.queryIntentActivities(query, 0);
            } catch (Exception e) {
                resolved = Collections.emptyList();
            }
            for (ResolveInfo ri : resolved) {
                if (ri.activityInfo == null || ri.activityInfo.applicationInfo == null) {
                    continue;
                }
                String pkg = ri.activityInfo.packageName;
                if (pkg == null || pkg.equals(getPackageName()) || byPkg.containsKey(pkg)) {
                    continue;
                }
                ApplicationInfo ai = ri.activityInfo.applicationInfo;
                AppItem item = new AppItem();
                item.pkg = pkg;
                try {
                    CharSequence l = ri.loadLabel(pm);
                    item.label = (l != null && l.length() > 0) ? l.toString() : ai.loadLabel(pm).toString();
                } catch (Exception e) {
                    item.label = pkg;
                }
                item.art = null; // loaded lazily by ensureArt() so listing stays fast
                byPkg.put(pkg, item);
            }
        }

        outAll.addAll(byPkg.values());
        Collections.sort(outAll, new Comparator<AppItem>() {
            @Override public int compare(AppItem a, AppItem b) {
                return String.CASE_INSENSITIVE_ORDER.compare(a.label, b.label);
            }
        });

        Set<String> hidden = hiddenApps();
        for (AppItem item : outAll) {
            if (!hidden.contains(item.pkg)) {
                outDrawer.add(item);
            }
        }
    }

    /** Loads app lists off the main thread, then posts the callback on UI. */
    private void loadAppsAsync(final Runnable onDone) {
        final int gen = ++appsLoadGen;
        new Thread(new Runnable() {
            @Override public void run() {
                final List<AppItem> newAll = new ArrayList<>();
                final List<AppItem> newDrawer = new ArrayList<>();
                buildAppLists(newAll, newDrawer);
                handler.post(new Runnable() {
                    @Override public void run() {
                        if (gen != appsLoadGen) {
                            return;
                        }
                        allApps.clear();
                        allApps.addAll(newAll);
                        drawerApps.clear();
                        drawerApps.addAll(newDrawer);
                        if (onDone != null) {
                            onDone.run();
                        }
                    }
                });
            }
        }).start();
    }

    private void ensureArt(AppItem item) {
        if (item.art != null) {
            return;
        }
        PackageManager pm = getPackageManager();
        try {
            ApplicationInfo ai = pm.getApplicationInfo(item.pkg, 0);
            Drawable art = pm.getApplicationBanner(ai);
            if (art == null) {
                art = ai.loadIcon(pm);
            }
            item.art = art;
        } catch (Exception ignored) {
        }
    }

    private List<String> pinnedOrder() {
        String raw = prefs.getString(KEY_PINNED, "");
        List<String> out = new ArrayList<>();
        if (!TextUtils.isEmpty(raw)) {
            for (String p : raw.split(",")) {
                if (!p.trim().isEmpty()) {
                    out.add(p.trim());
                }
            }
        }
        return out;
    }

    private Set<String> hiddenApps() {
        Set<String> stored = prefs.getStringSet(KEY_HIDDEN, Collections.<String>emptySet());
        return new HashSet<>(stored);
    }

    private void rebuildDockApps() {
        dockApps.clear();
        Map<String, AppItem> byPkg = new LinkedHashMap<>();
        for (AppItem item : allApps) {
            byPkg.put(item.pkg, item);
        }
        Set<String> hidden = hiddenApps();
        for (String pkg : pinnedOrder()) {
            AppItem item = byPkg.get(pkg);
            if (item != null && !hidden.contains(pkg)) {
                dockApps.add(item);
            }
        }
        if (dockApps.isEmpty()) {
            for (String pkg : DEFAULT_DOCK) {
                AppItem item = byPkg.get(pkg);
                if (item != null && !hidden.contains(pkg)) {
                    dockApps.add(item);
                }
            }
        }
        if (dockApps.isEmpty()) {
            for (int i = 0; i < Math.min(10, drawerApps.size()); i++) {
                dockApps.add(drawerApps.get(i));
            }
        }
    }

    private void togglePin(final AppItem item) {
        playSelect();
        List<String> pins = pinnedOrder();
        if (pins.contains(item.pkg)) {
            pins.remove(item.pkg);
            toast("Removed " + item.label + " from dock");
        } else {
            pins.add(0, item.pkg);
            toast("Pinned " + item.label + " to dock");
        }
        prefs.edit().putString(KEY_PINNED, TextUtils.join(",", pins)).apply();
        rebuildDockApps();
        buildDock();
        if (drawerAdapter != null) {
            drawerAdapter.notifyDataSetChanged();
        }
    }

    private void toggleHidden(final AppItem item) {
        playBack();
        Set<String> hidden = hiddenApps();
        if (hidden.contains(item.pkg)) {
            hidden.remove(item.pkg);
            toast("Showing " + item.label + " again");
        } else {
            hidden.add(item.pkg);
            toast("Hidden " + item.label);
        }
        prefs.edit().putStringSet(KEY_HIDDEN, hidden).apply();
        loadAppsAsync(new Runnable() {
            @Override public void run() {
                rebuildDockApps();
                buildDock();
                if (drawerAdapter != null) {
                    drawerAdapter.notifyDataSetChanged();
                }
            }
        });
    }

    // ------------------------------------------------------------------ dock

    private void buildDock() {
        dockRow.removeAllViews();
        boolean labelsAlways = prefs.getInt(KEY_LABELS, 1) == 0;
        for (final AppItem item : dockApps) {
            FrameLayout card = new FrameLayout(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(300), dp(168));
            lp.setMargins(dp(10), 0, dp(10), 0);
            card.setLayoutParams(lp);
            card.setBackground(cardSelector());
            card.setFocusable(true);
            card.setTag(item.pkg);

            ensureArt(item);
            ImageView art = new ImageView(this);
            art.setScaleType(ImageView.ScaleType.FIT_CENTER);
            art.setPadding(dp(16), dp(14), dp(16), dp(14));
            if (item.art != null) {
                art.setImageDrawable(item.art);
            }
            card.addView(art, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            final TextView label = makeText(15, Color.WHITE, true);
            label.setText(item.label);
            label.setGravity(Gravity.CENTER_HORIZONTAL);
            label.setMaxLines(1);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            FrameLayout.LayoutParams labelParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            labelParams.gravity = Gravity.BOTTOM;
            labelParams.setMargins(dp(10), 0, dp(10), dp(10));
            label.setLayoutParams(labelParams);
            label.setVisibility(labelsAlways ? View.VISIBLE : View.INVISIBLE);
            label.setBackground(labelsAlways ? labelBackground() : null);
            card.addView(label);

            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { launchApp(item); }
            });
            card.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    togglePin(item);
                    return true;
                }
            });
            card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean hasFocus) {
                    if (hasFocus) {
                        playTick();
                    }
                    v.animate().scaleX(hasFocus ? 1.16f : 1f)
                            .scaleY(hasFocus ? 1.16f : 1f).setDuration(140).start();
                    int mode = prefs.getInt(KEY_LABELS, 1);
                    label.setVisibility((mode == 0 || (mode == 1 && hasFocus))
                            ? View.VISIBLE : View.INVISIBLE);
                    label.setBackground(label.getVisibility() == View.VISIBLE ? labelBackground() : null);
                    if (hasFocus) {
                        dockScroll.smoothScrollTo(Math.max(0, v.getLeft() - dp(48)), 0);
                    }
                }
            });
            dockRow.addView(card);
        }
    }

    private void focusFirstDockCard() {
        dockRow.post(new Runnable() {
            @Override public void run() {
                if (dockRow.getChildCount() > 0) {
                    dockRow.getChildAt(0).requestFocus();
                }
            }
        });
    }

    private void launchApp(AppItem item) {
        PackageManager pm = getPackageManager();
        Intent intent = pm.getLeanbackLaunchIntentForPackage(item.pkg);
        if (intent == null) {
            intent = pm.getLaunchIntentForPackage(item.pkg);
        }
        if (intent == null) {
            toast(item.label + " cannot be opened");
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        playSelect();
        try {
            startActivity(intent);
        } catch (Exception e) {
            toast("Could not open " + item.label);
        }
    }

    // ------------------------------------------------------------- Fire TV opts

    private void launchPackage(String pkg, String label) {
        try {
            PackageManager pm = getPackageManager();
            Intent intent = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (intent == null) {
                intent = pm.getLaunchIntentForPackage(pkg);
            }
            if (intent == null) {
                toast(label + " is not available on this TV");
                return;
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            playSelect();
            startActivity(intent);
        } catch (Exception e) {
            toast("Could not open " + label);
        }
    }

    private void openTvSettings() {
        try {
            Intent i = new Intent();
            i.setComponent(new ComponentName("com.amazon.tv.launcher",
                    "com.amazon.tv.launcher.ui.MainSettingsActivity"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            playSelect();
            startActivity(i);
            return;
        } catch (Exception ignored) {
        }
        try {
            Intent i = new Intent(Settings.ACTION_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            playSelect();
            startActivity(i);
        } catch (Exception e) {
            toast("TV Settings not available");
        }
    }

    private void openAmazonHome() {
        try {
            Intent i = new Intent();
            i.setComponent(new ComponentName("com.amazon.tv.launcher",
                    "com.amazon.tv.launcher.ui.HomeActivity_vNext"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            playSelect();
            startActivity(i);
            return;
        } catch (Exception ignored) {
        }
        launchPackage("com.amazon.tv.launcher", "Amazon Home");
    }

    private void openFireTv() {
        drawerPanel.setVisibility(View.GONE);
        settingsPanel.setVisibility(View.GONE);
        fireTvPanel.setVisibility(View.VISIBLE);
        fireTvGrid.post(new Runnable() {
            @Override public void run() {
                if (fireTvGrid.getChildCount() > 0) {
                    fireTvGrid.getChildAt(0).requestFocus();
                }
            }
        });
    }

    // ---------------------------------------------------------------- drawer

    private View buildDrawerPanel() {
        drawerPanel = new FrameLayout(this);
        drawerPanel.setBackgroundColor(Color.argb(215, 4, 8, 18));
        drawerPanel.setVisibility(View.GONE);
        drawerPanel.setFocusable(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(40), dp(32), dp(40), dp(32));
        col.setBackground(panelDrawable());
        FrameLayout.LayoutParams colParams = new FrameLayout.LayoutParams(
                dp(860), ViewGroup.LayoutParams.MATCH_PARENT);
        colParams.gravity = Gravity.CENTER;
        colParams.setMargins(dp(30), dp(40), dp(30), dp(40));
        drawerPanel.addView(col, colParams);

        TextView title = makeText(24, Color.WHITE, true);
        title.setText("All Apps   ·   OK opens   ·   hold OK pins/unpins");
        col.addView(title);

        drawerGrid = new GridView(this);
        drawerGrid.setNumColumns(5);
        drawerGrid.setHorizontalSpacing(dp(16));
        drawerGrid.setVerticalSpacing(dp(16));
        drawerGrid.setPadding(0, dp(18), 0, 0);
        drawerGrid.setSelector(cardSelector());
        drawerGrid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        LinearLayout.LayoutParams gridParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        gridParams.topMargin = dp(12);
        col.addView(drawerGrid, gridParams);

        drawerAdapter = new DrawerAdapter();
        drawerGrid.setAdapter(drawerAdapter);
        drawerGrid.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override public void onItemClick(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                launchApp(drawerApps.get(pos));
                hidePanels();
            }
        });
        drawerGrid.setOnItemLongClickListener(new android.widget.AdapterView.OnItemLongClickListener() {
            @Override public boolean onItemLongClick(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                togglePin(drawerApps.get(pos));
                return true;
            }
        });
        return drawerPanel;
    }

    private final class DrawerAdapter extends BaseAdapter {
        @Override public int getCount() { return drawerApps.size(); }
        @Override public Object getItem(int position) { return drawerApps.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            FrameLayout card;
            Holder holder;
            if (convertView == null) {
                card = new FrameLayout(MainActivity.this);
                card.setLayoutParams(new GridView.LayoutParams(dp(272), dp(152)));
                ImageView iv = new ImageView(MainActivity.this);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                iv.setPadding(dp(14), dp(12), dp(14), dp(12));
                card.addView(iv, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                TextView tv = makeText(14, Color.WHITE, true);
                tv.setGravity(Gravity.CENTER_HORIZONTAL);
                tv.setMaxLines(1);
                tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
                FrameLayout.LayoutParams tvParams = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tvParams.gravity = Gravity.BOTTOM;
                tvParams.setMargins(dp(8), 0, dp(8), dp(8));
                tv.setLayoutParams(tvParams);
                tv.setBackground(labelBackground());
                card.addView(tv);
                holder = new Holder();
                holder.image = iv;
                holder.label = tv;
                card.setTag(holder);
                card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override public void onFocusChange(View v, boolean hasFocus) {
                        if (hasFocus) {
                            playTick();
                        }
                    }
                });
            } else {
                card = (FrameLayout) convertView;
                holder = (Holder) card.getTag();
            }
            AppItem item = drawerApps.get(position);
            ensureArt(item);
            holder.image.setImageDrawable(item.art);
            holder.label.setText(item.label);
            return card;
        }
    }

    private void openDrawer() {
        settingsPanel.setVisibility(View.GONE);
        if (fireTvPanel != null) {
            fireTvPanel.setVisibility(View.GONE);
        }
        drawerPanel.setVisibility(View.VISIBLE);
        loadAppsAsync(new Runnable() {
            @Override public void run() {
                rebuildDockApps();
                buildDock();
                if (drawerAdapter != null) {
                    drawerAdapter.notifyDataSetChanged();
                }
                drawerGrid.post(new Runnable() {
                    @Override public void run() {
                        if (drawerGrid.getChildCount() > 0) {
                            drawerGrid.getChildAt(0).requestFocus();
                        }
                    }
                });
            }
        });
    }

    // -------------------------------------------------------------- settings

    private View buildFireTvPanel() {
        fireTvPanel = new FrameLayout(this);
        fireTvPanel.setBackgroundColor(Color.argb(215, 4, 8, 18));
        fireTvPanel.setVisibility(View.GONE);
        fireTvPanel.setFocusable(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(36), dp(30), dp(36), dp(30));
        col.setBackground(panelDrawable());
        FrameLayout.LayoutParams colParams = new FrameLayout.LayoutParams(
                dp(860), ViewGroup.LayoutParams.MATCH_PARENT);
        colParams.gravity = Gravity.CENTER;
        colParams.setMargins(dp(30), dp(40), dp(30), dp(40));
        fireTvPanel.addView(col, colParams);

        TextView title = makeText(26, Color.WHITE, true);
        title.setText("Fire TV Options");
        col.addView(title);

        TextView sub = makeText(15, Color.parseColor("#AFC9EC"), false);
        sub.setText("Inputs, Live TV and system shortcuts for this TV");
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.setMargins(0, dp(4), 0, dp(8));
        sub.setLayoutParams(subParams);
        col.addView(sub);

        fireTvGrid = new GridView(this);
        fireTvGrid.setNumColumns(3);
        fireTvGrid.setHorizontalSpacing(dp(16));
        fireTvGrid.setVerticalSpacing(dp(16));
        fireTvGrid.setPadding(0, dp(14), 0, 0);
        fireTvGrid.setSelector(cardSelector());
        fireTvGrid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        LinearLayout.LayoutParams gridParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        fireTvGrid.setLayoutParams(gridParams);
        col.addView(fireTvGrid);

        fireTvGrid.setAdapter(new FireTvAdapter());
        fireTvGrid.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override public void onItemClick(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                switch (pos) {
                    case 0:
                        try {
                            playSelect();
                            startActivity(new Intent(MainActivity.this, HdmiActivity.class));
                        } catch (Exception e) {
                            toast("Could not open TV inputs");
                        }
                        break;
                    case 1:
                        launchPackage("com.amazon.tv.livetv", "Live TV");
                        break;
                    case 2:
                        openTvSettings();
                        break;
                    case 3:
                        openAmazonHome();
                        break;
                    default:
                        try {
                            Intent i = new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS);
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            playSelect();
                            startActivity(i);
                        } catch (Exception e) {
                            openTvSettings();
                        }
                        break;
                }
            }
        });
        return fireTvPanel;
    }

    private final class FireTvAdapter extends BaseAdapter {
        @Override public int getCount() { return FIRE_TV_TITLES.length; }
        @Override public Object getItem(int position) { return FIRE_TV_TITLES[position]; }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            FrameLayout card;
            FireTvHolder holder;
            if (convertView == null) {
                card = new FrameLayout(MainActivity.this);
                card.setLayoutParams(new GridView.LayoutParams(dp(260), dp(140)));
                card.setBackground(cardSelector());
                LinearLayout inner = new LinearLayout(MainActivity.this);
                inner.setOrientation(LinearLayout.VERTICAL);
                inner.setGravity(Gravity.CENTER);
                inner.setPadding(dp(18), dp(12), dp(18), dp(12));
                card.addView(inner, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                TextView titleTv = makeText(20, Color.WHITE, true);
                titleTv.setGravity(Gravity.CENTER);
                inner.addView(titleTv);
                TextView subTv = makeText(14, Color.parseColor("#AFC9EC"), false);
                subTv.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                subLp.topMargin = dp(6);
                subTv.setLayoutParams(subLp);
                inner.addView(subTv);
                holder = new FireTvHolder();
                holder.title = titleTv;
                holder.sub = subTv;
                card.setTag(holder);
                card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override public void onFocusChange(View v, boolean hasFocus) {
                        if (hasFocus) {
                            playTick();
                        }
                        v.animate().scaleX(hasFocus ? 1.06f : 1f)
                                .scaleY(hasFocus ? 1.06f : 1f).setDuration(120).start();
                    }
                });
            } else {
                card = (FrameLayout) convertView;
                holder = (FireTvHolder) card.getTag();
            }
            holder.title.setText(FIRE_TV_TITLES[position]);
            holder.sub.setText(FIRE_TV_SUBS[position]);
            return card;
        }
    }

    private View buildSettingsPanel() {
        settingsPanel = new FrameLayout(this);
        settingsPanel.setBackgroundColor(Color.argb(215, 4, 8, 18));
        settingsPanel.setVisibility(View.GONE);
        settingsPanel.setFocusable(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(36), dp(30), dp(36), dp(30));
        col.setBackground(panelDrawable());
        FrameLayout.LayoutParams colParams = new FrameLayout.LayoutParams(
                dp(760), ViewGroup.LayoutParams.WRAP_CONTENT);
        colParams.gravity = Gravity.CENTER;
        settingsPanel.addView(col, colParams);

        TextView title = makeText(26, Color.WHITE, true);
        title.setText("FamilyHub Settings");
        col.addView(title);

        photoRowValue = makeSettingRow(col, "Family photos slideshow", new View.OnClickListener() {
            @Override public void onClick(View v) { cyclePhotoSecs(); }
        });
        labelsRowValue = makeSettingRow(col, "App labels", new View.OnClickListener() {
            @Override public void onClick(View v) { cycleLabels(); }
        });
        particlesRowValue = makeSettingRow(col, "Aurora particles", new View.OnClickListener() {
            @Override public void onClick(View v) { toggleParticles(); }
        });
        soundsRowValue = makeSettingRow(col, "UI sounds", new View.OnClickListener() {
            @Override public void onClick(View v) { toggleSounds(); }
        });

        addSettingAction(col, "Open Android TV Settings", new View.OnClickListener() {
            @Override public void onClick(View v) {
                hidePanels();
                try {
                    Intent i = new Intent(Settings.ACTION_SETTINGS);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                } catch (Exception ignored) {
                }
            }
        });
        addSettingAction(col, "Reset dock pins and hidden apps", new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.edit().remove(KEY_PINNED).remove(KEY_HIDDEN).apply();
                loadAppsAsync(new Runnable() {
                    @Override public void run() {
                        rebuildDockApps();
                        buildDock();
                        if (drawerAdapter != null) {
                            drawerAdapter.notifyDataSetChanged();
                        }
                        toast("Layout reset");
                    }
                });
            }
        });
        addSettingAction(col, "Close", new View.OnClickListener() {
            @Override public void onClick(View v) { hidePanels(); focusFirstDockCard(); }
        });

        refreshSettingValues();
        return settingsPanel;
    }

    private TextView makeSettingRow(LinearLayout parent, String name, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(22), dp(13), dp(22), dp(13));
        row.setFocusable(true);
        row.setBackground(pillSelector());
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                playSelect();
                click.onClick(v);
            }
        });
        row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) {
                    playTick();
                }
            }
        });

        TextView nameTv = makeText(18, Color.WHITE, false);
        nameTv.setText(name);
        row.addView(nameTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView valueTv = makeText(18, Color.parseColor("#8FC1FF"), true);
        valueTv.setGravity(Gravity.RIGHT);
        row.addView(valueTv);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.setMargins(0, 0, 0, dp(10));
        parent.addView(row, rowParams);
        return valueTv;
    }

    private void addSettingAction(LinearLayout parent, String name, View.OnClickListener click) {
        TextView tv = makeText(18, Color.WHITE, false);
        tv.setText(name);
        tv.setPadding(dp(22), dp(13), dp(22), dp(13));
        tv.setFocusable(true);
        tv.setBackground(pillSelector());
        tv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                playSelect();
                click.onClick(v);
            }
        });
        tv.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) {
                    playTick();
                }
            }
        });
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionParams.setMargins(0, 0, 0, dp(10));
        parent.addView(tv, actionParams);
    }

    private void refreshSettingValues() {
        int secs = prefs.getInt(KEY_PHOTO_SECS, 60);
        photoRowValue.setText(photoSecsLabel(secs));
        labelsRowValue.setText(LABEL_MODES[prefs.getInt(KEY_LABELS, 1)]);
        particlesRowValue.setText(prefs.getBoolean(KEY_PARTICLES, true) ? "On" : "Off");
        soundsRowValue.setText(prefs.getBoolean(KEY_SOUNDS, true) ? "On" : "Off");
    }

    private String photoSecsLabel(int secs) {
        for (int i = 0; i < PHOTO_SECS.length; i++) {
            if (PHOTO_SECS[i] == secs) {
                return PHOTO_SECS_LABELS[i];
            }
        }
        return "1 min";
    }

    private void cyclePhotoSecs() {
        int secs = prefs.getInt(KEY_PHOTO_SECS, 60);
        int idx = 0;
        for (int i = 0; i < PHOTO_SECS.length; i++) {
            if (PHOTO_SECS[i] == secs) {
                idx = i;
                break;
            }
        }
        int next = PHOTO_SECS[(idx + 1) % PHOTO_SECS.length];
        prefs.edit().putInt(KEY_PHOTO_SECS, next).apply();
        refreshSettingValues();
        scheduleSlideshow();
    }

    private void cycleLabels() {
        int mode = (prefs.getInt(KEY_LABELS, 1) + 1) % LABEL_MODES.length;
        prefs.edit().putInt(KEY_LABELS, mode).apply();
        refreshSettingValues();
        buildDock();
    }

    private void toggleParticles() {
        boolean on = !prefs.getBoolean(KEY_PARTICLES, true);
        prefs.edit().putBoolean(KEY_PARTICLES, on).apply();
        refreshSettingValues();
        applyParticlePref();
    }

    private void toggleSounds() {
        boolean on = !prefs.getBoolean(KEY_SOUNDS, true);
        prefs.edit().putBoolean(KEY_SOUNDS, on).apply();
        refreshSettingValues();
        if (on) {
            playTick();
        }
    }

    private void applyParticlePref() {
        if (aurora != null) {
            aurora.setParticlesEnabled(prefs.getBoolean(KEY_PARTICLES, true));
        }
    }

    private void openSettings() {
        drawerPanel.setVisibility(View.GONE);
        if (fireTvPanel != null) {
            fireTvPanel.setVisibility(View.GONE);
        }
        refreshSettingValues();
        settingsPanel.setVisibility(View.VISIBLE);
        settingsPanel.post(new Runnable() {
            @Override public void run() {
                requestFirstChildFocus((ViewGroup) settingsPanel);
            }
        });
    }

    private void requestFirstChildFocus(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.isFocusable()) {
                child.requestFocus();
                return;
            }
            if (child instanceof ViewGroup) {
                requestFirstChildFocus((ViewGroup) child);
            }
        }
    }

    private void hidePanels() {
        drawerPanel.setVisibility(View.GONE);
        settingsPanel.setVisibility(View.GONE);
        if (fireTvPanel != null) {
            fireTvPanel.setVisibility(View.GONE);
        }
    }

    // ----------------------------------------------------------------- photos

    private final Runnable photoRunnable = new Runnable() {
        @Override public void run() {
            showNextPhoto();
            scheduleSlideshow();
        }
    };

    private void scheduleSlideshow() {
        handler.removeCallbacks(photoRunnable);
        int secs = prefs.getInt(KEY_PHOTO_SECS, 60);
        if (secs > 0) {
            handler.postDelayed(photoRunnable, secs * 1000L);
        }
    }

    private List<File> scanPhotos() {
        List<File> out = new ArrayList<>();
        List<File> dirs = new ArrayList<>();
        try {
            File pub = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_PICTURES), "FamilyHub");
            dirs.add(pub);
        } catch (Exception ignored) {
        }
        File appSpecific = getExternalFilesDir("photos");
        if (appSpecific != null) {
            dirs.add(appSpecific);
        }
        for (File dir : dirs) {
            File[] files = dir.listFiles();
            if (files == null) {
                continue;
            }
            for (File f : files) {
                if (!f.isFile() || f.length() == 0) {
                    continue;
                }
                String name = f.getName().toLowerCase(Locale.US);
                if (name.endsWith(".jpg") || name.endsWith(".jpeg")
                        || name.endsWith(".png") || name.endsWith(".webp")) {
                    out.add(f);
                }
            }
        }
        Collections.sort(out, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                return String.CASE_INSENSITIVE_ORDER.compare(a.getName(), b.getName());
            }
        });
        return out;
    }

    private void showNextPhoto() {
        if (photoLoading) {
            return;
        }
        photoLoading = true;
        // Scan + decode off the main thread; only the crossfade runs on UI.
        new Thread(new Runnable() {
            @Override public void run() {
                final List<File> photos = scanPhotos();
                if (photos.isEmpty()) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            photoLoading = false;
                            photoA.setAlpha(0f);
                            photoB.setAlpha(0f);
                            photoShown = false;
                        }
                    });
                    return;
                }
                photoPos = (photoPos + 1) % photos.size();
                final Bitmap bmp = decodeSampled(photos.get(photoPos), 1920, 1080);
                handler.post(new Runnable() {
                    @Override public void run() {
                        photoLoading = false;
                        if (bmp != null) {
                            applyPhotoBitmap(bmp);
                        }
                    }
                });
            }
        }).start();
    }

    private void applyPhotoBitmap(Bitmap bmp) {
        showingB = !showingB;
        ImageView incoming = showingB ? photoB : photoA;
        ImageView outgoing = showingB ? photoA : photoB;
        incoming.setImageBitmap(bmp);
        if (!photoShown) {
            incoming.setAlpha(1f);
        } else if (incoming == photoB) {
            incoming.setAlpha(0f);
            incoming.animate().alpha(1f).setDuration(1100).start();
            outgoing.setAlpha(1f);
        } else {
            incoming.setAlpha(1f);
            outgoing.animate().alpha(0f).setDuration(1100).start();
        }
        photoShown = true;
    }

    private Bitmap decodeSampled(File file, int reqW, int reqH) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            int sample = 1;
            while (bounds.outWidth / sample > reqW || bounds.outHeight / sample > reqH) {
                sample *= 2;
                if (sample > 64) {
                    break;
                }
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ clock

    private final Runnable clockRunnable = new Runnable() {
        @Override public void run() {
            updateClock();
            handler.postDelayed(this, 15000);
        }
    };

    private void updateClock() {
        Date now = new Date();
        int hour = Integer.parseInt(new SimpleDateFormat("H", Locale.getDefault()).format(now));
        String greeting = hour < 12 ? "Good morning" : (hour < 17 ? "Good afternoon" : "Good evening");
        greetingTv.setText(greeting + "  ·  FamilyHub");
        clockTv.setText(new SimpleDateFormat("h:mm", Locale.getDefault()).format(now));
        dateTv.setText(new SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now));
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void onResume() {
        super.onResume();
        loadAppsAsync(new Runnable() {
            @Override public void run() {
                rebuildDockApps();
                buildDock();
                focusFirstDockCard();
            }
        });
        refreshSettingValues();
        applyParticlePref();
        updateClock();
        handler.removeCallbacks(clockRunnable);
        handler.post(clockRunnable);
        if (!photoShown) {
            showNextPhoto();
        }
        scheduleSlideshow();
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(clockRunnable);
        handler.removeCallbacks(photoRunnable);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        synchronized (soundLock) {
            try {
                if (audioTrack != null) {
                    audioTrack.stop();
                    audioTrack.release();
                    audioTrack = null;
                }
            } catch (Exception ignored) {
            }
        }
        super.onDestroy();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK
                && (drawerPanel.getVisibility() == View.VISIBLE
                || settingsPanel.getVisibility() == View.VISIBLE
                || (fireTvPanel != null && fireTvPanel.getVisibility() == View.VISIBLE))) {
            playBack();
            hidePanels();
            focusFirstDockCard();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_MENU
                && drawerPanel.getVisibility() != View.VISIBLE
                && settingsPanel.getVisibility() != View.VISIBLE) {
            openSettings();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
