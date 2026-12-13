package com.glisse.liquid;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** The system's spinner: eight blades fading round, as iOS draws it. */
public class GlassSpinner extends View {
    private final CapsuleShape shape = new CapsuleShape();

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float smoothing;

    void applyPreset(GlassConfig.Preset p) {
        smoothing = p.style.cornerSmoothing;
        setColor(p.ink);
    }
    private ValueAnimator animator;
    private float turn;
    private int opacity;

    public void setColor(int color) {
        paint.setColor(color);
        opacity = paint.getAlpha();
        invalidate();
    }

    public GlassSpinner(Context context) {
        this(context, null);
    }

    public GlassSpinner(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GlassSpinner(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setColor(GlassPalette.of(context).muted);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final float density = getResources().getDisplayMetrics().density;
        final int size = resolveSize(Math.round(22 * density), widthMeasureSpec);
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        start();
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    private void start() {
        if (animator != null) return;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(900);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            turn = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    private void stop() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float density = getResources().getDisplayMetrics().density;
        final float cx = getWidth() / 2f;
        final float cy = getHeight() / 2f;
        final float outer = Math.min(getWidth(), getHeight()) / 2f - 1 * density;
        final float inner = outer * 0.52f;
        float r = Math.max(1.5f, outer * 0.18f) / 2;

        for (int i = 0; i < 8; i++) {
            final float alpha = 0.15f + 0.85f * ((i / 8f + turn) % 1f);
            paint.setAlpha(Math.round(opacity * alpha));
            canvas.save();
            canvas.rotate(i * 45f, cx, cy);
            shape.draw(canvas, paint, cx + inner - r, cy - r, cx + outer + r, cy + r, smoothing);
            canvas.restore();
        }
    }
}
