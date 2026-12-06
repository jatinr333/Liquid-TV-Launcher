package com.xfire.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;

import java.util.Random;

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
    // 0 Aurora (default deep blue), 1 Sunset, 2 Ocean, 3 Northern,
    // 4 Ember, 5 Slate. Index must match MainActivity.GRADIENT_STYLES.
    private static final int[][] BASE_COLORS = {
            {0xFF0A1B33, 0xFF050A16, 0xFF02040A},
            {0xFF3A1545, 0xFF1D0A31, 0xFF070312},
            {0xFF03384A, 0xFF01222E, 0xFF000B12},
            {0xFF07301F, 0xFF03170F, 0xFF010805},
            {0xFF33100A, 0xFF1A0605, 0xFF050202},
            {0xFF26303C, 0xFF141A22, 0xFF05070A},
    };
    // Base gradient direction per style: startX, startY, endX, endY (fractions).
    private static final float[][] BASE_DIRS = {
            {0f, 0f, 0f, 1f},
            {0f, 0f, 1f, 1f},
            {0f, 0f, 0f, 1f},
            {0f, 1f, 1f, 0f},
            {1f, 0f, 0f, 1f},
            {0f, 0f, 0f, 1f},
    };
    private static final int[][] BLOB_COLORS = {
            {0xFF0E7EA4, 0xFF1450A0, 0xFF5B2A86, 0xFF0B4F6C},
            {0xFFFF7A29, 0xFFE63E6D, 0xFF7A2A86, 0xFFFFB347},
            {0xFF00C2D8, 0xFF0077E6, 0xFF00A87E, 0xFF0038B8},
            {0xFF1FD67A, 0xFF0FB8A0, 0xFF3AE0C0, 0xFF0B6E4F},
            {0xFFFF5A1F, 0xFFD92B2B, 0xFFFF9A29, 0xFF7A1F00},
            {0xFF5A6B7F, 0xFF3D4B5E, 0xFF76879C, 0xFF2E3A47},
    };
    private int gradientStyle;
    private static final int PARTICLE_COUNT = 150;

    private final Paint bgPaint = new Paint();
    private final Paint[] blobPaints = new Paint[BLOBS.length];
    private final Paint particlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap bgCache;
    private float parallaxTarget;
    private float parallaxCurrent;
    private long boostUntilMs;
    private boolean backdropEnabled = true;

    private final float[] pX = new float[PARTICLE_COUNT];
    private final float[] pY = new float[PARTICLE_COUNT];
    private final float[] pSpeed = new float[PARTICLE_COUNT]; // px per second
    private final float[] pSize = new float[PARTICLE_COUNT];  // radius px
    private final float[] pPhase = new float[PARTICLE_COUNT];
    private final Random random = new Random(1234);

    private boolean particlesEnabled = true;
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
        particlePaint.setColor(0xDCEAF6FF);
        particlePaint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            pX[i] = random.nextFloat();
            pY[i] = random.nextFloat();
            float depth = random.nextFloat(); // 0 = far/small/slow, 1 = near/large/fast
            pSpeed[i] = density * (8f + depth * 30f);
            pSize[i] = density * (0.5f + depth * 2.1f);
            pPhase[i] = random.nextFloat() * (float) (Math.PI * 2);
        }
    }

    public void setParticlesEnabled(boolean enabled) {
        particlesEnabled = enabled;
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
        int w = getWidth();
        int h = getHeight();
        if (w > 0 && h > 0) {
            buildShaders(w, h);
            if (bgCache != null) {
                bgCache.recycle();
                bgCache = null;
            }
            buildBgCache(w, h);
        }
        invalidate();
    }

    /** When a fullscreen photo is showing, hide the opaque backdrop so only
     *  the motes overlay the photo; restore it when no photo is present. */
    public void setBackdropVisible(boolean visible) {
        backdropEnabled = visible;
        invalidate();
    }

    /** Tints the motes toward the current photo's palette (adaptive scrim). */
    public void setMoteTint(int color) {
        particlePaint.setColor(color);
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
    }

    /** Additive blending without a hard API 29+ dependency (BlendMode is API 29+). */
    private void applyAddBlend(Paint p) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                Class<?> blendMode = Class.forName("android.graphics.BlendMode");
                Object plus = java.lang.Enum.valueOf((Class) blendMode, "PLUS");
                Paint.class.getMethod("setBlendMode", blendMode).invoke(p, plus);
            } else {
                Class<?> clazz = Class.forName("android.graphics.PorterDuffXferMode");
                java.lang.reflect.Constructor<?> cons =
                        clazz.getConstructor(android.graphics.PorterDuff.Mode.class);
                p.setXfermode((android.graphics.Xfermode) cons.newInstance(android.graphics.PorterDuff.Mode.ADD));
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
                pY[i] -= (pSpeed[i] * dt * boost) / h;
                pX[i] += (float) (Math.sin(t * 0.35 + pPhase[i]) * 0.22 * dt * boost * density) / w;
                if (pY[i] < -0.02f) {
                    pY[i] = 1.02f;
                    pX[i] = random.nextFloat();
                }
                if (pX[i] < -0.02f) {
                    pX[i] += 1.04f;
                } else if (pX[i] > 1.02f) {
                    pX[i] -= 1.04f;
                }
            }
            int alpha = 60 + (int) (85 * (0.5 + 0.5 * Math.sin(t * 0.9 + pPhase[i] * 3)));
            particlePaint.setAlpha(alpha);
            canvas.drawCircle(pX[i] * w, pY[i] * h, pSize[i], particlePaint);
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
        super.onDetachedFromWindow();
    }
}
