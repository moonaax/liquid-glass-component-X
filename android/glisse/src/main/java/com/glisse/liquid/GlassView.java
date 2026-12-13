package com.glisse.liquid;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;

/**
 * A panel of glass. Put anything you like inside it.
 *
 * <pre>
 * GlassView panel = new GlassView(context);
 * panel.setStyle(GlassStyle.glass().radius(24));
 * panel.addView(label);
 * </pre>
 */
public class GlassView extends FrameLayout implements GlassSurface {

    LayerStack stack;
    protected final GlassPainter painter;
    protected GlassStyle style;

    public GlassView(Context context) {
        this(context, null);
    }

    public GlassView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GlassView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        painter = new GlassPainter(this);
        style = GlassStyle.glass();
        setWillNotDraw(false);
    }

    public void setStyle(GlassStyle style) {
        this.style = style != null ? style : GlassStyle.glass();
        painter.invalidate();
    }

    public GlassStyle getStyle() {
        return style;
    }

    public void setCornerRadius(float dp) {
        style.radius(dp);
        painter.invalidate();
    }

    public void setGlassyColor(int argb) {
        style.color(argb);
        painter.invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        painter.invalidate();
    }

    @Override
    public void draw(Canvas canvas) {
        if (GlassScene.isCapturing()) return;
        super.draw(canvas);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        GlassScene scene = getChildCount() == 0 ? null : GlassPainter.findScene(this);
        if (scene == null || scene.liveSource() == null || !canvas.isHardwareAccelerated()) {
            painter.draw(canvas, style);
            super.dispatchDraw(canvas);
            return;
        }
        if (stack == null) stack = new LayerStack(this, super::drawChild);
        stack.begin(scene, canvas, painter, style);
        try {
            super.dispatchDraw(canvas);
        } finally {
            stack.end();
        }
    }

    @Override protected boolean drawChild(Canvas canvas, View child, long time) {
        return stack == null ? super.drawChild(canvas, child, time) : stack.draw(canvas, child, time);
    }

    @Override protected void onDetachedFromWindow() {
        stack = null;
        super.onDetachedFromWindow();
    }

}
