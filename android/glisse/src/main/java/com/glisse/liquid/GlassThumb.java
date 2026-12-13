package com.glisse.liquid;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;

/**
 * A small lens, such as a switch's thumb or a slider's knob: glass over
 * whatever its host draws beneath it.
 */
class GlassThumb extends View implements GlassSurface {
    private final CapsuleShape shape = new CapsuleShape();

    final GlassPainter painter;
    GlassStyle style;
    private final android.graphics.Paint surface = new android.graphics.Paint(3);
    private float lift;
    int restingColor = 0xFFFFFFFF;

    void setLift(float amount) {
        lift = Math.max(0f, Math.min(1f, amount));
        invalidate();
    }

    GlassThumb(Context context) {
        super(context);
        setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View view, android.graphics.Outline outline) {
                shape.outline(outline, view.getWidth(), view.getHeight(), style.cornerSmoothing);
            }
        });
        setElevation(3f * getResources().getDisplayMetrics().density);
        painter = new GlassPainter(this);
        style = GlassStyle.clear();
        style.capsule = true;
        style.bend = 0.28f;
        style.dispersion = 1f;
        style.blurDp = 2f;
        style.shine = 0.55f;
    }

    void setUnderlay(GlassUnderlay underlay) {

        painter.setUnderlay(underlay);
    }

    void setStyle(GlassStyle style) {
        this.style = style != null ? style : GlassStyle.clear();
        invalidateOutline();
        painter.invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        painter.invalidate();
    }

    void refresh() {
        painter.invalidate();
    }

    @Override
    public void draw(Canvas canvas) {
        if (GlassScene.isCapturing()) return;
        super.draw(canvas);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (lift > 0f) painter.draw(canvas, style);
        surface.setColor(restingColor);
        surface.setAlpha(Math.round(surface.getAlpha() * (1f - 0.87f * lift)));
        canvas.drawPath(shape.path(getWidth(), getHeight(), style.cornerSmoothing), surface);
    }

}
