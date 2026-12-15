package com.xfire.tvhome;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioAttributes;
import android.media.ExifInterface;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothProfile;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Liquid TV Launcher — a PS5-inspired home screen for Fire TV Edition sets:
 * animated aurora background, family-photo slideshow, a bottom dock of
 * large focus-glow app cards, an all-apps drawer and a small settings page.
 *
 * Fire OS pins Amazon's launcher as HOME, so this screen is opened by a
 * Home-button redirector (FireStick Fixer / Home on Fire) configured with
 * this package as its target. Plain framework Views only: no AndroidX,
 * no third-party libraries, sized for 32-bit 2 GB televisions.
 */
public class MainActivity extends Activity {

    private static final String PREFS = "xfire";
    /** Panel hint sent by HomeKeyService's button mapper to open a panel. */
    public static final String EXTRA_PANEL = "panel";
    private static final String KEY_PINNED = "pinned_order";
    private static final String KEY_HIDDEN = "hidden_apps";
    private static final String KEY_PHOTO_SECS = "photo_secs";
    private static final String KEY_LABELS = "label_mode";
    private static final String KEY_PARTICLES = "particles";
    private static final String KEY_PARTICLE_STYLE = "particle_style";
    private static final String KEY_SOUNDS = "ui_sounds";
    private static final String KEY_CLOCK_24 = "clock_24";
    private static final String KEY_GRADIENT = "gradient_style";
    private static final String KEY_DOCK_STYLE = "dock_style"; // 0 PS5, 1 macOS
    private static final String KEY_PHOTO_AUTO = "photo_auto";
    private static final String KEY_WALLPAPER_SOURCE = "wallpaper_source"; // 0 family, 1 online, 2 mixed
    private static final String KEY_WALLPAPER_THEME = "wallpaper_theme";
    private static final String[] WALLPAPER_SOURCES = {"Family photos", "Online", "Mixed"};
    private static final String KEY_SPOTIFY_PLAYER = "spotify_player";

    private static final int[] PHOTO_SECS = {0, 30, 60, 300, 3600};
    private static final String[] PHOTO_SECS_LABELS = {"Off", "30 sec", "1 min", "5 min", "1 hour"};
    private static final String[] LABEL_MODES = {"Always", "Focused only", "Never"};
    // Must match AuroraView.BASE_COLORS order.
    private static final String[] GRADIENT_STYLES = {
            "PS5 Deep Blue", "Sunset", "Ocean", "Northern", "Ember", "Slate",
            "OLED Midnight", "Emerald"};
    // Particle effects; indices 0..3 must match AuroraView.PARTICLE_*.
    private static final String[] PARTICLE_STYLES = {
            "Motes", "Snow", "Fire ashes", "Stars", "Off"};

    private final String[] DEFAULT_DOCK = {
            "com.netflix.ninja",
            "com.google.android.youtube.tv",
            "com.amazon.firetv.youtube",
            "com.amazon.avod.thirdpartyclient",
            "com.amazon.firebat",
            "in.startv.hotstar",
            "com.disney.disneyplus",
            "com.spotify.tv.android",
            "com.apple.atve.androidtv.appletv",
    };

    private static final String[] FIRE_TV_TITLES = {
            "HDMI Inputs", "Live TV", "Appstore", "TV Settings", "Amazon Home", "About this TV"
    };
    private static final String[] FIRE_TV_SUBS = {
            "HDMI 1/2/3 · Composite", "Built-in tuner & guide", "Amazon apps & games",
            "Fire TV settings grid", "Switch back to Amazon home", "Device info & storage"
    };

    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private AuroraView aurora;
    private ImageView photoA;
    private ImageView photoB;
    private boolean showingB;
    private int photoPos = -1;

    // Online wallpaper queue: kept 3 deep so a transition never waits on the
    // network (fetching happens a batch at a time, off the UI thread).
    private final List<File> onlineQueue = new ArrayList<>();
    private final Object onlineLock = new Object();
    private boolean onlineFetching;
    private int wallpaperTick;

    // Frosted glass: one shared blurred backdrop, applied to every glass bar.
    private Bitmap blurBackdrop;
    private GlassDrawable dockGlassBg;
    private View dockGlassBar;
    private GlassDrawable clockGlassBg;
    private GlassDrawable pillsGlassBg;
    private View clockCapsule;
    private View pillsCapsule;
    private final List<GlassDrawable> dockRowGlass = new ArrayList<>();
    private boolean photoShown;
    /** Overscanned container the two photo views live in; D-pad LEFT/RIGHT
     *  shifts this layer for parallax depth (Ken Burns animates the inner
     *  ImageViews, so the two never fight over the same property). */
    private FrameLayout photoLayer;
    /** Soft accent light-leak wash rising from the dock edge over the
     *  current photo, tinted to the photo's palette (see PhotoGlowView). */
    private PhotoGlowView photoGlowView;
    /** While the startup splash covers the screen, dock cards are built
     *  hidden and their staggered entrance wave is replayed by
     *  runStartupCascade() so the animation is actually seen. */
    private boolean splashBlocking = true;
    private boolean dockEntrancePending;
    private float photoParallaxPx;
    private ValueAnimator photoParallaxAnim;

    private TextView greetingTv;
    private TextView clockTv;
    private TextView dateTv;
    private LinearLayout statusRow;
    private ImageView statusWifiIv;
    private ImageView statusBtIv;
    private ImageView statusDnsIv;
    private ImageView dockChevronIv;
    private final Map<String, Integer> iconTintCache = new HashMap<>();
    private HorizontalScrollView dockScroll;
    private LinearLayout dockRow;
    private LinearLayout dockRow1;
    private LinearLayout dockRow2;
    /** All dock rows (7 apps each, up to DOCK_MAX_ROWS); rows beyond the
     *  first start GONE and are revealed by D-pad Down expansion. */
    private final List<LinearLayout> dockRows = new ArrayList<>();
    private final List<View> dockCards = new ArrayList<>();
    /** True while more than the first dock row is visible (kept for the
     *  hint/context code; dockVisibleRows is the source of truth). */
    private boolean dockSecondRowOpen;
    private int dockVisibleRows = 1;
    private int dockTotalRows = 1;
    private static final int DOCK_FIRST_ROW_COUNT = 7;
    /** Dock rows of 7 apps each, expanded with D-pad Down up to 4 rows
     *  (28 dock apps); any remaining apps live in the All Apps drawer. */
    private static final int DOCK_MAX_ROWS = 4;
    private FrameLayout drawerPanel;
    private FrameLayout settingsPanel;
    private FrameLayout fireTvPanel;
    private GridView drawerGrid;
    private TextView drawerEmptyTv;
    private GridView fireTvGrid;
    private DrawerAdapter drawerAdapter;
    private FrameLayout contextPanel;
    private LinearLayout contextCol;
    private AppItem contextItem;

    // Remote button mapper panel (1x / 2x / 3x actions per remote button).
    private FrameLayout buttonPanel;
    private LinearLayout buttonCol;
    private int buttonView; // 0 buttons, 1 button detail, 2 action picker, 3 app picker
    private int buttonKey;
    private int buttonTap;
    private String pendingPanel;

    // Home-screen music player (Spotify controls + in-app preview search).
    private FrameLayout musicCard;
    /** Top bar row: clock | Spotify pill | corner toggles. */
    private LinearLayout topBarRow;
    private GlassDrawable musicGlassBg;
    private ImageView musicArtIv;
    private TextView musicTitleTv;
    private TextView musicArtistTv;
    private ImageView musicPlayIv;
    /** 0 = small pill, 1 = expanded detail card; animated on focus. */
    private float musicExpandT;
    private ValueAnimator musicExpandAnim;
    private TextView musicHintTv;
    private FrameLayout musicPanel;
    private LinearLayout musicResultsCol;
    private EditText musicSearchEdit;
    private TextView musicStatusTv;
    private final List<MusicSearch.Track> musicResults = new ArrayList<>();
    private final List<MusicSearch.Track> musicQueue = new ArrayList<>();
    private int musicIndex = -1;
    private MusicSearch.Track musicCurrent;
    private MediaPlayer musicPlayer;
    private boolean musicPreparing;
    private int musicSearchGen;
    private final Map<String, Bitmap> artCache = new HashMap<>();
    private Bitmap musicArtShown;
    private String musicArtUrlShown;
    private TextView spotifyRowValue;

    private TextView photoRowValue;
    private TextView labelsRowValue;
    private TextView particlesRowValue;
    private TextView soundsRowValue;
    private TextView clockRowValue;
    private TextView gradientRowValue;
    private TextView dockStyleRowValue;
    private TextView photoAutoRowValue;
    private TextView wallpaperSourceRowValue;
    private TextView wallpaperThemeRowValue;

    private GradientDrawable dockScrimGradient;
    private View hudDockWrap;
    private View hudButtons;
    private TextView hudHint;
    private TextView photoCaptionTv;
    private View settingsCol;
    private View fireTvCol;
    private Animator kenBurnsAnimator;
    private boolean hudHidden;
    private boolean startupPlayed;
    private boolean startupCascadeStarted;

    private FrameLayout rootLayout;
    private boolean launchInProgress;
    // Startup splash (cold launch only): black backdrop + LIQUID TV wordmark.
    private FrameLayout splashView;
    private TextView splashWord;
    private AnimatorSet breathingAnimator;
    private MediaPlayer startupPlayer;

    // Focus label shown above the icon-only top-right pills.
    private TextView pillFocusLabel;

    // Quick-settings chips in the Fire TV panel (Wi-Fi, BT, anims, DNS).
    private TextView[] qsStateTexts;
    private View dimView;
    private int lastClockMinute = -1;

    private SoundPool soundPool;
    private int tickSound;
    private int selectSound;
    private int backSound;
    private final Object soundLock = new Object();
    private long lastTickMs;
    private volatile boolean soundsReady;

    private final List<AppItem> allApps = new ArrayList<>();
    private final List<AppItem> dockApps = new ArrayList<>();
    private final List<AppItem> drawerApps = new ArrayList<>();
    private int appsLoadGen;
    private volatile boolean photoLoading;

    private static final class AppItem {
        String pkg;
        String label;
        Drawable art;
        boolean userApp;
    }

    private static final class Holder {
        ImageView image;
        TextView label;
        TextView badge;
    }

    private static final class FireTvHolder {
        TextView title;
        TextView sub;
    }

    // ------------------------------------------------------------------ setup

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Re-arm the Home redirect if Fire OS cleared it (update/reboot).
        A11yEnabler.ensureEnabled(this);
        // Let Spotify's media notification feed the home-screen player.
        NowPlayingService.ensureEnabled(this);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        rootLayout = root; // launch overlay mounts here (above every panel)

        aurora = new AuroraView(this);
        aurora.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (animationsOn()) {
            aurora.setAlpha(0f); // faded in by playStartupAnimation()
        }
        // Added above the photo views below, so motes overlay photos (backdrop auto-hides).

        // Parallax layer, overscanned 28dp per side so D-pad shifts never
        // expose the screen edge (photos clip to the layer, not the root).
        photoLayer = new FrameLayout(this);
        FrameLayout.LayoutParams layerLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        int over = dp(28);
        layerLp.setMargins(-over, -over, -over, -over);
        photoLayer.setLayoutParams(layerLp);
        photoA = makePhotoView();
        photoB = makePhotoView();
        photoLayer.addView(photoA);
        photoLayer.addView(photoB);
        photoA.setAlpha(0f);
        photoB.setAlpha(0f);
        root.addView(photoLayer);
        root.addView(aurora);
        // Accent light-leak over photos: a soft radial wash rising from the
        // dock edge, tinted to the current family photo (applyPhotoBitmap).
        // Above the photo/aurora, below the scrims and HUD.
        photoGlowView = new PhotoGlowView();
        photoGlowView.setAlpha(0f);
        FrameLayout.LayoutParams glowLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(440));
        glowLp.gravity = Gravity.BOTTOM;
        root.addView(photoGlowView, glowLp);

        dimView = new View(this);
        dimView.setBackgroundColor(Color.BLACK);
        dimView.setAlpha(0f);
        dimView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(dimView);

        // Cinematic top scrim: keeps the clock and pills readable on bright photos.
        View topScrim = new View(this);
        GradientDrawable topGradient = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xA6000000, 0x4D000000, 0x00000000});
        topScrim.setBackground(topGradient);
        FrameLayout.LayoutParams topScrimParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(260));
        topScrimParams.gravity = Gravity.TOP;
        root.addView(topScrim, topScrimParams);

        // Top bar: glass capsules left (clock) and right (quick pills).
        LinearLayout topBar = new LinearLayout(this);
        topBarRow = topBar;
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.TOP);
        FrameLayout.LayoutParams topParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        // Top margin clears TV overscan (FX Pro crops the top edge, which
        // was slicing the greeting/clock ascenders) while keeping the
        // clock block and corner pills close to the top edge.
        topParams.setMargins(dp(44), dp(26), dp(44), 0);
        root.addView(topBar, topParams);

        // Clock block, Apple-style (iOS lock screen / macOS): big light-weight
        // numerals with tight tracking, soft secondary date, status icons —
        // all sitting inside a frosted glass capsule.
        LinearLayout clockCol = new LinearLayout(this);
        clockCol.setOrientation(LinearLayout.VERTICAL);
        clockCol.setGravity(Gravity.CENTER_HORIZONTAL);
        // The wrap-content chain collapsed to 2 px on Fire OS when the
        // clock was first measured before updateClock() ran, which made the
        // numerals invisible. A fixed capsule width + full-width children
        // keeps the clock reliable across cold starts.
        clockCol.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        greetingTv = makeText(14, Color.argb(178, 255, 255, 255), false);
        greetingTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        clockTv = makeText(46, Color.WHITE, false);
        clockTv.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        clockTv.setLetterSpacing(-0.035f);
        clockTv.setShadowLayer(dp(4), 0, dp(1), 0x33000000);
        dateTv = makeText(14, Color.argb(190, 255, 255, 255), false);
        dateTv.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        // Font-padding headroom so glyph ascenders never clip at the top
        // of their bounds (seen intermittently on the FX Pro).
        greetingTv.setIncludeFontPadding(true);
        clockTv.setIncludeFontPadding(true);
        dateTv.setIncludeFontPadding(true);
        greetingTv.setPadding(0, dp(4), 0, 0);
        greetingTv.setLetterSpacing(0.005f);
        dateTv.setLetterSpacing(0.01f);
        prepareStartup(greetingTv, 0, -dp(14));
        prepareStartup(clockTv, 0, -dp(14));
        prepareStartup(dateTv, 0, -dp(14));
        clockTv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        clockTv.setGravity(Gravity.CENTER_HORIZONTAL);
        dateTv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dateTv.setGravity(Gravity.CENTER_HORIZONTAL);
        clockCol.addView(greetingTv);
        // Greeting title removed: clock numerals sit at the top directly.
        greetingTv.setVisibility(View.GONE);
        clockCol.addView(clockTv);
        clockCol.addView(dateTv);
        // Tiny low-opacity status indicators under the date (Wi-Fi /
        // Bluetooth connected / Private DNS hostname). Refreshed in
        // updateClock(); hidden icons take no space when off.
        statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_HORIZONTAL);
        statusWifiIv = makeStatusIcon(R.drawable.ic_wifi);
        statusBtIv = makeStatusIcon(R.drawable.ic_bluetooth);
        statusDnsIv = makeStatusIcon(R.drawable.ic_lock);
        statusRow.addView(statusWifiIv);
        statusRow.addView(statusBtIv);
        statusRow.addView(statusDnsIv);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = dp(7);
        clockCol.addView(statusRow, statusLp);
        prepareStartup(statusRow, 0, -dp(14));

        LinearLayout clockCapsule = new LinearLayout(this);
        clockCapsule.setOrientation(LinearLayout.VERTICAL);
        clockCapsule.setGravity(Gravity.CENTER_VERTICAL);
        clockGlassBg = new GlassDrawable(dp(26), 0x30FFFFFF, 0x70000000);
        clockCapsule.setBackground(clockGlassBg);
        clockCapsule.setPadding(dp(22), dp(14), dp(22), dp(15));
        clockCapsule.addView(clockCol);
        this.clockCapsule = clockCapsule;
        prepareStartup(clockCapsule, 0, -dp(14));
        LinearLayout.LayoutParams clockParams = new LinearLayout.LayoutParams(
                dp(192), ViewGroup.LayoutParams.WRAP_CONTENT);
        topBar.addView(clockCapsule, clockParams);
        // Spacer pushes the pill capsule to the right edge.
        topBar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.RIGHT);
        hudButtons = buttons;
        buttons.addView(makePill("Fire TV", R.drawable.ic_tv, new View.OnClickListener() {
            @Override public void onClick(View v) { openFireTv(); }
        }));
        buttons.addView(makePill("Settings", R.drawable.ic_gear, new View.OnClickListener() {
            @Override public void onClick(View v) { openSettings(); }
        }));
        buttons.addView(makePill("Original Settings", R.drawable.ic_sliders, new View.OnClickListener() {
            @Override public void onClick(View v) {
                hidePanels();
                openTvSettings();
            }
        }));
        for (int i = 0; i < buttons.getChildCount(); i++) {
            prepareStartup(buttons.getChildAt(i), dp(20), 0);
        }
        // Icon-only pills need a name: the label appears above the focused
        // pill (fade in/out) so the corner never reads as anonymous glyphs.
        pillFocusLabel = makeText(13, Color.WHITE, true);
        pillFocusLabel.setGravity(Gravity.END);
        pillFocusLabel.setAlpha(0f);
        pillFocusLabel.setPadding(dp(8), dp(3), dp(8), dp(3));
        pillFocusLabel.setShadowLayer(dp(6), 0, dp(2), 0xCC000000);
        LinearLayout pillsCapsule = new LinearLayout(this);
        pillsCapsule.setOrientation(LinearLayout.HORIZONTAL);
        pillsCapsule.setGravity(Gravity.CENTER_VERTICAL);
        pillsGlassBg = new GlassDrawable(dp(26), 0x30FFFFFF, 0x70000000);
        pillsCapsule.setBackground(pillsGlassBg);
        pillsCapsule.setPadding(dp(7), dp(5), dp(7), dp(5));
        pillsCapsule.addView(buttons);
        this.pillsCapsule = pillsCapsule;
        prepareStartup(pillsCapsule, dp(20), 0);
        // Overlay the focus caption UNDER the capsule instead of stacking
        // it above: that empty label row pushed the pill capsule ~24dp
        // lower than the clock block, so the corner icons never lined up
        // with the clock's top edge.
        FrameLayout buttonsWrap = new FrameLayout(this);
        buttonsWrap.setClipChildren(false);
        FrameLayout.LayoutParams capsuleLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        capsuleLp.gravity = Gravity.END | Gravity.TOP;
        buttonsWrap.addView(pillsCapsule, capsuleLp);
        FrameLayout.LayoutParams labelLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.gravity = Gravity.END | Gravity.TOP;
        buttonsWrap.addView(pillFocusLabel, labelLp);
        pillsCapsule.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                                                 int ol, int ot, int or, int ob) {
                pillFocusLabel.setTranslationY(pillsCapsule.getHeight() + dp(4));
            }
        });
        topBar.addView(buttonsWrap);

        // Bottom dock: floating frosted-glass shelf (blurred wallpaper, tint,
        // sheen, hairline edge) with the cards sitting on top of it.
        FrameLayout dockWrap = new FrameLayout(this);
        FrameLayout.LayoutParams dockParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(122));
        dockParams.gravity = Gravity.BOTTOM;
        dockParams.setMargins(0, 0, 0, dp(10));
        dockScrimGradient = new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0x8C000000, 0x00000000});
        dockWrap.setBackground(dockScrimGradient);
        dockWrap.setClipChildren(false);
        hudDockWrap = dockWrap;
        root.addView(dockWrap, dockParams);

        View dockGlassBar = new View(this);
        dockGlassBg = new GlassDrawable(dp(30), 0x18FFFFFF, 0x4D050812);
        dockGlassBar.setBackground(dockGlassBg);
        FrameLayout.LayoutParams dockGlassLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        dockGlassLp.setMargins(dp(36), dp(6), dp(36), dp(10));
        dockWrap.addView(dockGlassBar, dockGlassLp);
        this.dockGlassBar = dockGlassBar;

        hudHint = makeText(11, Color.parseColor("#8FA9C9"), false);
        hudHint.setText("Hold OK to pin  ·  MENU for Settings");
        FrameLayout.LayoutParams hintParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintParams.gravity = Gravity.BOTTOM | Gravity.LEFT;
        hintParams.setMargins(dp(56), 0, 0, dp(124));
        // Hint line removed ("Hold OK to pin · MENU for Settings").
        hudHint.setVisibility(View.GONE);
        prepareStartup(hudHint, 0, dp(10));
        root.addView(hudHint, hintParams);

        photoCaptionTv = makeText(13, Color.WHITE, false);
        photoCaptionTv.setPadding(dp(14), dp(6), dp(14), dp(6));
        photoCaptionTv.setBackground(labelBackground());
        FrameLayout.LayoutParams capParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        capParams.gravity = Gravity.BOTTOM | Gravity.LEFT;
        capParams.setMargins(dp(56), 0, 0, dp(150));
        photoCaptionTv.setLayoutParams(capParams);
        photoCaptionTv.setVisibility(View.GONE);
        root.addView(photoCaptionTv);

        dockScroll = new HorizontalScrollView(this);
        dockScroll.setHorizontalScrollBarEnabled(false);
        dockScroll.setClipChildren(false);
        dockRow = new LinearLayout(this);
        // Vertical stack of the two dock rows (row 1 = first 7 apps,
        // row 2 = the rest, expanded with D-pad Down).
        dockRow.setOrientation(LinearLayout.VERTICAL);
        // Cards sit on the bottom padding: dock is flush to the screen edge.
        dockRow.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        dockRow.setPadding(0, 0, 0, dp(9));
        dockRow.setClipChildren(false);
        dockRow.setClipToPadding(false);
        dockScroll.addView(dockRow, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams dockScrollLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        dockScrollLp.setMargins(dp(40), 0, dp(40), dp(10));
        dockWrap.addView(dockScroll, dockScrollLp);

        // Subtle expand hint at the dock's top edge: chevron-down when row 2
        // is collapsed ("more apps below"), rotating to chevron-up expanded.
        dockChevronIv = new ImageView(this);
        dockChevronIv.setImageResource(R.drawable.ic_chevron_down);
        dockChevronIv.setAlpha(0.6f);
        dockChevronIv.setVisibility(View.GONE);
        FrameLayout.LayoutParams chevLp = new FrameLayout.LayoutParams(dp(20), dp(14));
        chevLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        chevLp.topMargin = dp(2);
        dockWrap.addView(dockChevronIv, chevLp);

        // No overlay focus pill: each card's own selector + scale shows focus.

        buildMusicWidget(root);
        root.addView(buildDrawerPanel());
        root.addView(buildFireTvPanel());
        root.addView(buildSettingsPanel());
        root.addView(buildContextPanel());
        root.addView(buildButtonPanel());
        root.addView(buildMusicPanel());
        if (getIntent() != null) {
            pendingPanel = getIntent().getStringExtra(EXTRA_PANEL);
            getIntent().removeExtra(EXTRA_PANEL);
        }

        // Startup splash: solid black backdrop + wordmark, on top of
        // everything. playStartupAnimation() fades the wordmark in, then the
        // whole splash away, then runs the entrance cascade underneath.
        splashView = new FrameLayout(this);
        splashView.setBackgroundColor(Color.BLACK);
        splashWord = new TextView(this);
        splashWord.setText("LIQUID TV");
        splashWord.setTextColor(Color.WHITE);
        splashWord.setTextSize(44);
        splashWord.setLetterSpacing(0.24f);
        splashWord.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        splashWord.setGravity(Gravity.CENTER);
        splashWord.setShadowLayer(dp(26), 0, 0, 0x663399FF);
        splashView.addView(splashWord, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(splashView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
        applyParticlePref();
        applyGradientPref();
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

    /**
     * Top-right pill button: icon-only (the label is kept as the content
     * description for accessibility, and shown only if the icon fails to
     * load, so the button can never render as an empty target).
     */
    private TextView makePill(String label, int iconRes, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setContentDescription(label);
        tv.setTextSize(15);
        tv.setTextColor(Color.WHITE);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(6), dp(4), dp(6), dp(4));
        tv.setMinWidth(dp(38));
        tv.setMinHeight(dp(34));
        boolean iconShown = false;
        try {
            android.graphics.drawable.Drawable icon = getResources().getDrawable(iconRes, null);
            if (icon != null) {
                icon.setTint(Color.WHITE);
                // Fill the pill: draw the icon at 32dp instead of its 24dp
                // intrinsic size, so the glyph (which itself only spans
                // ~3..21 of the 24dp viewport) does not sit small in
                // a field of padding.
                int iconSize = dp(20);
                icon.setBounds(0, 0, iconSize, iconSize);
                tv.setCompoundDrawables(icon, null, null, null);
                iconShown = true;
            }
        } catch (Exception ignored) {
        }
        if (!iconShown) {
            tv.setText(label);
        }
        tv.setFocusable(true);
        tv.setBackground(pillSelector());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(4), 0, dp(4), 0);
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
                showPillFocusLabel(label, hasFocus);
                v.animate().scaleX(hasFocus ? 1.06f : 1f)
                        .scaleY(hasFocus ? 1.06f : 1f).setDuration(160)
                        .setInterpolator(new OvershootInterpolator(1.1f)).start();
            }
        });
        return tv;
    }

    /**
     * Shows the pill's name above the corner while it has focus. The tag
     * carries the owning pill's label, so when focus moves from one pill to
     * another the new label is set first and the old pill's blur (which runs
     * afterwards in some orders) cannot clear it.
     */
    private void showPillFocusLabel(String label, boolean hasFocus) {
        if (pillFocusLabel == null) {
            return;
        }
        if (hasFocus) {
            pillFocusLabel.setText(label);
            pillFocusLabel.setTag(label);
            pillFocusLabel.animate().cancel();
            pillFocusLabel.setAlpha(0f);
            pillFocusLabel.animate().alpha(1f).setDuration(animMs(160)).start();
        } else if (label.equals(pillFocusLabel.getTag())) {
            pillFocusLabel.animate().alpha(0f).setDuration(animMs(200)).start();
        }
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
        s.addState(new int[]{android.R.attr.state_focused}, focusedCardDrawable());
        s.addState(new int[]{android.R.attr.state_pressed}, focusedCardDrawable());
        s.addState(new int[]{},
                rounded(Color.parseColor("#C20F2033"), Color.parseColor("#33000000"), 1, 20));
        return s;
    }

    private Drawable focusedCardDrawable() {
        GradientDrawable glow = rounded(0x00000000, Color.parseColor("#4D66B3FF"), 6, 26);
        GradientDrawable face = rounded(Color.parseColor("#E61B3A5F"), Color.parseColor("#8FC1FF"), 3, 20);
        LayerDrawable layer = new LayerDrawable(new Drawable[]{glow, face});
        layer.setLayerInset(0, -dp(6), -dp(6), -dp(6), -dp(6));
        layer.setLayerInset(1, 0, 0, 0, 0);
        return layer;
    }

    private StateListDrawable pillSelector() {
        GradientDrawable focusFace = rounded(0x33FFFFFF, Color.parseColor("#D9FFFFFF"), 1, 24);
        GradientDrawable focusBase = rounded(Color.parseColor("#CC0A1826"), 0x00000000, 0, 24);
        LayerDrawable focused = new LayerDrawable(new Drawable[]{focusBase, focusFace});
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, focused);
        s.addState(new int[]{},
                rounded(Color.parseColor("#B30A1826"), Color.parseColor("#26FFFFFF"), 1, 24));
        return s;
    }

    private GradientDrawable panelDrawable() {
        return rounded(Color.parseColor("#FA0C1B31"), Color.parseColor("#264D7C"), 1, 24);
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
        // USAGE_MEDIA: follows the same volume the remote controls for TV apps.
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        // Four streams let a quick tick ring out under the confirm/back cue.
        soundPool = new SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(attrs)
                .build();
        tickSound = soundPool.load(this, R.raw.ps5_tick, 1);
        selectSound = soundPool.load(this, R.raw.ps5_select, 1);
        backSound = soundPool.load(this, R.raw.ps5_back, 1);
    }

    private void playSound(int soundId, float volume) {
        if (soundId == 0 || !soundOn() || !soundsReady) {
            return;
        }
        synchronized (soundLock) {
            if (soundPool == null) {
                return;
            }
            try {
                soundPool.play(soundId, volume, volume, 1, 0, 1f);
            } catch (Exception ignored) {
            }
        }
    }

    private void playTick() {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastTickMs < 45) {
            return;
        }
        lastTickMs = now;
        playSound(tickSound, 0.55f);
    }

    private void playSelect() { playSound(selectSound, 0.70f); }
    private void playBack() { playSound(backSound, 0.55f); }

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
                item.userApp = (ai.flags & ApplicationInfo.FLAG_SYSTEM) == 0;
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
        // User-installed apps first so they are actually visible in the
        // drawer/dock on Fire OS sets with 100+ preinstalled apps.
        for (AppItem item : outAll) {
            if (item.userApp && !hidden.contains(item.pkg)) {
                outDrawer.add(item);
            }
        }
        for (AppItem item : outAll) {
            if (!item.userApp && !hidden.contains(item.pkg)) {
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
        // App selector shelf: pinned apps first, then every remaining installed
        // app, so the row always overflows and scrolls instead of stopping at
        // the handful of pins that happen to fit on screen.
        Set<String> onShelf = new HashSet<>();
        for (AppItem item : dockApps) {
            onShelf.add(item.pkg);
        }
        for (AppItem item : drawerApps) {
            if (item != null && !hidden.contains(item.pkg) && onShelf.add(item.pkg)) {
                dockApps.add(item);
            }
        }
    }

    private void togglePin(final AppItem item) {
        playSelect();
        List<String> pins = pinnedOrder();
        if (pins.contains(item.pkg)) {
            pins.remove(item.pkg);
            toast("Unpinned " + item.label + " (still in the app row)");
        } else {
            pins.add(0, item.pkg);
            toast("Pinned " + item.label + " to the front");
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

    /** Dock design: 0 = PS5 strip (default), 1 = macOS glass dock. */
    private int dockStyle() {
        return prefs != null ? prefs.getInt(KEY_DOCK_STYLE, 0) : 0;
    }

    private int dockCollapsedDp() {
        return dockHeightForRows(1);
    }

    private int dockExpandedDp() {
        return dockHeightForRows(2);
    }

    /** Dock wrap height for a given number of visible rows. macOS bars
     *  are taller/wider so magnified icons (1.5x of 64dp = 96dp tall,
     *  neighbours shifted aside) fit and display fully inside the glass
     *  instead of spilling over its border. */
    private int dockHeightForRows(int visibleRows) {
        int rows = Math.max(1, visibleRows);
        return dockStyle() == 1
                ? 142 + (rows - 1) * 122
                : 128 + (rows - 1) * 64;
    }

    private GradientDrawable dockBarBackground() {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(24));
        g.setColor(Color.argb(115, 16, 20, 28));
        // macOS glass edge: a clear light border around the bar.
        g.setStroke(dp(2), Color.argb(120, 255, 255, 255));
        return g;
    }

    /** Uniform rounded glass tile behind each dock icon. */
    private GradientDrawable dockTileBackground() {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(14));
        g.setColor(Color.argb(28, 8, 12, 20));
        g.setStroke(dp(1), Color.argb(46, 255, 255, 255));
        return g;
    }

    /** Subtle rounded tile border behind each mac-dock icon. */
    private GradientDrawable macIconTileBackground() {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(14));
        g.setColor(Color.argb(20, 255, 255, 255));
        g.setStroke(dp(1), Color.argb(60, 255, 255, 255));
        return g;
    }

    /** One dock card's entrance: fade + rise with a per-index stagger. */
    private void playDockCardEntrance(final View card, int idx, long baseDelay) {
        card.animate().cancel();
        card.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        card.animate().alpha(1f).translationY(0f)
                .setStartDelay(animationsOn() ? baseDelay + idx * 35L : 0)
                .setDuration(animMs(260))
                .setInterpolator(new DecelerateInterpolator())
                .setListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator animation) {
                        card.setLayerType(View.LAYER_TYPE_NONE, null);
                    }
                    @Override public void onAnimationCancel(Animator animation) {
                        card.setLayerType(View.LAYER_TYPE_NONE, null);
                    }
                }).start();
    }

    private void buildDock() {
        dockRow.removeAllViews();
        dockCards.clear();
        dockRows.clear();
        dockRowGlass.clear();
        // Start collapsed (first row only); D-pad Down expands the next
        // row of 7 (up to DOCK_MAX_ROWS rows).
        dockSecondRowOpen = false;
        dockVisibleRows = 1;
        if (hudDockWrap != null) {
            FrameLayout.LayoutParams wrapLp =
                    (FrameLayout.LayoutParams) hudDockWrap.getLayoutParams();
            if (wrapLp != null) {
                wrapLp.height = dp(dockCollapsedDp());
                hudDockWrap.setLayoutParams(wrapLp);
            }
        }
        if (hudHint != null) {
            hudHint.setAlpha(1f);
        }
        if (dockChevronIv != null) {
            dockChevronIv.setRotation(0f);
            dockChevronIv.setVisibility(dockApps.size() > DOCK_FIRST_ROW_COUNT
                    ? View.VISIBLE : View.GONE);
        }
        int totalCards = Math.min(dockApps.size(),
                DOCK_FIRST_ROW_COUNT * DOCK_MAX_ROWS);
        dockTotalRows = Math.max(1, (totalCards + DOCK_FIRST_ROW_COUNT - 1)
                / DOCK_FIRST_ROW_COUNT);
        final boolean mac = dockStyle() == 1;
        // macOS mode gives every row its own frosted bar, so the shelf that
        // spans the whole dock area would double the glass — hide it there.
        if (dockGlassBar != null) {
            dockGlassBar.setVisibility(mac ? View.GONE : View.VISIBLE);
        }
        if (mac) {
            // macOS dock: one centered glass bar per row (fill the viewport
            // width so the bars center; scroll when a bar overflows).
            dockScroll.setFillViewport(true);
            dockRow.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            dockRow.setPadding(0, 0, 0, dp(14));
        } else {
            dockScroll.setFillViewport(true);
            dockRow.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            dockRow.setPadding(0, 0, 0, dp(9));
        }
        for (int r = 0; r < dockTotalRows; r++) {
            LinearLayout rowView = makeDockRow();
            if (r > 0) {
                rowView.setVisibility(View.GONE);
            }
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            if (r > 0) {
                rowLp.topMargin = dp(8);
            }
            dockRow.addView(rowView, rowLp);
            dockRows.add(rowView);
            if (mac) {
                GlassDrawable rowGlass = new GlassDrawable(dp(24), 0x2EFFFFFF, 0x4D000000);
                rowGlass.setBackdrop(blurBackdrop);
                dockRowGlass.add(rowGlass);
                rowView.setBackground(rowGlass);
                // Wide side padding contains neighbour displacement at
                // the bar ends; 38dp top padding holds the focused
                // icon's 1.5x growth (32dp above its layout top) inside
                // the glass.
                rowView.setPadding(dp(28), dp(38), dp(28), dp(10));
            } else {
                rowView.setBackground(null);
                rowView.setPadding(0, 0, 0, 0);
            }
        }
        dockRow1 = dockRows.get(0);
        dockRow2 = dockRows.size() > 1 ? dockRows.get(1) : null;
        boolean labelsAlways = prefs.getInt(KEY_LABELS, 1) == 0;
        int dockCardCount = totalCards;
        for (int idx = 0; idx < dockCardCount; idx++) {
            final AppItem item = dockApps.get(idx);
            FrameLayout card = new FrameLayout(this);
            // PS5: wide 112x63 banner cards. macOS: upright 64x64 icons.
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    mac ? dp(64) : dp(108), mac ? dp(64) : dp(78));
            lp.setMargins(mac ? dp(5) : dp(6), 0, mac ? dp(5) : dp(6), 0);
            card.setLayoutParams(lp);
            if (mac) {
                card.setClipChildren(false); // tooltip label floats above
            }
            // Both styles sit on the same subtle rounded tile so every
            // icon is framed identically along the row.
            card.setBackground(dockTileBackground());
            card.setElevation(dp(2));
            try {
                card.setOutlineSpotShadowColor(Color.parseColor("#66B3FF"));
            } catch (Exception ignored) {
            }
            card.setFocusable(true);
            card.setTag(item.pkg);

            ensureArt(item);
            ImageView art = new ImageView(this);
            // Always use the square launcher glyph, fitted whole: banners
            // crop differently per app (and are often low-res), which made
            // the row look ragged. Square glyphs at one size line up.
            art.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if (mac) {
                art.setPadding(dp(3), dp(3), dp(3), dp(3));
            } else {
                // Thin side margins and a short caption strip: the glyph
                // fills the tile instead of floating small in the middle.
                art.setPadding(dp(9), dp(4), dp(9), dp(22));
            }
            Drawable dockArt = item.art;
            try {
                Drawable squareIcon = getPackageManager()
                        .getApplicationIcon(item.pkg);
                if (squareIcon != null) {
                    dockArt = squareIcon;
                }
            } catch (Exception ignored) {
            }
            if (dockArt != null) {
                art.setImageDrawable(dockArt);
            }
            card.addView(art, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            final TextView label = makeText(mac ? 11 : 9, Color.WHITE, true);
            label.setText(item.label);
            label.setGravity(Gravity.CENTER_HORIZONTAL);
            label.setMaxLines(1);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            FrameLayout.LayoutParams labelParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (mac) {
                // macOS tooltip: label floats above the icon.
                labelParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                labelParams.setMargins(0, -dp(24), 0, 0);
            } else {
                labelParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                labelParams.setMargins(dp(7), 0, dp(7), dp(6));
            }
            label.setLayoutParams(labelParams);
            label.setVisibility(labelsAlways ? View.VISIBLE : View.INVISIBLE);
            label.setBackground(labelsAlways ? labelBackground() : null);
            card.addView(label);

            final SheenView sheen = new SheenView(this);
            sheen.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            sheen.setVisibility(View.INVISIBLE);
            card.addView(sheen);

            // Focus-rim overlay drawn ON TOP of the icon (a card background
            // stroke is hidden under opaque square icons — top edge lost).
            FocusRimView focusRim = new FocusRimView(this);
            focusRim.setTag("focusRim");
            focusRim.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            card.addView(focusRim);

            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { launchApp(item, v); }
            });
            card.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    openContextMenu(item);
                    return true;
                }
            });
            card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean hasFocus) {
                    final boolean macDock = dockStyle() == 1;
                    if (hasFocus) {
                        playTick();
                        if (animationsOn()) {
                            sheen.startSweep();
                        }
                        if (aurora != null) {
                            aurora.boostVelocity();
                        }
                        setCardFocusTint(v, item);
                        if (aurora != null) {
                            // PS5 dynamic backdrop: crossfade the whole
                            // aurora gradient toward this app's colour.
                            aurora.setAccentColor(sampleIconTint(item));
                        }
                        // Depth: neighbours shrink slightly, everything else
                        // dims, so the focused app clearly sits in front.
                        // macOS: cosine-bell magnification steps (focused
                        // 1.5x, then 1.32/1.14/1.05) growing from the dock
                        // baseline, with neighbours shifting aside so the
                        // grown icons do not overlap. Same row only — the
                        // second row is a separate bar.
                        int focusedIdx = dockCards.indexOf(v);
                        ViewGroup focusedParent = v.getParent() instanceof ViewGroup
                                ? (ViewGroup) v.getParent() : null;
                        int focusedRowIdx = focusedParent != null
                                ? focusedParent.indexOfChild(v) : focusedIdx;
                        for (int i = 0; i < dockCards.size(); i++) {
                            if (i == focusedIdx) {
                                continue;
                            }
                            View other = dockCards.get(i);
                            int dist = Math.abs(i - focusedIdx);
                            float s;
                            float shiftX = 0f;
                            float otherAlpha;
                            if (macDock) {
                                boolean sameRow = focusedParent != null
                                        && other.getParent() == focusedParent;
                                int otherRowIdx = sameRow
                                        ? focusedParent.indexOfChild(other) : -1;
                                int rowDist = sameRow
                                        ? Math.abs(otherRowIdx - focusedRowIdx)
                                        : Integer.MAX_VALUE;
                                s = rowDist == 1 ? 1.32f
                                        : rowDist == 2 ? 1.14f
                                        : rowDist == 3 ? 1.05f : 1f;
                                int shiftDp = rowDist == 1 ? 13
                                        : rowDist == 2 ? 20
                                        : rowDist == 3 ? 23
                                        : rowDist == Integer.MAX_VALUE ? 0 : 24;
                                float dir = otherRowIdx > focusedRowIdx ? 1f : -1f;
                                shiftX = dir * dp(shiftDp);
                                otherAlpha = rowDist <= 3 ? 1f : 0.92f;
                                other.setPivotX(other.getWidth() / 2f);
                                other.setPivotY(other.getHeight());
                            } else {
                                // PS5 strip: no scale drift, so every card
                                // stays on the same baseline and size.
                                s = 1f;
                                otherAlpha = dist <= 2 ? 0.94f : 0.88f;
                            }
                            other.animate().scaleX(s).scaleY(s)
                                    .translationX(shiftX)
                                    .translationY(0f)
                                    .alpha(otherAlpha)
                                    .setDuration(animMs(240))
                                    .setInterpolator(new OvershootInterpolator(1.2f)).start();
                            other.setElevation(dp(2));
                        }
                        // Wallpaper (aurora gradient or family photo) always
                        // stays behind the dock — no full-screen app artwork.
                        // No overlay pill: the card's own selector + scale shows focus.
                    }
                    if (!hasFocus) {
                        clearCardFocusTint(v);
                    }
                    v.setElevation(hasFocus ? dp(22) : dp(2));
                    if (macDock) {
                        // macOS magnification grows upward from the dock
                        // baseline (pivot at the card's bottom edge).
                        v.setPivotX(v.getWidth() / 2f);
                        v.setPivotY(v.getHeight());
                    }
                    v.setLayerType(View.LAYER_TYPE_HARDWARE, null);
                    float focusedScale = macDock ? 1.5f : 1f;
                    v.animate().scaleX(hasFocus ? focusedScale : 1f)
                            .scaleY(hasFocus ? focusedScale : 1f)
                            .translationX(0f)
                            .translationY(0f)
                            .alpha(hasFocus ? 1f : (macDock ? 0.92f : 0.94f))
                            .setDuration(animMs(240))
                            .setInterpolator(new OvershootInterpolator(1.4f))
                            .setListener(new AnimatorListenerAdapter() {
                                @Override public void onAnimationEnd(Animator animation) {
                                    v.setLayerType(View.LAYER_TYPE_NONE, null);
                                }
                                @Override public void onAnimationCancel(Animator animation) {
                                    v.setLayerType(View.LAYER_TYPE_NONE, null);
                                }
                            }).start();
                    int mode = prefs.getInt(KEY_LABELS, 1);
                    label.setVisibility((mode == 0 || (mode == 1 && hasFocus))
                            ? View.VISIBLE : View.INVISIBLE);
                    label.setBackground(label.getVisibility() == View.VISIBLE ? labelBackground() : null);
                    if (macDock) {
                        // Tooltip stays constant-size under magnification.
                        float labelScale = hasFocus ? (1f / 1.5f) : 1f;
                        label.animate().scaleX(labelScale).scaleY(labelScale)
                                .setDuration(animMs(240)).start();
                    }
                    if (hasFocus) {
                        // Smooth horizontal travel to the focused card (was a cut).
                        // Card sits in row 1/2 inside dockRow: sum the lefts up
                        // the chain to get its X in the scroll content.
                        int absLeft = 0;
                        View cursor = v;
                        while (cursor != null && cursor != dockRow) {
                            absLeft += cursor.getLeft();
                            ViewParent parent = cursor.getParent();
                            cursor = parent instanceof View ? (View) parent : null;
                        }
                        if (macDock) {
                            // macOS bars are centered and only scroll when
                            // they overflow the viewport (row 2 with many
                            // apps); row 1 unexpanded always fits: stay 0.
                            // When scrolling, centre the focused card so
                            // it (and its row) stays in view.
                            int maxScroll = Math.max(0, dockRow.getWidth()
                                    - dockScroll.getWidth());
                            int target = Math.min(Math.max(0,
                                    absLeft + v.getWidth() / 2
                                            - dockScroll.getWidth() / 2),
                                    maxScroll);
                            dockScroll.smoothScrollTo(target, 0);
                        } else {
                            dockScroll.smoothScrollTo(
                                    Math.max(0, absLeft - dp(48)), 0);
                        }
                    }
                }
            });
            dockRows.get(idx / DOCK_FIRST_ROW_COUNT).addView(card);
            dockCards.add(card);

            // Staggered launch wave: cards cascade up into place. While the
            // startup splash covers the screen the wave is deferred (cards
            // stay hidden) and replayed by runStartupCascade(), so the
            // entrance is actually seen instead of playing behind the splash.
            card.setAlpha(0f);
            card.setTranslationY(dp(16));
            if (splashBlocking) {
                dockEntrancePending = true;
            } else {
                playDockCardEntrance(card, idx, 0L);
            }
        }
    }

    /** PS5-style focus tint: sample the focused icon's dominant (saturation-
     *  weighted) colour once per app, then rim the card with a soft stroke
     *  in that colour and tint its elevation shadow to match. Cached. */
    private int sampleIconTint(AppItem item) {
        Integer cached = iconTintCache.get(item.pkg);
        if (cached != null) {
            return cached;
        }
        int color = Color.parseColor("#66B3FF");
        try {
            ensureArt(item);
            Drawable src = item.art;
            // Sample on a copy: setBounds on the shared art drawable leaves
            // it at 32x32, which collapses CENTER_CROP rendering for
            // drawables without an intrinsic size (tiny speck icons).
            Drawable d = src;
            try {
                if (src != null && src.getConstantState() != null) {
                    d = src.getConstantState().newDrawable().mutate();
                }
            } catch (Exception ignored) {
                d = src;
            }
            if (d != null) {
                int size = 32;
                Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bmp);
                d.setBounds(0, 0, size, size);
                d.draw(canvas);
                long rSum = 0;
                long gSum = 0;
                long bSum = 0;
                double wSum = 0;
                float[] hsv = new float[3];
                for (int y = 0; y < size; y++) {
                    for (int x = 0; x < size; x++) {
                        int px = bmp.getPixel(x, y);
                        if (Color.alpha(px) < 128) {
                            continue;
                        }
                        Color.colorToHSV(px, hsv);
                        double w = 0.25 + hsv[1] * 1.75;
                        rSum += Color.red(px) * w;
                        gSum += Color.green(px) * w;
                        bSum += Color.blue(px) * w;
                        wSum += w;
                    }
                }
                bmp.recycle();
                if (wSum > 0) {
                    int avg = Color.rgb((int) (rSum / wSum), (int) (gSum / wSum),
                            (int) (bSum / wSum));
                    Color.colorToHSV(avg, hsv);
                    hsv[1] = Math.max(0.5f, Math.min(hsv[1] * 1.15f, 0.95f));
                    hsv[2] = Math.max(0.55f, Math.min(hsv[2], 0.95f));
                    color = Color.HSVToColor(hsv);
                }
            }
        } catch (Exception ignored) {
        }
        iconTintCache.put(item.pkg, color);
        return color;
    }

    private FocusRimView findFocusRim(View card) {
        if (card instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) card;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (group.getChildAt(i) instanceof FocusRimView) {
                    return (FocusRimView) group.getChildAt(i);
                }
            }
        }
        return null;
    }

    private void clearCardFocusTint(View card) {
        FocusRimView rim = findFocusRim(card);
        if (rim != null) {
            rim.clearRim();
        } else {
            card.setBackground(null);
        }
    }

    /** Rims the focused card with a tinted stroke that hugs the icon's
     *  actual fitted rect (FIT_CENTER letterboxing included), not the
     *  whole card bounds — square icons in wide cards would otherwise
     *  show a wide overflowing U-shaped outline. Drawn by an overlay view
     *  on top of the icon so all four edges render (a background stroke
     *  loses its top edge under opaque square icons). */
    private void setCardFocusTint(View card, AppItem item) {
        int tint = sampleIconTint(item);
        float il = dp(4);
        float it = dp(4);
        float ir = dp(4);
        float ib = dp(4);
        try {
            ImageView art = null;
            if (card instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) card;
                for (int i = 0; i < group.getChildCount(); i++) {
                    if (group.getChildAt(i) instanceof ImageView) {
                        art = (ImageView) group.getChildAt(i);
                        break;
                    }
                }
            }
            Drawable d = art != null ? art.getDrawable() : null;
            int cw = card.getWidth();
            int ch = card.getHeight();
            if (art != null && d != null && cw > 0 && ch > 0
                    && d.getIntrinsicWidth() > 0 && d.getIntrinsicHeight() > 0) {
                int availW = Math.max(1, cw - art.getPaddingLeft()
                        - art.getPaddingRight());
                int availH = Math.max(1, ch - art.getPaddingTop()
                        - art.getPaddingBottom());
                if (art.getScaleType() == ImageView.ScaleType.CENTER_CROP) {
                    // Icon fills the padded box (cropped overflow): rim
                    // insets are just the padding on each side.
                    il = art.getPaddingLeft();
                    it = art.getPaddingTop();
                    ir = art.getPaddingRight();
                    ib = art.getPaddingBottom();
                } else {
                    float scale = Math.min(availW / (float) d.getIntrinsicWidth(),
                            availH / (float) d.getIntrinsicHeight());
                    int drawnW = Math.round(d.getIntrinsicWidth() * scale);
                    int drawnH = Math.round(d.getIntrinsicHeight() * scale);
                    il = art.getPaddingLeft() + (availW - drawnW) / 2f;
                    it = art.getPaddingTop() + (availH - drawnH) / 2f;
                    ir = Math.max(0, cw - il - drawnW);
                    ib = Math.max(0, ch - it - drawnH);
                }
            }
        } catch (Exception ignored) {
        }
        FocusRimView rim = findFocusRim(card);
        if (rim != null) {
            rim.setRim(tint, il, it, ir, ib);
        } else {
            GradientDrawable stroke = new GradientDrawable();
            stroke.setShape(GradientDrawable.RECTANGLE);
            stroke.setCornerRadius(dp(10));
            stroke.setColor(Color.TRANSPARENT);
            stroke.setStroke(dp(2), Color.argb(230, Color.red(tint),
                    Color.green(tint), Color.blue(tint)));
            card.setBackground(new InsetDrawable(stroke,
                    (int) il, (int) it, (int) ir, (int) ib));
        }
        try {
            card.setOutlineSpotShadowColor(Color.argb(200, Color.red(tint),
                    Color.green(tint), Color.blue(tint)));
        } catch (Exception ignored) {
        }
    }

    private int animMs(int ms) {
        return animationsOn() ? ms : 0;
    }

    private void focusFirstDockCard() {
        dockRow.post(new Runnable() {
            @Override public void run() {
                if (!dockCards.isEmpty()) {
                    dockCards.get(0).requestFocus();
                }
            }
        });
    }

    private LinearLayout makeDockRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // Focused cards scale 1.15x + lift above the row's layout bounds;
        // clipping would cut their top edge (rim top segment included).
        row.setClipChildren(false);
        row.setClipToPadding(false);
        return row;
    }

    /**
     * D-pad Down moves to the next dock row of 7, expanding it first when
     * it is the next hidden row (up to DOCK_MAX_ROWS rows); D-pad Up moves
     * back up and collapses the last row when leaving it. Returns true
     * when the key was consumed by dock navigation.
     */
    private boolean handleDockVerticalKey(int keyCode) {
        View focused = getCurrentFocus();
        int idx = focused != null ? dockCards.indexOf(focused) : -1;
        if (idx < 0) {
            return false;
        }
        int row = idx / DOCK_FIRST_ROW_COUNT;
        int col = idx % DOCK_FIRST_ROW_COUNT;
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            int targetRow = row + 1;
            if (targetRow >= dockTotalRows) {
                return true; // last row: stay put
            }
            if (targetRow >= dockVisibleRows) {
                playSelect();
                setDockVisibleRows(targetRow + 1);
            }
            int targetIdx = Math.min(targetRow * DOCK_FIRST_ROW_COUNT + col,
                    dockCards.size() - 1);
            // Clamp to the last card of the target row (short last row).
            int rowEnd = Math.min((targetRow + 1) * DOCK_FIRST_ROW_COUNT,
                    dockCards.size()) - 1;
            targetIdx = Math.min(targetIdx, rowEnd);
            final View target = dockCards.get(targetIdx);
            target.post(new Runnable() {
                @Override public void run() {
                    target.requestFocus();
                }
            });
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
            if (row == 0) {
                return false; // row 1: let default focus search happen
            }
            int targetRow = row - 1;
            int targetIdx = Math.min(targetRow * DOCK_FIRST_ROW_COUNT + col,
                    dockCards.size() - 1);
            int rowEnd = Math.min((targetRow + 1) * DOCK_FIRST_ROW_COUNT,
                    dockCards.size()) - 1;
            targetIdx = Math.min(targetIdx, rowEnd);
            dockCards.get(targetIdx).requestFocus();
            if (row == dockVisibleRows - 1 && dockVisibleRows > 1) {
                setDockVisibleRows(dockVisibleRows - 1);
            }
            return true;
        }
        return false;
    }

    /** Legacy two-row wrapper: true expands to the second row. */
    private void setSecondRowOpen(final boolean open) {
        setDockVisibleRows(open ? 2 : 1);
    }

    /** Shows/hides dock rows: the dock wrap grows upward from the bottom
     *  edge and the newly revealed row fades/slides in (or the last row
     *  fades out when collapsing). The hint fades out while expanded
     *  (it would sit on row 1). */
    private void setDockVisibleRows(final int rows) {
        final int targetRows = Math.max(1, Math.min(rows, dockTotalRows));
        final int oldRows = dockVisibleRows;
        dockVisibleRows = targetRows;
        dockSecondRowOpen = targetRows > 1;
        if (dockRows.isEmpty() || hudDockWrap == null) {
            return;
        }
        if (hudHint != null) {
            hudHint.animate().alpha(dockSecondRowOpen ? 0f : 1f)
                    .setDuration(animMs(200)).start();
        }
        if (dockChevronIv != null) {
            dockChevronIv.animate()
                    .rotation(targetRows >= dockTotalRows ? 180f : 0f)
                    .setDuration(animMs(220)).start();
        }
        FrameLayout.LayoutParams wrapLp =
                (FrameLayout.LayoutParams) hudDockWrap.getLayoutParams();
        if (wrapLp == null) {
            return;
        }
        final int fromH = wrapLp.height;
        final int toH = dp(dockHeightForRows(targetRows));
        if (!animationsOn()) {
            wrapLp.height = toH;
            hudDockWrap.setLayoutParams(wrapLp);
            for (int i = 0; i < dockRows.size(); i++) {
                LinearLayout rowView = dockRows.get(i);
                rowView.setVisibility(i < targetRows ? View.VISIBLE : View.GONE);
                rowView.setAlpha(1f);
                rowView.setTranslationY(0f);
            }
            return;
        }
        if (targetRows > oldRows) {
            final LinearLayout shown = dockRows.get(targetRows - 1);
            shown.setVisibility(View.VISIBLE);
            shown.setAlpha(0f);
            shown.setTranslationY(dp(12));
            shown.animate().alpha(1f).translationY(0f)
                    .setDuration(animMs(220))
                    .setInterpolator(new DecelerateInterpolator()).start();
        } else if (targetRows < oldRows) {
            for (int i = targetRows; i < dockRows.size(); i++) {
                final LinearLayout hidden = dockRows.get(i);
                if (i == targetRows) {
                    hidden.animate().alpha(0f)
                            .setDuration(animMs(160))
                            .setInterpolator(new DecelerateInterpolator())
                            .setListener(new AnimatorListenerAdapter() {
                                @Override public void onAnimationEnd(Animator animation) {
                                    if (dockRows.indexOf(hidden) >= dockVisibleRows) {
                                        hidden.setVisibility(View.GONE);
                                    }
                                }
                            }).start();
                } else {
                    hidden.setVisibility(View.GONE);
                }
            }
        }
        ValueAnimator heightAnim = ValueAnimator.ofInt(fromH, toH);
        heightAnim.setDuration(animMs(220));
        heightAnim.setInterpolator(new DecelerateInterpolator());
        final FrameLayout wrapRef = (FrameLayout) hudDockWrap;
        heightAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator animator) {
                FrameLayout.LayoutParams lp =
                        (FrameLayout.LayoutParams) wrapRef.getLayoutParams();
                if (lp != null) {
                    lp.height = (Integer) animator.getAnimatedValue();
                    wrapRef.setLayoutParams(lp);
                }
            }
        });
        heightAnim.start();
    }

    private void launchApp(final AppItem item) {
        launchApp(item, null);
    }

    private void launchApp(final AppItem item, final View sourceView) {
        PackageManager pm = getPackageManager();
        final Intent intent = pm.getLeanbackLaunchIntentForPackage(item.pkg) != null
                ? pm.getLeanbackLaunchIntentForPackage(item.pkg)
                : pm.getLaunchIntentForPackage(item.pkg);
        if (intent == null) {
            toast(item.label + " cannot be opened");
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        playSelect();
        pauseRedirectFor(item.pkg);
        if ("com.amazon.venezia".equals(item.pkg)) {
            // Appstore's trampoline first tries NAVIGATE_TO_GAMES, which the
            // current Fire OS home UI ignores (lands on Home tab). Send the
            // trampoline's fallback directly: HOME + navigate_node=l_apps
            // opens the Apps/For You page where the store lives.
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            home.putExtra("navigate_node", "l_apps");
            home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            try {
                startActivity(home);
            } catch (Exception e) {
                toast("Could not open " + item.label);
            }
            return;
        }
        final View card = sourceView != null ? sourceView
                : (dockRow != null ? dockRow.findViewWithTag(item.pkg) : null);
        if (animationsOn() && card != null) {
            if (launchInProgress) {
                return; // a cinematic launch is already flying; ignore repeats
            }
            launchInProgress = true;
            // Cinematic launch: a ghost of the app icon flies from its card
            // to the centre of the screen in 3D (perspective tilt + motion-
            // blur echoes), passes through a light burst + radial glow, then
            // expands past the screen edges while the HUD fades — and only
            // then does the real Android launch happen (native startActivity).
            playCinematicLaunch(card, new Runnable() {
                @Override public void run() {
                    hidePanels();
                    try {
                        startActivity(intent);
                    } catch (Exception e) {
                        toast("Could not open " + item.label);
                        fadeHud(1f); // launch failed: bring the HUD back
                    }
                }
            });
            return;
        }
        try {
            startActivity(intent);
        } catch (Exception e) {
            toast("Could not open " + item.label);
        }
    }

    /**
     * Full-screen launch choreography (see launchApp). The source card is
     * hidden the instant the ghost covers it (pixel-identical position, so
     * no visible pop), the ghost then flies to the screen centre with a
     * perspective tilt, two fading echoes trail it as motion blur, a radial
     * glow + one soft light burst mark the centre, and finally the icon
     * scales past the screen edges as everything fades. onLaunch fires once
     * at the end — that is where the real startActivity goes.
     */
    private void playCinematicLaunch(final View card, final Runnable onLaunch) {
        // Remember the card's resting transform so cleanup (or a failed
        // launch) can put it back exactly as it was, focus scale included.
        final float cardAlpha = card.getAlpha();
        final float cardScaleX = card.getScaleX();
        final float cardScaleY = card.getScaleY();
        final float cardTranslationX = card.getTranslationX();
        final float cardTranslationY = card.getTranslationY();
        card.animate().cancel();
        final ImageView iconView = (ImageView) findIconView(card);
        Drawable icon = iconView != null ? iconView.getDrawable() : null;
        if (icon == null || rootLayout == null || iconView.getWidth() <= 0
                || iconView.getHeight() <= 0 || rootLayout.getWidth() <= 0
                || rootLayout.getHeight() <= 0) {
            // No usable icon: keep the previous simple zoom so the launch
            // still feels animated instead of dead flat.
            final int fallback = animMs(260);
            card.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            card.animate().scaleX(1.6f).scaleY(1.6f).translationY(-dp(24))
                    .setDuration(fallback)
                    .setInterpolator(new AccelerateInterpolator()).start();
            View[] hud = {hudDockWrap, hudButtons, greetingTv, clockTv, dateTv,
                    hudHint, pillFocusLabel};
            for (View v : hud) {
                if (v != null) {
                    v.animate().alpha(0f).setDuration(fallback).start();
                }
            }
            handler.postDelayed(new Runnable() {
                @Override public void run() {
                    card.setLayerType(View.LAYER_TYPE_NONE, null);
                    card.setAlpha(cardAlpha);
                    card.setScaleX(cardScaleX);
                    card.setScaleY(cardScaleY);
                    card.setTranslationX(cardTranslationX);
                    card.setTranslationY(cardTranslationY);
                    launchInProgress = false;
                    onLaunch.run();
                }
            }, fallback + 5);
            return;
        }

        // Visual centre + size of the icon, in root coordinates. Walk from
        // the icon up to the root applying each ancestor's scale (around
        // its pivot), translation and scroll — so the focused card's 1.15x
        // scale and the dock's scroll offset are already included, and the
        // ghost starts exactly on top of the icon the user was looking at
        // (no pop, no shrink). Ancestor rotation is 0 throughout this UI.
        float cumScaleX = 1f;
        float cumScaleY = 1f;
        float iconCenterX = iconView.getWidth() / 2f;
        float iconCenterY = iconView.getHeight() / 2f;
        View cursor = iconView;
        while (cursor != null && cursor != rootLayout) {
            cumScaleX *= cursor.getScaleX();
            cumScaleY *= cursor.getScaleY();
            float pivotX = cursor.getPivotX();
            float pivotY = cursor.getPivotY();
            iconCenterX = cursor.getTranslationX() + pivotX
                    + (iconCenterX - pivotX) * cursor.getScaleX();
            iconCenterY = cursor.getTranslationY() + pivotY
                    + (iconCenterY - pivotY) * cursor.getScaleY();
            ViewParent parent = cursor.getParent();
            if (!(parent instanceof View)) {
                break;
            }
            View parentView = (View) parent;
            iconCenterX += cursor.getLeft() - parentView.getScrollX();
            iconCenterY += cursor.getTop() - parentView.getScrollY();
            cursor = parentView;
        }
        final int iconW = Math.max(1, Math.round(iconView.getWidth() * cumScaleX));
        final int iconH = Math.max(1, Math.round(iconView.getHeight() * cumScaleY));
        final int iconLeft = Math.round(iconCenterX - iconW / 2f);
        final int iconTop = Math.round(iconCenterY - iconH / 2f);
        final float centerX = rootLayout.getWidth() / 2f;
        final float centerY = rootLayout.getHeight() / 2f;
        final float tx = centerX - iconCenterX;
        final float ty = centerY - iconCenterY;
        // Perspective: the icon swings in from its side / top-bottom of the
        // screen, straightening to flat as it reaches the centre.
        final float startTiltY = iconCenterX < centerX ? -14f : 14f;
        final float startTiltX = iconCenterY > centerY ? 9f : -9f;

        FrameLayout overlay = new FrameLayout(this);
        overlay.setClipChildren(false);
        rootLayout.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Radial glow behind the icon (electric blue) + one soft burst.
        final int glowSize = dp(560);
        ImageView glow = makeRadialGlow(glowSize, 0xFF66B3FF, 0.85f);
        FrameLayout.LayoutParams glowParams = new FrameLayout.LayoutParams(glowSize, glowSize);
        glowParams.gravity = Gravity.CENTER;
        overlay.addView(glow, glowParams);
        glow.setAlpha(0f);
        glow.setScaleX(0.5f);
        glow.setScaleY(0.5f);

        final int burstSize = dp(420);
        ImageView burst = makeRadialGlow(burstSize, 0xFFEAF4FF, 1f);
        FrameLayout.LayoutParams burstParams = new FrameLayout.LayoutParams(burstSize, burstSize);
        burstParams.gravity = Gravity.CENTER;
        overlay.addView(burst, burstParams);
        burst.setAlpha(0f);
        burst.setScaleX(0.4f);
        burst.setScaleY(0.4f);

        // The ghost icon plus two delayed echoes (the motion blur). Echoes
        // go in first so the main ghost draws on top; every ghost is parked
        // at the icon's own position via layout margins (translation 0) —
        // the flight animator below moves them from there to the centre.
        ImageView echo2 = makeLaunchGhost(icon, iconView, iconW, iconH);
        overlay.addView(echo2, ghostLayoutParams(iconLeft, iconTop, iconW, iconH));
        ImageView echo1 = makeLaunchGhost(icon, iconView, iconW, iconH);
        overlay.addView(echo1, ghostLayoutParams(iconLeft, iconTop, iconW, iconH));
        ImageView ghost = makeLaunchGhost(icon, iconView, iconW, iconH);
        overlay.addView(ghost, ghostLayoutParams(iconLeft, iconTop, iconW, iconH));

        final int phase1 = animMs(300);   // fly to centre, tilt settles
        final int phase2 = animMs(340);   // expand past the screen edges
        final int total = animMs(90) + phase1 + phase2; // incl. slowest echo delay

        // Original card out from under the ghost (same spot: no visible pop);
        // restored in the final runnable so a failed launch isn't left blank.
        card.setAlpha(0f);

        ImageView[] ghosts = {ghost, echo1, echo2};
        float[] echoMaxAlpha = {1f, 0.34f, 0.17f};
        int[] echoDelay = {0, animMs(45), animMs(90)};
        // One ValueAnimator per ghost drives every property by hand. (The
        // obvious alternative — several chained ViewPropertyAnimators per
        // view — cancels whichever animator was started first, so poses
        // would jump mid-flight. Manual lerp cannot fight itself.)
        final List<ValueAnimator> flights = new ArrayList<>();
        final DecelerateInterpolator decel = new DecelerateInterpolator(1.6f);
        final AccelerateInterpolator accel = new AccelerateInterpolator(1.4f);
        for (int i = 0; i < ghosts.length; i++) {
            final ImageView g = ghosts[i];
            final float maxA = echoMaxAlpha[i];
            final int delay = echoDelay[i];
            g.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            g.setCameraDistance(dp(2600));
            g.setRotationY(startTiltY);
            g.setRotationX(startTiltX);
            g.setAlpha(0f);
            ValueAnimator flight = ValueAnimator.ofFloat(0f, 1f);
            flight.setDuration(delay + phase1 + phase2);
            flight.setInterpolator(new LinearInterpolator());
            flight.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator animator) {
                    long local = animator.getCurrentPlayTime() - delay;
                    if (local <= 0) {
                        g.setAlpha(0f);
                        return;
                    }
                    if (local < phase1) {
                        // Phase 1: glide to the centre, growing as it comes
                        // "toward" the viewer, perspective flattening out.
                        float t = decel.getInterpolation(local / (float) phase1);
                        g.setAlpha(maxA);
                        g.setTranslationX(tx * t);
                        g.setTranslationY(ty * t);
                        float s = 1f + (2.8f - 1f) * t;
                        g.setScaleX(s);
                        g.setScaleY(s);
                        g.setRotationY(startTiltY * (1f - t));
                        g.setRotationX(startTiltX * (1f - t));
                    } else {
                        // Phase 2: rush past the screen edges, fading out in
                        // the second half of the expansion.
                        float raw = Math.min(1f, (local - phase1) / (float) phase2);
                        float t = accel.getInterpolation(raw);
                        g.setTranslationX(tx);
                        g.setTranslationY(ty);
                        float s = 2.8f + (16f - 2.8f) * t;
                        g.setScaleX(s);
                        g.setScaleY(s);
                        g.setRotationY(0f);
                        g.setRotationX(0f);
                        float fadeStart = 0.45f;
                        float a = raw < fadeStart ? maxA
                                : maxA * (1f - (raw - fadeStart) / (1f - fadeStart));
                        g.setAlpha(Math.max(0f, a));
                    }
                }
            });
            flights.add(flight);
            flight.start();
        }

        // Radial lighting behind the icon: blooms as the ghost arrives at
        // the centre, then expands and dies away with the expansion. One
        // AnimatorSet of ObjectAnimators — no competing animators.
        AnimatorSet glowAnim = new AnimatorSet();
        glowAnim.playTogether(
                ObjectAnimator.ofFloat(glow, "alpha", 0f, 0.85f, 0.85f, 0f),
                ObjectAnimator.ofFloat(glow, "scaleX", 0.5f, 1f, 1f, 3.4f),
                ObjectAnimator.ofFloat(glow, "scaleY", 0.5f, 1f, 1f, 3.4f));
        glowAnim.setStartDelay(animMs(110));
        glowAnim.setDuration(Math.max(1, total - animMs(110)));
        glowAnim.setInterpolator(new AccelerateDecelerateInterpolator());
        glowAnim.start();

        // One gentle cinematic light burst at the centre — a single soft
        // pulse (0 -> 0.7 -> 0), never a strobe.
        AnimatorSet burstAnim = new AnimatorSet();
        burstAnim.playTogether(
                ObjectAnimator.ofFloat(burst, "alpha", 0f, 0.7f, 0f),
                ObjectAnimator.ofFloat(burst, "scaleX", 0.4f, 1f, 2.2f),
                ObjectAnimator.ofFloat(burst, "scaleY", 0.4f, 1f, 2.2f));
        burstAnim.setStartDelay(Math.max(0, phase1 - animMs(60)));
        burstAnim.setDuration(animMs(380));
        burstAnim.setInterpolator(new AccelerateDecelerateInterpolator());
        burstAnim.start();

        // HUD fades under the flight (same set fadeHud(1f) restores on resume).
        View[] hud = {hudDockWrap, hudButtons, greetingTv, clockTv, dateTv,
                hudHint, pillFocusLabel};
        for (View v : hud) {
            if (v != null) {
                v.animate().alpha(0f).setDuration(animMs(300)).start();
            }
        }

        handler.postDelayed(new Runnable() {
            @Override public void run() {
                // Unwind every transient this transition created.
                for (ValueAnimator flight : flights) {
                    flight.cancel();
                }
                for (View v : new View[]{ghost, echo1, echo2}) {
                    v.animate().cancel();
                    v.setLayerType(View.LAYER_TYPE_NONE, null);
                }
                overlay.removeAllViews();
                rootLayout.removeView(overlay);
                card.setAlpha(cardAlpha);
                card.setScaleX(cardScaleX);
                card.setScaleY(cardScaleY);
                card.setTranslationX(cardTranslationX);
                card.setTranslationY(cardTranslationY);
                launchInProgress = false;
                onLaunch.run();
            }
        }, total + 5);
    }

    /** First ImageView inside a card (dock cards and drawer tiles). */
    private View findIconView(View card) {
        if (card instanceof ImageView) {
            return (ImageView) card;
        }
        if (card instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) card;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (group.getChildAt(i) instanceof ImageView) {
                    return group.getChildAt(i);
                }
            }
        }
        return null;
    }

    /** Ghost copy of the source icon: same drawable, scale type and padding
     *  so it renders pixel-identical when parked over the original. The
     *  caller positions it with ghostLayoutParams (margins, not setX — the
     *  flight animator owns translation and must start from 0). */
    private ImageView makeLaunchGhost(Drawable icon, View src, int w, int h) {
        ImageView g = new ImageView(this);
        g.setImageDrawable(icon);
        if (src instanceof ImageView) {
            ImageView s = (ImageView) src;
            g.setScaleType(s.getScaleType());
            // Padding scales with the bounds: `w`/`h` are the icon's visual
            // (already focus-scaled) size, the padding is in unscaled px.
            float sx = s.getWidth() > 0 ? w / (float) s.getWidth() : 1f;
            float sy = s.getHeight() > 0 ? h / (float) s.getHeight() : 1f;
            g.setPadding(Math.round(s.getPaddingLeft() * sx),
                    Math.round(s.getPaddingTop() * sy),
                    Math.round(s.getPaddingRight() * sx),
                    Math.round(s.getPaddingBottom() * sy));
        }
        g.setAlpha(0f);
        return g;
    }

    private FrameLayout.LayoutParams ghostLayoutParams(int left, int top, int w, int h) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
        lp.leftMargin = left;
        lp.topMargin = top;
        return lp;
    }

    /** Soft radial light: opaque centre colour fading to transparent. */
    private ImageView makeRadialGlow(int sizePx, int centerColor, float centerAlpha) {
        Bitmap bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        int opaque = Color.argb(Math.round(255 * centerAlpha),
                Color.red(centerColor), Color.green(centerColor), Color.blue(centerColor));
        RadialGradient gradient = new RadialGradient(
                sizePx / 2f, sizePx / 2f, sizePx / 2f,
                new int[]{opaque, Color.TRANSPARENT},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(gradient);
        canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, paint);
        ImageView view = new ImageView(this);
        view.setImageBitmap(bmp);
        return view;
    }

    /**
     * Amazon Appstore is not a standalone store UI on Fire TV: its launcher
     * activity opens Amazon Home on the Games/Apps tab. Pause the Home
     * redirect so that tab can actually appear instead of bouncing to Xfire.
     */
    private void pauseRedirectFor(String pkg) {
        if ("com.amazon.venezia".equals(pkg)) {
            HomeKeyService.suppressRedirect(120000);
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
            pauseRedirectFor(pkg);
            startActivity(intent);
        } catch (Exception e) {
            toast("Could not open " + label);
        }
    }

    private void openTvSettings() {
        // Callers play the select sound; don't double it here.
        HomeKeyService.suppressRedirect(10000);
        // Fire OS keeps the real settings grid inside the launcher package.
        // Start it by component so ACTION_SETTINGS cannot trampoline through
        // HomeActivity_vNext and get caught by the Home redirect.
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
            Intent i = new Intent(Settings.ACTION_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            toast("Fire TV Settings not available");
        }
    }

    private void openAmazonHome() {
        // This tile is the escape hatch back to Amazon's own home screen.
        // Pause the redirect long enough to use it; a later Home press resumes.
        HomeKeyService.suppressRedirect(8000);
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
        refreshQuickToggles();
        if (fireTvCol != null) {
            fireTvCol.setTranslationX(dp(360));
            fireTvCol.animate().translationX(0f).setDuration(animMs(260))
                    .setInterpolator(new DecelerateInterpolator()).start();
        }
        if (dimView != null) {
            dimView.animate().alpha(0.35f).setDuration(animMs(260)).start();
        }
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
        drawerPanel.setBackgroundColor(Color.argb(130, 4, 8, 18)); // frosted: photo shows through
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

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = makeText(26, Color.WHITE, true);
        title.setText("All Apps");
        title.setLetterSpacing(0.02f);
        header.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView headerHint = makeText(12, Color.parseColor("#8FA9C9"), false);
        headerHint.setText("Hold OK to pin");
        headerHint.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        header.addView(headerHint);
        col.addView(header);

        View headerDivider = new View(this);
        headerDivider.setBackgroundColor(Color.parseColor("#1FFFFFFF"));
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        dividerParams.topMargin = dp(14);
        col.addView(headerDivider, dividerParams);

        drawerGrid = new GridView(this);
        drawerGrid.setNumColumns(6);
        drawerGrid.setHorizontalSpacing(dp(12));
        drawerGrid.setVerticalSpacing(dp(12));
        drawerGrid.setPadding(0, dp(18), 0, 0);
        // No selection border in the drawer: focus is shown by the icon
        // scaling up and its label appearing (see DrawerAdapter).
        drawerGrid.setSelector(new ColorDrawable(Color.TRANSPARENT));
        drawerGrid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        LinearLayout.LayoutParams gridParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        gridParams.topMargin = dp(12);
        col.addView(drawerGrid, gridParams);

        drawerEmptyTv = makeText(16, Color.parseColor("#8FA9C9"), false);
        drawerEmptyTv.setGravity(Gravity.CENTER);
        drawerEmptyTv.setPadding(dp(24), dp(24), dp(24), dp(24));
        drawerEmptyTv.setVisibility(View.GONE);
        col.addView(drawerEmptyTv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        drawerAdapter = new DrawerAdapter();
        drawerGrid.setAdapter(drawerAdapter);
        drawerGrid.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override public void onItemClick(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                launchApp(drawerApps.get(pos), view);
                // With the cinematic transition, launchApp hides panels at
                // launch time; hiding now would kill the zoom mid-flight.
                if (!animationsOn()) {
                    hidePanels();
                }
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
                // 6 columns in the 780dp-wide grid area: (780 - 5*12) / 6 = 120dp.
                // Tiles are square and borderless: the app icon fills the tile
                // (no card background, no selection outline — focus = scale-up
                // plus the label appearing). Cards must match the column width
                // or GridView clips/overlaps them.
                card.setLayoutParams(new GridView.LayoutParams(dp(120), dp(120)));
                ImageView iv = new ImageView(MainActivity.this);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                card.addView(iv, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                TextView tv = makeText(12, Color.WHITE, true);
                tv.setGravity(Gravity.CENTER_HORIZONTAL);
                tv.setMaxLines(1);
                tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
                FrameLayout.LayoutParams tvParams = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tvParams.gravity = Gravity.BOTTOM;
                tvParams.setMargins(dp(6), 0, dp(6), dp(6));
                tv.setLayoutParams(tvParams);
                // Icons only at rest: the name shows while the tile is focused.
                tv.setVisibility(View.INVISIBLE);
                card.addView(tv);
                TextView badge = makeText(9, Color.parseColor("#FFD166"), true);
                badge.setText("★ Pinned");
                badge.setPadding(dp(5), dp(2), dp(5), dp(2));
                badge.setBackground(labelBackground());
                FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                badgeParams.gravity = Gravity.TOP | Gravity.RIGHT;
                badgeParams.setMargins(0, dp(8), dp(8), 0);
                badge.setLayoutParams(badgeParams);
                badge.setVisibility(View.GONE);
                card.addView(badge);
                holder = new Holder();
                holder.image = iv;
                holder.label = tv;
                holder.badge = badge;
                card.setTag(holder);
                card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override public void onFocusChange(View v, boolean hasFocus) {
                        if (hasFocus) {
                            playTick();
                        }
                        Holder h = (Holder) v.getTag();
                        if (h != null && h.label != null) {
                            h.label.setVisibility(hasFocus ? View.VISIBLE : View.INVISIBLE);
                        }
                        v.animate().scaleX(hasFocus ? 1.15f : 1f)
                                .scaleY(hasFocus ? 1.15f : 1f)
                                .translationY(hasFocus ? -dp(6) : 0f)
                                .setDuration(animMs(180))
                                .setInterpolator(new OvershootInterpolator(1.3f)).start();
                    }
                });
            } else {
                card = (FrameLayout) convertView;
                holder = (Holder) card.getTag();
            }
            card.setAlpha(1f);
            card.setTranslationY(0f);
            card.setScaleX(1f);
            card.setScaleY(1f);
            AppItem item = drawerApps.get(position);
            ensureArt(item);
            holder.image.setImageDrawable(item.art);
            holder.label.setText(item.label);
            holder.label.setVisibility(card.hasFocus() ? View.VISIBLE : View.INVISIBLE);
            holder.badge.setVisibility(pinnedOrder().contains(item.pkg) ? View.VISIBLE : View.GONE);
            return card;
        }
    }

    private void openDrawer() {
        settingsPanel.setVisibility(View.GONE);
        if (fireTvPanel != null) {
            fireTvPanel.setVisibility(View.GONE);
        }
        drawerPanel.setVisibility(View.VISIBLE);
        drawerPanel.setScaleX(0.94f);
        drawerPanel.setScaleY(0.94f);
        drawerPanel.setAlpha(0f);
        drawerPanel.animate().scaleX(1f).scaleY(1f).alpha(1f)
                .setDuration(animMs(200)).setInterpolator(new DecelerateInterpolator()).start();
        if (drawerEmptyTv != null) {
            drawerEmptyTv.setText("Loading apps…");
            drawerEmptyTv.setVisibility(View.VISIBLE);
        }
        loadAppsAsync(new Runnable() {
            @Override public void run() {
                rebuildDockApps();
                buildDock();
                if (drawerAdapter != null) {
                    drawerAdapter.notifyDataSetChanged();
                }
                if (drawerEmptyTv != null) {
                    if (drawerApps.isEmpty()) {
                        drawerEmptyTv.setText("No apps found");
                        drawerEmptyTv.setVisibility(View.VISIBLE);
                    } else {
                        drawerEmptyTv.setVisibility(View.GONE);
                    }
                }
                drawerGrid.post(new Runnable() {
                    @Override public void run() {
                        if (drawerGrid.getChildCount() > 0) {
                            drawerGrid.getChildAt(0).requestFocus();
                        }
                        for (int i = 0; i < drawerGrid.getChildCount(); i++) {
                            View child = drawerGrid.getChildAt(i);
                            child.setAlpha(0f);
                            child.setTranslationY(dp(12));
                            child.animate().alpha(1f).translationY(0f)
                                    .setStartDelay(animationsOn() ? i * 35L : 0)
                                    .setDuration(animMs(180))
                                    .setInterpolator(new DecelerateInterpolator()).start();
                        }
                    }
                });
            }
        });
    }

    // -------------------------------------------------------------- settings

    /**
     * 2x2 quick-toggle chips (Wi-Fi, Bluetooth, animations, Private DNS).
     * These write system settings directly, which Xfire can do because
     * install-custom-launcher.ps1 grants WRITE_SECURE_SETTINGS once over ADB.
     * State is re-read on every panel open; toggles that the OS refuses
     * report a toast instead of pretending they worked.
     */
    private View buildQuickToggles() {
        final String[] names = {"Wi-Fi", "Bluetooth", "Animations", "Private DNS"};
        qsStateTexts = new TextView[names.length];
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams wrapParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wrapParams.topMargin = dp(8);
        wrapParams.bottomMargin = dp(4);
        for (int row = 0; row < 2; row++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 2; c++) {
                final int idx = row * 2 + c;
                LinearLayout chip = new LinearLayout(this);
                chip.setOrientation(LinearLayout.VERTICAL);
                chip.setGravity(Gravity.CENTER_VERTICAL);
                chip.setFocusable(true);
                chip.setBackground(pillSelector());
                chip.setPadding(dp(14), dp(7), dp(14), dp(7));
                TextView name = makeText(14, Color.WHITE, true);
                name.setText(names[idx]);
                TextView state = makeText(12, Color.parseColor("#8FC1FF"), false);
                state.setText("…");
                qsStateTexts[idx] = state;
                chip.addView(name);
                chip.addView(state);
                LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                chipParams.setMargins(c == 0 ? 0 : dp(8), 0, c == 0 ? dp(8) : 0, dp(6));
                chip.setLayoutParams(chipParams);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        playSelect();
                        toggleQuickSetting(idx);
                    }
                });
                chip.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override public void onFocusChange(View v, boolean hasFocus) {
                        if (hasFocus) {
                            playTick();
                        }
                        v.animate().scaleX(hasFocus ? 1.04f : 1f)
                                .scaleY(hasFocus ? 1.04f : 1f).setDuration(animMs(150))
                                .setInterpolator(new OvershootInterpolator(1.2f)).start();
                    }
                });
                line.addView(chip, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            wrap.addView(line, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        return wrap;
    }

    private void refreshQuickToggles() {
        if (qsStateTexts == null) {
            return;
        }
        boolean wifi = wifiEnabled();
        boolean bt = bluetoothEnabled();
        boolean anims = Settings.Global.getFloat(getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f;
        boolean dns = "hostname".equals(Settings.Global.getString(getContentResolver(),
                "private_dns_mode"));
        setState(qsStateTexts[0], wifi ? "On" : "Off", wifi);
        setState(qsStateTexts[1], bt ? "On" : "Off", bt);
        setState(qsStateTexts[2], anims ? "On" : "Off", anims);
        setState(qsStateTexts[3], dns ? "AdGuard" : "Off", dns);
    }

    private void setState(TextView tv, String text, boolean on) {
        tv.setText(text);
        tv.setTextColor(Color.parseColor(on ? "#7CE38B" : "#8FA9C9"));
    }

    private boolean wifiEnabled() {
        try {
            WifiManager wm = (WifiManager) getApplicationContext()
                    .getSystemService(WIFI_SERVICE);
            return wm != null && wm.isWifiEnabled();
        } catch (Exception e) {
            return false;
        }
    }

    private boolean bluetoothEnabled() {
        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            return adapter != null && adapter.isEnabled();
        } catch (Exception e) {
            return false;
        }
    }

    private void toggleQuickSetting(int idx) {
        switch (idx) {
            case 0: {
                // Android 11+ blocks setWifiEnabled for normal apps; try it,
                // and fall back to the Wi-Fi settings page when refused.
                boolean want = !wifiEnabled();
                try {
                    WifiManager wm = (WifiManager) getApplicationContext()
                            .getSystemService(WIFI_SERVICE);
                    if (wm != null && wm.setWifiEnabled(want)) {
                        toast(want ? "Wi-Fi on" : "Wi-Fi off");
                        break;
                    }
                } catch (Exception ignored) {
                }
                toast("Opening Wi-Fi settings");
                try {
                    Intent i = new Intent(Settings.ACTION_WIFI_SETTINGS);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                } catch (Exception e) {
                    toast("Wi-Fi settings not available");
                }
                break;
            }
            case 1: {
                try {
                    BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                    if (adapter == null) {
                        toast("No Bluetooth on this TV");
                        break;
                    }
                    boolean want = !adapter.isEnabled();
                    if (want) {
                        adapter.enable();
                    } else {
                        adapter.disable();
                    }
                    toast(want ? "Bluetooth on" : "Bluetooth off");
                } catch (Exception e) {
                    toast("Bluetooth can't be changed from here");
                }
                break;
            }
            case 2: {
                float want = Settings.Global.getFloat(getContentResolver(),
                        Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f ? 0f : 1f;
                try {
                    Settings.Global.putFloat(getContentResolver(),
                            Settings.Global.ANIMATOR_DURATION_SCALE, want);
                    Settings.Global.putFloat(getContentResolver(),
                            Settings.Global.WINDOW_ANIMATION_SCALE, want);
                    Settings.Global.putFloat(getContentResolver(),
                            Settings.Global.TRANSITION_ANIMATION_SCALE, want);
                    toast(want == 0f ? "Animations off" : "Animations on");
                } catch (Exception e) {
                    toast("Can't change animation scale");
                }
                break;
            }
            case 3: {
                boolean on = "hostname".equals(Settings.Global.getString(getContentResolver(),
                        "private_dns_mode"));
                try {
                    Settings.Global.putString(getContentResolver(),
                            "private_dns_mode", on ? "off" : "hostname");
                    if (!on) {
                        Settings.Global.putString(getContentResolver(),
                                "private_dns_specifier", "dns.adguard-dns.com");
                    }
                    toast(on ? "Private DNS off" : "Private DNS: AdGuard");
                } catch (Exception e) {
                    toast("Can't change Private DNS");
                }
                break;
            }
            default:
                break;
        }
        refreshQuickToggles();
    }

    private View buildFireTvPanel() {
        fireTvPanel = new FrameLayout(this);
        fireTvPanel.setBackgroundColor(Color.TRANSPARENT); // photo stays visible left of the drawer
        fireTvPanel.setVisibility(View.GONE);
        fireTvPanel.setFocusable(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(36), dp(30), dp(36), dp(30));
        col.setBackground(panelDrawable());
        fireTvCol = col;
        FrameLayout.LayoutParams colParams = new FrameLayout.LayoutParams(
                dp(330), ViewGroup.LayoutParams.MATCH_PARENT);
        colParams.gravity = Gravity.RIGHT | Gravity.CENTER_VERTICAL;
        colParams.setMargins(0, dp(24), dp(24), dp(24));
        fireTvPanel.addView(col, colParams);

        TextView title = makeText(22, Color.WHITE, true);
        title.setText("Fire TV Options");
        col.addView(title);

        TextView sub = makeText(15, Color.parseColor("#AFC9EC"), false);
        sub.setText("Inputs, Appstore and system shortcuts for this TV");
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.setMargins(0, dp(4), 0, dp(8));
        sub.setLayoutParams(subParams);
        col.addView(sub);

        col.addView(buildQuickToggles());

        fireTvGrid = new GridView(this);
        fireTvGrid.setNumColumns(1);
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
                        launchPackage("com.amazon.venezia", "Appstore");
                        break;
                    case 3:
                        playSelect();
                        openTvSettings();
                        break;
                    case 4:
                        openAmazonHome();
                        break;
                    default:
                        try {
                            Intent i = new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS);
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            playSelect();
                            startActivity(i);
                        } catch (Exception e) {
                            playSelect();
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
                inner.setGravity(Gravity.CENTER_VERTICAL);
                inner.setPadding(dp(18), dp(12), dp(18), dp(12));
                card.addView(inner, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                TextView titleTv = makeText(19, Color.WHITE, true);
                titleTv.setGravity(Gravity.CENTER_VERTICAL);
                inner.addView(titleTv);
                TextView subTv = makeText(14, Color.parseColor("#AFC9EC"), false);
                subTv.setGravity(Gravity.CENTER_VERTICAL);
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
                        v.animate().scaleX(hasFocus ? 1.03f : 1f)
                                .scaleY(hasFocus ? 1.03f : 1f).setDuration(animMs(180))
                                .setInterpolator(new OvershootInterpolator(1.2f)).start();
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
        settingsPanel.setBackgroundColor(Color.TRANSPARENT); // photo stays visible left of the drawer
        settingsPanel.setVisibility(View.GONE);
        settingsPanel.setFocusable(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(36), dp(30), dp(36), dp(30));
        col.setBackground(panelDrawable());
        settingsCol = col;
        // Scrollable wrapper: on 1080p/low-density TVs the extra rows would
        // otherwise run past the bottom of the panel.
        android.widget.ScrollView settingsScroll = new android.widget.ScrollView(this);
        settingsScroll.setFillViewport(true);
        settingsScroll.setVerticalScrollBarEnabled(false);
        settingsScroll.addView(col, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        settingsScroll.setBackground(null);
        FrameLayout.LayoutParams colParams = new FrameLayout.LayoutParams(
                dp(330), ViewGroup.LayoutParams.MATCH_PARENT);
        colParams.gravity = Gravity.RIGHT | Gravity.CENTER_VERTICAL;
        colParams.setMargins(0, dp(24), dp(24), dp(24));
        settingsPanel.addView(settingsScroll, colParams);

        TextView title = makeText(22, Color.WHITE, true);
        title.setText("Liquid TV Settings");
        col.addView(title);

        photoRowValue = makeSettingRow(col, "Family photos slideshow", new View.OnClickListener() {
            @Override public void onClick(View v) { cyclePhotoSecs(); }
        });
        photoAutoRowValue = makeSettingRow(col, "Auto slideshow", new View.OnClickListener() {
            @Override public void onClick(View v) { togglePhotoAuto(); }
        });
        wallpaperSourceRowValue = makeSettingRow(col, "Wallpapers", new View.OnClickListener() {
            @Override public void onClick(View v) { cycleWallpaperSource(); }
        });
        wallpaperThemeRowValue = makeSettingRow(col, "Online theme", new View.OnClickListener() {
            @Override public void onClick(View v) { cycleWallpaperTheme(); }
        });
        labelsRowValue = makeSettingRow(col, "App labels", new View.OnClickListener() {
            @Override public void onClick(View v) { cycleLabels(); }
        });
        particlesRowValue = makeSettingRow(col, "Particles", new View.OnClickListener() {
            @Override public void onClick(View v) { cycleParticles(); }
        });
        gradientRowValue = makeSettingRow(col, "Wallpaper gradient", new View.OnClickListener() {
            @Override public void onClick(View v) { cycleGradient(); }
        });
        dockStyleRowValue = makeSettingRow(col, "Dock style", new View.OnClickListener() {
            @Override public void onClick(View v) { cycleDockStyle(); }
        });
        soundsRowValue = makeSettingRow(col, "UI sounds", new View.OnClickListener() {
            @Override public void onClick(View v) { toggleSounds(); }
        });
        clockRowValue = makeSettingRow(col, "Clock format", new View.OnClickListener() {
            @Override public void onClick(View v) { toggleClockFormat(); }
        });

        spotifyRowValue = makeSettingRow(col, "Spotify player", new View.OnClickListener() {
            @Override public void onClick(View v) { toggleSpotifyPlayer(); }
        });
        addSettingAction(col, "Remote button mapper", new View.OnClickListener() {
            @Override public void onClick(View v) {
                openButtonMapper();
            }
        });
        addSettingAction(col, "Open Fire TV Settings", new View.OnClickListener() {
            @Override public void onClick(View v) {
                hidePanels();
                openTvSettings();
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
                v.animate().scaleX(hasFocus ? 1.02f : 1f)
                        .scaleY(hasFocus ? 1.02f : 1f).setDuration(animMs(150))
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
        });

        TextView nameTv = makeText(16, Color.WHITE, false);
        nameTv.setText(name);
        row.addView(nameTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView valueTv = makeText(16, Color.parseColor("#8FC1FF"), true);
        valueTv.setGravity(Gravity.RIGHT);
        row.addView(valueTv);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.setMargins(0, 0, 0, dp(10));
        parent.addView(row, rowParams);
        return valueTv;
    }

    private void addSettingAction(LinearLayout parent, String name, View.OnClickListener click) {
        TextView tv = makeText(16, Color.WHITE, false);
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
                v.animate().scaleX(hasFocus ? 1.02f : 1f)
                        .scaleY(hasFocus ? 1.02f : 1f).setDuration(animMs(150))
                        .setInterpolator(new DecelerateInterpolator()).start();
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
        particlesRowValue.setText(PARTICLE_STYLES[particleStyle()]);
        soundsRowValue.setText(prefs.getBoolean(KEY_SOUNDS, true) ? "On" : "Off");
        clockRowValue.setText(prefs.getBoolean(KEY_CLOCK_24, false) ? "24-hour" : "12-hour");
        photoAutoRowValue.setText(prefs.getBoolean(KEY_PHOTO_AUTO, true) ? "On" : "Off");
        int g = prefs.getInt(KEY_GRADIENT, 0);
        gradientRowValue.setText(GRADIENT_STYLES[Math.max(0, Math.min(g, GRADIENT_STYLES.length - 1))]);
        dockStyleRowValue.setText(dockStyle() == 1 ? "macOS" : "PS5");
        int src = wallpaperSource();
        wallpaperSourceRowValue.setText(src == 0
                ? "Family photos"
                : WALLPAPER_SOURCES[src] + " · " + WallpaperSource.THEMES[wallpaperTheme()]);
        wallpaperThemeRowValue.setText(WallpaperSource.THEMES[wallpaperTheme()]);
        wallpaperThemeRowValue.setAlpha(src == 0 ? 0.45f : 1f);
        if (spotifyRowValue != null) {
            spotifyRowValue.setText(prefs.getBoolean(KEY_SPOTIFY_PLAYER, true) ? "On" : "Off");
        }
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

    /** Current particle style, migrating the old particles on/off boolean
     *  (true -> Motes, false -> Off) the first time the new pref is absent. */
    private int particleStyle() {
        int s = prefs.getInt(KEY_PARTICLE_STYLE, -1);
        if (s < 0) {
            s = prefs.getBoolean(KEY_PARTICLES, true)
                    ? AuroraView.PARTICLE_MOTES : PARTICLE_STYLES.length - 1;
        }
        return Math.max(0, Math.min(s, PARTICLE_STYLES.length - 1));
    }

    private void cycleParticles() {
        int next = (particleStyle() + 1) % PARTICLE_STYLES.length;
        prefs.edit()
                .putInt(KEY_PARTICLE_STYLE, next)
                .putBoolean(KEY_PARTICLES, next != PARTICLE_STYLES.length - 1)
                .apply();
        refreshSettingValues();
        applyParticlePref();
    }

    private void toggleSounds() {
        boolean on = !prefs.getBoolean(KEY_SOUNDS, true);
        prefs.edit().putBoolean(KEY_SOUNDS, on).apply();
        refreshSettingValues();
        // No extra tick here: the settings row click already plays "select".
    }

    private void toggleClockFormat() {
        boolean h24 = !prefs.getBoolean(KEY_CLOCK_24, false);
        prefs.edit().putBoolean(KEY_CLOCK_24, h24).apply();
        refreshSettingValues();
        // -1 so updateClock() repaints immediately without the minute-flip.
        lastClockMinute = -1;
        updateClock();
    }

    /** Auto slideshow on/off: off keeps the current photo as a still
     *  wallpaper (no rotation); the interval row still sets the cadence. */
    private void togglePhotoAuto() {
        boolean on = !prefs.getBoolean(KEY_PHOTO_AUTO, true);
        prefs.edit().putBoolean(KEY_PHOTO_AUTO, on).apply();
        refreshSettingValues();
        if (on) {
            scheduleSlideshow();
        } else {
            handler.removeCallbacks(photoRunnable);
        }
    }

    /** Switches the dock design between the PS5 strip and the macOS glass
     *  dock; rebuilds the dock in the new style immediately. */
    private void cycleDockStyle() {
        int next = dockStyle() == 1 ? 0 : 1;
        prefs.edit().putInt(KEY_DOCK_STYLE, next).apply();
        refreshSettingValues();
        buildDock();
        focusFirstDockCard();
    }

    /** Wallpaper source: family photos -> online -> mixed. */
    private void cycleWallpaperSource() {
        int next = (wallpaperSource() + 1) % WALLPAPER_SOURCES.length;
        prefs.edit().putInt(KEY_WALLPAPER_SOURCE, next).apply();
        refreshSettingValues();
        if (next != 0) {
            ensureOnlineQueue();
        }
        showNextPhoto();
        scheduleSlideshow();
    }

    /** Wallhaven/Picsum theme; clears the prefetch queue so it refills. */
    private void cycleWallpaperTheme() {
        int next = (wallpaperTheme() + 1) % WallpaperSource.THEMES.length;
        prefs.edit().putInt(KEY_WALLPAPER_THEME, next).apply();
        synchronized (onlineLock) {
            onlineQueue.clear();
            onlineFetching = false;
        }
        refreshSettingValues();
        ensureOnlineQueue();
        if (wallpaperSource() != 0) {
            showNextPhoto();
        }
    }

    private void cycleGradient() {
        int cur = prefs.getInt(KEY_GRADIENT, 0);
        int next = (Math.max(0, Math.min(cur, GRADIENT_STYLES.length - 1)) + 1)
                % GRADIENT_STYLES.length;
        prefs.edit().putInt(KEY_GRADIENT, next).apply();
        refreshSettingValues();
        applyGradientPref();
    }

    private void applyGradientPref() {
        if (aurora != null) {
            aurora.setGradientStyle(prefs.getInt(KEY_GRADIENT, 0));
        }
    }

    private void applyParticlePref() {
        if (aurora != null) {
            int s = particleStyle();
            aurora.setParticlesEnabled(s != PARTICLE_STYLES.length - 1);
            aurora.setParticleStyle(Math.min(s, AuroraView.PARTICLE_STARS));
        }
    }

    private void openSettings() {
        drawerPanel.setVisibility(View.GONE);
        if (fireTvPanel != null) {
            fireTvPanel.setVisibility(View.GONE);
        }
        refreshSettingValues();
        settingsPanel.setVisibility(View.VISIBLE);
        if (settingsCol != null) {
            settingsCol.setTranslationX(dp(360));
            settingsCol.animate().translationX(0f).setDuration(animMs(260))
                    .setInterpolator(new DecelerateInterpolator()).start();
        }
        if (dimView != null) {
            dimView.animate().alpha(0.35f).setDuration(animMs(260)).start();
        }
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
        if (contextPanel != null) {
            contextPanel.setVisibility(View.GONE);
        }
        if (buttonPanel != null) {
            buttonPanel.setVisibility(View.GONE);
        }
        if (musicPanel != null) {
            musicPanel.setVisibility(View.GONE);
        }
        if (dimView != null) {
            dimView.animate().alpha(0f).setDuration(animMs(200)).start();
        }
    }

    // ------------------------------------------------------- context menu

    private View buildContextPanel() {
        contextPanel = new FrameLayout(this);
        contextPanel.setFocusable(true);
        contextPanel.setVisibility(View.GONE);
        contextCol = new LinearLayout(this);
        contextCol.setOrientation(LinearLayout.VERTICAL);
        contextCol.setPadding(dp(30), dp(24), dp(30), dp(20));
        contextCol.setBackground(panelDrawable());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                dp(400), ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.setMargins(0, 0, 0, dp(122));
        contextPanel.addView(contextCol, lp);
        return contextPanel;
    }

    /** Compact frosted menu for the focused dock app (long-press OK / Menu):
     *  Pin/Unpin, Move Left/Right, App Info — without leaving the launcher. */
    private void openContextMenu(final AppItem item) {
        contextItem = item;
        contextCol.removeAllViews();
        TextView title = makeText(19, Color.WHITE, true);
        title.setText(item.label);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.bottomMargin = dp(2);
        contextCol.addView(title, titleLp);
        TextView sub = makeText(11, Color.parseColor("#8FA9C9"), false);
        sub.setText(item.pkg);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.bottomMargin = dp(14);
        contextCol.addView(sub, subLp);

        boolean pinned = pinnedOrder().contains(item.pkg);
        TextView firstValue = makeSettingRow(contextCol, pinned ? "Unpin" : "Pin",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        togglePin(item);
                        closeContextMenu(item.pkg);
                    }
                });
        makeSettingRow(contextCol, "Move Left", new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (moveDockItem(item, -1)) {
                    closeContextMenu(item.pkg);
                }
            }
        });
        makeSettingRow(contextCol, "Move Right", new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (moveDockItem(item, 1)) {
                    closeContextMenu(item.pkg);
                }
            }
        });
        makeSettingRow(contextCol, "App Info", new View.OnClickListener() {
            @Override public void onClick(View v) {
                hidePanels();
                contextItem = null;
                openAppInfo(item);
            }
        });

        FrameLayout.LayoutParams lp =
                (FrameLayout.LayoutParams) contextCol.getLayoutParams();
        int dockH = dockHeightForRows(Math.max(1, dockVisibleRows));
        lp.bottomMargin = dp(dockStyle() == 1 ? dockH + 16 : dockH - 6);
        contextCol.setLayoutParams(lp);
        contextPanel.setVisibility(View.VISIBLE);
        contextPanel.setScaleX(0.96f);
        contextPanel.setScaleY(0.96f);
        contextPanel.setAlpha(0f);
        contextPanel.animate().scaleX(1f).scaleY(1f).alpha(1f)
                .setDuration(animMs(180))
                .setInterpolator(new DecelerateInterpolator()).start();
        final View firstRow = (View) firstValue.getParent();
        contextPanel.post(new Runnable() {
            @Override public void run() {
                firstRow.requestFocus();
            }
        });
    }

    private void closeContextMenu(String pkg) {
        if (contextPanel != null) {
            contextPanel.setVisibility(View.GONE);
        }
        contextItem = null;
        refocusCardByPkg(pkg);
    }

    private void refocusCardByPkg(final String pkg) {
        if (dockRow == null || pkg == null) {
            focusFirstDockCard();
            return;
        }
        dockRow.post(new Runnable() {
            @Override public void run() {
                View card = dockRow.findViewWithTag(pkg);
                if (card != null) {
                    int cardIdx = dockCards.indexOf(card);
                    if (cardIdx >= 0) {
                        int cardRow = cardIdx / DOCK_FIRST_ROW_COUNT;
                        if (cardRow >= dockVisibleRows) {
                            setDockVisibleRows(cardRow + 1);
                        }
                    }
                    card.requestFocus();
                } else {
                    focusFirstDockCard();
                }
            }
        });
    }

    // --------------------------------------------------- home music player

    private void buildMusicWidget(FrameLayout root) {
        musicCard = new FrameLayout(this);
        musicGlassBg = new GlassDrawable(dp(24), 0x38FFFFFF, 0xA6050812);
        musicCard.setBackground(musicGlassBg);
        musicCard.setFocusable(true);
        musicCard.setClipChildren(false);
        musicCard.setPadding(dp(12), 0, dp(14), 0);
        // A horizontal pill that lives in the top bar, just left of the
        // corner toggles. Focus widens it in place to reveal the artist.
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                dp(MUSIC_PILL_W_DP), dp(MUSIC_PILL_H_DP));
        lp.rightMargin = dp(10);
        // TOP gravity so alignMusicPill()'s topMargin is honoured (the
        // row's CENTER_VERTICAL would centre against the tall clock).
        if (topBarRow != null) {
            // Between the clock spacer (1) and the toggles (2).
            topBarRow.addView(musicCard, 2, lp);
        } else {
            root.addView(musicCard, lp);
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        musicCard.addView(row, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        musicArtIv = new ImageView(this);
        musicArtIv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        GradientDrawable artBg = new GradientDrawable();
        artBg.setColor(0x22FFFFFF);
        artBg.setCornerRadius(dp(16));
        musicArtIv.setBackground(artBg);
        row.addView(musicArtIv, new LinearLayout.LayoutParams(dp(28), dp(28)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.leftMargin = dp(12);
        row.addView(col, colLp);

        musicTitleTv = makeText(14, Color.WHITE, true);
        musicTitleTv.setMaxLines(1);
        musicTitleTv.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(musicTitleTv);

        musicArtistTv = makeText(12, Color.parseColor("#C9DBF2"), false);
        musicArtistTv.setMaxLines(1);
        musicArtistTv.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(musicArtistTv);

        // Kept for the shared text setter; the pill has no room for a
        // third line, so it is never shown.
        musicHintTv = makeText(10, Color.parseColor("#8FA9C9"), false);
        musicHintTv.setVisibility(View.GONE);
        col.addView(musicHintTv);

        // Transport affordance: pressing OK toggles play/pause.
        musicPlayIv = new ImageView(this);
        musicPlayIv.setImageResource(R.drawable.ic_play);
        musicPlayIv.setAlpha(0.92f);
        LinearLayout.LayoutParams playLp = new LinearLayout.LayoutParams(dp(20), dp(20));
        playLp.leftMargin = dp(8);
        row.addView(musicPlayIv, playLp);

        musicCard.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                playSelect();
                musicCardAction();
            }
        });
        musicCard.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                playTick();
                openMusicSearch();
                return true;
            }
        });
        musicCard.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                        musicPrev();
                        return true;
                    }
                    if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                        musicNext();
                        return true;
                    }
                }
                return false;
            }
        });
        musicCard.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) {
                    playTick();
                }
                setMusicExpanded(hasFocus);
            }
        });
        applyMusicExpand(0f);
        updateMusicWidget();
        musicCard.post(new Runnable() {
            @Override public void run() { alignMusicPill(); }
        });
        if (pillsCapsule != null) {
            pillsCapsule.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                                                     int ol, int ot, int or, int ob) {
                    alignMusicPill();
                }
            });
        }
    }

    /** Centre the pill against the corner-toggle capsule, whatever the
     *  font scale or caption label does to that capsule's height. */
    private void alignMusicPill() {
        if (musicCard == null || pillsCapsule == null) {
            return;
        }
        View bar = (View) musicCard.getParent();
        if (bar == null) {
            return;
        }
        int[] capsule = new int[2];
        int[] parent = new int[2];
        pillsCapsule.getLocationInWindow(capsule);
        bar.getLocationInWindow(parent);
        if (musicCard.getHeight() == 0 || pillsCapsule.getHeight() == 0) {
            return;
        }
        int top = capsule[1] - parent[1]
                + (pillsCapsule.getHeight() - musicCard.getHeight()) / 2;
        ViewGroup.LayoutParams glp = musicCard.getLayoutParams();
        if (glp instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) glp;
            int clamped = Math.max(0, top);
            if (lp.topMargin != clamped) {
                lp.topMargin = clamped;
                musicCard.setLayoutParams(lp);
            }
        }
    }

    private static final int MUSIC_PILL_W_DP = 176;
    private static final int MUSIC_PILL_H_DP = 44;
    private static final int MUSIC_CARD_W_DP = 356;
    private static final int MUSIC_ART_PILL_DP = 28;
    private static final int MUSIC_ART_CARD_DP = 34;

    /** Expand on focus / collapse to the corner pill on blur. */
    private void setMusicExpanded(boolean expand) {
        if (musicCard == null || musicArtistTv == null) {
            return;
        }
        float target = expand ? 1f : 0f;
        if (musicExpandAnim != null) {
            musicExpandAnim.cancel();
            musicExpandAnim = null;
        }
        if (Math.abs(musicExpandT - target) < 0.001f) {
            applyMusicExpand(target);
            return;
        }
        if (expand) {
            musicArtistTv.setVisibility(View.VISIBLE);
        }
        ValueAnimator anim = ValueAnimator.ofFloat(musicExpandT, target);
        anim.setDuration(animMs(200));
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                applyMusicExpand((float) a.getAnimatedValue());
            }
        });
        musicExpandAnim = anim;
        anim.start();
    }

    private void applyMusicExpand(float t) {
        if (musicCard == null || musicArtIv == null) {
            return;
        }
        musicExpandT = t;
        LinearLayout.LayoutParams lp =
                (LinearLayout.LayoutParams) musicCard.getLayoutParams();
        lp.width = dp(MUSIC_PILL_W_DP)
                + Math.round((dp(MUSIC_CARD_W_DP) - dp(MUSIC_PILL_W_DP)) * t);
        lp.height = dp(MUSIC_PILL_H_DP);
        musicCard.setLayoutParams(lp);
        int art = dp(MUSIC_ART_PILL_DP)
                + Math.round((dp(MUSIC_ART_CARD_DP) - dp(MUSIC_ART_PILL_DP)) * t);
        LinearLayout.LayoutParams artLp =
                (LinearLayout.LayoutParams) musicArtIv.getLayoutParams();
        artLp.width = art;
        artLp.height = art;
        musicArtIv.setLayoutParams(artLp);
        if (musicArtistTv != null) {
            musicArtistTv.setAlpha(t);
            // The artist line takes no space when collapsed, so the pill
            // is a single compact row rather than a half-empty card.
            int vis = t > 0.001f ? View.VISIBLE : View.GONE;
            if (musicArtistTv.getVisibility() != vis) {
                musicArtistTv.setVisibility(vis);
            }
        }
    }

    private View buildMusicPanel() {
        musicPanel = new FrameLayout(this);
        musicPanel.setBackgroundColor(Color.argb(130, 4, 8, 18));
        musicPanel.setVisibility(View.GONE);
        musicPanel.setFocusable(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(34), dp(28), dp(34), dp(26));
        col.setBackground(panelDrawable());

        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(col, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                dp(720), ViewGroup.LayoutParams.MATCH_PARENT);
        lp.gravity = Gravity.CENTER;
        lp.setMargins(dp(30), dp(36), dp(30), dp(36));
        musicPanel.addView(scroll, lp);

        TextView title = makeText(24, Color.WHITE, true);
        title.setText("Search songs");
        col.addView(title);

        TextView sub = makeText(12, Color.parseColor("#8FA9C9"), false);
        sub.setText("OK plays a 30 s preview right here · hold OK on a result opens it in Spotify");
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.bottomMargin = dp(14);
        col.addView(sub, subLp);

        musicSearchEdit = new EditText(this);
        musicSearchEdit.setSingleLine(true);
        musicSearchEdit.setHint("Song or artist");
        musicSearchEdit.setHintTextColor(Color.argb(140, 255, 255, 255));
        musicSearchEdit.setTextColor(Color.WHITE);
        musicSearchEdit.setTextSize(18);
        musicSearchEdit.setInputType(InputType.TYPE_CLASS_TEXT);
        musicSearchEdit.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        GradientDrawable field = new GradientDrawable();
        field.setColor(0x22FFFFFF);
        field.setCornerRadius(dp(14));
        field.setStroke(dp(1), 0x55FFFFFF);
        musicSearchEdit.setBackground(field);
        musicSearchEdit.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams editLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        editLp.bottomMargin = dp(12);
        col.addView(musicSearchEdit, editLp);
        musicSearchEdit.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH
                        || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                        && event.getAction() == KeyEvent.ACTION_DOWN)) {
                    handler.removeCallbacks(musicDebounce);
                    final String q = musicSearchEdit.getText().toString().trim();
                    if (q.length() >= 2) {
                        searchMusic(q);
                    }
                    return true;
                }
                return false;
            }
        });
        musicSearchEdit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {
            }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {
            }
            @Override public void afterTextChanged(Editable s) {
                handler.removeCallbacks(musicDebounce);
                final String q = s.toString().trim();
                if (q.length() >= 2) {
                    handler.postDelayed(musicDebounce, 650);
                }
            }
        });

        musicStatusTv = makeText(13, Color.parseColor("#8FA9C9"), false);
        musicStatusTv.setText("Type a song or artist to search.");
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.bottomMargin = dp(10);
        col.addView(musicStatusTv, stLp);

        musicResultsCol = new LinearLayout(this);
        musicResultsCol.setOrientation(LinearLayout.VERTICAL);
        col.addView(musicResultsCol, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView close = makeText(16, Color.WHITE, true);
        close.setText("Close");
        close.setPadding(dp(22), dp(13), dp(22), dp(13));
        close.setFocusable(true);
        close.setBackground(pillSelector());
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                playBack();
                closeMusicPanel();
            }
        });
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.topMargin = dp(6);
        col.addView(close, closeLp);
        return musicPanel;
    }

    private final Runnable musicDebounce = new Runnable() {
        @Override public void run() {
            if (musicSearchEdit == null) {
                return;
            }
            String q = musicSearchEdit.getText().toString().trim();
            if (q.length() >= 2 && !q.equals(lastMusicQuery)) {
                searchMusic(q);
            }
        }
    };
    private String lastMusicQuery = "";

    private void openMusicSearch() {
        if (musicPanel == null) {
            return;
        }
        hidePanels();
        musicSearchGen++;
        lastMusicQuery = "";
        musicResults.clear();
        if (musicResultsCol != null) {
            musicResultsCol.removeAllViews();
        }
        if (musicStatusTv != null) {
            musicStatusTv.setText("Type a song or artist to search.");
            musicStatusTv.setVisibility(View.VISIBLE);
        }
        if (musicSearchEdit != null) {
            musicSearchEdit.setText("");
        }
        musicPanel.setVisibility(View.VISIBLE);
        musicPanel.setAlpha(0f);
        musicPanel.setScaleX(0.97f);
        musicPanel.setScaleY(0.97f);
        musicPanel.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(animMs(200)).setInterpolator(new DecelerateInterpolator()).start();
        if (dimView != null) {
            dimView.animate().alpha(0.35f).setDuration(animMs(240)).start();
        }
        musicPanel.postDelayed(new Runnable() {
            @Override public void run() {
                if (musicSearchEdit == null || musicPanel.getVisibility() != View.VISIBLE) {
                    return;
                }
                musicSearchEdit.requestFocus();
                try {
                    android.view.inputmethod.InputMethodManager imm =
                            (android.view.inputmethod.InputMethodManager)
                                    getSystemService(INPUT_METHOD_SERVICE);
                    if (imm != null) {
                        imm.showSoftInput(musicSearchEdit, 0);
                    }
                } catch (Exception ignored) {
                }
            }
        }, 260);
    }

    private void closeMusicPanel() {
        if (musicPanel != null) {
            musicPanel.setVisibility(View.GONE);
        }
        if (dimView != null) {
            dimView.animate().alpha(0f).setDuration(animMs(200)).start();
        }
        if (musicCard != null && musicCard.getVisibility() == View.VISIBLE) {
            musicCard.requestFocus();
        } else {
            focusFirstDockCard();
        }
    }

    private void toggleSpotifyPlayer() {
        boolean on = !prefs.getBoolean(KEY_SPOTIFY_PLAYER, true);
        prefs.edit().putBoolean(KEY_SPOTIFY_PLAYER, on).apply();
        if (!on) {
            if (musicPanel != null && musicPanel.getVisibility() == View.VISIBLE) {
                hidePanels();
            }
            stopPreview();
        }
        refreshSettingValues();
        updateMusicWidget();
    }

    private void updateMusicWidget() {
        if (musicCard == null) {
            return;
        }
        boolean on = prefs.getBoolean(KEY_SPOTIFY_PLAYER, true);
        musicCard.setVisibility(on ? View.VISIBLE : View.GONE);
        if (!on) {
            return;
        }
        if (musicCurrent != null) {
            setMusicText(musicCurrent.title, musicCurrent.artist,
                    musicPlayer != null && !musicPreparing
                            ? (isPreviewPlaying() ? "Preview playing · ◀ ▶ skip" : "Preview paused · OK resume")
                            : "Preview loading…");
            updateMusicPlayIcon();
            setMusicArtUrl(musicCurrent.artUrl);
            return;
        }
        String t = NowPlayingService.title;
        String a = NowPlayingService.artist;
        if (t != null && !t.isEmpty()
                && System.currentTimeMillis() - NowPlayingService.updatedAt < 6L * 3600L * 1000L) {
            setMusicText(t, a == null ? "" : a,
                    "Spotify · ◀ ▶ skip · OK play/pause · hold OK search");
            setMusicArtBitmap(NowPlayingService.art);
            updateMusicPlayIcon();
            return;
        }
        setMusicText("Spotify", "No song playing",
                "Hold OK to search songs · ◀ ▶ skip");
        setMusicArtBitmap(null);
    }

    private void updateMusicPlayIcon() {
        if (musicPlayIv == null) {
            return;
        }
        boolean playing = musicCurrent != null && isPreviewPlaying();
        musicPlayIv.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
        musicPlayIv.setContentDescription(playing ? "Pause" : "Play");
    }

    private boolean isPreviewPlaying() {
        try {
            return musicPlayer != null && musicPlayer.isPlaying();
        } catch (Exception e) {
            return false;
        }
    }

    private void setMusicText(String title, String artist, String hint) {
        if (musicTitleTv == null) {
            return;
        }
        if (!title.equals(musicTitleTv.getText().toString())) {
            musicTitleTv.setText(title);
        }
        if (!artist.equals(musicArtistTv.getText().toString())) {
            musicArtistTv.setText(artist);
        }
        if (!hint.equals(musicHintTv.getText().toString())) {
            musicHintTv.setText(hint);
        }
    }

    private void setMusicArtUrl(String url) {
        if (musicArtIv == null) {
            return;
        }
        if (url == null || url.isEmpty()) {
            setMusicArtBitmap(null);
            return;
        }
        if (url.equals(musicArtUrlShown)) {
            return;
        }
        musicArtUrlShown = url;
        musicArtShown = null;
        loadArt(url, musicArtIv, dp(62));
    }

    private void setMusicArtBitmap(Bitmap b) {
        if (musicArtIv == null) {
            return;
        }
        if (b == musicArtShown) {
            return;
        }
        musicArtUrlShown = null;
        musicArtShown = b;
        musicArtIv.setTag(null);
        if (b == null) {
            musicArtIv.setImageDrawable(null);
        } else {
            musicArtIv.setImageBitmap(roundedArt(b, dp(62)));
        }
    }

    private void musicCardAction() {
        if (musicCurrent != null) {
            togglePreviewPlay();
        } else if (NowPlayingService.title != null
                && System.currentTimeMillis() - NowPlayingService.updatedAt < 6L * 3600L * 1000L) {
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
        } else {
            openMusicSearch();
        }
    }

    private void musicPrev() {
        if (musicCurrent != null && musicQueue.size() > 1) {
            playPreviewAt((musicIndex - 1 + musicQueue.size()) % musicQueue.size());
        } else if (musicCurrent == null) {
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS);
        }
    }

    private void musicNext() {
        if (musicCurrent != null && musicQueue.size() > 1) {
            playPreviewAt((musicIndex + 1) % musicQueue.size());
        } else if (musicCurrent == null) {
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT);
        }
    }

    private void sendMediaKey(int code) {
        try {
            android.media.AudioManager am =
                    (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
            if (am == null) {
                return;
            }
            long t = SystemClock.uptimeMillis();
            am.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0));
            am.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0));
        } catch (Exception ignored) {
        }
    }

    private void togglePreviewPlay() {
        if (musicPlayer == null || musicPreparing) {
            return;
        }
        try {
            if (musicPlayer.isPlaying()) {
                musicPlayer.pause();
            } else {
                musicPlayer.start();
            }
        } catch (Exception ignored) {
        }
        updateMusicWidget();
    }

    private void playTrackFromResults(MusicSearch.Track tr) {
        musicQueue.clear();
        musicQueue.addAll(musicResults);
        if (musicQueue.indexOf(tr) < 0) {
            musicQueue.clear();
            musicQueue.add(tr);
        }
        int idx = musicQueue.indexOf(tr);
        if (musicPanel != null && musicPanel.getVisibility() == View.VISIBLE) {
            closeMusicPanel();
        }
        playPreviewAt(idx);
    }

    private void playPreviewAt(int index) {
        if (index < 0 || index >= musicQueue.size()) {
            return;
        }
        final MusicSearch.Track tr = musicQueue.get(index);
        stopPreview();
        musicIndex = index;
        musicCurrent = tr;
        updateMusicWidget();
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            mp.setDataSource(tr.previewUrl);
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer p) {
                    if (p != musicPlayer) {
                        return;
                    }
                    musicPreparing = false;
                    try {
                        p.start();
                    } catch (Exception ignored) {
                    }
                    updateMusicWidget();
                }
            });
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer p) {
                    if (p != musicPlayer) {
                        return;
                    }
                    if (musicQueue.size() > 1) {
                        musicNext();
                    } else {
                        stopPreview();
                    }
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer p, int what, int extra) {
                    if (p == musicPlayer) {
                        toast("Preview unavailable");
                        stopPreview();
                    }
                    return true;
                }
            });
            musicPlayer = mp;
            musicPreparing = true;
            mp.prepareAsync();
        } catch (Exception e) {
            toast("Could not play preview");
            stopPreview();
        }
    }

    private void stopPreview() {
        MediaPlayer p = musicPlayer;
        musicPlayer = null;
        musicPreparing = false;
        musicIndex = -1;
        musicCurrent = null;
        if (p != null) {
            try {
                p.stop();
            } catch (Exception ignored) {
            }
            try {
                p.release();
            } catch (Exception ignored) {
            }
        }
        updateMusicWidget();
    }

    private void openInSpotify(MusicSearch.Track tr) {
        Uri uri = Uri.parse("spotify:search:" + Uri.encode(tr.spotifyQuery()));
        PackageManager pm = getPackageManager();
        String[] pkgs = {"com.spotify.tv.android", "com.spotify.music"};
        for (String pkg : pkgs) {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, uri);
                i.setPackage(pkg);
                if (i.resolveActivity(pm) != null) {
                    HomeKeyService.suppressRedirect(8000);
                    playSelect();
                    startActivity(i);
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        toast("Spotify is not installed on this TV");
    }

    private void searchMusic(final String query) {
        lastMusicQuery = query;
        final int gen = ++musicSearchGen;
        if (musicStatusTv != null) {
            musicStatusTv.setText("Searching…");
            musicStatusTv.setVisibility(View.VISIBLE);
        }
        if (musicResultsCol != null) {
            musicResultsCol.removeAllViews();
        }
        new Thread(new Runnable() {
            @Override public void run() {
                final List<MusicSearch.Track> got = MusicSearch.search(query);
                handler.post(new Runnable() {
                    @Override public void run() {
                        if (gen != musicSearchGen || musicPanel == null
                                || musicPanel.getVisibility() != View.VISIBLE) {
                            return;
                        }
                        musicResults.clear();
                        musicResults.addAll(got);
                        renderMusicResults();
                    }
                });
            }
        }).start();
    }

    private void renderMusicResults() {
        if (musicResultsCol == null) {
            return;
        }
        musicResultsCol.removeAllViews();
        if (musicResults.isEmpty()) {
            if (musicStatusTv != null) {
                musicStatusTv.setText("No matches — try another spelling.");
                musicStatusTv.setVisibility(View.VISIBLE);
            }
            return;
        }
        if (musicStatusTv != null) {
            musicStatusTv.setVisibility(View.GONE);
        }
        for (int i = 0; i < musicResults.size(); i++) {
            final MusicSearch.Track tr = musicResults.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setFocusable(true);
            row.setBackground(pillSelector());

            ImageView art = new ImageView(this);
            loadArt(tr.artUrl, art, dp(54));
            row.addView(art, new LinearLayout.LayoutParams(dp(54), dp(54)));

            LinearLayout tc = new LinearLayout(this);
            tc.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tcLp.leftMargin = dp(14);
            row.addView(tc, tcLp);

            TextView tt = makeText(15, Color.WHITE, true);
            tt.setText(tr.title);
            tt.setMaxLines(1);
            tt.setEllipsize(TextUtils.TruncateAt.END);
            tc.addView(tt);

            TextView st = makeText(12, Color.parseColor("#8FA9C9"), false);
            String sub = tr.artist;
            if (tr.album != null && !tr.album.isEmpty()) {
                sub = sub + " · " + tr.album;
            }
            st.setText(sub);
            st.setMaxLines(1);
            st.setEllipsize(TextUtils.TruncateAt.END);
            tc.addView(st);

            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    playSelect();
                    playTrackFromResults(tr);
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    openInSpotify(tr);
                    return true;
                }
            });
            row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean hasFocus) {
                    if (hasFocus) {
                        playTick();
                    }
                    v.animate().scaleX(hasFocus ? 1.02f : 1f)
                            .scaleY(hasFocus ? 1.02f : 1f).setDuration(animMs(150))
                            .setInterpolator(new DecelerateInterpolator()).start();
                }
            });
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dp(8);
            musicResultsCol.addView(row, rowLp);
        }
    }

    private void loadArt(final String url, final ImageView iv, final int sizePx) {
        if (url == null || url.isEmpty()) {
            return;
        }
        Bitmap cached;
        synchronized (artCache) {
            cached = artCache.get(url);
        }
        if (cached != null) {
            iv.setImageBitmap(cached);
            return;
        }
        iv.setTag(url);
        iv.setImageDrawable(null);
        new Thread(new Runnable() {
            @Override public void run() {
                final Bitmap b = fetchArt(url, sizePx);
                if (b == null) {
                    return;
                }
                synchronized (artCache) {
                    if (artCache.size() > 30) {
                        artCache.clear();
                    }
                    artCache.put(url, b);
                }
                handler.post(new Runnable() {
                    @Override public void run() {
                        if (url.equals(iv.getTag())) {
                            iv.setImageBitmap(b);
                        }
                    }
                });
            }
        }).start();
    }

    private static Bitmap fetchArt(String url, int sizePx) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(12000);
            c.setRequestProperty("User-Agent", "LiquidTVLauncher/1.9");
            if (c.getResponseCode() != 200) {
                return null;
            }
            InputStream in = c.getInputStream();
            Bitmap src = BitmapFactory.decodeStream(in);
            in.close();
            if (src == null) {
                return null;
            }
            Bitmap out = roundedArt(src, sizePx);
            if (out != src) {
                src.recycle();
            }
            return out;
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    /** Centre-crops to a square and clips rounded corners (Apple-ish tile). */
    private static Bitmap roundedArt(Bitmap src, int size) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        RectF r = new RectF(0, 0, size, size);
        Path path = new Path();
        path.addRoundRect(r, size * 0.26f, size * 0.26f, Path.Direction.CW);
        canvas.clipPath(path);
        float s = Math.max(size / (float) src.getWidth(), size / (float) src.getHeight());
        float w = src.getWidth() * s;
        float h = src.getHeight() * s;
        RectF dst = new RectF((size - w) / 2f, (size - h) / 2f,
                (size + w) / 2f, (size + h) / 2f);
        canvas.drawBitmap(src, null, dst, paint);
        return out;
    }

    private final Runnable musicTick = new Runnable() {
        @Override public void run() {
            updateMusicWidget();
            handler.postDelayed(this, 1500);
        }
    };

    // ------------------------------------------------------- button mapper

    private View buildButtonPanel() {
        buttonPanel = new FrameLayout(this);
        buttonPanel.setBackgroundColor(Color.argb(130, 4, 8, 18));
        buttonPanel.setVisibility(View.GONE);
        buttonPanel.setFocusable(true);

        buttonCol = new LinearLayout(this);
        buttonCol.setOrientation(LinearLayout.VERTICAL);
        buttonCol.setPadding(dp(34), dp(28), dp(34), dp(26));
        buttonCol.setBackground(panelDrawable());
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(buttonCol, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                dp(640), ViewGroup.LayoutParams.MATCH_PARENT);
        lp.gravity = Gravity.CENTER;
        lp.setMargins(dp(30), dp(36), dp(30), dp(36));
        buttonPanel.addView(scroll, lp);
        return buttonPanel;
    }

    /** Settings → Remote button mapper: list / button detail / action picker /
     *  app picker all render into the same scrollable glass panel. */
    private void openButtonMapper() {
        hidePanels();
        buttonView = 0;
        buttonPanel.setVisibility(View.VISIBLE);
        if (dimView != null) {
            dimView.animate().alpha(0.35f).setDuration(animMs(240)).start();
        }
        renderButtonPanel();
    }

    private void renderButtonPanel() {
        if (buttonCol == null) {
            return;
        }
        buttonCol.removeAllViews();
        if (buttonView == 0) {
            renderButtonList();
        } else if (buttonView == 1) {
            renderButtonDetail();
        } else if (buttonView == 2) {
            renderActionPicker();
        } else {
            renderAppPicker();
        }
        buttonPanel.post(new Runnable() {
            @Override public void run() {
                requestFirstChildFocus(buttonCol);
            }
        });
    }

    private void addMapperHeader(String title, String hint) {
        TextView t = makeText(23, Color.WHITE, true);
        t.setText(title);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.bottomMargin = dp(2);
        buttonCol.addView(t, tLp);
        if (hint != null && !hint.isEmpty()) {
            TextView h = makeText(12, Color.parseColor("#8FA9C9"), false);
            h.setText(hint);
            h.setLineSpacing(dp(2), 1f);
            LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hLp.bottomMargin = dp(14);
            buttonCol.addView(h, hLp);
        }
    }

    private void addMapperRow(String title, String subtitle, final Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(22), dp(11), dp(22), dp(11));
        row.setFocusable(true);
        row.setBackground(pillSelector());
        TextView t = makeText(16, Color.WHITE, true);
        t.setText(title);
        row.addView(t);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = makeText(12, Color.parseColor("#8FA9C9"), false);
            s.setText(subtitle);
            s.setMaxLines(1);
            s.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = dp(2);
            row.addView(s, sLp);
        }
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                playSelect();
                action.run();
            }
        });
        row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) {
                    playTick();
                }
                v.animate().scaleX(hasFocus ? 1.02f : 1f)
                        .scaleY(hasFocus ? 1.02f : 1f).setDuration(animMs(150))
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        buttonCol.addView(row, lp);
    }

    private void renderButtonList() {
        addMapperHeader("Remote buttons",
                "Map a remote button to single (1×), double (2×) or triple (3×) tap actions. "
                        + "Works over any app via the accessibility service; unmapped buttons pass through.");
        for (int i = 0; i < ButtonMapper.KEYS.length; i++) {
            final int kc = ButtonMapper.KEYS[i];
            addMapperRow(ButtonMapper.KEY_LABELS[i],
                    ButtonMapper.summary(this, prefs, kc),
                    new Runnable() {
                        @Override public void run() {
                            buttonKey = kc;
                            buttonView = 1;
                            renderButtonPanel();
                        }
                    });
        }
        addMapperRow("Close", "Back to the launcher", new Runnable() {
            @Override public void run() {
                buttonPanel.setVisibility(View.GONE);
                if (dimView != null) {
                    dimView.animate().alpha(0f).setDuration(animMs(180)).start();
                }
                focusFirstDockCard();
            }
        });
    }

    private void renderButtonDetail() {
        addMapperRow("‹ All buttons", "Back to the button list", new Runnable() {
            @Override public void run() {
                buttonView = 0;
                renderButtonPanel();
            }
        });
        addMapperHeader(ButtonMapper.keyLabel(buttonKey),
                ButtonMapper.hasMultiTap(prefs, buttonKey)
                        ? "Multi-tap is on: single taps wait ~0.4 s so double/triple taps can be detected."
                        : "Tap a slot to choose what this button does.");
        final String[] tapNames = {"Single tap (1×)", "Double tap (2×)", "Triple tap (3×)"};
        for (int t = 1; t <= 3; t++) {
            final int tap = t;
            String action = ButtonMapper.get(prefs, buttonKey, tap);
            addMapperRow(tapNames[t - 1],
                    ButtonMapper.actionLabel(this, action),
                    new Runnable() {
                        @Override public void run() {
                            buttonTap = tap;
                            buttonView = 2;
                            renderButtonPanel();
                        }
                    });
        }
        addMapperRow("Reset this button", "Back to default mapping", new Runnable() {
            @Override public void run() {
                ButtonMapper.reset(prefs, buttonKey);
                toast(ButtonMapper.keyLabel(buttonKey) + " reset");
                renderButtonPanel();
            }
        });
    }

    private void renderActionPicker() {
        addMapperRow("‹ " + ButtonMapper.keyLabel(buttonKey) + " · "
                        + (buttonTap == 1 ? "1×" : buttonTap == 2 ? "2×" : "3×"),
                "Back to the button's slots", new Runnable() {
                    @Override public void run() {
                        buttonView = 1;
                        renderButtonPanel();
                    }
                });
        addMapperHeader("Choose action", null);
        final String current = ButtonMapper.get(prefs, buttonKey, buttonTap);
        for (int i = 0; i < ButtonMapper.ACTIONS.length; i++) {
            final String action = ButtonMapper.ACTIONS[i];
            boolean selected = action.equals(current);
            addMapperRow((selected ? "✓ " : "") + ButtonMapper.ACTION_LABELS[i],
                    null,
                    new Runnable() {
                        @Override public void run() {
                            ButtonMapper.set(prefs, buttonKey, buttonTap, action);
                            buttonView = 1;
                            renderButtonPanel();
                        }
                    });
        }
        boolean launchSelected = current.startsWith(ButtonMapper.ACTION_LAUNCH_PREFIX);
        addMapperRow((launchSelected ? "✓ " : "") + "Launch app…",
                launchSelected ? ButtonMapper.actionLabel(this, current) : "Pick an installed app",
                new Runnable() {
                    @Override public void run() {
                        buttonView = 3;
                        renderButtonPanel();
                    }
                });
    }

    private void renderAppPicker() {
        addMapperRow("‹ Choose action", "Back to the action list", new Runnable() {
            @Override public void run() {
                buttonView = 2;
                renderButtonPanel();
            }
        });
        addMapperHeader("Launch app", null);
        final String current = ButtonMapper.get(prefs, buttonKey, buttonTap);
        List<ButtonMapper.AppChoice> apps = ButtonMapper.launchableApps(this);
        if (apps.isEmpty()) {
            TextView none = makeText(14, Color.parseColor("#8FA9C9"), false);
            none.setText("No launchable apps found");
            buttonCol.addView(none);
            return;
        }
        for (final ButtonMapper.AppChoice app : apps) {
            final String action = ButtonMapper.ACTION_LAUNCH_PREFIX + app.pkg;
            addMapperRow((action.equals(current) ? "✓ " : "") + app.label, app.pkg,
                    new Runnable() {
                        @Override public void run() {
                            ButtonMapper.set(prefs, buttonKey, buttonTap, action);
                            buttonView = 1;
                            renderButtonPanel();
                        }
                    });
        }
    }

    /** D-pad/keyboard Back inside the mapper: returns true if we moved up a
     *  view, false when already at the button list (caller closes the panel). */
    private boolean buttonBack() {
        if (buttonView == 0) {
            return false;
        }
        if (buttonView == 3) {
            buttonView = 2;
        } else if (buttonView == 2) {
            buttonView = 1;
        } else {
            buttonView = 0;
        }
        renderButtonPanel();
        return true;
    }

    /** Moves a dock app one slot left/right by rewriting the pinned-order
     *  prefix (dock order = pins first, then the remaining shelf). */
    private boolean moveDockItem(AppItem item, int dir) {
        int idx = dockApps.indexOf(item);
        if (idx < 0) {
            return false;
        }
        int target = idx + dir;
        if (target < 0 || target >= dockApps.size()) {
            playBack();
            toast(dir < 0 ? "Already first" : "Already last");
            return false;
        }
        List<String> order = new ArrayList<>();
        for (AppItem a : dockApps) {
            order.add(a.pkg);
        }
        Collections.swap(order, idx, target);
        int len = Math.max(pinnedOrder().size(), Math.max(idx, target) + 1);
        List<String> pins = new ArrayList<>(
                order.subList(0, Math.min(len, order.size())));
        prefs.edit().putString(KEY_PINNED, TextUtils.join(",", pins)).apply();
        rebuildDockApps();
        buildDock();
        if (drawerAdapter != null) {
            drawerAdapter.notifyDataSetChanged();
        }
        return true;
    }

    private void openAppInfo(AppItem item) {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(Uri.parse("package:" + item.pkg));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            HomeKeyService.suppressRedirect(10000);
            startActivity(i);
        } catch (Exception e) {
            toast("App info unavailable");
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
        if (!prefs.getBoolean(KEY_PHOTO_AUTO, true)) {
            return; // still wallpaper, but no rotation
        }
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
                    Environment.DIRECTORY_PICTURES), "LiquidTV");
            dirs.add(pub);
        } catch (Exception ignored) {
        }
        try {
            // Pre-rename photo folder: keep showing existing family photos.
            File legacy = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_PICTURES), "Xfire");
            if (!dirs.contains(legacy)) {
                dirs.add(legacy);
            }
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

    // ---------------------------------------------------- online wallpapers

    private int wallpaperSource() {
        int s = prefs.getInt(KEY_WALLPAPER_SOURCE, 0);
        return Math.max(0, Math.min(s, WALLPAPER_SOURCES.length - 1));
    }

    private int wallpaperTheme() {
        int t = prefs.getInt(KEY_WALLPAPER_THEME, 0);
        return Math.max(0, Math.min(t, WallpaperSource.THEMES.length - 1));
    }

    /** Keep three wallpapers ready so a transition never waits on the network. */
    private void ensureOnlineQueue() {
        if (wallpaperSource() == 0) {
            return;
        }
        synchronized (onlineLock) {
            if (onlineFetching || onlineQueue.size() >= 3) {
                return;
            }
            onlineFetching = true;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                List<File> got = WallpaperSource.fetch(
                        MainActivity.this, 3, wallpaperTheme());
                synchronized (onlineLock) {
                    onlineQueue.addAll(got);
                    onlineFetching = false;
                }
            }
        }).start();
    }

    /** Next queued wallpaper, fetching one batch inline if the queue is dry. */
    private File nextOnlineFile() {
        synchronized (onlineLock) {
            if (!onlineQueue.isEmpty()) {
                File f = onlineQueue.remove(0);
                ensureOnlineQueue();
                return f;
            }
        }
        List<File> got = WallpaperSource.fetch(this, 3, wallpaperTheme());
        if (got.isEmpty()) {
            return null;
        }
        synchronized (onlineLock) {
            onlineQueue.addAll(got.subList(1, got.size()));
        }
        ensureOnlineQueue();
        return got.get(0);
    }

    private void showNextPhoto() {
        if (photoLoading) {
            return;
        }
        photoLoading = true;
        final int source = wallpaperSource();
        // Network fetch, decode and blur all happen off the main thread; only
        // the crossfade runs on UI.
        new Thread(new Runnable() {
            @Override public void run() {
                final List<File> photos = source == 1
                        ? Collections.<File>emptyList() : scanPhotos();
                wallpaperTick++;
                File file = null;
                String caption = null;
                boolean wantOnline = source == 1
                        || (source == 2 && (photos.isEmpty() || (wallpaperTick % 2) == 0));
                if (wantOnline) {
                    file = nextOnlineFile();
                }
                if (file == null && !photos.isEmpty()) {
                    photoPos = (photoPos + 1) % photos.size();
                    file = photos.get(photoPos);
                    caption = computeCaption(file);
                }
                if (file == null) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            photoLoading = false;
                            clearWallpaperNow();
                        }
                    });
                    return;
                }
                final Bitmap bmp = decodeSampled(file, 1920, 1080);
                final int accent = bmp != null ? computeAccent(bmp)
                        : Color.parseColor("#0A1A33");
                final String cap = caption;
                final Bitmap blur = bmp != null ? frostBlur(bmp) : null;
                handler.post(new Runnable() {
                    @Override public void run() {
                        photoLoading = false;
                        if (bmp != null) {
                            applyPhotoBitmap(bmp, accent, cap, blur);
                        }
                        ensureOnlineQueue();
                    }
                });
            }
        }).start();
    }

    /** No wallpaper available: fall back to the aurora backdrop. */
    private void clearWallpaperNow() {
        photoA.setAlpha(0f);
        photoB.setAlpha(0f);
        if (kenBurnsAnimator != null) {
            kenBurnsAnimator.cancel();
            kenBurnsAnimator = null;
        }
        if (photoGlowView != null) {
            photoGlowView.animate().alpha(0f).setDuration(600).start();
        }
        if (photoParallaxAnim != null) {
            photoParallaxAnim.cancel();
        }
        photoParallaxPx = 0f;
        photoLayer.setTranslationX(0f);
        if (aurora != null) {
            aurora.setBackdropVisible(true);
        }
        applyBackdrop(null);
        photoShown = false;
    }

    /** Cheap frosted backdrop: 1/10-scale bitmap + two box-blur passes. */
    private static Bitmap frostBlur(Bitmap src) {
        try {
            int w = 180;
            int h = Math.max(1, Math.round(w * src.getHeight() / (float) src.getWidth()));
            Bitmap small = Bitmap.createScaledBitmap(src, w, h, true);
            int[] px = new int[w * h];
            small.getPixels(px, 0, w, 0, 0, w, h);
            small.recycle();
            boxBlur(px, w, h, 3);
            boxBlur(px, w, h, 3);
            return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Separable box blur (horizontal then vertical), clamped at the edges. */
    private static void boxBlur(int[] px, int w, int h, int r) {
        int[] tmp = new int[px.length];
        int span = 2 * r + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int a = 0, rr = 0, gg = 0, bb = 0;
                for (int dx = -r; dx <= r; dx++) {
                    int sx = Math.max(0, Math.min(w - 1, x + dx));
                    int c = px[row + sx];
                    a += (c >>> 24) & 0xFF;
                    rr += (c >> 16) & 0xFF;
                    gg += (c >> 8) & 0xFF;
                    bb += c & 0xFF;
                }
                tmp[row + x] = ((a / span) << 24) | ((rr / span) << 16)
                        | ((gg / span) << 8) | (bb / span);
            }
        }
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                int a = 0, rr = 0, gg = 0, bb = 0;
                for (int dy = -r; dy <= r; dy++) {
                    int sy = Math.max(0, Math.min(h - 1, y + dy));
                    int c = tmp[sy * w + x];
                    a += (c >>> 24) & 0xFF;
                    rr += (c >> 16) & 0xFF;
                    gg += (c >> 8) & 0xFF;
                    bb += c & 0xFF;
                }
                px[y * w + x] = ((a / span) << 24) | ((rr / span) << 16)
                        | ((gg / span) << 8) | (bb / span);
            }
        }
    }

    /** Push the blurred wallpaper into every glass surface. */
    private void applyBackdrop(Bitmap blur) {
        blurBackdrop = blur;
        if (dockGlassBg != null) {
            dockGlassBg.setBackdrop(blur);
        }
        if (clockGlassBg != null) {
            clockGlassBg.setBackdrop(blur);
        }
        if (pillsGlassBg != null) {
            pillsGlassBg.setBackdrop(blur);
        }
        if (musicGlassBg != null) {
            musicGlassBg.setBackdrop(blur);
        }
        for (GlassDrawable g : dockRowGlass) {
            g.setBackdrop(blur);
        }
    }

    private void applyPhotoBitmap(Bitmap bmp, int accent, String caption, Bitmap blur) {
        if (aurora != null) {
            aurora.setBackdropVisible(false); // motes only, over the photo
        }
        applyBackdrop(blur);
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
        // Adaptive ambient scrim: tint the dock gradient + aurora motes to the photo.
        if (dockScrimGradient != null) {
            int r = Color.red(accent) * 35 / 100;
            int g = Color.green(accent) * 35 / 100;
            int b = Color.blue(accent) * 35 / 100;
            dockScrimGradient.setColors(new int[]{Color.argb(140, r, g, b), Color.argb(0, r, g, b)});
        }
        if (aurora != null) {
            int lr = (Color.red(accent) + 255) / 2;
            int lg = (Color.green(accent) + 255) / 2;
            int lb = (Color.blue(accent) + 255) / 2;
            aurora.setMoteTint(Color.rgb(lr, lg, lb));
        }
        // Photo-driven ambience: the light-leak wash takes the photo's
        // accent so photo, motes and dock scrim share one palette.
        if (photoGlowView != null) {
            photoGlowView.setGlowColor(accent);
            photoGlowView.animate().cancel();
            photoGlowView.animate().alpha(1f)
                    .setDuration(animationsOn() ? 1400 : 0).start();
        }
        if (photoCaptionTv != null) {
            if (caption != null && !caption.isEmpty()) {
                photoCaptionTv.setText(caption);
                photoCaptionTv.setVisibility(View.VISIBLE);
                photoCaptionTv.setAlpha(0f);
                photoCaptionTv.animate().alpha(1f).setStartDelay(600).setDuration(800).start();
            } else {
                photoCaptionTv.setVisibility(View.GONE);
            }
        }
        startKenBurns(incoming);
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

    private boolean animationsOn() {
        try {
            return Settings.Global.getInt(getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1) != 0;
        } catch (Exception e) {
            return true;
        }
    }

    /** Slow 1.0x -> 1.06x zoom + drift over the slideshow interval (Ken Burns). */
    private void startKenBurns(ImageView view) {
        startKenBurns(view, photoPos);
    }

    private void startKenBurns(ImageView view, int seed) {
        if (kenBurnsAnimator != null) {
            kenBurnsAnimator.cancel();
            kenBurnsAnimator = null;
        }
        view.setScaleX(1f);
        view.setScaleY(1f);
        view.setTranslationX(0f);
        view.setTranslationY(0f);
        if (!animationsOn()) {
            return;
        }
        int secs = prefs.getInt(KEY_PHOTO_SECS, 60);
        long duration = secs > 0 ? secs * 1000L : 60000L;
        int w = view.getWidth() > 0 ? view.getWidth() : getResources().getDisplayMetrics().widthPixels;
        int h = view.getHeight() > 0 ? view.getHeight() : getResources().getDisplayMetrics().heightPixels;
        int dir = Math.floorMod(seed, 4);
        view.setPivotX(w * ((dir == 1 || dir == 2) ? 0.78f : 0.22f));
        view.setPivotY(h * ((dir == 2 || dir == 3) ? 0.78f : 0.22f));
        float dx = w * 0.02f * ((dir % 2 == 0) ? -1f : 1f);
        float dy = h * 0.02f * (dir < 2 ? 1f : -1f);
        AnimatorSet set = new AnimatorSet();
        set.playTogether(
                ObjectAnimator.ofFloat(view, "scaleX", 1f, 1.07f),
                ObjectAnimator.ofFloat(view, "scaleY", 1f, 1.07f),
                ObjectAnimator.ofFloat(view, "translationX", 0f, dx),
                ObjectAnimator.ofFloat(view, "translationY", 0f, dy));
        set.setDuration(duration);
        set.setInterpolator(new LinearInterpolator());
        kenBurnsAnimator = set;
        set.start();
    }

    /** Average colour of the photo's lower half, from a 16x16 thumbnail. */
    private int computeAccent(Bitmap bmp) {
        try {
            Bitmap small = Bitmap.createScaledBitmap(bmp, 16, 16, true);
            int[] px = new int[16 * 16];
            small.getPixels(px, 0, 16, 0, 0, 16, 16);
            small.recycle();
            long r = 0;
            long g = 0;
            long b = 0;
            int n = 0;
            for (int y = 8; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int c = px[y * 16 + x];
                    r += Color.red(c);
                    g += Color.green(c);
                    b += Color.blue(c);
                    n++;
                }
            }
            if (n == 0) {
                return Color.parseColor("#0A1A33");
            }
            return Color.rgb((int) (r / n), (int) (g / n), (int) (b / n));
        } catch (Exception e) {
            return Color.parseColor("#0A1A33");
        }
    }

    /** "Goa Trip • Dec 2025" from filename + EXIF date, or whichever exists. */
    private String computeCaption(File file) {
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            name = name.substring(0, dot);
        }
        String cleaned = name.replace('_', ' ').replace('-', ' ').trim().replaceAll("\\s+", " ");
        String lower = cleaned.toLowerCase(Locale.US);
        String title = null;
        if (!lower.startsWith("img") && !lower.startsWith("dsc") && !lower.startsWith("pxl")
                && !lower.startsWith("vid") && cleaned.length() > 2) {
            title = cleaned;
        }
        String date = null;
        try {
            ExifInterface exif = new ExifInterface(file.getAbsolutePath());
            String dt = exif.getAttribute("DateTimeOriginal");
            if (dt == null) {
                dt = exif.getAttribute(ExifInterface.TAG_DATETIME);
            }
            if (dt != null) {
                java.text.SimpleDateFormat in = new java.text.SimpleDateFormat(
                        "yyyy:MM:dd HH:mm:ss", Locale.US);
                java.util.Date parsed = in.parse(dt.trim());
                if (parsed != null) {
                    date = new java.text.SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(parsed);
                }
            }
        } catch (Exception ignored) {
        }
        if (title != null && date != null) {
            return title + " • " + date;
        }
        if (title != null) {
            return title;
        }
        return date != null ? date : "";
    }

    // ------------------------------------------------------------------ clock

    private final Runnable clockRunnable = new Runnable() {
        @Override public void run() {
            updateClock();
            handler.postDelayed(this, 15000);
        }
    };

    private ImageView makeStatusIcon(int resId) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(resId);
        iv.setAlpha(0.55f);
        iv.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(14), dp(14));
        lp.rightMargin = dp(8);
        iv.setLayoutParams(lp);
        return iv;
    }

    /** Refreshes the tiny clock status icons: Wi-Fi connected, Bluetooth
     *  A2DP/Headset connected, Private DNS pinned to a hostname. */
    private void refreshStatusIcons() {
        if (statusWifiIv == null) {
            return;
        }
        boolean wifi = false;
        try {
            WifiManager wm = (WifiManager) getSystemService(WIFI_SERVICE);
            wifi = wm != null && wm.isWifiEnabled()
                    && wm.getConnectionInfo() != null
                    && wm.getConnectionInfo().getNetworkId() != -1;
        } catch (Exception ignored) {
        }
        statusWifiIv.setVisibility(wifi ? View.VISIBLE : View.GONE);
        boolean bt = false;
        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            bt = adapter != null && adapter.isEnabled()
                    && (adapter.getProfileConnectionState(BluetoothProfile.A2DP)
                            == BluetoothAdapter.STATE_CONNECTED
                        || adapter.getProfileConnectionState(BluetoothProfile.HEADSET)
                            == BluetoothAdapter.STATE_CONNECTED);
        } catch (Exception ignored) {
        }
        statusBtIv.setVisibility(bt ? View.VISIBLE : View.GONE);
        boolean dns = false;
        try {
            dns = "hostname".equals(Settings.Global.getString(
                    getContentResolver(), "private_dns_mode"));
        } catch (Exception ignored) {
        }
        statusDnsIv.setVisibility(dns ? View.VISIBLE : View.GONE);
        statusRow.setVisibility(
                (wifi || bt || dns) ? View.VISIBLE : View.INVISIBLE);
    }

    private void updateClock() {
        Date now = new Date();
        int hour = Integer.parseInt(new SimpleDateFormat("H", Locale.getDefault()).format(now));
        String greeting = hour < 12 ? "Good morning" : (hour < 17 ? "Good afternoon" : "Good evening");
        greetingTv.setText(greeting);
        clockTv.setText(new SimpleDateFormat(
                prefs.getBoolean(KEY_CLOCK_24, false) ? "H:mm" : "h:mm",
                Locale.getDefault()).format(now));
        dateTv.setText(new SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now));
        int minute = java.util.Calendar.getInstance().get(java.util.Calendar.MINUTE);
        if (lastClockMinute != -1 && minute != lastClockMinute && animationsOn()) {
            clockTv.setTranslationY(dp(8));
            clockTv.setAlpha(0f);
            clockTv.animate().translationY(0f).alpha(1f).setDuration(180)
                    .setInterpolator(new DecelerateInterpolator()).start();
        }
        refreshStatusIcons();
        lastClockMinute = minute;
    }

    // ---------------------------------------------------------- startup

    /** Breathing loop for the splash wordmark: gentle scale + alpha pulse. */
    private void startBreathingLogo() {
        stopBreathingLogo();
        if (splashWord == null) {
            return;
        }
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(splashWord, "scaleX", 1f, 1.07f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(splashWord, "scaleY", 1f, 1.07f);
        ObjectAnimator alpha = ObjectAnimator.ofFloat(splashWord, "alpha", 1f, 0.8f);
        for (ObjectAnimator child : new ObjectAnimator[]{scaleX, scaleY, alpha}) {
            child.setDuration(1400);
            child.setInterpolator(new AccelerateDecelerateInterpolator());
            child.setRepeatMode(ValueAnimator.REVERSE);
            child.setRepeatCount(ValueAnimator.INFINITE);
        }
        breathingAnimator = new AnimatorSet();
        breathingAnimator.playTogether(scaleX, scaleY, alpha);
        breathingAnimator.start();
    }

    private void stopBreathingLogo() {
        if (breathingAnimator != null) {
            breathingAnimator.cancel();
            breathingAnimator = null;
        }
    }

    /** Plays the ~3.6s startup cue (res/raw/ps5_start.mp3) on the media
     *  stream, so the remote volume controls it; respects the UI sounds
     *  toggle. Released on completion, on pause, and on destroy. */
    private void playStartupSound() {
        if (!soundOn() || startupPlayer != null) {
            return;
        }
        try {
            android.content.res.AssetFileDescriptor fd =
                    getResources().openRawResourceFd(R.raw.ps5_start);
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            mp.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
            fd.close();
            mp.setLooping(false);
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer p) {
                    try {
                        p.start();
                    } catch (Exception ignored) {
                    }
                }
            });
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer p) {
                    p.release();
                    if (startupPlayer == p) {
                        startupPlayer = null;
                    }
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer p, int what, int extra) {
                    p.release();
                    if (startupPlayer == p) {
                        startupPlayer = null;
                    }
                    return true;
                }
            });
            startupPlayer = mp;
            mp.prepareAsync();
        } catch (Exception ignored) {
            startupPlayer = null;
        }
    }

    private void stopStartupSound() {
        if (startupPlayer != null) {
            try {
                startupPlayer.stop();
            } catch (Exception ignored) {
            }
            try {
                startupPlayer.release();
            } catch (Exception ignored) {
            }
            startupPlayer = null;
        }
    }

    /**
     * Cold-start sequence, played once from the first onResume (after
     * fadeHud(1f) has run, so its container fades do not clash): the splash
     * wordmark fades in over black, the splash lifts away, then the aurora
     * backdrop fades in, the greeting/clock/date drop in staggered, the
     * top-right icon pills cascade in, and the hint rises last. The dock
     * cards' cascade is deferred while the splash covers the screen and is
     * replayed by runStartupCascade(). Returning via Home does not replay it.
     */
    private void playStartupAnimation() {
        if (!animationsOn()) {
            if (splashView != null) {
                splashView.setVisibility(View.GONE);
            }
            resetStartup(aurora);
            resetStartup(clockCapsule);
            resetStartup(pillsCapsule);
            resetStartup(greetingTv);
            resetStartup(clockTv);
            resetStartup(dateTv);
            resetStartup(hudHint);
            if (hudButtons != null) {
                hudButtons.animate().cancel();
                hudButtons.setAlpha(1f);
                for (int i = 0; i < ((ViewGroup) hudButtons).getChildCount(); i++) {
                    resetStartup(((ViewGroup) hudButtons).getChildAt(i));
                }
            }
            // Animations off: no deferred dock wave — reveal cards at once.
            splashBlocking = false;
            dockEntrancePending = false;
            for (int i = 0; i < dockCards.size(); i++) {
                View c = dockCards.get(i);
                c.animate().cancel();
                c.setAlpha(1f);
                c.setTranslationY(0f);
            }
            return;
        }
        // Splash: startup sound starts with the wordmark fading in; the
        // wordmark then breathes (scale + alpha pulse) while the ~3.6s cue
        // plays, and the whole splash lifts away into the cascade.
        playStartupSound();
        splashWord.setAlpha(0f);
        splashWord.setScaleX(1f);
        splashWord.setScaleY(1f);
        splashWord.animate().alpha(1f).setStartDelay(150).setDuration(450)
                .setInterpolator(new DecelerateInterpolator())
                .setListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator animation) {
                        startBreathingLogo();
                    }
                }).start();
        splashView.animate().alpha(0f).setStartDelay(2600).setDuration(700)
                .setInterpolator(new AccelerateInterpolator())
                .setListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator animation) {
                        stopBreathingLogo();
                        splashView.setVisibility(View.GONE);
                        runStartupCascade();
                    }
                }).start();
    }

    /** Entrance cascade underneath the splash (see playStartupAnimation). */
    private void runStartupCascade() {
        if (startupCascadeStarted) {
            return;
        }
        startupCascadeStarted = true;
        splashBlocking = false;
        aurora.animate().alpha(1f).setDuration(800)
                .setInterpolator(new DecelerateInterpolator()).start();
        startupFade(clockCapsule, 40);
        startupFade(pillsCapsule, 140);
        startupFade(greetingTv, 60);
        startupFade(clockTv, 140);
        startupFade(dateTv, 220);
        if (hudButtons != null) {
            // fadeHud() animates the container; the stagger lives on the
            // pills themselves, so pin the container visible first.
            hudButtons.animate().cancel();
            hudButtons.setAlpha(1f);
            for (int i = 0; i < ((ViewGroup) hudButtons).getChildCount(); i++) {
                startupFade(((ViewGroup) hudButtons).getChildAt(i), 180 + i * 60L);
            }
        }
        startupFade(hudHint, 500);
        if (dockEntrancePending) {
            // The dock wave waited for the splash to lift (see buildDock).
            dockEntrancePending = false;
            for (int i = 0; i < dockCards.size(); i++) {
                playDockCardEntrance(dockCards.get(i), i, 300L);
            }
        }
    }

    private void prepareStartup(View v, float fromX, float fromY) {
        if (v == null || !animationsOn()) {
            return;
        }
        v.setAlpha(0f);
        v.setTranslationX(fromX);
        v.setTranslationY(fromY);
    }

    private void startupFade(View v, long delayMs) {
        if (v == null) {
            return;
        }
        v.animate().alpha(1f).translationX(0f).translationY(0f)
                .setStartDelay(delayMs).setDuration(360)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private void resetStartup(View v) {
        if (v == null) {
            return;
        }
        v.animate().cancel();
        v.setAlpha(1f);
        v.setTranslationX(0f);
        v.setTranslationY(0f);
    }

    // ------------------------------------------------------------- idle HUD

    private final Runnable idleRunnable = new Runnable() {
        @Override public void run() {
            if (anyPanelVisible()) {
                handler.postDelayed(this, 5000);
                return;
            }
            hudHidden = true;
            fadeAmbient(true);
        }
    };

    private boolean anyPanelVisible() {
        return drawerPanel.getVisibility() == View.VISIBLE
                || settingsPanel.getVisibility() == View.VISIBLE
                || (buttonPanel != null && buttonPanel.getVisibility() == View.VISIBLE)
                || (musicPanel != null && musicPanel.getVisibility() == View.VISIBLE)
                || (fireTvPanel != null && fireTvPanel.getVisibility() == View.VISIBLE)
                || (contextPanel != null && contextPanel.getVisibility() == View.VISIBLE);
    }

    private void fadeHud(float alpha) {
        // clockTv too: the launch transition fades it, and without this the
        // clock would come back invisible after returning from an app.
        View[] views = {hudDockWrap, hudButtons, clockCapsule, pillsCapsule,
                musicCard, greetingTv, clockTv, dateTv, hudHint};
        for (View v : views) {
            if (v != null) {
                v.animate().cancel();
                v.animate().alpha(alpha).setDuration(alpha == 1f ? 300 : 900).start();
            }
        }
    }

    /** Idle ambient mode: after 75s without input, fade the dock, pills and
     *  clock chrome out so only the clock numerals and AuroraView particles
     *  remain. Any key wakes it (resetIdleTimer). */
    private void fadeAmbient(boolean hide) {
        View[] views = {hudDockWrap, hudButtons, pillsCapsule, musicCard,
                greetingTv, hudHint, photoCaptionTv, dockChevronIv};
        for (View v : views) {
            if (v != null) {
                float target = hide ? 0f : 1f;
                if (v == hudHint && dockSecondRowOpen) {
                    target = 0f; // hint stays hidden while row 2 is expanded
                }
                v.animate().cancel();
                v.animate().alpha(target)
                        .setDuration(animMs(hide ? 900 : 300)).start();
            }
        }
    }

    private void resetIdleTimer() {
        handler.removeCallbacks(idleRunnable);
        if (hudHidden) {
            hudHidden = false;
            fadeHud(1f);
            fadeAmbient(false);
        }
        handler.postDelayed(idleRunnable, 75000);
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // A mapped remote button asked for a panel while we were already up.
        if (intent != null) {
            pendingPanel = intent.getStringExtra(EXTRA_PANEL);
            intent.removeExtra(EXTRA_PANEL);
        }
        // Home-key service brought us to front while already resumed: wake HUD.
        hudHidden = false;
        fadeHud(1f);
        fadeAmbient(false);
        resetIdleTimer();
        applyPendingPanelSoon();
    }

    /** Applies a pending EXTRA_PANEL hint once the launcher has laid out. */
    private void applyPendingPanelSoon() {
        if (pendingPanel == null) {
            return;
        }
        final String panel = pendingPanel;
        pendingPanel = null;
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                applyPanelHint(panel);
            }
        }, 320);
    }

    private void applyPanelHint(String panel) {
        if (panel == null) {
            return;
        }
        if (ButtonMapper.ACTION_SETTINGS.equals(panel)) {
            openSettings();
        } else if (ButtonMapper.ACTION_APPS.equals(panel)) {
            openDrawer();
        } else if (ButtonMapper.ACTION_INPUTS.equals(panel)
                || ButtonMapper.ACTION_FIRETV.equals(panel)) {
            openFireTv();
        }
    }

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
        hudHidden = false;
        fadeHud(1f);
        fadeAmbient(false);
        refreshSettingValues();
        applyParticlePref();
        applyGradientPref();
        updateClock();
        if (!startupPlayed) {
            startupPlayed = true;
            playStartupAnimation();
        }
        handler.removeCallbacks(clockRunnable);
        handler.post(clockRunnable);
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                soundsReady = true;
            }
        }, 800);
        if (!photoShown) {
            showNextPhoto();
        }
        ensureOnlineQueue();
        scheduleSlideshow();
        resetIdleTimer();
        applyPendingPanelSoon();
        handler.removeCallbacks(musicTick);
        handler.post(musicTick);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(clockRunnable);
        handler.removeCallbacks(photoRunnable);
        handler.removeCallbacks(idleRunnable);
        handler.removeCallbacks(musicTick);
        handler.removeCallbacks(musicDebounce);
        stopPreview();
        stopBreathingLogo();
        stopStartupSound();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        synchronized (soundLock) {
            try {
                if (soundPool != null) {
                    soundPool.release();
                    soundPool = null;
                }
            } catch (Exception ignored) {
            }
        }
        stopBreathingLogo();
        stopStartupSound();
        super.onDestroy();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        // D-pad navigation is consumed by the focus system before onKeyDown,
        // so wake/reset the idle HUD here where every key is seen first.
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (hudHidden) {
                resetIdleTimer();
                return true;
            }
            resetIdleTimer();
            if (event.getRepeatCount() == 0
                    && (event.getKeyCode() == KeyEvent.KEYCODE_DPAD_LEFT
                    || event.getKeyCode() == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                // Parallax: aurora layers + the photo layer drift opposite
                // the D-pad direction. dispatchKeyEvent sees every key
                // first — consumed D-pad events never reach onKeyDown.
                int dir = event.getKeyCode() == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
                if (aurora != null) {
                    aurora.onNavigate(dir);
                }
                shiftPhotoParallax(dir);
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (hudHidden) {
            resetIdleTimer();
            return true;
        }
        resetIdleTimer();
        // (D-pad parallax lives in dispatchKeyEvent — consumed D-pad events
        //  never reach onKeyDown.)
        if (keyCode == KeyEvent.KEYCODE_BACK
                && (drawerPanel.getVisibility() == View.VISIBLE
                || settingsPanel.getVisibility() == View.VISIBLE
                || (contextPanel != null && contextPanel.getVisibility() == View.VISIBLE)
                || (buttonPanel != null && buttonPanel.getVisibility() == View.VISIBLE)
                || (musicPanel != null && musicPanel.getVisibility() == View.VISIBLE)
                || (fireTvPanel != null && fireTvPanel.getVisibility() == View.VISIBLE))) {
            playBack();
            if (buttonPanel != null && buttonPanel.getVisibility() == View.VISIBLE
                    && buttonBack()) {
                return true;
            }
            AppItem menuItem = contextItem;
            hidePanels();
            if (menuItem != null) {
                contextItem = null;
                refocusCardByPkg(menuItem.pkg);
            } else {
                focusFirstDockCard();
            }
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_MENU
                && drawerPanel.getVisibility() != View.VISIBLE
                && settingsPanel.getVisibility() != View.VISIBLE
                && (buttonPanel == null || buttonPanel.getVisibility() != View.VISIBLE)
                && (musicPanel == null || musicPanel.getVisibility() != View.VISIBLE)
                && (contextPanel == null || contextPanel.getVisibility() != View.VISIBLE)) {
            // Menu on a focused dock card opens its context menu; elsewhere
            // it keeps opening Xfire Settings as before.
            View focused = getCurrentFocus();
            int dockIdx = focused != null ? dockCards.indexOf(focused) : -1;
            if (dockIdx >= 0 && dockIdx < dockApps.size()) {
                openContextMenu(dockApps.get(dockIdx));
            } else {
                openSettings();
            }
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                || keyCode == KeyEvent.KEYCODE_DPAD_UP) {
            // Dock is two rows: Down on row 1 expands row 2 (remaining apps)
            // and moves focus into it; Up on row 2 collapses back to row 1.
            if (handleDockVerticalKey(keyCode)) {
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    /** D-pad parallax: the photo layer drifts opposite the key direction
     *  (the aurora handles its own layers via onNavigate). Key repeats are
     *  filtered by the caller; the target clamps at ±22dp. */
    private void shiftPhotoParallax(int dir) {
        if (!animationsOn() || photoLayer == null) {
            return;
        }
        float max = dp(22);
        photoParallaxPx = Math.max(-max,
                Math.min(max, photoParallaxPx - dir * dp(9)));
        if (photoParallaxAnim != null) {
            photoParallaxAnim.cancel();
        }
        final float from = photoLayer.getTranslationX();
        final float to = photoParallaxPx;
        photoParallaxAnim = ValueAnimator.ofFloat(from, to);
        photoParallaxAnim.setDuration(280);
        photoParallaxAnim.setInterpolator(new DecelerateInterpolator());
        photoParallaxAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator animation) {
                photoLayer.setTranslationX((Float) animation.getAnimatedValue());
            }
        });
        photoParallaxAnim.start();
    }

    /** Accent light-leak: a soft radial wash rising from the dock edge over
     *  the family photo, tinted to the photo's palette so the wallpaper
     *  "bleeds" into the dock. The shader rebuilds only when the accent
     *  changes; photo transitions animate the view's alpha. */
    private final class PhotoGlowView extends View {
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private RadialGradient glowShader;
        private int glowColor = 0xFF66B3FF;

        PhotoGlowView() {
            super(MainActivity.this);
        }

        void setGlowColor(int color) {
            glowColor = color & 0x00FFFFFF;
            glowShader = null;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            if (glowShader == null) {
                int r = (glowColor >> 16) & 0xFF;
                int g = (glowColor >> 8) & 0xFF;
                int b = glowColor & 0xFF;
                glowShader = new RadialGradient(
                        w / 2f, h * 1.5f, w * 0.9f,
                        new int[]{Color.argb(96, r, g, b),
                                Color.argb(40, r, g, b), Color.TRANSPARENT},
                        new float[]{0f, 0.55f, 1f},
                        Shader.TileMode.CLAMP);
            }
            glowPaint.setShader(glowShader);
            canvas.drawRect(0f, 0f, w, h, glowPaint);
        }
    }

    /** Tinted focus rim drawn on top of the dock icon: a rounded-rect
     *  stroke centred on the icon's fitted-rect edge, so all four sides
     *  render over opaque square icons (drawable backgrounds hid the top). */
    private static final class FocusRimView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path rimPath = new android.graphics.Path();
        private final float density;
        private float insetL;
        private float insetT;
        private float insetR;
        private float insetB;
        private boolean rimVisible;

        FocusRimView(android.content.Context context) {
            super(context);
            density = getResources().getDisplayMetrics().density;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3f * density);
        }

        void setRim(int tint, float l, float t, float r, float b) {
            // Lighten the sampled tint so the rim stays visible against
            // both the icon art and the dark wallpaper.
            float[] hsv = new float[3];
            Color.colorToHSV(tint, hsv);
            hsv[1] = Math.min(hsv[1], 0.85f);
            hsv[2] = Math.max(hsv[2], 0.92f);
            int lightened = Color.HSVToColor(hsv);
            paint.setColor(Color.argb(240, Color.red(lightened),
                    Color.green(lightened), Color.blue(lightened)));
            insetL = l;
            insetT = t;
            insetR = r;
            insetB = b;
            rimVisible = true;
            invalidate();
        }

        void clearRim() {
            rimVisible = false;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (!rimVisible) {
                return;
            }
            // Rect is exactly the icon's fitted rect: the stroke (centred
            // on the path) straddles the icon edge and its corners follow
            // the icon's corners instead of wrapping outside them.
            float half = paint.getStrokeWidth() / 2f;
            float left = Math.max(half, insetL - half);
            float top = Math.max(half, insetT - half);
            float right = getWidth() - Math.max(half, insetR - half);
            float bottom = getHeight() - Math.max(half, insetB - half);
            if (right > left && bottom > top) {
                float radius = 6f * density;
                rimPath.reset();
                rimPath.addRoundRect(new RectF(left, top, right, bottom),
                        radius, radius, android.graphics.Path.Direction.CW);
                canvas.drawPath(rimPath, paint);
            }
        }
    }

    /** Diagonal light-sheen sweep for focused cards; shader/matrix reused, no per-frame allocation. */
    private static final class SheenView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix matrix = new Matrix();
        private float progress = 1f;
        private ValueAnimator animator;

        SheenView(android.content.Context context) {
            super(context);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            super.onSizeChanged(w, h, oldW, oldH);
            if (w > 0 && h > 0) {
                paint.setShader(new LinearGradient(0, 0, w * 0.7f, h,
                        new int[]{0x00000000, 0x5AFFFFFF, 0x00000000}, null, Shader.TileMode.CLAMP));
            }
        }

        void startSweep() {
            if (animator != null) {
                animator.cancel();
            }
            progress = 0f;
            setVisibility(View.VISIBLE);
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(600);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator a) {
                    progress = (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            animator.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    progress = 1f;
                    setVisibility(View.INVISIBLE);
                    invalidate();
                }
                @Override public void onAnimationCancel(Animator animation) {
                    progress = 1f;
                    setVisibility(View.INVISIBLE);
                    invalidate();
                }
            });
            animator.start();
        }

        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            if (w <= 0 || progress >= 1f || paint.getShader() == null) {
                return;
            }
            matrix.reset();
            matrix.setTranslate(-w + progress * 2f * w, 0);
            paint.getShader().setLocalMatrix(matrix);
            canvas.drawRect(0, 0, w, getHeight(), paint);
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
