package com.familyhub.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlendMode;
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
 * PS5-inspired living background: near-black blue base, four soft additive
 * aurora glows (teal / blue / violet) and a sparse field of slowly drifting
 * dust motes. Pure Canvas, no bitmaps, all shaders/paints preallocated in
 * onSizeChanged so the draw loop does no allocation. Respects the system
 * animator-duration scale: freezes instantly when animations are disabled.
 */
public class AuroraView extends View {

    // blob: centerX fraction, centerY fraction, radius fraction, colour
    private static final float[][] BLOBS = {
            {0.18f, 0.22f, 0.55f, 0xFF0E7EA4},
            {0.82f, 0.30f, 0.62f, 0xFF1450A0},
            {0.62f, 0.88f, 0.58f, 0xFF5B2A86},
            {0.30f, 0.82f, 0.48f, 0xFF0B4F6C},
    };
    private static final int PARTICLE_COUNT = 150;

    private final Paint bgPaint = new Paint();
    private final Paint[] blobPaints = new Paint[BLOBS.length];
    private final Paint particlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap bgCache;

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
            pSpeed[i] = density * (3f + depth * 15f);
            pSize[i] = density * (0.5f + depth * 2.1f);
            pPhase[i] = random.nextFloat() * (float) (Math.PI * 2);
        }
    }

    public void setParticlesEnabled(boolean enabled) {
        particlesEnabled = enabled;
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
        bgPaint.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xFF0A1B33, 0xFF050A16, 0xFF02040A},
                null, Shader.TileMode.CLAMP));
        float maxDim = Math.max(w, h);
        for (int i = 0; i < BLOBS.length; i++) {
            float cx = BLOBS[i][0] * w;
            float cy = BLOBS[i][1] * h;
            float r = BLOBS[i][2] * maxDim;
            int rgb = (int) BLOBS[i][3];
            int center = (rgb & 0x00FFFFFF) | 0x73000000; // alpha ~115, stronger PS-style glow
            Paint p = new Paint();
            p.setBlendMode(BlendMode.PLUS);
            p.setShader(new RadialGradient(cx, cy, r, center, 0x00000000, Shader.TileMode.CLAMP));
            blobPaints[i] = p;
        }
        buildBgCache(w, h);
        lastFrameNs = System.nanoTime();
    }

    /** Pre-renders gradient + aurora blobs once per size; frames then just blit it. */
    private void buildBgCache(int w, int h) {
        if (bgCache != null && bgCache.getWidth() == w && bgCache.getHeight() == h) {
            return;
        }
        if (bgCache != null) {
            bgCache.recycle();
            bgCache = null;
        }
        try {
            bgCache = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bgCache);
            c.drawRect(0, 0, w, h, bgPaint);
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
        if (bgCache != null) {
            canvas.drawBitmap(bgCache, 0, 0, null);
        } else {
            canvas.drawRect(0, 0, w, h, bgPaint);
            for (int i = 0; i < BLOBS.length; i++) {
                if (blobPaints[i] != null) {
                    canvas.drawCircle(BLOBS[i][0] * w, BLOBS[i][1] * h,
                            BLOBS[i][2] * Math.max(w, h), blobPaints[i]);
                }
            }
        }

        if (!particlesEnabled) {
            return;
        }
        long now = System.nanoTime();
        float dt = (now - lastFrameNs) / 1_000_000_000f;
        lastFrameNs = now;
        if (dt > 0.05f) {
            dt = 0.05f;
        }
        boolean animate = animationsOn();
        double t = now / 1_000_000_000.0;
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            if (animate) {
                pY[i] -= (pSpeed[i] * dt) / h;
                pX[i] += (float) (Math.sin(t * 0.35 + pPhase[i]) * 0.10 * dt * density) / w;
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
        if (running && animate) {
            postInvalidateDelayed(33); // ~30 fps is plenty for drifting motes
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
