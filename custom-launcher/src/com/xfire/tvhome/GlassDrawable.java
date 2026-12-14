package com.xfire.tvhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Apple-style "liquid glass": a pre-blurred copy of the current wallpaper
 * clipped to a rounded rect, a vertical scrim for legibility, a top sheen
 * and a hairline light border.
 *
 * Fire OS 8 is Android 11, so RenderEffect/background blur is not available;
 * MainActivity hands us a cheaply blurred, heavily downscaled bitmap instead
 * (see frostBlur) and we scale it up with bilinear filtering, which reads as
 * frosted glass and costs nothing per frame.
 */
public class GlassDrawable extends Drawable {

    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF rect = new RectF();
    private final RectF borderRect = new RectF();
    private final RectF dst = new RectF();

    private final float radiusPx;
    private final int tintTop;
    private final int tintBottom;
    private Bitmap backdrop;

    public GlassDrawable(float radiusPx, int tintTop, int tintBottom) {
        this.radiusPx = radiusPx;
        this.tintTop = tintTop;
        this.tintBottom = tintBottom;
    }

    /** The blurred wallpaper (or null to fall back to tint only). */
    public void setBackdrop(Bitmap bmp) {
        this.backdrop = bmp;
        invalidateSelf();
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) {
            return;
        }
        rect.set(b);
        clip.reset();
        clip.addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW);
        int save = canvas.save();
        canvas.clipPath(clip);
        if (backdrop != null && !backdrop.isRecycled()) {
            // Centre-crop the blurred wallpaper into the glass.
            float s = Math.max(rect.width() / (float) backdrop.getWidth(),
                    rect.height() / (float) backdrop.getHeight());
            float dw = backdrop.getWidth() * s;
            float dh = backdrop.getHeight() * s;
            dst.set(rect.centerX() - dw / 2f, rect.centerY() - dh / 2f,
                    rect.centerX() + dw / 2f, rect.centerY() + dh / 2f);
            canvas.drawBitmap(backdrop, null, dst, bitmapPaint);
        }
        tintPaint.setShader(new LinearGradient(0, rect.top, 0, rect.bottom,
                tintTop, tintBottom, Shader.TileMode.CLAMP));
        canvas.drawRect(rect, tintPaint);
        // Bright top half: the "light catching the glass" sheen.
        sheenPaint.setShader(new LinearGradient(0, rect.top,
                0, rect.top + rect.height() * 0.48f,
                0x2BFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRect(rect, sheenPaint);
        canvas.restoreToCount(save);

        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Math.max(1f, radiusPx * 0.06f));
        borderPaint.setColor(0x3DFFFFFF);
        borderRect.set(rect);
        borderRect.inset(borderPaint.getStrokeWidth() / 2f, borderPaint.getStrokeWidth() / 2f);
        canvas.drawRoundRect(borderRect, radiusPx, radiusPx, borderPaint);
    }

    @Override public void setAlpha(int alpha) {
        bitmapPaint.setAlpha(alpha);
        tintPaint.setAlpha(alpha);
    }

    @Override public void setColorFilter(android.graphics.ColorFilter cf) {
        bitmapPaint.setColorFilter(cf);
        tintPaint.setColorFilter(cf);
    }

    @Override public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
