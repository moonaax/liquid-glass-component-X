package com.glisse.liquid;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;

/**
 * iOS's slider: a rail, a fill, and a glass knob that magnifies what it passes
 * over, as glisse's lifted thumb does.
 */
public class GlassSlider extends ViewGroup implements GlassSurface {
    private final CapsuleShape shape = new CapsuleShape();

    private static final float HEIGHT_DP = 40f;
    // Leave room for the 48dp raised lens at either end of the track.
    private static final float INSET_DP = 8f;
    private static final float RAIL_DP = 6f;
    private static final float LIFTED_RAIL_DP = 8f;
    private static final float THUMB_W_DP = 48f;
    private static final float THUMB_H_DP = 32f;
    private static final float REST_SCALE = 0.72f;

    private final GlassThumb thumb;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rail = new RectF();

    private float progress = 0.35f;
    private float displayed = progress;
    private boolean following;
    private long lastFrame;
    private float followMs;
    private final Runnable follow = this::advanceThumb;
    private float thumbLeft;
    private float thumbTop;
    private int underlayVersion;
    private float lift;
    private boolean dragging;
    private int pointer = MotionEvent.INVALID_POINTER_ID;
    private final int slop;
    private float downX, downY, grabOffset;
    private boolean grabbed;
    private ValueAnimator progressAnimator;
    private ValueAnimator liftAnimator;
    private OnValueChangeListener listener;

    public interface OnValueChangeListener {
        void onValueChanged(GlassSlider slider, float progress);
    }

    public GlassSlider(Context context) {
        this(context, null);
    }

    public GlassSlider(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GlassSlider(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setWillNotDraw(false);
        thumb = new GlassThumb(context);
        final GlassStyle style = GlassStyle.clear();
        style.capsule = true;
        style.bend = 0.5f;
        style.dispersion = 0.9f;
        style.blurDp = 2f;
        style.shine = 0.6f;
        thumb.setStyle(style);
        addView(thumb);
        thumb.setUnderlay(new GlassUnderlay() {
            @Override
            public void drawUnderlay(Canvas canvas, float width, float height) {
                drawRail(canvas, true);
            }

            @Override
            public int underlayVersion() {
                return underlayVersion;
            }
        });
    }

    private GlassConfig.Preset preset;

    void applyPreset(GlassConfig.Preset p) {
        preset = p;
        underlayVersion++;
        thumb.restingColor = p.fill;
        setStyle(p.style.capsule(true));
        invalidate();
    }

    public void setStyle(GlassStyle style) {
        thumb.setStyle(style);
    }

    public float getProgress() {
        return progress;
    }

    public void setProgress(float progress) {
        setProgress(progress, false);
    }

    public void setProgress(float progress, boolean animate) {
        stopFollowing();
        if (progressAnimator != null) progressAnimator.cancel();
        final float clamped = Math.max(0f, Math.min(1f, progress));
        if (animate) {
            final ValueAnimator animator = ValueAnimator.ofFloat(displayed, clamped);
            progressAnimator = animator;
            animator.setDuration(220);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(a -> {
                displayed = this.progress = (float) a.getAnimatedValue();
                layoutThumb();
                underlayVersion++;
                thumb.refresh();
                invalidate();
            });
            animator.start();
            return;
        }
        displayed = this.progress = clamped;
        layoutThumb();
        underlayVersion++;
        thumb.refresh();
        invalidate();
    }

    public void setOnValueChangeListener(OnValueChangeListener listener) {
        this.listener = listener;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final float density = getResources().getDisplayMetrics().density;
        final int width = resolveSize((int) (240 * density), widthMeasureSpec);
        final int height = resolveSize((int) (HEIGHT_DP * density + 0.5f), heightMeasureSpec);
        setMeasuredDimension(width, height);
        final int tw = (int) (THUMB_W_DP * density + 0.5f);
        final int th = (int) (THUMB_H_DP * density + 0.5f);
        thumb.measure(MeasureSpec.makeMeasureSpec(tw, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(th, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        thumb.layout(0, 0, thumb.getMeasuredWidth(), thumb.getMeasuredHeight());
        layoutThumb();
    }

    private void layoutThumb() {
        final float density = getResources().getDisplayMetrics().density;
        final float inset = INSET_DP * density;
        final float restW = THUMB_W_DP * density * REST_SCALE;
        final float travel = Math.max(0, getWidth() - 2 * inset - restW);
        final float centerX = inset + restW / 2f + travel * displayed;
        final float centerY = getHeight() / 2f;
        thumbLeft = centerX - thumb.getWidth() / 2f;
        thumbTop = centerY - thumb.getHeight() / 2f;
        thumb.setTranslationX(thumbLeft);
        thumb.setTranslationY(thumbTop);
        final float scale = REST_SCALE + (1f - REST_SCALE) * lift;
        thumb.setLift(lift);
        thumb.setScaleX(scale);
        thumb.setScaleY(scale);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        drawRail(canvas, false);
        super.dispatchDraw(canvas);
    }

    private void drawRail(Canvas canvas, boolean underlay) {
        final GlassPalette palette = GlassPalette.of(getContext());
        final float density = getResources().getDisplayMetrics().density;
        if (underlay) canvas.translate(-thumbLeft, -thumbTop);

        final float inset = INSET_DP * density;
        final float railHeight = (underlay ? LIFTED_RAIL_DP : RAIL_DP) * density
                * (underlay ? (0.7f + 0.3f * lift) : 1f);
        final float cy = getHeight() / 2f;
        rail.set(inset, cy - railHeight / 2f, getWidth() - inset, cy + railHeight / 2f);

        paint.setColor(preset == null ? palette.rail : preset.track);
        shape.draw(canvas, paint, rail.left, rail.top, rail.right, rail.bottom, thumb.style.cornerSmoothing);

        // The thumb travels inside the track, but the fill spans its full width.
        if (displayed > 0f) {
            canvas.save();
            if (displayed < 1f) {
                canvas.clipRect(rail.left, rail.top, rail.left + rail.width() * displayed, rail.bottom);
            }
            paint.setColor(preset == null ? palette.fill : preset.accent);
            shape.draw(canvas, paint, rail.left, rail.top, rail.right, rail.bottom, thumb.style.cornerSmoothing);
            canvas.restore();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            finishTouch();
            return false;
        }
        final int index = event.findPointerIndex(pointer);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (progressAnimator != null) progressAnimator.cancel();
                pointer = event.getPointerId(0);
                // Reserve the first MOVE until we know the dominant axis.
                requestDisallowInterceptTouchEvent(true);
                downX = event.getX();
                downY = event.getY();
                grabOffset = downX - (thumbLeft + thumb.getWidth() / 2f);
                grabbed = Math.abs(grabOffset) <= 22f * getResources().getDisplayMetrics().density;
                if (grabbed) animateLift(1f);
                else grabOffset = 0f;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (index < 0) return true;
                if (!dragging) {
                    float dx = Math.abs(event.getX(index) - downX);
                    float dy = Math.abs(event.getY(index) - downY);
                    if (Math.max(dx, dy) <= slop) return true;
                    if (dy >= dx) {
                        finishTouch();
                        return true;
                    }
                    dragging = true;
                    if (!grabbed) animateLift(1f);
                }
                setProgressFromX(event.getX(index) - grabOffset);
                return true;
            case MotionEvent.ACTION_POINTER_UP:
                if (event.getActionIndex() == index) finishTouch();
                return true;
            case MotionEvent.ACTION_UP:
                if (index >= 0) {
                    if (dragging) setProgressFromX(event.getX(index) - grabOffset);
                    else {
                        if (!grabbed) setProgressFromX(downX);
                        performClick();
                    }
                }
                finishTouch();
                return true;
            case MotionEvent.ACTION_CANCEL:
                finishTouch();
                return true;
            default:
                return true;
        }
    }

    private void finishTouch() {
        if (pointer == MotionEvent.INVALID_POINTER_ID) return;
        requestDisallowInterceptTouchEvent(false);
        if (grabbed || dragging) animateLift(0f);
        pointer = MotionEvent.INVALID_POINTER_ID;
        dragging = false;
        grabbed = false;
    }

    private void setProgressFromX(float x) {
        final float density = getResources().getDisplayMetrics().density;
        final float inset = INSET_DP * density;
        final float size = THUMB_W_DP * density * REST_SCALE;
        final float travel = Math.max(1, getWidth() - 2 * inset - size);
        final float value = Math.max(0f, Math.min(1f, (x - inset - size / 2f) / travel));
        if (progress == value) return;
        progress = value;
        // Only ease the visual position. Keep the input value and callbacks immediate.
        followMs = dragging ? 42f : 48f;
        if (dragging) {
            float gap = 16f * density / travel;
            displayed = Math.max(value - gap, Math.min(value + gap, displayed));
        }
        if (!following) {
            following = true;
            lastFrame = android.view.animation.AnimationUtils.currentAnimationTimeMillis();
            postOnAnimation(follow);
        }
        if (listener != null) listener.onValueChanged(this, progress);
    }

    private void advanceThumb() {
        long now = android.view.animation.AnimationUtils.currentAnimationTimeMillis();
        long dt = Math.max(1L, now - lastFrame);
        lastFrame = now;
        displayed += (progress - displayed) * (1f - (float) Math.exp(-dt / followMs));
        following = Math.abs(progress - displayed) * getWidth() > 0.35f;
        if (following) postOnAnimation(follow);
        else displayed = progress;
        layoutThumb();
        underlayVersion++;
        thumb.refresh();
        invalidate();
    }

    private void stopFollowing() {
        if (following) removeCallbacks(follow);
        following = false;
    }

    @Override
    protected void onDetachedFromWindow() {
        stopFollowing();
        displayed = progress;
        super.onDetachedFromWindow();
    }

    private void animateLift(float target) {
        if (liftAnimator != null) liftAnimator.cancel();
        liftAnimator = ValueAnimator.ofFloat(lift, target);
        liftAnimator.setDuration(target > lift ? 110 : 200);
        liftAnimator.addUpdateListener(animation -> {
            lift = (float) animation.getAnimatedValue();
            layoutThumb();
            underlayVersion++;
            thumb.refresh();
            invalidate();
        });
        liftAnimator.start();
    }


    @Override
    public void draw(Canvas canvas) {
        if (GlassScene.isCapturing()) return;
        super.draw(canvas);
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return "android.widget.SeekBar";
    }
}
