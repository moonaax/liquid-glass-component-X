package com.glisse.liquid;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** A glass capsule that fills with colour, iOS's determinate progress bar. */
public class GlassProgress extends View implements GlassSurface {
    private final CapsuleShape shape = new CapsuleShape();

    private final GlassPainter painter;
    private GlassStyle style;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private float progress = 0.4f;
    private int color = 0;

    public GlassProgress(Context context) {
        this(context, null);
    }

    public GlassProgress(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GlassProgress(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        painter = new GlassPainter(this);
        style = GlassStyle.clear();
        style.capsule = true;
        style.bend = 0.6f;
        style.blurDp = 3f;
        style.dropShadow = false;
    }

    void applyPreset(GlassConfig.Preset p) {
        style = p.style.capsule(true);
        setProgressColor(p.accent);
        painter.invalidate();
    }

    public void setProgress(float progress) {
        this.progress = Math.max(0f, Math.min(1f, progress));
        invalidate();
    }

    public float getProgress() {
        return progress;
    }

    public void setProgressColor(int color) {
        this.color = color;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final float density = getResources().getDisplayMetrics().density;
        final int height = resolveSize(Math.round(9 * density), heightMeasureSpec);
        final int width = resolveSize(Math.round(200 * density), widthMeasureSpec);
        setMeasuredDimension(width, height);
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
    protected void onDraw(Canvas canvas) {
        painter.draw(canvas, style);
        final float radius = getHeight() / 2f;
        rect.set(0, 0, Math.max(radius * 2, getWidth() * progress), getHeight());
        paint.setColor(color != 0 ? color : GlassPalette.of(getContext()).fill);
        if (progress > 0) shape.draw(canvas, paint, rect.left, rect.top, rect.right, rect.bottom, style.cornerSmoothing);
    }

}
