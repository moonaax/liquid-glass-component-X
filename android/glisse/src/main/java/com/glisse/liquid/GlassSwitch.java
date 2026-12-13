package com.glisse.liquid;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;

/**
 * iOS's glass switch: a capsule track with a lens for a thumb, which bends the
 * track as it slides.
 */
public class GlassSwitch extends ViewGroup implements GlassSurface {
    private final CapsuleShape shape = new CapsuleShape();

    private static final float WIDTH_DP = 62f;
    private static final float HEIGHT_DP = 44f;
    private static final float TRACK_INSET_X_DP = 3f;
    private static final float TRACK_HEIGHT_DP = 28f;
    private static final float THUMB_W_DP = 34f;
    private static final float THUMB_H_DP = 24f;

    private final GlassThumb thumb;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF track = new RectF();
    private boolean checked;
    private float position;
    private ValueAnimator animator;
    private OnCheckedChangeListener listener;
    private int underlayVersion;
    private float thumbLeft;
    private float thumbTop;

    public interface OnCheckedChangeListener {
        void onCheckedChanged(GlassSwitch view, boolean checked);
    }

    public GlassSwitch(Context context) {
        this(context, null);
    }

    public GlassSwitch(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GlassSwitch(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWillNotDraw(false);
        setClickable(true);
        setFocusable(true);
        thumb = new GlassThumb(context);
        addView(thumb);
        thumb.setUnderlay(new GlassUnderlay() {
            @Override
            public void drawUnderlay(Canvas canvas, float width, float height) {
                drawTrack(canvas, true);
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

    @Override
    public void setPressed(boolean pressed) {
        super.setPressed(pressed);
        if (thumb == null || (animator != null && animator.isRunning())) return;
        thumb.setLift(pressed ? 1f : 0f);
        thumb.setScaleX(pressed ? 1.18f : 1f);
        thumb.setScaleY(pressed ? 1.22f : 1f);
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean checked) {
        setChecked(checked, true);
    }

    public void setChecked(boolean checked, boolean animate) {
        if (this.checked == checked) return;
        this.checked = checked;
        if (animator != null) animator.cancel();
        final float target = checked ? 1f : 0f;
        if (!animate) {
            thumb.setLift(0f);
            position = target;
            thumb.setScaleX(1f);
            thumb.setScaleY(1f);
            layoutThumb();
            underlayVersion++;
            thumb.refresh();
            invalidate();
            notifyListener();
            return;
        }
        animator = ValueAnimator.ofFloat(position, target);
        animator.setDuration(checked ? 320 : 260);
        animator.setInterpolator(new OvershootInterpolator(checked ? 0.9f : 0.4f));
        animator.addUpdateListener(animation -> {
            position = (float) animation.getAnimatedValue();
            float lift = Math.max(0f, 4f * position * (1f - position));
            thumb.setLift(lift);
            thumb.setScaleX(1f + lift * 0.18f);
            thumb.setScaleY(1f + lift * 0.22f);
            layoutThumb();
            underlayVersion++;
            thumb.refresh();
            invalidate();
        });
        animator.start();
        notifyListener();
    }

    public void setOnCheckedChangeListener(OnCheckedChangeListener listener) {
        this.listener = listener;
    }

    private void notifyListener() {
        if (listener != null) listener.onCheckedChanged(this, checked);
    }

    @Override
    public boolean performClick() {
        setChecked(!checked);
        return super.performClick();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final float density = getResources().getDisplayMetrics().density;
        final int width = (int) (WIDTH_DP * density + 0.5f);
        final int height = (int) (HEIGHT_DP * density + 0.5f);
        setMeasuredDimension(resolveSize(width, widthMeasureSpec), resolveSize(height, heightMeasureSpec));
        final int thumbW = (int) (THUMB_W_DP * density + 0.5f);
        final int thumbH = (int) (THUMB_H_DP * density + 0.5f);
        thumb.measure(MeasureSpec.makeMeasureSpec(thumbW, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(thumbH, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        thumb.layout(0, 0, thumb.getMeasuredWidth(), thumb.getMeasuredHeight());
        final float density = getResources().getDisplayMetrics().density;
        track.set(TRACK_INSET_X_DP * density, Math.max(0f, (getHeight() - TRACK_HEIGHT_DP * density) / 2f),
                getWidth() - TRACK_INSET_X_DP * density, getHeight() - Math.max(0f, (getHeight() - TRACK_HEIGHT_DP * density) / 2f));
        layoutThumb();
    }

    private void layoutThumb() {
        final float travel = Math.max(0, track.width() - thumb.getWidth() - 4f * getResources().getDisplayMetrics().density);
        thumbLeft = track.left + 2f * getResources().getDisplayMetrics().density + travel * position;
        thumbTop = (getHeight() - thumb.getHeight()) / 2f;
        thumb.setTranslationX(thumbLeft);
        thumb.setTranslationY(thumbTop);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        drawTrack(canvas, false);
        super.dispatchDraw(canvas);
    }

    private void drawTrack(Canvas canvas, boolean underlay) {
        final GlassPalette palette = GlassPalette.of(getContext());
        final float density = getResources().getDisplayMetrics().density;
        final float insetY = Math.max(0f, (getHeight() - TRACK_HEIGHT_DP * density) / 2f);
        track.set(TRACK_INSET_X_DP * density, insetY,
                getWidth() - TRACK_INSET_X_DP * density, getHeight() - insetY);
        if (underlay) canvas.translate(-thumbLeft, -thumbTop);

        // Under the thumb, the track is drawn a little smaller, so the glass
        // rings it, as Aave's switch draws it (glisse's .lg-switch-inset).
        final float pad = underlay ? 4f * density : 0f;
        final float left = track.left + pad;
        final float top = track.top + pad;
        final float right = track.right - pad;
        final float bottom = track.bottom - pad;
        if (right - left <= 0 || bottom - top <= 0) return;
        float smoothing = thumb.style.cornerSmoothing;

        paint.setColor(preset == null ? blend(palette.track, palette.on, position)
                : blend(preset.track, preset.accent, position));
        shape.draw(canvas, paint, left, top, right, bottom, smoothing);

        if (!underlay) {
            paint.setColor(0x06000000);
            shape.draw(canvas, paint, left, top, right, bottom, smoothing);
        }
    }

    /** An ARGB blend, as CSS mixes the on colour over the track. */
    static int blend(int from, int to, float t) {
        t = Math.max(0f, Math.min(1f, t));
        final float fa = Color.alpha(from) / 255f;
        final float ta = Color.alpha(to) / 255f;
        final float a = fa + (ta - fa) * t;
        if (a <= 0) return 0;
        final float r = (Color.red(from) * fa * (1 - t) + Color.red(to) * ta * t) / a;
        final float g = (Color.green(from) * fa * (1 - t) + Color.green(to) * ta * t) / a;
        final float b = (Color.blue(from) * fa * (1 - t) + Color.blue(to) * ta * t) / a;
        return Color.argb(Math.round(a * 255), clamp255(Math.round(r)),
                clamp255(Math.round(g)), clamp255(Math.round(b)));
    }

    private static int clamp255(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }


    @Override
    public void draw(Canvas canvas) {
        if (GlassScene.isCapturing()) return;
        super.draw(canvas);
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return "android.widget.Switch";
    }
}
