package com.glisse.liquid;

import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.Shape;
import android.os.Build;

/** Reuses the same contour for solid fills, ripple masks, shadows and clips. */
final class CapsuleShape {
    private final Path path = new Path();
    private float width = -1, height, amount;

    Path path(float w, float h, float smoothing) {
        if (width != w || height != h || amount != smoothing) {
            width = w;
            height = h;
            amount = smoothing;
            ContinuousCorners.capsule(path, w, h, smoothing);
        }
        return path;
    }

    void draw(Canvas canvas, Paint paint, float left, float top, float right, float bottom, float smoothing) {
        if (right <= left || bottom <= top) return;
        canvas.save();
        canvas.translate(left, top);
        canvas.drawPath(path(right - left, bottom - top, smoothing), paint);
        canvas.restore();
    }

    void outline(Outline out, int w, int h, float smoothing) {
        if (Build.VERSION.SDK_INT >= 30) out.setPath(path(w, h, smoothing));
        else out.setRoundRect(0, 0, w, h, Math.min(w, h) / 2f);
    }

    static ShapeDrawable background(int color, float smoothing) {
        CapsuleShape capsule = new CapsuleShape();
        ShapeDrawable drawable = new ShapeDrawable(new Shape() {
            @Override public void draw(Canvas canvas, Paint paint) {
                canvas.drawPath(capsule.path(getWidth(), getHeight(), smoothing), paint);
            }
            @Override public void getOutline(Outline out) {
                capsule.outline(out, (int) getWidth(), (int) getHeight(), smoothing);
            }
        });
        drawable.getPaint().setColor(color);
        return drawable;
    }
}
