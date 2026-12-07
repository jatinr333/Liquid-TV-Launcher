package com.xfire.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;

import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * PS5-inspired living background: a dark gradient base (six selectable
 * wallpaper gradient styles, see BASE_COLORS), four soft additive
 * aurora glows and a sparse field of slowly drifting
 * dust motes. Pure Canvas, no bitmaps, all shaders/paints preallocated in
 * onSizeChanged so the draw loop does no allocation. Respects the system
 * animator-duration scale: freezes instantly when animations are disabled.
 */
public class AuroraView extends View {

    // Blob geometry: centreX, centreY, radius (fractions).
    // Colours come from BLOB_COLORS[gradientStyle] below.
    private static final float[][] BLOBS = {
            {0.18f, 0.22f, 0.55f},
            {0.82f, 0.30f, 0.62f},
            {0.62f, 0.88f, 0.58f},
            {0.30f, 0.82f, 0.48f},
    };
    // Wallpaper gradient styles, selectable in Xfire Settings:
    // 0 PS5 Deep Blue (default), 1 Sunset, 2 Ocean, 3 Northern,
    // 4 Ember, 5 Slate, 6 OLED Midnight, 7 Emerald.
    // Index must match MainActivity.GRADIENT_STYLES.
    private static final int[][] BASE_COLORS = {
            {0xFF0A1B33, 0xFF050A16, 0xFF02040A},
            {0xFF3A1545, 0xFF1D0A31, 0xFF070312},
            {0xFF03384A, 0xFF01222E, 0xFF000B12},
            {0xFF07301F, 0xFF03170F, 0xFF010805},
            {0xFF33100A, 0xFF1A0605, 0xFF050202},
            {0xFF26303C, 0xFF141A22, 0xFF05070A},
            {0xFF05070D, 0xFF020308, 0xFF000000},
            {0xFF04301F, 0xFF021A12, 0xFF010806},
    };
    // Base gradient direction per style: startX, startY, endX, endY (fractions).
    private static final float[][] BASE_DIRS = {
            {0f, 0f, 0f, 1f},
            {0f, 0f, 1f, 1f},
            {0f, 0f, 0f, 1f},
            {0f, 1f, 1f, 0f},
            {1f, 0f, 0f, 1f},
            {0f, 0f, 0f, 1f},
            {0f, 1f, 0f, 0f},
            {0f, 0f, 1f, 1f},
    };
    private static final int[][] BLOB_COLORS = {
            {0xFF0E7EA4, 0xFF1450A0, 0xFF5B2A86, 0xFF0B4F6C},
            {0xFFFF7A29, 0xFFE63E6D, 0xFF7A2A86, 0xFFFFB347},
            {0xFF00C2D8, 0xFF0077E6, 0xFF00A87E, 0xFF0038B8},
            {0xFF1FD67A, 0xFF0FB8A0, 0xFF3AE0C0, 0xFF0B6E4F},
            {0xFFFF5A1F, 0xFFD92B2B, 0xFFFF9A29, 0xFF7A1F00},
            {0xFF5A6B7F, 0xFF3D4B5E, 0xFF76879C, 0xFF2E3A47},
            {0xFF123A6B, 0xFF0A2450, 0xFF1A2A6B, 0xFF081A3A},
            {0xFF00C48C, 0xFF00A87E, 0xFF2A86C5, 0xFF0B8A5F},
    };
    private int gradientStyle;
    private static final int PARTICLE_COUNT = 150;

    // Particle effect styles (index must match MainActivity.PARTICLE_STYLES,
    // which additionally has the "Off" entry at the end).
    public static final int PARTICLE_MOTES = 0;
    public static final int PARTICLE_SNOW = 1;
    public static final int PARTICLE_EMBERS = 2;
    public static final int PARTICLE_STARS = 3;
    private static final int[] EMBER_COLORS = {
            0xFFFF9A29, 0xFFFF5A1F, 0xFFE63E2A, 0xFFFFC46B};
    private static final int[] STAR_COLORS = {
            0xFFFFFFFF, 0xFFBFD9FF, 0xFFFFF3C4, 0xFFFFFFFF};

    private final Paint bgPaint = new Paint();
    private final Paint[] blobPaints = new Paint[BLOBS.length];
    private final Paint particlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blendPaint = new Paint();
    private final Paint vignettePaint = new Paint();
    private Bitmap bgCache;
    private Bitmap bgCacheTarget;
    private long accentTransitionStartMs;
    private int accentColor;
    private static final long ACCENT_TRANSITION_MS = 650;
    // Accent caches are built on a single background thread (debounced):
    // building a full-screen bitmap on the UI thread at every focus change
    // froze the particle drift. Generation counter discards stale builds.
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ExecutorService accentExecutor;
    private Future<?> accentFuture;
    private int accentGeneration;
    private final Runnable accentDebounceRunnable = new Runnable() {
        @Override public void run() {
            startAccentBuild(accentColor, accentGeneration, false);
        }
    };
    private float parallaxTarget;
    private float parallaxCurrent;
    private long boostUntilMs;
    private boolean backdropEnabled = true;

    private final float[] pX = new float[PARTICLE_COUNT];
    private final float[] pY = new float[PARTICLE_COUNT];
    private final float[] pSpeed = new float[PARTICLE_COUNT]; // px per second
    private final float[] pSize = new float[PARTICLE_COUNT];  // radius px
    private final float[] pPhase = new float[PARTICLE_COUNT];
    private final float[] pDrift = new float[PARTICLE_COUNT]; // sway amplitude, px/sec
    private final int[] pKind = new int[PARTICLE_COUNT];      // colour bucket 0..3
    private final Random random = new Random(1234);

    private boolean particlesEnabled = true;
    private int particleStyle = PARTICLE_MOTES;
    private int moteTintColor = 0xF2E3BC; // warm white-gold PS5 dust motes
    private boolean running;
    private long lastFrameNs;
    private float density = 1f;

    public AuroraView(Context context) {
        super(context);
        init();
    }

    public AuroraView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        density = getResources().getDisplayMetrics().density;
        particlePaint.setColor(moteTintColor);
        particlePaint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            pX[i] = random.nextFloat();
            pY[i] = random.nextFloat();
            float depth = random.nextFloat(); // 0 = far/small/slow, 1 = near/large/fast
            pSpeed[i] = density * (8f + depth * 30f);
            pSize[i] = density * (0.5f + depth * 2.1f);
            pPhase[i] = random.nextFloat() * (float) (Math.PI * 2);
            pDrift[i] = density * (0.25f + random.nextFloat() * 0.85f);
            float kindRoll = random.nextFloat();
            pKind[i] = kindRoll < 0.45f ? 0 : kindRoll < 0.70f ? 1
                    : kindRoll < 0.90f ? 2 : 3;
        }
    }

    public void setParticlesEnabled(boolean enabled) {
        particlesEnabled = enabled;
        invalidate();
    }

    /** Selects the particle effect: motes, falling snow, rising fire-ash
     *  embers, or a static twinkling star field. Colours are per-particle
     *  for embers/stars; motes keep the photo-adaptive tint. */
    public void setParticleStyle(int style) {
        int s = Math.max(PARTICLE_MOTES, Math.min(style, PARTICLE_STARS));
        if (s == particleStyle) {
            return;
        }
        particleStyle = s;
        particlePaint.setColor(s == PARTICLE_MOTES ? moteTintColor : 0xFFFFFFFF);
        invalidate();
    }

    /** Switches the backdrop gradient style (0..5, see BASE_COLORS) and
     *  re-renders the cached backdrop; safe to call before layout. */
    public void setGradientStyle(int style) {
        int s = Math.max(0, Math.min(style, BASE_COLORS.length - 1));
        if (s == gradientStyle) {
            return;
        }
        gradientStyle = s;
        cancelPendingAccent();
        int w = getWidth();
        int h = getHeight();
        if (w > 0 && h > 0) {
            buildShaders(w, h);
            if (bgCache != null) {
                bgCache.recycle();
                bgCache = null;
            }
            if (bgCacheTarget != null) {
                recycleAsync(bgCacheTarget);
                bgCacheTarget = null;
            }
            buildBgCache(w, h);
            if (accentColor != 0 && bgCache != null) {
                // Re-apply the per-app accent on the new style (async).
                startAccentBuild(accentColor, ++accentGeneration, true);
            }
        }
        invalidate();
    }

    /** PS5-style dynamic backdrop: crossfade the whole gradient toward the
     *  focused app's dominant colour. The accent cache is built on a
     *  background thread (debounced 140ms so fast dock traversal coalesces
     *  into one build), then onDraw alpha-blends it over the current cache
     *  for ~650ms. The UI thread never builds a full-screen bitmap, so the
     *  particle drift keeps animating smoothly during focus changes. */
    public void setAccentColor(int color) {
        int rgb = color & 0x00FFFFFF;
        if (rgb == accentColor && bgCacheTarget == null) {
            return;
        }
        accentColor = rgb;
        final int gen = ++accentGeneration;
        mainHandler.removeCallbacks(accentDebounceRunnable);
        if (accentFuture != null) {
            accentFuture.cancel(false);
            accentFuture = null;
        }
        if (getWidth() <= 0 || getHeight() <= 0 || bgCache == null) {
            return; // applied on next onSizeChanged
        }
        if (!animationsOn()) {
            startAccentBuild(rgb, gen, true);
        } else {
            mainHandler.postDelayed(accentDebounceRunnable, 140);
        }
    }

    private void startAccentBuild(final int rgb, final int gen, final boolean instant) {
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0 || bgCache == null) {
            return;
        }
        final int style = gradientStyle;
        final int[][] palettes = accentPalettes(rgb, style);
        if (accentExecutor == null) {
            accentExecutor = Executors.newSingleThreadExecutor();
        }
        if (accentFuture != null) {
            accentFuture.cancel(false);
        }
        accentFuture = accentExecutor.submit(new Runnable() {
            @Override public void run() {
                final Bitmap built = buildAccentCache(w, h, style,
                        palettes[0], palettes[1]);
                mainHandler.post(new Runnable() {
                    @Override public void run() {
                        if (gen != accentGeneration || w != getWidth()
                                || h != getHeight()) {
                            recycleAsync(built);
                            return;
                        }
                        if (built == null) {
                            return;
                        }
                        if (instant) {
                            Bitmap old = bgCache;
                            bgCache = built;
                            if (bgCacheTarget != null) {
                                recycleAsync(bgCacheTarget);
                                bgCacheTarget = null;
                            }
                            recycleAsync(old);
                        } else {
                            if (bgCacheTarget != null) {
                                recycleAsync(bgCacheTarget);
                            }
                            bgCacheTarget = built;
                            accentTransitionStartMs = System.currentTimeMillis();
                        }
                        invalidate();
                    }
                });
            }
        });
    }

    private void recycleAsync(final Bitmap bmp) {
        if (bmp == null) {
            return;
        }
        ExecutorService ex = accentExecutor;
        if (ex != null) {
            try {
                ex.execute(new Runnable() {
                    @Override public void run() {
                        try {
                            bmp.recycle();
                        } catch (Exception ignored) {
                        }
                    }
                });
                return;
            } catch (Exception ignored) {
            }
        }
        try {
            bmp.recycle();
        } catch (Exception ignored) {
        }
    }

    private void cancelPendingAccent() {
        accentGeneration++;
        mainHandler.removeCallbacks(accentDebounceRunnable);
        if (accentFuture != null) {
            accentFuture.cancel(false);
            accentFuture = null;
        }
    }

    private static int blendRgb(int a, int b, float t) {
        int r = Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t);
        int g = Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t);
        int bl = Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t);
        return Color.rgb(r, g, bl);
    }

    private static int shadeRgb(int rgb, float f) {
        return Color.rgb(Math.min(255, Math.round(Color.red(rgb) * f)),
                Math.min(255, Math.round(Color.green(rgb) * f)),
                Math.min(255, Math.round(Color.blue(rgb) * f)));
    }

    /** Accent-blended palette for a style: darkened accent into the base
     *  gradient, accent into the blobs (blob 2 keeps the style colour). */
    private static int[][] accentPalettes(int rgb, int style) {
        int[] base = BASE_COLORS[style];
        int[] blobs = BLOB_COLORS[style];
        int[] newBase = new int[]{
                blendRgb(shadeRgb(rgb, 0.42f), base[0], 0.45f),
                blendRgb(shadeRgb(rgb, 0.22f), base[1], 0.45f),
                blendRgb(shadeRgb(rgb, 0.10f), base[2], 0.5f)};
        int[] newBlobs = new int[]{
                blendRgb(rgb, blobs[0], 0.5f),
                blendRgb(shadeRgb(rgb, 0.75f), blobs[1], 0.5f),
                blobs[2],
                blendRgb(shadeRgb(rgb, 0.5f), blobs[3], 0.5f)};
        return new int[][]{newBase, newBlobs};
    }

    /** Renders an accent-blended cache variant. Runs on the accent
     *  background thread (or the UI thread only on size/style changes). */
    private Bitmap buildAccentCache(int w, int h, int style,
                                    int[] newBase, int[] newBlobs) {
        try {
            Bitmap bmp = Bitmap.createBitmap(w + 64, h + 64, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            c.translate(32, 32);
            float[] dir = BASE_DIRS[style];
            Paint bg = new Paint();
            bg.setShader(new LinearGradient(
                    dir[0] * w, dir[1] * h, dir[2] * w, dir[3] * h,
                    newBase, null, Shader.TileMode.CLAMP));
            c.drawRect(-32, -32, w + 64, h + 64, bg);
            float maxDim = Math.max(w, h);
            for (int i = 0; i < BLOBS.length; i++) {
                Paint p = new Paint();
                applyAddBlend(p);
                int center = (newBlobs[i] & 0x00FFFFFF) | 0x73000000;
                p.setShader(new RadialGradient(
                        BLOBS[i][0] * w, BLOBS[i][1] * h, BLOBS[i][2] * maxDim,
                        center, 0x00000000, Shader.TileMode.CLAMP));
                c.drawCircle(BLOBS[i][0] * w, BLOBS[i][1] * h,
                        BLOBS[i][2] * maxDim, p);
            }
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    /** When a fullscreen photo is showing, hide the opaque backdrop so only
     *  the motes overlay the photo; restore it when no photo is present. */
    public void setBackdropVisible(boolean visible) {
        backdropEnabled = visible;
        invalidate();
    }

    /** Tints the motes toward the current photo's palette (adaptive scrim). */
    public void setMoteTint(int color) {
        moteTintColor = color;
        if (particleStyle == PARTICLE_MOTES) {
            particlePaint.setColor(color);
        }
        invalidate();
    }

    /** Shift layers opposite the D-pad direction (called by the activity). */
    public void onNavigate(int direction) {
        float maxShift = 28f * density;
        parallaxTarget -= direction * maxShift;
        if (parallaxTarget < -maxShift) {
            parallaxTarget = -maxShift;
        }
        if (parallaxTarget > maxShift) {
            parallaxTarget = maxShift;
        }
        boostUntilMs = System.currentTimeMillis() + 400;
        invalidate();
    }

    /** Briefly boosts mote drift (Next Photo / dock movement), then settles. */
    public void boostVelocity() {
        boostUntilMs = System.currentTimeMillis() + 400;
        invalidate();
    }

    private boolean animationsOn() {
        try {
            return Settings.Global.getInt(getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1) != 0;
        } catch (Exception e) {
            return true;
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (w <= 0 || h <= 0) {
            return;
        }
        buildShaders(w, h);
        buildBgCache(w, h);
        cancelPendingAccent();
        if (bgCacheTarget != null) {
            recycleAsync(bgCacheTarget);
            bgCacheTarget = null;
        }
        if (accentColor != 0 && bgCache != null) {
            // Re-apply the per-app accent palette at the new size (async).
            startAccentBuild(accentColor, ++accentGeneration, true);
        }
        lastFrameNs = System.nanoTime();
    }

    /** (Re)creates the base gradient + blob shaders for the current style. */
    private void buildShaders(int w, int h) {
        float[] dir = BASE_DIRS[gradientStyle];
        bgPaint.setShader(new LinearGradient(
                dir[0] * w, dir[1] * h, dir[2] * w, dir[3] * h,
                BASE_COLORS[gradientStyle], null, Shader.TileMode.CLAMP));
        float maxDim = Math.max(w, h);
        for (int i = 0; i < BLOBS.length; i++) {
            float cx = BLOBS[i][0] * w;
            float cy = BLOBS[i][1] * h;
            float r = BLOBS[i][2] * maxDim;
            int rgb = BLOB_COLORS[gradientStyle][i];
            int center = (rgb & 0x00FFFFFF) | 0x73000000; // alpha ~115, stronger PS-style glow
            Paint p = new Paint();
            applyAddBlend(p);
            p.setShader(new RadialGradient(cx, cy, r, center, 0x00000000, Shader.TileMode.CLAMP));
            blobPaints[i] = p;
        }
        // Soft dark vignette behind the title/clock area (top-left), so text
        // stays readable over bright aurora blobs.
        vignettePaint.setShader(new RadialGradient(
                0.16f * w, 0.10f * h, 0.6f * maxDim,
                new int[]{0x59000000, 0x00000000}, null, Shader.TileMode.CLAMP));
    }

    private static Object cachedPlusBlendMode;
    private static android.graphics.PorterDuffXfermode cachedAddXfermode;
    private static boolean blendCacheInitDone;

    /** Additive blending without a hard API 29+ dependency (BlendMode is API 29+).
     *  The BlendMode/Xfermode objects are cached (reflection per build was
     *  part of the focus-change hitch). */
    private void applyAddBlend(Paint p) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                if (!blendCacheInitDone) {
                    synchronized (AuroraView.class) {
                        if (!blendCacheInitDone) {
                            Class<?> blendMode = Class.forName("android.graphics.BlendMode");
                            cachedPlusBlendMode = java.lang.Enum.valueOf(
                                    (Class) blendMode, "PLUS");
                            blendCacheInitDone = true;
                        }
                    }
                }
                if (cachedPlusBlendMode != null) {
                    Paint.class.getMethod("setBlendMode", cachedPlusBlendMode.getClass())
                            .invoke(p, cachedPlusBlendMode);
                }
            } else {
                if (cachedAddXfermode == null) {
                    cachedAddXfermode = new android.graphics.PorterDuffXfermode(
                            android.graphics.PorterDuff.Mode.ADD);
                }
                p.setXfermode(cachedAddXfermode);
            }
        } catch (Exception ignored) {
        }
    }

    /** Pre-renders gradient + aurora blobs once per size; frames then just blit it. */
    private void buildBgCache(int w, int h) {
        // Cache is overscanned by 32px on every side so parallax shifts never expose edges.
        if (bgCache != null && bgCache.getWidth() == w + 64 && bgCache.getHeight() == h + 64) {
            return;
        }
        if (bgCache != null) {
            bgCache.recycle();
            bgCache = null;
        }
        try {
            bgCache = Bitmap.createBitmap(w + 64, h + 64, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bgCache);
            c.translate(32, 32);
            c.drawRect(-32, -32, w + 64, h + 64, bgPaint);
            float maxDim = Math.max(w, h);
            for (int i = 0; i < BLOBS.length; i++) {
                if (blobPaints[i] != null) {
                    c.drawCircle(BLOBS[i][0] * w, BLOBS[i][1] * h,
                            BLOBS[i][2] * maxDim, blobPaints[i]);
                }
            }
        } catch (Exception e) {
            bgCache = null;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        parallaxCurrent += (parallaxTarget - parallaxCurrent) * 0.12f;
        if (Math.abs(parallaxTarget - parallaxCurrent) < 0.1f) {
            parallaxCurrent = parallaxTarget;
        }
        if (backdropEnabled) {
            if (bgCache != null) {
                canvas.drawBitmap(bgCache, parallaxCurrent * 0.43f - 32f, -32f, null);
                if (bgCacheTarget != null) {
                    long elapsed = System.currentTimeMillis() - accentTransitionStartMs;
                    float raw = Math.min(1f, elapsed / (float) ACCENT_TRANSITION_MS);
                    float eased = 1f - (1f - raw) * (1f - raw);
                    blendPaint.setAlpha((int) (eased * 255));
                    canvas.drawBitmap(bgCacheTarget,
                            parallaxCurrent * 0.43f - 32f, -32f, blendPaint);
                    if (raw >= 1f) {
                        Bitmap old = bgCache;
                        bgCache = bgCacheTarget;
                        bgCacheTarget = null;
                        blendPaint.setAlpha(255);
                        if (old != null && old != bgCache) {
                            recycleAsync(old);
                        }
                    } else {
                        postInvalidateOnAnimation(); // keep the crossfade flowing
                    }
                }
            } else {
                canvas.drawRect(0, 0, w, h, bgPaint);
                for (int i = 0; i < BLOBS.length; i++) {
                    if (blobPaints[i] != null) {
                        canvas.drawCircle(BLOBS[i][0] * w, BLOBS[i][1] * h,
                                BLOBS[i][2] * Math.max(w, h), blobPaints[i]);
                    }
                }
            }
        }

        if (backdropEnabled) {
            canvas.drawRect(0, 0, w, h, vignettePaint); // soft title-area shade
        }
        if (!particlesEnabled) {
            if (running && Math.abs(parallaxTarget - parallaxCurrent) > 0.5f) {
                postInvalidateOnAnimation();
            }
            return;
        }
        long now = System.nanoTime();
        float dt = (now - lastFrameNs) / 1_000_000_000f;
        lastFrameNs = now;
        if (dt > 0.12f) {
            dt = 0.12f; // don't slow-motion the drift when frames are late
        }
        boolean animate = animationsOn();
        double t = now / 1_000_000_000.0;
        long nowMs = System.currentTimeMillis();
        float boost = 1f;
        if (nowMs < boostUntilMs) {
            boost = 1f + 1.2f * ((boostUntilMs - nowMs) / 400f);
        }
        canvas.save();
        canvas.translate(parallaxCurrent, 0f); // near layer: full ±28dp shift
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            if (animate) {
                if (particleStyle == PARTICLE_SNOW) {
                    // Snow: gentle fall with a soft side-to-side sway.
                    pY[i] += (pSpeed[i] * 2.1f * dt * boost) / h;
                    pX[i] += (float) (Math.sin(t * 0.8 + pPhase[i])
                            * pDrift[i] * dt * boost) / w;
                    if (pY[i] > 1.02f) {
                        pY[i] = -0.02f;
                        pX[i] = random.nextFloat();
                    }
                } else if (particleStyle == PARTICLE_EMBERS) {
                    // Fire ashes: red/orange sparkles streaming up the whole
                    // screen, faster near the top, turbulent sway.
                    pY[i] -= (pSpeed[i] * 3.4f * dt * boost) / h;
                    pX[i] += (float) (Math.sin(t * 2.1 + pPhase[i])
                            * pDrift[i] * 2.0f * dt * boost) / w;
                    if (pY[i] < -0.02f) {
                        pY[i] = 1.02f;
                        pX[i] = random.nextFloat();
                    }
                } else if (particleStyle == PARTICLE_MOTES) {
                    // Dust motes: slow rise through the upper background,
                    // barely-there sway; respawn in the lower-middle so the
                    // upper field stays populated.
                    pY[i] -= (pSpeed[i] * dt * boost) / h;
                    pX[i] += (float) (Math.sin(t * 0.35 + pPhase[i])
                            * pDrift[i] * 0.3f * dt * boost) / w;
                    if (pY[i] < -0.02f) {
                        pY[i] = 0.45f + random.nextFloat() * 0.55f;
                        pX[i] = random.nextFloat();
                    }
                }
                // Stars stay put (only the parallax layer + twinkle move).
                if (particleStyle != PARTICLE_STARS) {
                    if (pX[i] < -0.02f) {
                        pX[i] += 1.04f;
                    } else if (pX[i] > 1.02f) {
                        pX[i] -= 1.04f;
                    }
                }
            }

            float radius = pSize[i];
            int alpha;
            if (particleStyle == PARTICLE_SNOW) {
                particlePaint.setColor(pKind[i] == 0 ? 0xFFFFFFFF : 0xFFEAF4FF);
                radius *= 1.3f;
                alpha = 150 + (int) (80 * (0.5 + 0.5 * Math.sin(t * 0.7 + pPhase[i] * 2)));
            } else if (particleStyle == PARTICLE_EMBERS) {
                particlePaint.setColor(EMBER_COLORS[pKind[i]]);
                radius *= 0.7f;
                // Hard flicker: two unsynchronised sines, sparkle-like.
                alpha = 110 + (int) (90 * Math.sin(t * 9 + pPhase[i] * 7))
                        + (int) (50 * Math.sin(t * 23 + pPhase[i] * 11));
            } else if (particleStyle == PARTICLE_STARS) {
                particlePaint.setColor(STAR_COLORS[pKind[i]]);
                radius *= 0.85f;
                alpha = 45 + (int) (185 * (0.5 + 0.5 * Math.sin(t * 0.55 + pPhase[i] * 4)));
            } else {
                particlePaint.setColor(moteTintColor);
                alpha = 60 + (int) (85 * (0.5 + 0.5 * Math.sin(t * 0.9 + pPhase[i] * 3)));
            }
            if (alpha < 0) {
                alpha = 0;
            } else if (alpha > 255) {
                alpha = 255;
            }
            particlePaint.setAlpha(alpha);
            float px = pX[i] * w;
            float py = pY[i] * h;
            canvas.drawCircle(px, py, radius, particlePaint);
            if (particleStyle == PARTICLE_STARS && pKind[i] == 3) {
                // Brightest stars get a small plus-shaped sparkle.
                float len = radius * 4.5f;
                float half = Math.max(0.6f * density, radius * 0.35f);
                canvas.drawRect(px - len, py - half, px + len, py + half, particlePaint);
                canvas.drawRect(px - half, py - len, px + half, py + len, particlePaint);
            }
        }
        canvas.restore();
        if (running && animate
                && (particlesEnabled || Math.abs(parallaxTarget - parallaxCurrent) > 0.5f)) {
            postInvalidateOnAnimation(); // vsync-paced drift
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        running = true;
        lastFrameNs = System.nanoTime();
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        mainHandler.removeCallbacks(accentDebounceRunnable);
        if (accentFuture != null) {
            accentFuture.cancel(false);
            accentFuture = null;
        }
        if (accentExecutor != null) {
            accentExecutor.shutdownNow();
            accentExecutor = null;
        }
        super.onDetachedFromWindow();
    }
}
