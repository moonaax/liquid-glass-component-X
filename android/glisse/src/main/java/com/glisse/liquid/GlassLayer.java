package com.glisse.liquid;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;

/** A linear layout whose background and earlier children are visible to nested glass. */
public class GlassLayer extends LinearLayout {
    final LayerStack stack = new LayerStack(this, super::drawChild);

    public GlassLayer(Context context) { this(context, null); }
    public GlassLayer(Context context, AttributeSet attrs) { this(context, attrs, 0); }
    public GlassLayer(Context context, AttributeSet attrs, int style) { super(context, attrs, style); }

    @Override protected void dispatchDraw(Canvas canvas) {
        GlassScene scene = GlassPainter.findScene(this);
        if (scene == null || scene.liveSource() == null || !canvas.isHardwareAccelerated()) {
            super.dispatchDraw(canvas);
            return;
        }
        stack.begin(scene, canvas, null, null);
        try {
            super.dispatchDraw(canvas);
        } finally {
            stack.end();
        }
    }

    @Override protected boolean drawChild(Canvas canvas, View child, long time) {
        return stack.draw(canvas, child, time);
    }

    @Override protected void onDetachedFromWindow() {
        stack.clear();
        super.onDetachedFromWindow();
    }
}
