package com.arafat.multimuse;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** A ring around an account's badge: the part of the weekly limit that is left. */
class Ring extends Drawable {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int left, track;
    private final float width;

    Ring(int left, int track, float width) { this.left = left; this.track = track; this.width = width; }

    static int color(int left) { return left > 40 ? 0xFF2E9E5B : left > 15 ? 0xFFD9941A : 0xFFD0453B; }

    @Override public void draw(Canvas c) {
        RectF r = new RectF(getBounds());
        r.inset(width / 2, width / 2);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(track);
        c.drawOval(r, p);
        if (left <= 0) return;
        p.setColor(color(left));
        c.drawArc(r, -90, 3.6f * left, false, p);
    }

    @Override public void setAlpha(int a) {}
    @Override public void setColorFilter(ColorFilter f) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
